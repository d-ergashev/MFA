package com.example.sentinel.vision.verification

import com.example.sentinel.authentication.SentinelVerificationResult
import com.example.sentinel.vision.camera.CameraPermissionState
import com.example.sentinel.vision.model.VisionAnalysisResult
import kotlin.math.abs

/**
 * Deterministic sequential state machine driving the 7-step SENTINEL X
 * Real Vision verification wizard.
 *
 * Enforces strict step ordering, temporal transitions (open->closed->open blink,
 * left->right->straight head movement, open->close mouth movement), timeouts,
 * session ID stale-callback rejection, and retry/reset safety.
 */
class SequentialVerificationEngine(
    private val config: VerificationConfig = VerificationConfig()
) {
    companion object {
        val REQUIRED_BLENDSHAPES = listOf(
            "eyeBlinkLeft",
            "eyeBlinkRight",
            "jawOpen",
            "mouthSmileLeft",
            "mouthSmileRight",
            "browInnerUp"
        )
    }

    private var uiState = VerificationUiState()
    private var stepEnteredTimeMs = 0L

    // Step 2: Face stability tracking
    private var faceStableSinceMs: Long? = null

    // Step 3: Blink state tracking
    private var blinkPhase = BlinkPhase.WAIT_FOR_OPEN

    // Step 4: Head movement tracking
    private var headSubStep = HeadMovementSubStep.TURN_LEFT
    private var headHoldSinceMs: Long? = null

    // Step 5: Mouth movement tracking
    private var mouthSubStep = MouthMovementSubStep.OPEN_MOUTH
    private var mouthHoldSinceMs: Long? = null

    // Step 6: Signal analysis tracking
    private var signalStartMs: Long? = null
    private var validSignalFrames = 0
    private var lastSignalTimestampMs = -1L

    private var permissionState = CameraPermissionState.NOT_REQUESTED
    private var isCameraBound = false
    private var isModelLoaded = false
    private var hasReceivedStreamFrame = false

    fun currentState(): VerificationUiState = uiState

    /**
     * Resets the entire verification session back to Step 1 and increments [sessionId]
     * so any in-flight callbacks from an older session are ignored.
     */
    fun resetSession(nowMs: Long): VerificationUiState {
        val nextSessionId = uiState.sessionId + 1L
        clearTemporalTrackers()
        isCameraBound = false
        hasReceivedStreamFrame = false
        stepEnteredTimeMs = nowMs

        val initialResults = VerificationUiState.defaultStepResults().toMutableMap()
        val (initialState, initialStatus, reason) = when (permissionState) {
            CameraPermissionState.GRANTED -> {
                initialResults[VerificationStep.CAMERA_INIT] = StepUiStatus.IN_PROGRESS
                Triple(
                    VerificationState.CAMERA_INITIALIZING,
                    StepUiStatus.IN_PROGRESS,
                    VerificationFailureReason.NONE
                )
            }
            CameraPermissionState.DENIED_CAN_RETRY -> {
                initialResults[VerificationStep.CAMERA_INIT] = StepUiStatus.RETRY
                Triple(
                    VerificationState.CAMERA_PERMISSION,
                    StepUiStatus.RETRY,
                    VerificationFailureReason.PERMISSION_DENIED
                )
            }
            CameraPermissionState.PERMANENTLY_DENIED -> {
                initialResults[VerificationStep.CAMERA_INIT] = StepUiStatus.FAILED
                Triple(
                    VerificationState.FAILED,
                    StepUiStatus.FAILED,
                    VerificationFailureReason.PERMISSION_PERMANENTLY_DENIED
                )
            }
            CameraPermissionState.NOT_REQUESTED -> {
                initialResults[VerificationStep.CAMERA_INIT] = StepUiStatus.WAITING
                Triple(
                    VerificationState.CAMERA_PERMISSION,
                    StepUiStatus.WAITING,
                    VerificationFailureReason.PERMISSION_REQUIRED
                )
            }
        }

        uiState = VerificationUiState(
            state = initialState,
            currentStep = VerificationStep.CAMERA_INIT,
            stepStatus = initialStatus,
            stepResults = initialResults,
            attentionOrFailureReason = reason,
            failedAtStep = if (initialState == VerificationState.FAILED) VerificationStep.CAMERA_INIT else null,
            sessionStartTimeMs = nowMs,
            sessionId = nextSessionId
        )
        return uiState
    }

    /**
     * Updates camera permission status and advances Step 1 to camera initialization once granted.
     */
    fun onPermissionChanged(newPermissionState: CameraPermissionState, nowMs: Long): VerificationUiState {
        permissionState = newPermissionState
        if (uiState.state == VerificationState.VERIFICATION_SUMMARY ||
            uiState.state == VerificationState.MFA_CONTINUATION
        ) {
            return uiState
        }

        val results = uiState.stepResults.toMutableMap()
        return when (newPermissionState) {
            CameraPermissionState.GRANTED -> {
                if (uiState.state == VerificationState.CAMERA_PERMISSION ||
                    (uiState.state == VerificationState.FAILED &&
                        (uiState.attentionOrFailureReason == VerificationFailureReason.PERMISSION_DENIED ||
                            uiState.attentionOrFailureReason == VerificationFailureReason.PERMISSION_PERMANENTLY_DENIED))
                ) {
                    stepEnteredTimeMs = nowMs
                    results[VerificationStep.CAMERA_INIT] = StepUiStatus.IN_PROGRESS
                    uiState = uiState.copy(
                        state = VerificationState.CAMERA_INITIALIZING,
                        currentStep = VerificationStep.CAMERA_INIT,
                        stepStatus = StepUiStatus.IN_PROGRESS,
                        stepResults = results,
                        attentionOrFailureReason = VerificationFailureReason.NONE,
                        failedAtStep = null,
                        remainingStepSeconds = (config.cameraInitTimeoutMs / 1000L).toInt()
                    )
                    tryAdvanceFromCameraInit(nowMs)
                } else {
                    uiState
                }
            }
            CameraPermissionState.DENIED_CAN_RETRY -> {
                results[VerificationStep.CAMERA_INIT] = StepUiStatus.RETRY
                uiState = uiState.copy(
                    state = VerificationState.CAMERA_PERMISSION,
                    currentStep = VerificationStep.CAMERA_INIT,
                    stepStatus = StepUiStatus.RETRY,
                    stepResults = results,
                    attentionOrFailureReason = VerificationFailureReason.PERMISSION_DENIED
                )
                uiState
            }
            CameraPermissionState.PERMANENTLY_DENIED -> {
                failAtStep(
                    step = VerificationStep.CAMERA_INIT,
                    reason = VerificationFailureReason.PERMISSION_PERMANENTLY_DENIED
                )
            }
            CameraPermissionState.NOT_REQUESTED -> {
                results[VerificationStep.CAMERA_INIT] = StepUiStatus.WAITING
                uiState = uiState.copy(
                    state = VerificationState.CAMERA_PERMISSION,
                    currentStep = VerificationStep.CAMERA_INIT,
                    stepStatus = StepUiStatus.WAITING,
                    stepResults = results,
                    attentionOrFailureReason = VerificationFailureReason.PERMISSION_REQUIRED
                )
                uiState
            }
        }
    }

    fun onModelLoadChanged(loaded: Boolean, failed: Boolean, nowMs: Long): VerificationUiState {
        isModelLoaded = loaded
        if (failed && uiState.state == VerificationState.CAMERA_INITIALIZING) {
            return failAtStep(
                step = VerificationStep.CAMERA_INIT,
                reason = VerificationFailureReason.MODEL_LOAD_FAILED
            )
        }
        return tryAdvanceFromCameraInit(nowMs)
    }

    fun onCameraBound(nowMs: Long): VerificationUiState {
        isCameraBound = true
        return tryAdvanceFromCameraInit(nowMs)
    }

    fun onCameraUnavailable(): VerificationUiState {
        isCameraBound = false
        hasReceivedStreamFrame = false
        return failAtStep(
            step = VerificationStep.CAMERA_INIT,
            reason = VerificationFailureReason.CAMERA_UNAVAILABLE
        )
    }

    /**
     * Marks that CameraX actually delivered a streaming frame.
     * Step 1 passes ONLY once camera is bound, model is loaded, and frames are streaming.
     */
    fun onCameraStreamFrameReceived(nowMs: Long): VerificationUiState {
        hasReceivedStreamFrame = true
        if (!uiState.cameraFramesStreaming) {
            uiState = uiState.copy(cameraFramesStreaming = true)
        }
        return tryAdvanceFromCameraInit(nowMs)
    }

    /**
     * Handles app backgrounding or camera interruption during active verification.
     * Prevents advancing with stale frames and lets the user resume cleanly via Retry.
     */
    fun onCameraInterrupted(): VerificationUiState {
        isCameraBound = false
        hasReceivedStreamFrame = false
        uiState = uiState.copy(cameraFramesStreaming = false)

        val state = uiState.state
        if (state == VerificationState.FACE_DETECTION ||
            state == VerificationState.EYE_BLINK ||
            state == VerificationState.HEAD_MOVEMENT ||
            state == VerificationState.MOUTH_MOVEMENT ||
            state == VerificationState.FACIAL_SIGNAL_ANALYSIS
        ) {
            return failAtStep(
                step = uiState.currentStep,
                reason = VerificationFailureReason.CAMERA_INTERRUPTED
            )
        }
        return uiState
    }

    /**
     * Evaluates a live MediaPipe frame against the currently active step.
     * Drops callbacks carrying an outdated [frameSessionId].
     */
    fun onVisionResult(
        result: VisionAnalysisResult,
        nowMs: Long,
        frameSessionId: Long = uiState.sessionId
    ): VerificationUiState {
        if (frameSessionId != uiState.sessionId) return uiState

        if (!hasReceivedStreamFrame) {
            hasReceivedStreamFrame = true
            uiState = uiState.copy(cameraFramesStreaming = true)
            if (uiState.state == VerificationState.CAMERA_INITIALIZING) {
                tryAdvanceFromCameraInit(nowMs)
            }
        }

        if (uiState.state == VerificationState.FAILED ||
            uiState.state == VerificationState.VERIFICATION_SUMMARY ||
            uiState.state == VerificationState.MFA_CONTINUATION
        ) {
            return uiState
        }

        val timeoutError = checkTimeout(nowMs)
        if (timeoutError != null) return timeoutError

        return when (uiState.state) {
            VerificationState.FACE_DETECTION -> evaluateFaceDetection(result, nowMs)
            VerificationState.EYE_BLINK -> evaluateEyeBlink(result, nowMs)
            VerificationState.HEAD_MOVEMENT -> evaluateHeadMovement(result, nowMs)
            VerificationState.MOUTH_MOVEMENT -> evaluateMouthMovement(result, nowMs)
            VerificationState.FACIAL_SIGNAL_ANALYSIS -> evaluateSignalAnalysis(result, nowMs)
            else -> uiState
        }
    }

    /**
     * Periodic timeout ticker so steps time out cleanly even if no frames arrive.
     */
    fun onTick(nowMs: Long): VerificationUiState {
        if (uiState.state == VerificationState.FAILED ||
            uiState.state == VerificationState.VERIFICATION_SUMMARY ||
            uiState.state == VerificationState.MFA_CONTINUATION ||
            uiState.state == VerificationState.CAMERA_PERMISSION
        ) {
            return uiState
        }
        return checkTimeout(nowMs) ?: uiState
    }

    /**
     * Retries the failed step (or restarts active step) while resetting temporal measurements
     * and incrementing [sessionId] to ignore stale in-flight frames.
     */
    fun retryFailedOrCurrentStep(nowMs: Long): VerificationUiState {
        val targetStep = uiState.failedAtStep ?: uiState.currentStep
        if (targetStep == VerificationStep.CAMERA_INIT) {
            return resetSession(nowMs)
        }

        val nextSessionId = uiState.sessionId + 1L
        clearTemporalTrackers()
        stepEnteredTimeMs = nowMs

        val results = uiState.stepResults.toMutableMap()
        results[targetStep] = StepUiStatus.IN_PROGRESS

        val targetState = stateForStep(targetStep)
        uiState = uiState.copy(
            state = targetState,
            currentStep = targetStep,
            stepStatus = StepUiStatus.IN_PROGRESS,
            stepProgress = 0f,
            stepResults = results,
            headSubStep = HeadMovementSubStep.TURN_LEFT,
            mouthSubStep = MouthMovementSubStep.OPEN_MOUTH,
            blinkPhase = BlinkPhase.WAIT_FOR_OPEN,
            attentionOrFailureReason = VerificationFailureReason.NONE,
            failedAtStep = null,
            remainingStepSeconds = (timeoutForState(targetState) / 1000L).toInt(),
            allChecksPassed = false,
            sessionId = nextSessionId
        )
        return uiState
    }

    /**
     * Transitions from Step 7 summary to MFA continuation ONLY if all checks passed.
     */
    fun proceedToMfaContinuation(): VerificationUiState {
        if (uiState.state != VerificationState.VERIFICATION_SUMMARY || !uiState.allChecksPassed) {
            return uiState
        }
        uiState = uiState.copy(state = VerificationState.MFA_CONTINUATION)
        return uiState
    }

    /**
     * Produces a structured [SentinelVerificationResult] bound to [transactionId] for
     * evaluation by SecureMFA's authentication engine.
     */
    fun buildVerificationResult(
        transactionId: String,
        nowMs: Long
    ): SentinelVerificationResult {
        val passed = uiState.allChecksPassed &&
            (uiState.state == VerificationState.VERIFICATION_SUMMARY ||
                uiState.state == VerificationState.MFA_CONTINUATION) &&
            uiState.signalSnapshot != null
        val completedSteps = uiState.stepResults
            .filterValues { it == StepUiStatus.PASS }
            .keys
        val verifiedAt = if (uiState.sessionCompletedTimeMs > 0L) {
            uiState.sessionCompletedTimeMs
        } else {
            nowMs
        }
        val sessionToken = "SX-${transactionId.takeLast(8)}-${uiState.sessionId}-${uiState.sessionStartTimeMs}"
        return SentinelVerificationResult(
            transactionId = transactionId,
            sentinelSessionId = sessionToken,
            passed = passed,
            completedSteps = completedSteps,
            verifiedAtMs = verifiedAt,
            durationMs = uiState.sessionDurationMs,
            signalAvailabilityValid = uiState.signalSnapshot != null,
            failureReason = if (passed) VerificationFailureReason.NONE else uiState.attentionOrFailureReason,
            isSimulated = false
        )
    }

    private fun tryAdvanceFromCameraInit(nowMs: Long): VerificationUiState {
        if (uiState.state != VerificationState.CAMERA_INITIALIZING) return uiState
        if (permissionState == CameraPermissionState.GRANTED &&
            isCameraBound &&
            isModelLoaded &&
            hasReceivedStreamFrame
        ) {
            return completeStepAndAdvance(
                completed = VerificationStep.CAMERA_INIT,
                nextState = VerificationState.FACE_DETECTION,
                nextStep = VerificationStep.FACE_DETECTION,
                nowMs = nowMs
            )
        }
        return uiState
    }

    private fun evaluateFaceDetection(result: VisionAnalysisResult, nowMs: Long): VerificationUiState {
        if (result.faceCount == 0 || !result.faceDetected) {
            faceStableSinceMs = null
            uiState = uiState.copy(
                stepStatus = StepUiStatus.RETRY,
                stepProgress = 0f,
                detectedFaceCount = 0,
                attentionOrFailureReason = VerificationFailureReason.NO_FACE_DETECTED
            )
            return uiState
        }

        if (result.faceCount > 1) {
            faceStableSinceMs = null
            uiState = uiState.copy(
                stepStatus = StepUiStatus.RETRY,
                stepProgress = 0f,
                detectedFaceCount = result.faceCount,
                attentionOrFailureReason = VerificationFailureReason.MULTIPLE_FACES_DETECTED
            )
            return uiState
        }

        val startMs = faceStableSinceMs ?: nowMs.also { faceStableSinceMs = it }
        val elapsed = (nowMs - startMs).coerceAtLeast(0L)
        val progress = (elapsed.toFloat() / config.faceStabilityDurationMs.toFloat()).coerceIn(0f, 1f)

        if (elapsed >= config.faceStabilityDurationMs) {
            return completeStepAndAdvance(
                completed = VerificationStep.FACE_DETECTION,
                nextState = VerificationState.EYE_BLINK,
                nextStep = VerificationStep.EYE_BLINK,
                nowMs = nowMs
            )
        }

        uiState = uiState.copy(
            stepStatus = StepUiStatus.IN_PROGRESS,
            stepProgress = progress,
            detectedFaceCount = 1,
            attentionOrFailureReason = VerificationFailureReason.NONE
        )
        return uiState
    }

    private fun evaluateEyeBlink(result: VisionAnalysisResult, nowMs: Long): VerificationUiState {
        if (result.faceCount != 1 || !result.faceDetected) {
            blinkPhase = BlinkPhase.WAIT_FOR_OPEN
            uiState = uiState.copy(
                stepStatus = StepUiStatus.RETRY,
                stepProgress = 0f,
                blinkPhase = blinkPhase,
                detectedFaceCount = result.faceCount,
                attentionOrFailureReason = if (result.faceCount > 1) {
                    VerificationFailureReason.MULTIPLE_FACES_DETECTED
                } else {
                    VerificationFailureReason.NO_FACE_DETECTED
                }
            )
            return uiState
        }

        val hasBlinkBlendshapes = "eyeBlinkLeft" in result.blendshapes && "eyeBlinkRight" in result.blendshapes
        val leftBlinkScore = result.blendshapes["eyeBlinkLeft"] ?: 0f
        val rightBlinkScore = result.blendshapes["eyeBlinkRight"] ?: 0f

        val eyesOpen = if (hasBlinkBlendshapes) {
            leftBlinkScore < config.blinkOpenThreshold && rightBlinkScore < config.blinkOpenThreshold
        } else {
            !result.eyeMovement.leftEyeBlinking && !result.eyeMovement.rightEyeBlinking
        }

        val eyesClosed = if (hasBlinkBlendshapes) {
            leftBlinkScore >= config.blinkClosedThreshold && rightBlinkScore >= config.blinkClosedThreshold
        } else {
            result.eyeMovement.bothEyesBlinking
        }

        when (blinkPhase) {
            BlinkPhase.WAIT_FOR_OPEN -> {
                if (eyesOpen) {
                    blinkPhase = BlinkPhase.WAIT_FOR_CLOSE
                }
            }
            BlinkPhase.WAIT_FOR_CLOSE -> {
                if (eyesClosed) {
                    blinkPhase = BlinkPhase.WAIT_FOR_REOPEN
                }
            }
            BlinkPhase.WAIT_FOR_REOPEN -> {
                if (eyesOpen) {
                    blinkPhase = BlinkPhase.COMPLETED
                    return completeStepAndAdvance(
                        completed = VerificationStep.EYE_BLINK,
                        nextState = VerificationState.HEAD_MOVEMENT,
                        nextStep = VerificationStep.HEAD_MOVEMENT,
                        nowMs = nowMs
                    )
                }
            }
            BlinkPhase.COMPLETED -> Unit
        }

        val progress = when (blinkPhase) {
            BlinkPhase.WAIT_FOR_OPEN -> 0.1f
            BlinkPhase.WAIT_FOR_CLOSE -> 0.35f
            BlinkPhase.WAIT_FOR_REOPEN -> 0.72f
            BlinkPhase.COMPLETED -> 1.0f
        }

        uiState = uiState.copy(
            stepStatus = StepUiStatus.IN_PROGRESS,
            stepProgress = progress,
            blinkPhase = blinkPhase,
            detectedFaceCount = 1,
            attentionOrFailureReason = VerificationFailureReason.NONE
        )
        return uiState
    }

    private fun evaluateHeadMovement(result: VisionAnalysisResult, nowMs: Long): VerificationUiState {
        if (result.faceCount != 1 || !result.faceDetected) {
            headHoldSinceMs = null
            uiState = uiState.copy(
                stepStatus = StepUiStatus.RETRY,
                detectedFaceCount = result.faceCount,
                attentionOrFailureReason = if (result.faceCount > 1) {
                    VerificationFailureReason.MULTIPLE_FACES_DETECTED
                } else {
                    VerificationFailureReason.NO_FACE_DETECTED
                }
            )
            return uiState
        }

        val yaw = result.headPose.yawDegrees
        val targetMet = when (headSubStep) {
            HeadMovementSubStep.TURN_LEFT -> yaw <= -config.headTurnThresholdDeg
            HeadMovementSubStep.TURN_RIGHT -> yaw >= config.headTurnThresholdDeg
            HeadMovementSubStep.LOOK_STRAIGHT -> abs(yaw) <= config.headCenterThresholdDeg
            HeadMovementSubStep.COMPLETED -> true
        }

        if (targetMet) {
            val holdStart = headHoldSinceMs ?: nowMs.also { headHoldSinceMs = it }
            if (nowMs - holdStart >= config.headHoldDurationMs) {
                headHoldSinceMs = null
                when (headSubStep) {
                    HeadMovementSubStep.TURN_LEFT -> headSubStep = HeadMovementSubStep.TURN_RIGHT
                    HeadMovementSubStep.TURN_RIGHT -> headSubStep = HeadMovementSubStep.LOOK_STRAIGHT
                    HeadMovementSubStep.LOOK_STRAIGHT -> {
                        headSubStep = HeadMovementSubStep.COMPLETED
                        return completeStepAndAdvance(
                            completed = VerificationStep.HEAD_MOVEMENT,
                            nextState = VerificationState.MOUTH_MOVEMENT,
                            nextStep = VerificationStep.MOUTH_MOVEMENT,
                            nowMs = nowMs
                        )
                    }
                    HeadMovementSubStep.COMPLETED -> Unit
                }
            }
        } else {
            headHoldSinceMs = null
        }

        val progress = when (headSubStep) {
            HeadMovementSubStep.TURN_LEFT -> if (headHoldSinceMs != null) 0.25f else 0.05f
            HeadMovementSubStep.TURN_RIGHT -> if (headHoldSinceMs != null) 0.58f else 0.35f
            HeadMovementSubStep.LOOK_STRAIGHT -> if (headHoldSinceMs != null) 0.90f else 0.68f
            HeadMovementSubStep.COMPLETED -> 1.0f
        }

        uiState = uiState.copy(
            stepStatus = StepUiStatus.IN_PROGRESS,
            stepProgress = progress,
            headSubStep = headSubStep,
            detectedFaceCount = 1,
            attentionOrFailureReason = VerificationFailureReason.NONE
        )
        return uiState
    }

    private fun evaluateMouthMovement(result: VisionAnalysisResult, nowMs: Long): VerificationUiState {
        if (result.faceCount != 1 || !result.faceDetected) {
            mouthHoldSinceMs = null
            uiState = uiState.copy(
                stepStatus = StepUiStatus.RETRY,
                detectedFaceCount = result.faceCount,
                attentionOrFailureReason = if (result.faceCount > 1) {
                    VerificationFailureReason.MULTIPLE_FACES_DETECTED
                } else {
                    VerificationFailureReason.NO_FACE_DETECTED
                }
            )
            return uiState
        }

        val jawScore = result.blendshapes["jawOpen"] ?: result.blendshapes["mouthOpen"]
        val ratio = result.lipMovement.mouthOpenRatio

        val isMouthOpenNow = if (jawScore != null) {
            jawScore >= config.mouthOpenJawThreshold
        } else {
            ratio >= config.mouthOpenRatioThreshold
        }

        val isMouthClosedNow = if (jawScore != null) {
            jawScore <= config.mouthClosedJawThreshold
        } else {
            ratio <= config.mouthClosedRatioThreshold
        }

        val targetMet = when (mouthSubStep) {
            MouthMovementSubStep.OPEN_MOUTH -> isMouthOpenNow
            MouthMovementSubStep.CLOSE_MOUTH -> isMouthClosedNow
            MouthMovementSubStep.COMPLETED -> true
        }

        if (targetMet) {
            val holdStart = mouthHoldSinceMs ?: nowMs.also { mouthHoldSinceMs = it }
            if (nowMs - holdStart >= config.mouthHoldDurationMs) {
                mouthHoldSinceMs = null
                when (mouthSubStep) {
                    MouthMovementSubStep.OPEN_MOUTH -> mouthSubStep = MouthMovementSubStep.CLOSE_MOUTH
                    MouthMovementSubStep.CLOSE_MOUTH -> {
                        mouthSubStep = MouthMovementSubStep.COMPLETED
                        return completeStepAndAdvance(
                            completed = VerificationStep.MOUTH_MOVEMENT,
                            nextState = VerificationState.FACIAL_SIGNAL_ANALYSIS,
                            nextStep = VerificationStep.FACIAL_SIGNAL_ANALYSIS,
                            nowMs = nowMs
                        )
                    }
                    MouthMovementSubStep.COMPLETED -> Unit
                }
            }
        } else {
            mouthHoldSinceMs = null
        }

        val progress = when (mouthSubStep) {
            MouthMovementSubStep.OPEN_MOUTH -> if (mouthHoldSinceMs != null) 0.40f else 0.1f
            MouthMovementSubStep.CLOSE_MOUTH -> if (mouthHoldSinceMs != null) 0.85f else 0.55f
            MouthMovementSubStep.COMPLETED -> 1.0f
        }

        uiState = uiState.copy(
            stepStatus = StepUiStatus.IN_PROGRESS,
            stepProgress = progress,
            mouthSubStep = mouthSubStep,
            detectedFaceCount = 1,
            attentionOrFailureReason = VerificationFailureReason.NONE
        )
        return uiState
    }

    private fun evaluateSignalAnalysis(result: VisionAnalysisResult, nowMs: Long): VerificationUiState {
        if (result.faceCount != 1 || !result.faceDetected) {
            signalStartMs = null
            validSignalFrames = 0
            uiState = uiState.copy(
                stepStatus = StepUiStatus.RETRY,
                stepProgress = 0f,
                detectedFaceCount = result.faceCount,
                attentionOrFailureReason = if (result.faceCount > 1) {
                    VerificationFailureReason.MULTIPLE_FACES_DETECTED
                } else {
                    VerificationFailureReason.NO_FACE_DETECTED
                }
            )
            return uiState
        }

        val blendshapes = result.blendshapes
        val allRequiredValid = REQUIRED_BLENDSHAPES.all { key ->
            val v = blendshapes[key]
            v != null && v.isFinite() && v in 0.0f..1.0f
        }

        if (!allRequiredValid) {
            signalStartMs = null
            validSignalFrames = 0
            uiState = uiState.copy(
                stepStatus = StepUiStatus.RETRY,
                stepProgress = 0f,
                detectedFaceCount = 1,
                attentionOrFailureReason = VerificationFailureReason.SIGNAL_DATA_INVALID
            )
            return uiState
        }

        if (result.timestampMs != lastSignalTimestampMs) {
            lastSignalTimestampMs = result.timestampMs
            validSignalFrames++
        }

        val startMs = signalStartMs ?: nowMs.also { signalStartMs = it }
        val elapsed = (nowMs - startMs).coerceAtLeast(0L)
        val timeProgress = (elapsed.toFloat() / config.signalAnalysisDurationMs.toFloat()).coerceIn(0f, 1f)
        val countProgress = (validSignalFrames.toFloat() / config.minSignalValidFrames.toFloat()).coerceIn(0f, 1f)
        val progress = minOf(timeProgress, countProgress)

        val snapshot = SignalAnalysisSnapshot(
            eyeBlinkLeft = blendshapes.getValue("eyeBlinkLeft"),
            eyeBlinkRight = blendshapes.getValue("eyeBlinkRight"),
            jawOpen = blendshapes.getValue("jawOpen"),
            mouthSmileLeft = blendshapes.getValue("mouthSmileLeft"),
            mouthSmileRight = blendshapes.getValue("mouthSmileRight"),
            browInnerUp = blendshapes.getValue("browInnerUp"),
            validFrameCount = validSignalFrames
        )

        if (elapsed >= config.signalAnalysisDurationMs && validSignalFrames >= config.minSignalValidFrames) {
            val results = uiState.stepResults.toMutableMap()
            results[VerificationStep.FACIAL_SIGNAL_ANALYSIS] = StepUiStatus.PASS
            results[VerificationStep.VERIFICATION_SUMMARY] = StepUiStatus.PASS

            val allPriorPassed = listOf(
                VerificationStep.CAMERA_INIT,
                VerificationStep.FACE_DETECTION,
                VerificationStep.EYE_BLINK,
                VerificationStep.HEAD_MOVEMENT,
                VerificationStep.MOUTH_MOVEMENT,
                VerificationStep.FACIAL_SIGNAL_ANALYSIS
            ).all { results[it] == StepUiStatus.PASS }

            val duration = (nowMs - uiState.sessionStartTimeMs).coerceAtLeast(0L)
            uiState = uiState.copy(
                state = VerificationState.VERIFICATION_SUMMARY,
                currentStep = VerificationStep.VERIFICATION_SUMMARY,
                stepStatus = StepUiStatus.PASS,
                stepProgress = 1.0f,
                overallProgress = 1.0f,
                stepResults = results,
                signalSnapshot = snapshot,
                sessionCompletedTimeMs = nowMs,
                sessionDurationMs = duration,
                remainingStepSeconds = 0,
                allChecksPassed = allPriorPassed,
                attentionOrFailureReason = VerificationFailureReason.NONE
            )
            return uiState
        }

        uiState = uiState.copy(
            stepStatus = StepUiStatus.IN_PROGRESS,
            stepProgress = progress,
            signalSnapshot = snapshot,
            detectedFaceCount = 1,
            attentionOrFailureReason = VerificationFailureReason.NONE
        )
        return uiState
    }

    private fun completeStepAndAdvance(
        completed: VerificationStep,
        nextState: VerificationState,
        nextStep: VerificationStep,
        nowMs: Long
    ): VerificationUiState {
        clearTemporalTrackers()
        stepEnteredTimeMs = nowMs

        val results = uiState.stepResults.toMutableMap()
        results[completed] = StepUiStatus.PASS
        results[nextStep] = StepUiStatus.IN_PROGRESS

        val completedCount = results.values.count { it == StepUiStatus.PASS }
        val overallProgress = completedCount.toFloat() / VerificationStep.entries.size.toFloat()

        uiState = uiState.copy(
            state = nextState,
            currentStep = nextStep,
            stepStatus = StepUiStatus.IN_PROGRESS,
            stepProgress = 0f,
            overallProgress = overallProgress,
            stepResults = results,
            headSubStep = HeadMovementSubStep.TURN_LEFT,
            mouthSubStep = MouthMovementSubStep.OPEN_MOUTH,
            blinkPhase = BlinkPhase.WAIT_FOR_OPEN,
            attentionOrFailureReason = VerificationFailureReason.NONE,
            remainingStepSeconds = (timeoutForState(nextState) / 1000L).toInt()
        )
        return uiState
    }

    private fun checkTimeout(nowMs: Long): VerificationUiState? {
        val timeout = timeoutForState(uiState.state)
        if (timeout <= 0L) return null
        val elapsed = (nowMs - stepEnteredTimeMs).coerceAtLeast(0L)
        val remaining = ((timeout - elapsed + 999L) / 1000L).toInt().coerceAtLeast(0)
        uiState = uiState.copy(remainingStepSeconds = remaining)

        if (elapsed >= timeout) {
            val reason = when (uiState.state) {
                VerificationState.CAMERA_INITIALIZING -> VerificationFailureReason.CAMERA_TIMEOUT
                VerificationState.FACE_DETECTION -> VerificationFailureReason.NO_FACE_DETECTED
                else -> VerificationFailureReason.STEP_TIMEOUT
            }
            return failAtStep(uiState.currentStep, reason)
        }
        return null
    }

    private fun failAtStep(
        step: VerificationStep,
        reason: VerificationFailureReason
    ): VerificationUiState {
        clearTemporalTrackers()
        val results = uiState.stepResults.toMutableMap()
        results[step] = StepUiStatus.FAILED
        uiState = uiState.copy(
            state = VerificationState.FAILED,
            currentStep = step,
            stepStatus = StepUiStatus.FAILED,
            stepProgress = 0f,
            stepResults = results,
            attentionOrFailureReason = reason,
            failedAtStep = step,
            remainingStepSeconds = 0,
            allChecksPassed = false
        )
        return uiState
    }

    private fun timeoutForState(state: VerificationState): Long = when (state) {
        VerificationState.CAMERA_INITIALIZING -> config.cameraInitTimeoutMs
        VerificationState.HEAD_MOVEMENT -> config.headMovementTimeoutMs
        VerificationState.FACE_DETECTION,
        VerificationState.EYE_BLINK,
        VerificationState.MOUTH_MOVEMENT,
        VerificationState.FACIAL_SIGNAL_ANALYSIS -> config.stepTimeoutMs
        else -> 0L
    }

    private fun stateForStep(step: VerificationStep): VerificationState = when (step) {
        VerificationStep.CAMERA_INIT -> VerificationState.CAMERA_INITIALIZING
        VerificationStep.FACE_DETECTION -> VerificationState.FACE_DETECTION
        VerificationStep.EYE_BLINK -> VerificationState.EYE_BLINK
        VerificationStep.HEAD_MOVEMENT -> VerificationState.HEAD_MOVEMENT
        VerificationStep.MOUTH_MOVEMENT -> VerificationState.MOUTH_MOVEMENT
        VerificationStep.FACIAL_SIGNAL_ANALYSIS -> VerificationState.FACIAL_SIGNAL_ANALYSIS
        VerificationStep.VERIFICATION_SUMMARY -> VerificationState.VERIFICATION_SUMMARY
    }

    private fun clearTemporalTrackers() {
        faceStableSinceMs = null
        blinkPhase = BlinkPhase.WAIT_FOR_OPEN
        headSubStep = HeadMovementSubStep.TURN_LEFT
        headHoldSinceMs = null
        mouthSubStep = MouthMovementSubStep.OPEN_MOUTH
        mouthHoldSinceMs = null
        signalStartMs = null
        validSignalFrames = 0
        lastSignalTimestampMs = -1L
    }
}
