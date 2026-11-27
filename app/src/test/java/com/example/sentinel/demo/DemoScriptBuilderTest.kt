package com.example.sentinel.demo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests verifying deterministic behavior across all Demo Mode scenarios.
 */
class DemoScriptBuilderTest {

    @Test
    fun `success scenario produces deterministic pass outcome and no MFA fallback prompt`() {
        val steps1 = DemoScriptBuilder.stepsFor(DemoScenarioType.SUCCESS)
        val steps2 = DemoScriptBuilder.stepsFor(DemoScenarioType.SUCCESS)

        assertEquals(steps1, steps2)
        assertEquals(DemoOutcome.AUTHENTICATED_SIMULATED, DemoScriptBuilder.finalOutcomeFor(DemoScenarioType.SUCCESS))
        assertFalse(DemoScriptBuilder.offersMfaFallback(DemoScenarioType.SUCCESS))
        assertTrue(steps1.last().livenessScore >= 0.9f)
    }

    @Test
    fun `failure scenario ends in DENIED_SIMULATED with MFA fallback enabled`() {
        val steps = DemoScriptBuilder.stepsFor(DemoScenarioType.FAILURE)

        assertEquals(DemoOutcome.DENIED_SIMULATED, DemoScriptBuilder.finalOutcomeFor(DemoScenarioType.FAILURE))
        assertTrue(DemoScriptBuilder.offersMfaFallback(DemoScenarioType.FAILURE))
        assertTrue(steps.any { it.status == DemoStepStatus.FAILED })
    }

    @Test
    fun `spoofing scenario blocks static frame and keeps zero movement scores`() {
        val steps = DemoScriptBuilder.stepsFor(DemoScenarioType.SPOOFING_ATTEMPT)

        assertEquals(
            DemoOutcome.SPOOFING_BLOCKED_SIMULATED,
            DemoScriptBuilder.finalOutcomeFor(DemoScenarioType.SPOOFING_ATTEMPT)
        )
        assertTrue(DemoScriptBuilder.offersMfaFallback(DemoScenarioType.SPOOFING_ATTEMPT))
        assertTrue(steps.all { it.blinkScore < 0.05f })
        assertTrue(steps.last().livenessScore < 0.25f)
    }

    @Test
    fun `recovery scenario concludes ready for Traditional MFA fallback`() {
        val steps = DemoScriptBuilder.stepsFor(DemoScenarioType.RECOVERY)

        assertEquals(
            DemoOutcome.RECOVERY_READY_SIMULATED,
            DemoScriptBuilder.finalOutcomeFor(DemoScenarioType.RECOVERY)
        )
        assertTrue(DemoScriptBuilder.offersMfaFallback(DemoScenarioType.RECOVERY))
        assertEquals(1.0f, steps.last().progressFraction, 0.001f)
    }
}
