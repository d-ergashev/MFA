package com.example.sentinel.demo

import androidx.annotation.StringRes

/**
 * Deterministic presentation/demo scenarios for SENTINEL X Presentation Mode.
 *
 * All outcomes and telemetry produced in Demo Mode are strictly synthetic and
 * completely isolated from real CameraX + MediaPipe vision inference.
 */
enum class DemoScenarioType {
    /** Simulates a complete successful live-challenge walkthrough. */
    SUCCESS,
    /** Simulates a challenge timeout / failed verification. */
    FAILURE,
    /** Simulates a static photo/replay spoofing attempt blocked by liveness checks. */
    SPOOFING_ATTEMPT,
    /** Simulates SENTINEL X denial followed by safe recovery to Traditional MFA. */
    RECOVERY
}

/**
 * Status of an individual step in the simulated security event timeline.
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
    RECOVERY_READY_SIMULATED
}

/**
 * A single chronological entry in the simulated security event timeline.
 *
 * Every timeline event carries [isSimulated] = true and is visibly labeled
 * `[DEMO / SIMULATED]` in the UI.
 */
data class DemoTimelineEvent(
    val id: String,
    val relativeTimeLabel: String,
    @StringRes val messageRes: Int,
    val status: DemoStepStatus,
    val isSimulated: Boolean = true
)

/**
 * Represents one scripted step in a deterministic demo scenario.
 */
data class DemoScriptStep(
    val relativeTimeLabel: String,
    @StringRes val messageRes: Int,
    val status: DemoStepStatus,
    val faceDetected: Boolean,
    val livenessScore: Float,
    @StringRes val activeChallengeRes: Int?,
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
    val progressFraction: Float = 0f,
    val simulatedFaceDetected: Boolean = false,
    val simulatedLivenessScore: Float = 0f,
    @StringRes val currentChallengeRes: Int? = null,
    val simulatedBlinkScore: Float = 0f,
    val simulatedMouthScore: Float = 0f,
    val simulatedYawDegrees: Float = 0f,
    val outcome: DemoOutcome = DemoOutcome.IDLE,
    val timelineEvents: List<DemoTimelineEvent> = emptyList(),
    val showMfaFallbackAction: Boolean = false
)
