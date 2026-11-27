package com.example.sentinel.demo

import androidx.annotation.StringRes
import com.example.sentinel.vision.verification.StepUiStatus
import com.example.sentinel.vision.verification.VerificationStep

/**
 * Deterministic presentation/demo scenarios for SENTINEL X Presentation Mode.
 *
 * Mirrors the 7-step sequential workflow while keeping all data and outcomes
 * strictly synthetic and isolated from Real Vision Mode.
 */
enum class DemoScenarioType {
    /** All 7 simulated steps pass sequentially. */
    SUCCESS,
    /** Step 4 (Head Movement) fails on timeout and blocks progression. */
    FAILURE,
    /** Basic liveness check (Eye Blink) fails/inconclusive without claiming perfect spoof detection. */
    SPOOFING_ATTEMPT,
    /** Step 3 hits RETRY and then recovers cleanly through all remaining steps to PASS. */
    RECOVERY
}

/**
 * Status of an individual entry in the simulated security event timeline.
 */
enum class DemoStepStatus {
    INFO,
    PASSED,
    WARNING,
    FAILED
}

/**
 * Overall simulated outcome of a Demo Mode run.
 */
enum class DemoOutcome {
    IDLE,
    RUNNING,
    AUTHENTICATED_SIMULATED,
    DENIED_SIMULATED,
    SPOOFING_BLOCKED_SIMULATED,
    RECOVERY_COMPLETED_SIMULATED
}

/**
 * Chronological event entry in the simulated security event timeline.
 * Every entry carries [isSimulated] = true and is labeled `[DEMO / SIMULATED]`.
 */
data class DemoTimelineEvent(
    val id: String,
    val relativeTimeLabel: String,
    @StringRes val messageRes: Int,
    val status: DemoStepStatus,
    val isSimulated: Boolean = true
)

/**
 * Represents one scripted step in a deterministic sequential demo scenario.
 */
data class DemoScriptStep(
    val relativeTimeLabel: String,
    val activeStep: VerificationStep,
    val activeStepStatus: StepUiStatus,
    val stepResults: Map<VerificationStep, StepUiStatus>,
    @StringRes val messageRes: Int,
    @StringRes val activeChallengeRes: Int?,
    val status: DemoStepStatus,
    val faceDetected: Boolean,
    val livenessScore: Float,
    val blinkScore: Float,
    val mouthScore: Float,
    val yawDegrees: Float,
    val progressFraction: Float
)

/**
 * Full immutable UI state for SENTINEL X Presentation / Demo Mode.
 */
data class DemoSimulationState(
    val selectedScenario: DemoScenarioType? = null,
    val isRunning: Boolean = false,
    val isCompleted: Boolean = false,
    val currentStep: VerificationStep = VerificationStep.CAMERA_INIT,
    val currentStepStatus: StepUiStatus = StepUiStatus.WAITING,
    val stepResults: Map<VerificationStep, StepUiStatus> =
        VerificationStep.entries.associateWith { StepUiStatus.WAITING },
    val progressFraction: Float = 0f,
    val simulatedFaceDetected: Boolean = false,
    val simulatedLivenessScore: Float = 0f,
    @StringRes val currentChallengeRes: Int? = null,
    val simulatedBlinkScore: Float = 0f,
    val simulatedMouthScore: Float = 0f,
    val simulatedYawDegrees: Float = 0f,
    val outcome: DemoOutcome = DemoOutcome.IDLE,
    val timelineEvents: List<DemoTimelineEvent> = emptyList(),
    val canContinueToMfa: Boolean = false,
    val showMfaFallbackAction: Boolean = false,
    val isSimulated: Boolean = true
)
