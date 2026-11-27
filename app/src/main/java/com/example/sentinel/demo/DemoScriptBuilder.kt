package com.example.sentinel.demo

import com.example.R
import com.example.sentinel.vision.verification.StepUiStatus
import com.example.sentinel.vision.verification.VerificationStep

/**
 * Builds deterministic 7-step sequential scripts for all [DemoScenarioType] scenarios.
 *
 * Pure Kotlin logic so every scenario's step order, blocking behavior, recovery
 * path, and `[DEMO / SIMULATED]` markers can be unit tested on JVM.
 */
object DemoScriptBuilder {

    private fun mapSteps(vararg pairs: Pair<VerificationStep, StepUiStatus>): Map<VerificationStep, StepUiStatus> {
        val base = VerificationStep.entries.associateWith { StepUiStatus.WAITING }.toMutableMap()
        pairs.forEach { (k, v) -> base[k] = v }
        return base
    }

    /**
     * Returns the ordered sequence of simulated steps for [scenario].
     */
    fun stepsFor(scenario: DemoScenarioType): List<DemoScriptStep> = when (scenario) {
        DemoScenarioType.SUCCESS -> listOf(
            DemoScriptStep(
                relativeTimeLabel = "+0.0s",
                activeStep = VerificationStep.CAMERA_INIT,
                activeStepStatus = StepUiStatus.PASS,
                stepResults = mapSteps(
                    VerificationStep.CAMERA_INIT to StepUiStatus.PASS,
                    VerificationStep.FACE_DETECTION to StepUiStatus.IN_PROGRESS
                ),
                messageRes = R.string.sentinel_demo_step_cam_ready,
                activeChallengeRes = R.string.sentinel_inst_camera_ready,
                status = DemoStepStatus.PASSED,
                faceDetected = false,
                livenessScore = 0.14f,
                blinkScore = 0.02f,
                mouthScore = 0.03f,
                yawDegrees = 0f,
                progressFraction = 1f / 7f
            ),
            DemoScriptStep(
                relativeTimeLabel = "+0.8s",
                activeStep = VerificationStep.FACE_DETECTION,
                activeStepStatus = StepUiStatus.PASS,
                stepResults = mapSteps(
                    VerificationStep.CAMERA_INIT to StepUiStatus.PASS,
                    VerificationStep.FACE_DETECTION to StepUiStatus.PASS,
                    VerificationStep.EYE_BLINK to StepUiStatus.IN_PROGRESS
                ),
                messageRes = R.string.sentinel_demo_step_face_locked,
                activeChallengeRes = R.string.sentinel_inst_face_detection,
                status = DemoStepStatus.PASSED,
                faceDetected = true,
                livenessScore = 0.30f,
                blinkScore = 0.05f,
                mouthScore = 0.04f,
                yawDegrees = 0f,
                progressFraction = 2f / 7f
            ),
            DemoScriptStep(
                relativeTimeLabel = "+1.6s",
                activeStep = VerificationStep.EYE_BLINK,
                activeStepStatus = StepUiStatus.PASS,
                stepResults = mapSteps(
                    VerificationStep.CAMERA_INIT to StepUiStatus.PASS,
                    VerificationStep.FACE_DETECTION to StepUiStatus.PASS,
                    VerificationStep.EYE_BLINK to StepUiStatus.PASS,
                    VerificationStep.HEAD_MOVEMENT to StepUiStatus.IN_PROGRESS
                ),
                messageRes = R.string.sentinel_demo_step_blink_ok,
                activeChallengeRes = R.string.sentinel_inst_eye_blink,
                status = DemoStepStatus.PASSED,
                faceDetected = true,
                livenessScore = 0.48f,
                blinkScore = 0.89f,
                mouthScore = 0.05f,
                yawDegrees = 0f,
                progressFraction = 3f / 7f
            ),
            DemoScriptStep(
                relativeTimeLabel = "+2.4s",
                activeStep = VerificationStep.HEAD_MOVEMENT,
                activeStepStatus = StepUiStatus.PASS,
                stepResults = mapSteps(
                    VerificationStep.CAMERA_INIT to StepUiStatus.PASS,
                    VerificationStep.FACE_DETECTION to StepUiStatus.PASS,
                    VerificationStep.EYE_BLINK to StepUiStatus.PASS,
                    VerificationStep.HEAD_MOVEMENT to StepUiStatus.PASS,
                    VerificationStep.MOUTH_MOVEMENT to StepUiStatus.IN_PROGRESS
                ),
                messageRes = R.string.sentinel_demo_step_head_turn_ok,
                activeChallengeRes = R.string.sentinel_inst_head_straight,
                status = DemoStepStatus.PASSED,
                faceDetected = true,
                livenessScore = 0.66f,
                blinkScore = 0.06f,
                mouthScore = 0.05f,
                yawDegrees = 18f,
                progressFraction = 4f / 7f
            ),
            DemoScriptStep(
                relativeTimeLabel = "+3.2s",
                activeStep = VerificationStep.MOUTH_MOVEMENT,
                activeStepStatus = StepUiStatus.PASS,
                stepResults = mapSteps(
                    VerificationStep.CAMERA_INIT to StepUiStatus.PASS,
                    VerificationStep.FACE_DETECTION to StepUiStatus.PASS,
                    VerificationStep.EYE_BLINK to StepUiStatus.PASS,
                    VerificationStep.HEAD_MOVEMENT to StepUiStatus.PASS,
                    VerificationStep.MOUTH_MOVEMENT to StepUiStatus.PASS,
                    VerificationStep.FACIAL_SIGNAL_ANALYSIS to StepUiStatus.IN_PROGRESS
                ),
                messageRes = R.string.sentinel_demo_step_mouth_ok,
                activeChallengeRes = R.string.sentinel_inst_mouth_close,
                status = DemoStepStatus.PASSED,
                faceDetected = true,
                livenessScore = 0.80f,
                blinkScore = 0.05f,
                mouthScore = 0.68f,
                yawDegrees = 0f,
                progressFraction = 5f / 7f
            ),
            DemoScriptStep(
                relativeTimeLabel = "+4.0s",
                activeStep = VerificationStep.FACIAL_SIGNAL_ANALYSIS,
                activeStepStatus = StepUiStatus.PASS,
                stepResults = mapSteps(
                    VerificationStep.CAMERA_INIT to StepUiStatus.PASS,
                    VerificationStep.FACE_DETECTION to StepUiStatus.PASS,
                    VerificationStep.EYE_BLINK to StepUiStatus.PASS,
                    VerificationStep.HEAD_MOVEMENT to StepUiStatus.PASS,
                    VerificationStep.MOUTH_MOVEMENT to StepUiStatus.PASS,
                    VerificationStep.FACIAL_SIGNAL_ANALYSIS to StepUiStatus.PASS,
                    VerificationStep.VERIFICATION_SUMMARY to StepUiStatus.PASS
                ),
                messageRes = R.string.sentinel_demo_step_signals_valid,
                activeChallengeRes = R.string.sentinel_inst_summary_passed,
                status = DemoStepStatus.PASSED,
                faceDetected = true,
                livenessScore = 0.94f,
                blinkScore = 0.06f,
                mouthScore = 0.12f,
                yawDegrees = 0f,
                progressFraction = 1.0f
            ),
            DemoScriptStep(
                relativeTimeLabel = "+4.4s",
                activeStep = VerificationStep.VERIFICATION_SUMMARY,
                activeStepStatus = StepUiStatus.PASS,
                stepResults = VerificationStep.entries.associateWith { StepUiStatus.PASS },
                messageRes = R.string.sentinel_demo_step_success_final,
                activeChallengeRes = R.string.sentinel_inst_summary_passed,
                status = DemoStepStatus.PASSED,
                faceDetected = true,
                livenessScore = 0.94f,
                blinkScore = 0.06f,
                mouthScore = 0.10f,
                yawDegrees = 0f,
                progressFraction = 1.0f
            )
        )

        DemoScenarioType.FAILURE -> listOf(
            DemoScriptStep(
                relativeTimeLabel = "+0.0s",
                activeStep = VerificationStep.CAMERA_INIT,
                activeStepStatus = StepUiStatus.PASS,
                stepResults = mapSteps(
                    VerificationStep.CAMERA_INIT to StepUiStatus.PASS,
                    VerificationStep.FACE_DETECTION to StepUiStatus.IN_PROGRESS
                ),
                messageRes = R.string.sentinel_demo_step_cam_ready,
                activeChallengeRes = R.string.sentinel_inst_camera_ready,
                status = DemoStepStatus.PASSED,
                faceDetected = false,
                livenessScore = 0.14f,
                blinkScore = 0.02f,
                mouthScore = 0.03f,
                yawDegrees = 0f,
                progressFraction = 0.15f
            ),
            DemoScriptStep(
                relativeTimeLabel = "+0.8s",
                activeStep = VerificationStep.FACE_DETECTION,
                activeStepStatus = StepUiStatus.PASS,
                stepResults = mapSteps(
                    VerificationStep.CAMERA_INIT to StepUiStatus.PASS,
                    VerificationStep.FACE_DETECTION to StepUiStatus.PASS,
                    VerificationStep.EYE_BLINK to StepUiStatus.IN_PROGRESS
                ),
                messageRes = R.string.sentinel_demo_step_face_locked,
                activeChallengeRes = R.string.sentinel_inst_face_detection,
                status = DemoStepStatus.PASSED,
                faceDetected = true,
                livenessScore = 0.28f,
                blinkScore = 0.04f,
                mouthScore = 0.04f,
                yawDegrees = 0f,
                progressFraction = 0.30f
            ),
            DemoScriptStep(
                relativeTimeLabel = "+1.6s",
                activeStep = VerificationStep.EYE_BLINK,
                activeStepStatus = StepUiStatus.PASS,
                stepResults = mapSteps(
                    VerificationStep.CAMERA_INIT to StepUiStatus.PASS,
                    VerificationStep.FACE_DETECTION to StepUiStatus.PASS,
                    VerificationStep.EYE_BLINK to StepUiStatus.PASS,
                    VerificationStep.HEAD_MOVEMENT to StepUiStatus.IN_PROGRESS
                ),
                messageRes = R.string.sentinel_demo_step_blink_ok,
                activeChallengeRes = R.string.sentinel_inst_head_left,
                status = DemoStepStatus.PASSED,
                faceDetected = true,
                livenessScore = 0.42f,
                blinkScore = 0.85f,
                mouthScore = 0.04f,
                yawDegrees = 0f,
                progressFraction = 0.45f
            ),
            DemoScriptStep(
                relativeTimeLabel = "+2.4s",
                activeStep = VerificationStep.HEAD_MOVEMENT,
                activeStepStatus = StepUiStatus.FAILED,
                stepResults = mapSteps(
                    VerificationStep.CAMERA_INIT to StepUiStatus.PASS,
                    VerificationStep.FACE_DETECTION to StepUiStatus.PASS,
                    VerificationStep.EYE_BLINK to StepUiStatus.PASS,
                    VerificationStep.HEAD_MOVEMENT to StepUiStatus.FAILED
                ),
                messageRes = R.string.sentinel_demo_step_challenge_timeout,
                activeChallengeRes = R.string.sentinel_inst_head_left,
                status = DemoStepStatus.FAILED,
                faceDetected = true,
                livenessScore = 0.31f,
                blinkScore = 0.05f,
                mouthScore = 0.04f,
                yawDegrees = -2f,
                progressFraction = 0.45f
            ),
            DemoScriptStep(
                relativeTimeLabel = "+3.0s",
                activeStep = VerificationStep.HEAD_MOVEMENT,
                activeStepStatus = StepUiStatus.FAILED,
                stepResults = mapSteps(
                    VerificationStep.CAMERA_INIT to StepUiStatus.PASS,
                    VerificationStep.FACE_DETECTION to StepUiStatus.PASS,
                    VerificationStep.EYE_BLINK to StepUiStatus.PASS,
                    VerificationStep.HEAD_MOVEMENT to StepUiStatus.FAILED
                ),
                messageRes = R.string.sentinel_demo_step_failure_final,
                activeChallengeRes = null,
                status = DemoStepStatus.FAILED,
                faceDetected = true,
                livenessScore = 0.31f,
                blinkScore = 0.05f,
                mouthScore = 0.04f,
                yawDegrees = 0f,
                progressFraction = 0.45f
            )
        )

        DemoScenarioType.SPOOFING_ATTEMPT -> listOf(
            DemoScriptStep(
                relativeTimeLabel = "+0.0s",
                activeStep = VerificationStep.CAMERA_INIT,
                activeStepStatus = StepUiStatus.PASS,
                stepResults = mapSteps(
                    VerificationStep.CAMERA_INIT to StepUiStatus.PASS,
                    VerificationStep.FACE_DETECTION to StepUiStatus.IN_PROGRESS
                ),
                messageRes = R.string.sentinel_demo_step_cam_ready,
                activeChallengeRes = R.string.sentinel_inst_camera_ready,
                status = DemoStepStatus.PASSED,
                faceDetected = true,
                livenessScore = 0.14f,
                blinkScore = 0.01f,
                mouthScore = 0.01f,
                yawDegrees = 0f,
                progressFraction = 0.15f
            ),
            DemoScriptStep(
                relativeTimeLabel = "+0.8s",
                activeStep = VerificationStep.FACE_DETECTION,
                activeStepStatus = StepUiStatus.PASS,
                stepResults = mapSteps(
                    VerificationStep.CAMERA_INIT to StepUiStatus.PASS,
                    VerificationStep.FACE_DETECTION to StepUiStatus.PASS,
                    VerificationStep.EYE_BLINK to StepUiStatus.IN_PROGRESS
                ),
                messageRes = R.string.sentinel_demo_step_spoof_static_detected,
                activeChallengeRes = R.string.sentinel_inst_eye_blink,
                status = DemoStepStatus.WARNING,
                faceDetected = true,
                livenessScore = 0.18f,
                blinkScore = 0.01f,
                mouthScore = 0.01f,
                yawDegrees = 0f,
                progressFraction = 0.30f
            ),
            DemoScriptStep(
                relativeTimeLabel = "+1.6s",
                activeStep = VerificationStep.EYE_BLINK,
                activeStepStatus = StepUiStatus.FAILED,
                stepResults = mapSteps(
                    VerificationStep.CAMERA_INIT to StepUiStatus.PASS,
                    VerificationStep.FACE_DETECTION to StepUiStatus.PASS,
                    VerificationStep.EYE_BLINK to StepUiStatus.FAILED
                ),
                messageRes = R.string.sentinel_demo_step_spoof_no_response,
                activeChallengeRes = R.string.sentinel_inst_eye_blink,
                status = DemoStepStatus.FAILED,
                faceDetected = true,
                livenessScore = 0.12f,
                blinkScore = 0.01f,
                mouthScore = 0.01f,
                yawDegrees = 0f,
                progressFraction = 0.30f
            ),
            DemoScriptStep(
                relativeTimeLabel = "+2.4s",
                activeStep = VerificationStep.EYE_BLINK,
                activeStepStatus = StepUiStatus.FAILED,
                stepResults = mapSteps(
                    VerificationStep.CAMERA_INIT to StepUiStatus.PASS,
                    VerificationStep.FACE_DETECTION to StepUiStatus.PASS,
                    VerificationStep.EYE_BLINK to StepUiStatus.FAILED
                ),
                messageRes = R.string.sentinel_demo_step_spoof_blocked,
                activeChallengeRes = null,
                status = DemoStepStatus.FAILED,
                faceDetected = true,
                livenessScore = 0.12f,
                blinkScore = 0.01f,
                mouthScore = 0.01f,
                yawDegrees = 0f,
                progressFraction = 0.30f
            )
        )

        DemoScenarioType.RECOVERY -> listOf(
            DemoScriptStep(
                relativeTimeLabel = "+0.0s",
                activeStep = VerificationStep.CAMERA_INIT,
                activeStepStatus = StepUiStatus.PASS,
                stepResults = mapSteps(
                    VerificationStep.CAMERA_INIT to StepUiStatus.PASS,
                    VerificationStep.FACE_DETECTION to StepUiStatus.PASS,
                    VerificationStep.EYE_BLINK to StepUiStatus.IN_PROGRESS
                ),
                messageRes = R.string.sentinel_demo_step_face_locked,
                activeChallengeRes = R.string.sentinel_inst_eye_blink,
                status = DemoStepStatus.PASSED,
                faceDetected = true,
                livenessScore = 0.28f,
                blinkScore = 0.04f,
                mouthScore = 0.04f,
                yawDegrees = 0f,
                progressFraction = 2f / 7f
            ),
            DemoScriptStep(
                relativeTimeLabel = "+0.8s",
                activeStep = VerificationStep.EYE_BLINK,
                activeStepStatus = StepUiStatus.RETRY,
                stepResults = mapSteps(
                    VerificationStep.CAMERA_INIT to StepUiStatus.PASS,
                    VerificationStep.FACE_DETECTION to StepUiStatus.PASS,
                    VerificationStep.EYE_BLINK to StepUiStatus.RETRY
                ),
                messageRes = R.string.sentinel_demo_step_recovery_retry_triggered,
                activeChallengeRes = R.string.sentinel_inst_eye_blink,
                status = DemoStepStatus.WARNING,
                faceDetected = true,
                livenessScore = 0.26f,
                blinkScore = 0.12f,
                mouthScore = 0.04f,
                yawDegrees = 0f,
                progressFraction = 2f / 7f
            ),
            DemoScriptStep(
                relativeTimeLabel = "+1.6s",
                activeStep = VerificationStep.EYE_BLINK,
                activeStepStatus = StepUiStatus.PASS,
                stepResults = mapSteps(
                    VerificationStep.CAMERA_INIT to StepUiStatus.PASS,
                    VerificationStep.FACE_DETECTION to StepUiStatus.PASS,
                    VerificationStep.EYE_BLINK to StepUiStatus.PASS,
                    VerificationStep.HEAD_MOVEMENT to StepUiStatus.IN_PROGRESS
                ),
                messageRes = R.string.sentinel_demo_step_recovery_blink_recovered,
                activeChallengeRes = R.string.sentinel_inst_head_left,
                status = DemoStepStatus.PASSED,
                faceDetected = true,
                livenessScore = 0.54f,
                blinkScore = 0.84f,
                mouthScore = 0.05f,
                yawDegrees = 0f,
                progressFraction = 3f / 7f
            ),
            DemoScriptStep(
                relativeTimeLabel = "+2.4s",
                activeStep = VerificationStep.HEAD_MOVEMENT,
                activeStepStatus = StepUiStatus.PASS,
                stepResults = mapSteps(
                    VerificationStep.CAMERA_INIT to StepUiStatus.PASS,
                    VerificationStep.FACE_DETECTION to StepUiStatus.PASS,
                    VerificationStep.EYE_BLINK to StepUiStatus.PASS,
                    VerificationStep.HEAD_MOVEMENT to StepUiStatus.PASS,
                    VerificationStep.MOUTH_MOVEMENT to StepUiStatus.PASS,
                    VerificationStep.FACIAL_SIGNAL_ANALYSIS to StepUiStatus.IN_PROGRESS
                ),
                messageRes = R.string.sentinel_demo_step_mouth_ok,
                activeChallengeRes = R.string.sentinel_inst_signal_analysis,
                status = DemoStepStatus.PASSED,
                faceDetected = true,
                livenessScore = 0.80f,
                blinkScore = 0.06f,
                mouthScore = 0.65f,
                yawDegrees = 14f,
                progressFraction = 5f / 7f
            ),
            DemoScriptStep(
                relativeTimeLabel = "+3.2s",
                activeStep = VerificationStep.VERIFICATION_SUMMARY,
                activeStepStatus = StepUiStatus.PASS,
                stepResults = VerificationStep.entries.associateWith { StepUiStatus.PASS },
                messageRes = R.string.sentinel_demo_step_recovery_complete,
                activeChallengeRes = R.string.sentinel_inst_summary_passed,
                status = DemoStepStatus.PASSED,
                faceDetected = true,
                livenessScore = 0.91f,
                blinkScore = 0.06f,
                mouthScore = 0.08f,
                yawDegrees = 0f,
                progressFraction = 1.0f
            )
        )
    }

    /**
     * Returns the deterministic final [DemoOutcome] upon completion of [scenario].
     */
    fun finalOutcomeFor(scenario: DemoScenarioType): DemoOutcome = when (scenario) {
        DemoScenarioType.SUCCESS -> DemoOutcome.AUTHENTICATED_SIMULATED
        DemoScenarioType.FAILURE -> DemoOutcome.DENIED_SIMULATED
        DemoScenarioType.SPOOFING_ATTEMPT -> DemoOutcome.SPOOFING_BLOCKED_SIMULATED
        DemoScenarioType.RECOVERY -> DemoOutcome.RECOVERY_COMPLETED_SIMULATED
    }

    /**
     * Only SUCCESS and RECOVERY pass all 7 simulated steps and unlock MFA continuation.
     */
    fun allowsMfaContinuation(scenario: DemoScenarioType): Boolean =
        scenario == DemoScenarioType.SUCCESS || scenario == DemoScenarioType.RECOVERY

    /**
     * Failure and Spoofing Attempt block progression and offer Traditional MFA fallback instead.
     */
    fun offersMfaFallback(scenario: DemoScenarioType): Boolean =
        scenario == DemoScenarioType.FAILURE || scenario == DemoScenarioType.SPOOFING_ATTEMPT
}
