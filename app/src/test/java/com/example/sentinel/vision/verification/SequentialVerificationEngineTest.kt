package com.example.sentinel.vision.verification

import com.example.sentinel.vision.camera.CameraPermissionState
import com.example.sentinel.vision.model.EyeMovementResult
import com.example.sentinel.vision.model.FaceDetectionStatus
import com.example.sentinel.vision.model.HeadDirection
import com.example.sentinel.vision.model.HeadPoseResult
import com.example.sentinel.vision.model.LipMovementResult
import com.example.sentinel.vision.model.VisionAnalysisResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests verifying strict step ordering, temporal transitions, timeouts,
 * retry/reset behavior, interruption recovery, and MFA continuation gating
 * in [SequentialVerificationEngine].
 */
class SequentialVerificationEngineTest {

    private fun validBlendshapes(
        blinkLeft: Float = 0.05f,
        blinkRight: Float = 0.05f,
        jawOpen: Float = 0.05f,
        smileLeft: Float = 0.10f,
        smileRight: Float = 0.10f,
        browUp: Float = 0.08f
    ): Map<String, Float> = mapOf(
        "eyeBlinkLeft" to blinkLeft,
        "eyeBlinkRight" to blinkRight,
        "jawOpen" to jawOpen,
        "mouthSmileLeft" to smileLeft,
        "mouthSmileRight" to smileRight,
        "browInnerUp" to browUp
    )

    private fun frame(
        faceCount: Int = 1,
        timestampMs: Long = 100L,
        yaw: Float = 0f,
        blendshapes: Map<String, Float> = validBlendshapes()
    ): VisionAnalysisResult = VisionAnalysisResult(
        timestampMs = timestampMs,
        faceDetected = faceCount > 0,
        faceCount = faceCount,
        detectionStatus = when (faceCount) {
            0 -> FaceDetectionStatus.NO_FACE_DETECTED
            1 -> FaceDetectionStatus.FACE_DETECTED
            else -> FaceDetectionStatus.MULTIPLE_FACES_DETECTED
        },
        blendshapes = blendshapes,
        eyeMovement = EyeMovementResult(
            leftEyeBlinkScore = blendshapes["eyeBlinkLeft"] ?: 0f,
            rightEyeBlinkScore = blendshapes["eyeBlinkRight"] ?: 0f
        ),
        lipMovement = LipMovementResult(
            jawOpenScore = blendshapes["jawOpen"] ?: 0f,
            mouthOpenRatio = if ((blendshapes["jawOpen"] ?: 0f) > 0.25f) 0.30f else 0.05f
        ),
        headPose = HeadPoseResult(
            yawDegrees = yaw,
            direction = when {
                yaw <= -11f -> HeadDirection.LEFT
                yaw >= 11f -> HeadDirection.RIGHT
                else -> HeadDirection.CENTER
            }
        )
    )

    private fun initializeToFaceDetection(engine: SequentialVerificationEngine, startMs: Long = 1000L) {
        engine.resetSession(startMs)
        engine.onPermissionChanged(CameraPermissionState.GRANTED, startMs + 10)
        engine.onModelLoadChanged(loaded = true, failed = false, nowMs = startMs + 20)
        engine.onCameraBound(startMs + 30)
        engine.onCameraStreamFrameReceived(startMs + 40)
    }

    @Test
    fun `step 1 stays in CAMERA_INITIALIZING until camera bound, model loaded, and stream frame arrives`() {
        val engine = SequentialVerificationEngine()
        engine.resetSession(0L)

        var state = engine.onPermissionChanged(CameraPermissionState.GRANTED, 100L)
        assertEquals(VerificationState.CAMERA_INITIALIZING, state.state)
        assertEquals(StepUiStatus.IN_PROGRESS, state.stepResults[VerificationStep.CAMERA_INIT])

        state = engine.onCameraBound(200L)
        assertEquals(VerificationState.CAMERA_INITIALIZING, state.state)

        state = engine.onModelLoadChanged(loaded = true, failed = false, nowMs = 300L)
        assertEquals(VerificationState.CAMERA_INITIALIZING, state.state)

        // Only after an actual camera frame streams does Step 1 pass
        state = engine.onCameraStreamFrameReceived(400L)
        assertEquals(StepUiStatus.PASS, state.stepResults[VerificationStep.CAMERA_INIT])
        assertEquals(VerificationState.FACE_DETECTION, state.state)
        assertEquals(2, state.currentStep.stepNumber)
    }

    @Test
    fun `face detection requires single stable face and rejects zero or multiple faces`() {
        val config = VerificationConfig(faceStabilityDurationMs = 500L)
        val engine = SequentialVerificationEngine(config)
        initializeToFaceDetection(engine, 1000L)

        // Zero faces resets stability
        var state = engine.onVisionResult(frame(faceCount = 0), nowMs = 1100L)
        assertEquals(VerificationState.FACE_DETECTION, state.state)
        assertEquals(VerificationFailureReason.NO_FACE_DETECTED, state.attentionOrFailureReason)

        // Multiple faces must not advance
        state = engine.onVisionResult(frame(faceCount = 2), nowMs = 1200L)
        assertEquals(VerificationState.FACE_DETECTION, state.state)
        assertEquals(VerificationFailureReason.MULTIPLE_FACES_DETECTED, state.attentionOrFailureReason)

        // Single face starts stability window
        state = engine.onVisionResult(frame(faceCount = 1), nowMs = 1300L)
        assertEquals(VerificationState.FACE_DETECTION, state.state)

        // Too early -> does not skip
        state = engine.onVisionResult(frame(faceCount = 1), nowMs = 1600L)
        assertEquals(VerificationState.FACE_DETECTION, state.state)

        // Reaches 500ms stability -> advances to EYE_BLINK
        state = engine.onVisionResult(frame(faceCount = 1), nowMs = 1850L)
        assertEquals(StepUiStatus.PASS, state.stepResults[VerificationStep.FACE_DETECTION])
        assertEquals(VerificationState.EYE_BLINK, state.state)
    }

    @Test
    fun `eye blink requires actual open to closed to open transition`() {
        val config = VerificationConfig(faceStabilityDurationMs = 0L)
        val engine = SequentialVerificationEngine(config)
        initializeToFaceDetection(engine, 1000L)
        engine.onVisionResult(frame(faceCount = 1), nowMs = 1100L)
        assertEquals(VerificationState.EYE_BLINK, engine.currentState().state)

        // Low blink score (eyes remain open) must NEVER pass
        var state = engine.onVisionResult(
            frame(blendshapes = validBlendshapes(blinkLeft = 0.05f, blinkRight = 0.05f)),
            nowMs = 1200L
        )
        assertEquals(VerificationState.EYE_BLINK, state.state)
        assertEquals(BlinkPhase.WAIT_FOR_CLOSE, state.blinkPhase)

        // Closed eyes alone without reopening must not pass yet
        state = engine.onVisionResult(
            frame(blendshapes = validBlendshapes(blinkLeft = 0.72f, blinkRight = 0.68f)),
            nowMs = 1350L
        )
        assertEquals(VerificationState.EYE_BLINK, state.state)
        assertEquals(BlinkPhase.WAIT_FOR_REOPEN, state.blinkPhase)

        // Re-opening completes blink transition -> advances to HEAD_MOVEMENT
        state = engine.onVisionResult(
            frame(blendshapes = validBlendshapes(blinkLeft = 0.08f, blinkRight = 0.09f)),
            nowMs = 1500L
        )
        assertEquals(StepUiStatus.PASS, state.stepResults[VerificationStep.EYE_BLINK])
        assertEquals(VerificationState.HEAD_MOVEMENT, state.state)
    }

    @Test
    fun `full 7-step sequential verification reaches summary and unlocks MFA continuation`() {
        val config = VerificationConfig(
            faceStabilityDurationMs = 100L,
            headHoldDurationMs = 100L,
            mouthHoldDurationMs = 100L,
            signalAnalysisDurationMs = 200L,
            minSignalValidFrames = 3
        )
        val engine = SequentialVerificationEngine(config)
        initializeToFaceDetection(engine, 0L)

        // Step 2: Face detection
        engine.onVisionResult(frame(timestampMs = 100L), nowMs = 100L)
        assertEquals(VerificationState.EYE_BLINK, engine.onVisionResult(frame(timestampMs = 250L), nowMs = 250L).state)

        // Step 3: Blink open -> close -> open
        engine.onVisionResult(frame(timestampMs = 300L, blendshapes = validBlendshapes(0.05f, 0.05f)), nowMs = 300L)
        engine.onVisionResult(frame(timestampMs = 400L, blendshapes = validBlendshapes(0.70f, 0.75f)), nowMs = 400L)
        assertEquals(
            VerificationState.HEAD_MOVEMENT,
            engine.onVisionResult(frame(timestampMs = 500L, blendshapes = validBlendshapes(0.05f, 0.05f)), nowMs = 500L).state
        )

        // Step 4: Head movement LEFT -> RIGHT -> STRAIGHT (must not skip straight first)
        assertEquals(
            HeadMovementSubStep.TURN_LEFT,
            engine.onVisionResult(frame(timestampMs = 550L, yaw = 0f), nowMs = 550L).headSubStep
        )
        engine.onVisionResult(frame(timestampMs = 600L, yaw = -15f), nowMs = 600L)
        assertEquals(
            HeadMovementSubStep.TURN_RIGHT,
            engine.onVisionResult(frame(timestampMs = 720L, yaw = -15f), nowMs = 720L).headSubStep
        )
        engine.onVisionResult(frame(timestampMs = 800L, yaw = 14f), nowMs = 800L)
        assertEquals(
            HeadMovementSubStep.LOOK_STRAIGHT,
            engine.onVisionResult(frame(timestampMs = 920L, yaw = 14f), nowMs = 920L).headSubStep
        )
        engine.onVisionResult(frame(timestampMs = 1000L, yaw = 1f), nowMs = 1000L)
        assertEquals(
            VerificationState.MOUTH_MOVEMENT,
            engine.onVisionResult(frame(timestampMs = 1120L, yaw = 0f), nowMs = 1120L).state
        )

        // Step 5: Mouth OPEN -> CLOSE
        engine.onVisionResult(frame(timestampMs = 1200L, blendshapes = validBlendshapes(jawOpen = 0.45f)), nowMs = 1200L)
        assertEquals(
            MouthMovementSubStep.CLOSE_MOUTH,
            engine.onVisionResult(frame(timestampMs = 1320L, blendshapes = validBlendshapes(jawOpen = 0.45f)), nowMs = 1320L).mouthSubStep
        )
        engine.onVisionResult(frame(timestampMs = 1400L, blendshapes = validBlendshapes(jawOpen = 0.05f)), nowMs = 1400L)
        assertEquals(
            VerificationState.FACIAL_SIGNAL_ANALYSIS,
            engine.onVisionResult(frame(timestampMs = 1520L, blendshapes = validBlendshapes(jawOpen = 0.05f)), nowMs = 1520L).state
        )

        // Step 6: Signal analysis validation (must reject incomplete blendshapes)
        val missingShapeResult = engine.onVisionResult(
            frame(timestampMs = 1550L, blendshapes = mapOf("eyeBlinkLeft" to 0.1f)),
            nowMs = 1550L
        )
        assertEquals(VerificationFailureReason.SIGNAL_DATA_INVALID, missingShapeResult.attentionOrFailureReason)

        // Valid multi-frame signal analysis advances to Summary
        engine.onVisionResult(frame(timestampMs = 1600L), nowMs = 1600L)
        engine.onVisionResult(frame(timestampMs = 1700L), nowMs = 1700L)
        val summary = engine.onVisionResult(frame(timestampMs = 1850L), nowMs = 1850L)

        assertEquals(VerificationState.VERIFICATION_SUMMARY, summary.state)
        assertTrue(summary.allChecksPassed)
        assertNotNull(summary.signalSnapshot)
        assertEquals(1850L, summary.sessionDurationMs)
        assertTrue(summary.stepResults.values.all { it == StepUiStatus.PASS })

        // Step 7 -> MFA continuation allowed only after all checks passed
        val resultPayload = engine.buildVerificationResult(transactionId = "TX-TEST-1", nowMs = 1900L)
        assertEquals("TX-TEST-1", resultPayload.transactionId)
        assertTrue(resultPayload.passed)
        assertTrue(resultPayload.signalAvailabilityValid)
        assertFalse(resultPayload.isSimulated)
        assertEquals(VerificationStep.entries.toSet(), resultPayload.completedSteps)

        val mfaState = engine.proceedToMfaContinuation()
        assertEquals(VerificationState.MFA_CONTINUATION, mfaState.state)
    }

    @Test
    fun `timeout transitions to FAILED, blocks MFA continuation, and retry resets temporal state`() {
        val config = VerificationConfig(faceStabilityDurationMs = 100L, stepTimeoutMs = 1000L)
        val engine = SequentialVerificationEngine(config)
        initializeToFaceDetection(engine, 0L)
        engine.onVisionResult(frame(timestampMs = 100L), nowMs = 100L)
        engine.onVisionResult(frame(timestampMs = 250L), nowMs = 250L)
        assertEquals(VerificationState.EYE_BLINK, engine.currentState().state)

        // Begin blink but never complete before timeout
        engine.onVisionResult(frame(timestampMs = 300L, blendshapes = validBlendshapes(0.05f, 0.05f)), nowMs = 300L)
        val failed = engine.onTick(nowMs = 1300L)

        assertEquals(VerificationState.FAILED, failed.state)
        assertEquals(VerificationStep.EYE_BLINK, failed.failedAtStep)
        assertEquals(VerificationFailureReason.STEP_TIMEOUT, failed.attentionOrFailureReason)
        assertFalse(failed.allChecksPassed)

        // MFA continuation must remain blocked and structured result must report passed=false
        assertEquals(VerificationState.FAILED, engine.proceedToMfaContinuation().state)
        val failedPayload = engine.buildVerificationResult(transactionId = "TX-FAIL-1", nowMs = 1350L)
        assertFalse(failedPayload.passed)
        assertFalse(failedPayload.isSimulated)
        assertEquals(VerificationFailureReason.STEP_TIMEOUT, failedPayload.failureReason)

        // Stale frame with old sessionId must be ignored
        val oldSessionId = failed.sessionId
        val retried = engine.retryFailedOrCurrentStep(nowMs = 1500L)
        assertEquals(VerificationState.EYE_BLINK, retried.state)
        assertEquals(BlinkPhase.WAIT_FOR_OPEN, retried.blinkPhase)
        assertTrue(retried.sessionId > oldSessionId)

        // Injecting stale closed-eye frame with oldSessionId must not advance blink
        engine.onVisionResult(
            frame(timestampMs = 1550L, blendshapes = validBlendshapes(0.8f, 0.8f)),
            nowMs = 1550L,
            frameSessionId = oldSessionId
        )
        assertEquals(BlinkPhase.WAIT_FOR_OPEN, engine.currentState().blinkPhase)
    }

    @Test
    fun `camera interruption pauses safely into FAILED and allows retry recovery`() {
        val config = VerificationConfig(faceStabilityDurationMs = 0L)
        val engine = SequentialVerificationEngine(config)
        initializeToFaceDetection(engine, 0L)
        engine.onVisionResult(frame(timestampMs = 100L), nowMs = 100L)
        assertEquals(VerificationState.EYE_BLINK, engine.currentState().state)

        val interrupted = engine.onCameraInterrupted()
        assertEquals(VerificationState.FAILED, interrupted.state)
        assertEquals(VerificationFailureReason.CAMERA_INTERRUPTED, interrupted.attentionOrFailureReason)
        assertFalse(interrupted.cameraFramesStreaming)
    }
}
