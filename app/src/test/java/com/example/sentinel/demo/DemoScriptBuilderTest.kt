package com.example.sentinel.demo

import com.example.sentinel.vision.verification.StepUiStatus
import com.example.sentinel.vision.verification.VerificationStep
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests verifying sequential workflow behavior across all 4 Demo Mode scenarios.
 */
class DemoScriptBuilderTest {

    @Test
    fun `success scenario passes all 7 steps sequentially and unlocks MFA continuation`() {
        val steps1 = DemoScriptBuilder.stepsFor(DemoScenarioType.SUCCESS)
        val steps2 = DemoScriptBuilder.stepsFor(DemoScenarioType.SUCCESS)

        assertEquals(steps1, steps2)
        assertEquals(VerificationStep.VERIFICATION_SUMMARY, steps1.last().activeStep)
        assertTrue(steps1.last().stepResults.values.all { it == StepUiStatus.PASS })
        assertEquals(DemoOutcome.AUTHENTICATED_SIMULATED, DemoScriptBuilder.finalOutcomeFor(DemoScenarioType.SUCCESS))
        assertTrue(DemoScriptBuilder.allowsMfaContinuation(DemoScenarioType.SUCCESS))
        assertFalse(DemoScriptBuilder.offersMfaFallback(DemoScenarioType.SUCCESS))
    }

    @Test
    fun `failure scenario stops at step 4 and blocks progression to MFA continuation`() {
        val steps = DemoScriptBuilder.stepsFor(DemoScenarioType.FAILURE)
        val last = steps.last()

        assertEquals(VerificationStep.HEAD_MOVEMENT, last.activeStep)
        assertEquals(StepUiStatus.FAILED, last.stepResults[VerificationStep.HEAD_MOVEMENT])
        assertEquals(StepUiStatus.WAITING, last.stepResults[VerificationStep.VERIFICATION_SUMMARY])
        assertEquals(DemoOutcome.DENIED_SIMULATED, DemoScriptBuilder.finalOutcomeFor(DemoScenarioType.FAILURE))
        assertFalse(DemoScriptBuilder.allowsMfaContinuation(DemoScenarioType.FAILURE))
        assertTrue(DemoScriptBuilder.offersMfaFallback(DemoScenarioType.FAILURE))
    }

    @Test
    fun `spoofing scenario demonstrates inconclusive liveness at step 3 and blocks progression`() {
        val steps = DemoScriptBuilder.stepsFor(DemoScenarioType.SPOOFING_ATTEMPT)
        val last = steps.last()

        assertEquals(VerificationStep.EYE_BLINK, last.activeStep)
        assertEquals(StepUiStatus.FAILED, last.stepResults[VerificationStep.EYE_BLINK])
        assertEquals(StepUiStatus.WAITING, last.stepResults[VerificationStep.VERIFICATION_SUMMARY])
        assertEquals(
            DemoOutcome.SPOOFING_BLOCKED_SIMULATED,
            DemoScriptBuilder.finalOutcomeFor(DemoScenarioType.SPOOFING_ATTEMPT)
        )
        assertFalse(DemoScriptBuilder.allowsMfaContinuation(DemoScenarioType.SPOOFING_ATTEMPT))
        assertTrue(DemoScriptBuilder.offersMfaFallback(DemoScenarioType.SPOOFING_ATTEMPT))
        assertTrue(steps.all { it.blinkScore < 0.05f })
    }

    @Test
    fun `recovery scenario shows RETRY at step 3 before passing all 7 steps`() {
        val steps = DemoScriptBuilder.stepsFor(DemoScenarioType.RECOVERY)

        assertTrue(steps.any { it.activeStep == VerificationStep.EYE_BLINK && it.activeStepStatus == StepUiStatus.RETRY })
        assertEquals(VerificationStep.VERIFICATION_SUMMARY, steps.last().activeStep)
        assertTrue(steps.last().stepResults.values.all { it == StepUiStatus.PASS })
        assertEquals(
            DemoOutcome.RECOVERY_COMPLETED_SIMULATED,
            DemoScriptBuilder.finalOutcomeFor(DemoScenarioType.RECOVERY)
        )
        assertTrue(DemoScriptBuilder.allowsMfaContinuation(DemoScenarioType.RECOVERY))
        assertFalse(DemoScriptBuilder.offersMfaFallback(DemoScenarioType.RECOVERY))
    }
}
