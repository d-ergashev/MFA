package com.example.sentinel.vision.verification

/**
 * Ordered 7-step sequential biometric verification flow for SENTINEL X.
 */
enum class VerificationStep(val stepNumber: Int) {
    CAMERA_INIT(1),
    FACE_DETECTION(2),
    EYE_BLINK(3),
    HEAD_MOVEMENT(4),
    MOUTH_MOVEMENT(5),
    FACIAL_SIGNAL_ANALYSIS(6),
    VERIFICATION_SUMMARY(7)
}

/**
 * Granular state machine states for sequential SENTINEL X verification.
 */
enum class VerificationState {
    CAMERA_PERMISSION,
    CAMERA_INITIALIZING,
    FACE_DETECTION,
    EYE_BLINK,
    HEAD_MOVEMENT,
    MOUTH_MOVEMENT,
    FACIAL_SIGNAL_ANALYSIS,
    VERIFICATION_SUMMARY,
    MFA_CONTINUATION,
    FAILED
}

/**
 * Visual status badge for steps and overall progress.
 * Color mapping in UI:
 * - WAITING / RETRY -> Yellow
 * - IN_PROGRESS -> Cyan
 * - PASS -> Green
 * - FAILED -> Red
 */
enum class StepUiStatus {
    WAITING,
    IN_PROGRESS,
    PASS,
    RETRY,
    FAILED
}

/**
 * Sequential sub-steps for Step 4 (Head Movement).
 */
enum class HeadMovementSubStep {
    TURN_LEFT,
    TURN_RIGHT,
    LOOK_STRAIGHT,
    COMPLETED
}

/**
 * Sequential sub-steps for Step 5 (Mouth Movement).
 */
enum class MouthMovementSubStep {
    OPEN_MOUTH,
    CLOSE_MOUTH,
    COMPLETED
}

/**
 * Temporal blink state machine for Step 3 (Eye Blink).
 * Requires an actual open -> closed -> open transition.
 */
enum class BlinkPhase {
    WAIT_FOR_OPEN,
    WAIT_FOR_CLOSE,
    WAIT_FOR_REOPEN,
    COMPLETED
}

/**
 * Specific failure or attention reasons mapped to localized UI explanations.
 */
enum class VerificationFailureReason {
    NONE,
    PERMISSION_REQUIRED,
    PERMISSION_DENIED,
    PERMISSION_PERMANENTLY_DENIED,
    CAMERA_UNAVAILABLE,
    CAMERA_TIMEOUT,
    NO_FACE_DETECTED,
    MULTIPLE_FACES_DETECTED,
    STEP_TIMEOUT,
    CAMERA_INTERRUPTED,
    SIGNAL_DATA_INVALID,
    MODEL_LOAD_FAILED
}

/**
 * Tunable thresholds and timing windows for sequential verification.
 */
data class VerificationConfig(
    val faceStabilityDurationMs: Long = 1000L,
    val cameraInitTimeoutMs: Long = 10_000L,
    val stepTimeoutMs: Long = 15_000L,
    val headMovementTimeoutMs: Long = 20_000L,
    val blinkOpenThreshold: Float = 0.32f,
    val blinkClosedThreshold: Float = 0.42f,
    val headTurnThresholdDeg: Float = 11f,
    val headCenterThresholdDeg: Float = 7f,
    val headHoldDurationMs: Long = 200L,
    val mouthOpenJawThreshold: Float = 0.28f,
    val mouthOpenRatioThreshold: Float = 0.22f,
    val mouthClosedJawThreshold: Float = 0.14f,
    val mouthClosedRatioThreshold: Float = 0.15f,
    val mouthHoldDurationMs: Long = 150L,
    val signalAnalysisDurationMs: Long = 1200L,
    val minSignalValidFrames: Int = 4
)

/**
 * Snapshot of measured facial movement signals captured during Step 6.
 * Explicitly separates measured values from non-identity/non-emotion interpretations.
 */
data class SignalAnalysisSnapshot(
    val eyeBlinkLeft: Float,
    val eyeBlinkRight: Float,
    val jawOpen: Float,
    val mouthSmileLeft: Float,
    val mouthSmileRight: Float,
    val browInnerUp: Float,
    val validFrameCount: Int
)

/**
 * Complete immutable state exposed by [SequentialVerificationEngine] to UI.
 */
data class VerificationUiState(
    val state: VerificationState = VerificationState.CAMERA_PERMISSION,
    val currentStep: VerificationStep = VerificationStep.CAMERA_INIT,
    val stepStatus: StepUiStatus = StepUiStatus.WAITING,
    val stepProgress: Float = 0f,
    val overallProgress: Float = 0f,
    val stepResults: Map<VerificationStep, StepUiStatus> = defaultStepResults(),
    val headSubStep: HeadMovementSubStep = HeadMovementSubStep.TURN_LEFT,
    val mouthSubStep: MouthMovementSubStep = MouthMovementSubStep.OPEN_MOUTH,
    val blinkPhase: BlinkPhase = BlinkPhase.WAIT_FOR_OPEN,
    val attentionOrFailureReason: VerificationFailureReason = VerificationFailureReason.NONE,
    val failedAtStep: VerificationStep? = null,
    val detectedFaceCount: Int = 0,
    val cameraFramesStreaming: Boolean = false,
    val signalSnapshot: SignalAnalysisSnapshot? = null,
    val sessionStartTimeMs: Long = 0L,
    val sessionCompletedTimeMs: Long = 0L,
    val sessionDurationMs: Long = 0L,
    val remainingStepSeconds: Int = 0,
    val allChecksPassed: Boolean = false,
    val sessionId: Long = 1L
) {
    companion object {
        fun defaultStepResults(): Map<VerificationStep, StepUiStatus> =
            VerificationStep.entries.associateWith { StepUiStatus.WAITING }
    }
}
