package com.example.sentinel.demo

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * ViewModel driving SENTINEL X Presentation / Demo Mode.
 *
 * Completely isolated from [com.example.sentinel.vision.ui.SentinelVisionViewModel].
 * Executes deterministic scripted scenarios without accessing camera hardware
 * or external network services.
 */
class SentinelDemoViewModel : ViewModel() {

    companion object {
        private const val STEP_DELAY_MS = 850L
    }

    private val _state = MutableStateFlow(DemoSimulationState())
    val state: StateFlow<DemoSimulationState> = _state.asStateFlow()

    private var playbackJob: Job? = null

    /**
     * Starts deterministic playback for the selected [scenario].
     */
    fun runScenario(scenario: DemoScenarioType) {
        playbackJob?.cancel()
        val steps = DemoScriptBuilder.stepsFor(scenario)
        val finalOutcome = DemoScriptBuilder.finalOutcomeFor(scenario)
        val offersFallback = DemoScriptBuilder.offersMfaFallback(scenario)

        _state.value = DemoSimulationState(
            selectedScenario = scenario,
            isRunning = true,
            isCompleted = false,
            outcome = DemoOutcome.RUNNING,
            timelineEvents = emptyList()
        )

        playbackJob = viewModelScope.launch {
            val collectedEvents = mutableListOf<DemoTimelineEvent>()

            for ((index, step) in steps.withIndex()) {
                if (index > 0) {
                    delay(STEP_DELAY_MS)
                }

                val event = DemoTimelineEvent(
                    id = "${scenario.name}_$index",
                    relativeTimeLabel = step.relativeTimeLabel,
                    messageRes = step.messageRes,
                    status = step.status,
                    isSimulated = true
                )
                collectedEvents.add(event)

                val isLast = index == steps.lastIndex
                _state.value = DemoSimulationState(
                    selectedScenario = scenario,
                    isRunning = !isLast,
                    isCompleted = isLast,
                    progressFraction = step.progressFraction,
                    simulatedFaceDetected = step.faceDetected,
                    simulatedLivenessScore = step.livenessScore,
                    currentChallengeRes = step.activeChallengeRes,
                    simulatedBlinkScore = step.blinkScore,
                    simulatedMouthScore = step.mouthScore,
                    simulatedYawDegrees = step.yawDegrees,
                    outcome = if (isLast) finalOutcome else DemoOutcome.RUNNING,
                    timelineEvents = collectedEvents.toList(),
                    showMfaFallbackAction = isLast && offersFallback
                )
            }
        }
    }

    /**
     * Replays the currently selected scenario deterministically from step 0.
     */
    fun replayScenario() {
        val current = _state.value.selectedScenario ?: DemoScenarioType.SUCCESS
        runScenario(current)
    }

    /**
     * Stops active playback and clears all simulated telemetry and timeline events.
     */
    fun resetDemo() {
        playbackJob?.cancel()
        playbackJob = null
        _state.value = DemoSimulationState()
    }

    /**
     * Pauses/stops active playback when user switches away from Demo Mode.
     */
    fun pausePlayback() {
        playbackJob?.cancel()
        playbackJob = null
        if (_state.value.isRunning) {
            _state.value = _state.value.copy(isRunning = false)
        }
    }

    override fun onCleared() {
        super.onCleared()
        playbackJob?.cancel()
    }
}
