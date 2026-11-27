package com.example.sentinel.demo

import com.example.sentinel.vision.verification.StepUiStatus
import com.example.sentinel.vision.verification.VerificationStep
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Unit tests for [SentinelDemoViewModel] sequential playback, replay, reset,
 * and `[DEMO / SIMULATED]` isolation.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SentinelDemoViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `runScenario SUCCESS completes all 7 steps and unlocks MFA continuation`() = runTest {
        val vm = SentinelDemoViewModel()

        vm.runScenario(DemoScenarioType.SUCCESS)
        advanceUntilIdle()

        val state = vm.state.value
        assertTrue(state.isSimulated)
        assertFalse(state.isRunning)
        assertTrue(state.isCompleted)
        assertEquals(DemoOutcome.AUTHENTICATED_SIMULATED, state.outcome)
        assertEquals(VerificationStep.VERIFICATION_SUMMARY, state.currentStep)
        assertTrue(state.stepResults.values.all { it == StepUiStatus.PASS })
        assertEquals(7, state.timelineEvents.size)
        assertEquals("+0.0s", state.timelineEvents.first().relativeTimeLabel)
        assertTrue(state.timelineEvents.all { it.isSimulated })
        assertTrue(state.canContinueToMfa)
        assertFalse(state.showMfaFallbackAction)
    }

    @Test
    fun `runScenario SPOOFING_ATTEMPT blocks continuation and offers MFA fallback`() = runTest {
        val vm = SentinelDemoViewModel()

        vm.runScenario(DemoScenarioType.SPOOFING_ATTEMPT)
        advanceUntilIdle()

        val state = vm.state.value
        assertEquals(DemoOutcome.SPOOFING_BLOCKED_SIMULATED, state.outcome)
        assertFalse(state.canContinueToMfa)
        assertTrue(state.showMfaFallbackAction)
        assertEquals(StepUiStatus.FAILED, state.stepResults[VerificationStep.EYE_BLINK])
        assertEquals(4, state.timelineEvents.size)
    }

    @Test
    fun `runScenario RECOVERY recovers after retry and unlocks MFA continuation`() = runTest {
        val vm = SentinelDemoViewModel()

        vm.runScenario(DemoScenarioType.RECOVERY)
        advanceUntilIdle()

        val state = vm.state.value
        assertEquals(DemoOutcome.RECOVERY_COMPLETED_SIMULATED, state.outcome)
        assertTrue(state.canContinueToMfa)
        assertFalse(state.showMfaFallbackAction)
        assertTrue(state.stepResults.values.all { it == StepUiStatus.PASS })
    }

    @Test
    fun `resetDemo clears scenario, checklist, and timeline events`() = runTest {
        val vm = SentinelDemoViewModel()

        vm.runScenario(DemoScenarioType.FAILURE)
        advanceUntilIdle()
        assertEquals(DemoOutcome.DENIED_SIMULATED, vm.state.value.outcome)

        vm.resetDemo()

        val reset = vm.state.value
        assertNull(reset.selectedScenario)
        assertEquals(DemoOutcome.IDLE, reset.outcome)
        assertTrue(reset.timelineEvents.isEmpty())
        assertFalse(reset.canContinueToMfa)
        assertFalse(reset.showMfaFallbackAction)
        assertTrue(reset.stepResults.values.all { it == StepUiStatus.WAITING })
    }
}
