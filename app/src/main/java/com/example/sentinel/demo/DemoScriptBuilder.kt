package com.example.sentinel.demo

import com.example.R

/**
 * Builds deterministic scripted timelines and final outcomes for each [DemoScenarioType].
 *
 * Pure Kotlin logic with no Android/coroutine runtime dependencies so every
 * scenario can be deterministically verified in JVM unit tests.
 */
object DemoScriptBuilder {

    /**
     * Returns the ordered sequence of simulated steps for [scenario].
     */
    fun stepsFor(scenario: DemoScenarioType): List<DemoScriptStep> = when (scenario) {
        DemoScenarioType.SUCCESS -> listOf(
            DemoScriptStep(
                relativeTimeLabel = "+0.0s",
                messageRes = R.string.sentinel_demo_step_session_init,
                status = DemoStepStatus.INFO,
                faceDetected = false,
                livenessScore = 0.0f,
                activeChallengeRes = R.string.sentinel_demo_challenge_align,
                blinkScore = 0.02f,
                mouthScore = 0.04f,
                yawDegrees = 0f,
                progressFraction = 0.2f
            ),
            DemoScriptStep(
                relativeTimeLabel = "+0.9s",
                messageRes = R.string.sentinel_demo_step_face_locked,
                status = DemoStepStatus.PASSED,
                faceDetected = true,
                livenessScore = 0.35f,
                activeChallengeRes = R.string.sentinel_demo_challenge_blink,
                blinkScore = 0.05f,
                mouthScore = 0.05f,
                yawDegrees = 1f,
                progressFraction = 0.4f
            ),
            DemoScriptStep(
                relativeTimeLabel = "+1.8s",
                messageRes = R.string.sentinel_demo_step_blink_ok,
                status = DemoStepStatus.PASSED,
                faceDetected = true,
                livenessScore = 0.62f,
                activeChallengeRes = R.string.sentinel_demo_challenge_turn_right,
                blinkScore = 0.89f,
                mouthScore = 0.08f,
                yawDegrees = 2f,
                progressFraction = 0.65f
            ),
            DemoScriptStep(
                relativeTimeLabel = "+2.7s",
                messageRes = R.string.sentinel_demo_step_head_turn_ok,
                status = DemoStepStatus.PASSED,
                faceDetected = true,
                livenessScore = 0.84f,
                activeChallengeRes = R.string.sentinel_demo_challenge_smile,
                blinkScore = 0.07f,
                mouthScore = 0.72f,
                yawDegrees = 22f,
                progressFraction = 0.85f
            ),
            DemoScriptStep(
                relativeTimeLabel = "+3.6s",
                messageRes = R.string.sentinel_demo_step_success_final,
                status = DemoStepStatus.PASSED,
                faceDetected = true,
                livenessScore = 0.94f,
                activeChallengeRes = null,
                blinkScore = 0.06f,
                mouthScore = 0.78f,
                yawDegrees = 0f,
                progressFraction = 1.0f
            )
        )

        DemoScenarioType.FAILURE -> listOf(
            DemoScriptStep(
                relativeTimeLabel = "+0.0s",
                messageRes = R.string.sentinel_demo_step_session_init,
                status = DemoStepStatus.INFO,
                faceDetected = false,
                livenessScore = 0.0f,
                activeChallengeRes = R.string.sentinel_demo_challenge_align,
                blinkScore = 0.02f,
                mouthScore = 0.03f,
                yawDegrees = 0f,
                progressFraction = 0.25f
            ),
            DemoScriptStep(
                relativeTimeLabel = "+0.9s",
                messageRes = R.string.sentinel_demo_step_face_locked,
                status = DemoStepStatus.PASSED,
                faceDetected = true,
                livenessScore = 0.28f,
                activeChallengeRes = R.string.sentinel_demo_challenge_blink,
                blinkScore = 0.04f,
                mouthScore = 0.05f,
                yawDegrees = 0f,
                progressFraction = 0.5f
            ),
            DemoScriptStep(
                relativeTimeLabel = "+1.8s",
                messageRes = R.string.sentinel_demo_step_challenge_timeout,
                status = DemoStepStatus.FAILED,
                faceDetected = true,
                livenessScore = 0.31f,
                activeChallengeRes = R.string.sentinel_demo_challenge_turn_left,
                blinkScore = 0.08f,
                mouthScore = 0.04f,
                yawDegrees = -2f,
                progressFraction = 0.75f
            ),
            DemoScriptStep(
                relativeTimeLabel = "+2.7s",
                messageRes = R.string.sentinel_demo_step_failure_final,
                status = DemoStepStatus.FAILED,
                faceDetected = true,
                livenessScore = 0.31f,
                activeChallengeRes = null,
                blinkScore = 0.05f,
                mouthScore = 0.04f,
                yawDegrees = 0f,
                progressFraction = 1.0f
            )
        )

        DemoScenarioType.SPOOFING_ATTEMPT -> listOf(
            DemoScriptStep(
                relativeTimeLabel = "+0.0s",
                messageRes = R.string.sentinel_demo_step_session_init,
                status = DemoStepStatus.INFO,
                faceDetected = true,
                livenessScore = 0.15f,
                activeChallengeRes = R.string.sentinel_demo_challenge_blink,
                blinkScore = 0.01f,
                mouthScore = 0.01f,
                yawDegrees = 0f,
                progressFraction = 0.25f
            ),
            DemoScriptStep(
                relativeTimeLabel = "+0.9s",
                messageRes = R.string.sentinel_demo_step_spoof_static_detected,
                status = DemoStepStatus.WARNING,
                faceDetected = true,
                livenessScore = 0.18f,
                activeChallengeRes = R.string.sentinel_demo_challenge_blink,
                blinkScore = 0.01f,
                mouthScore = 0.01f,
                yawDegrees = 0f,
                progressFraction = 0.55f
            ),
            DemoScriptStep(
                relativeTimeLabel = "+1.8s",
                messageRes = R.string.sentinel_demo_step_spoof_no_response,
                status = DemoStepStatus.FAILED,
                faceDetected = true,
                livenessScore = 0.12f,
                activeChallengeRes = null,
                blinkScore = 0.01f,
                mouthScore = 0.01f,
                yawDegrees = 0f,
                progressFraction = 0.85f
            ),
            DemoScriptStep(
                relativeTimeLabel = "+2.7s",
                messageRes = R.string.sentinel_demo_step_spoof_blocked,
                status = DemoStepStatus.FAILED,
                faceDetected = true,
                livenessScore = 0.12f,
                activeChallengeRes = null,
                blinkScore = 0.01f,
                mouthScore = 0.01f,
                yawDegrees = 0f,
                progressFraction = 1.0f
            )
        )

        DemoScenarioType.RECOVERY -> listOf(
            DemoScriptStep(
                relativeTimeLabel = "+0.0s",
                messageRes = R.string.sentinel_demo_step_session_init,
                status = DemoStepStatus.INFO,
                faceDetected = false,
                livenessScore = 0.0f,
                activeChallengeRes = R.string.sentinel_demo_challenge_align,
                blinkScore = 0f,
                mouthScore = 0f,
                yawDegrees = 0f,
                progressFraction = 0.25f
            ),
            DemoScriptStep(
                relativeTimeLabel = "+0.9s",
                messageRes = R.string.sentinel_demo_step_recovery_poor_lighting,
                status = DemoStepStatus.WARNING,
                faceDetected = false,
                livenessScore = 0.20f,
                activeChallengeRes = R.string.sentinel_demo_challenge_align,
                blinkScore = 0f,
                mouthScore = 0f,
                yawDegrees = 0f,
                progressFraction = 0.55f
            ),
            DemoScriptStep(
                relativeTimeLabel = "+1.8s",
                messageRes = R.string.sentinel_demo_step_recovery_denied,
                status = DemoStepStatus.FAILED,
                faceDetected = false,
                livenessScore = 0.20f,
                activeChallengeRes = null,
                blinkScore = 0f,
                mouthScore = 0f,
                yawDegrees = 0f,
                progressFraction = 0.8f
            ),
            DemoScriptStep(
                relativeTimeLabel = "+2.7s",
                messageRes = R.string.sentinel_demo_step_recovery_mfa_ready,
                status = DemoStepStatus.PASSED,
                faceDetected = false,
                livenessScore = 0.20f,
                activeChallengeRes = null,
                blinkScore = 0f,
                mouthScore = 0f,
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
        DemoScenarioType.RECOVERY -> DemoOutcome.RECOVERY_READY_SIMULATED
    }

    /**
     * Whether Traditional MFA fallback CTA should be highlighted upon completion.
     */
    fun offersMfaFallback(scenario: DemoScenarioType): Boolean =
        scenario != DemoScenarioType.SUCCESS
}
