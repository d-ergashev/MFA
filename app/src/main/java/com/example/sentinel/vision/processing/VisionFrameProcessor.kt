package com.example.sentinel.vision.processing

import com.example.sentinel.vision.model.LipMovementResult
import com.example.sentinel.vision.model.VisionAnalysisResult

/**
 * Post-processes raw per-frame [VisionAnalysisResult] to add
 * temporal analysis (e.g., lip movement detection across frames).
 *
 * Maintains a small rolling window of recent results to detect
 * patterns that cannot be identified from a single frame.
 */
class VisionFrameProcessor {

    companion object {
        private const val LIP_HISTORY_SIZE = 5
        private const val LIP_OSCILLATION_THRESHOLD = 0.015f
    }

    private val recentMouthOpenRatios = ArrayDeque<Float>(LIP_HISTORY_SIZE + 1)

    /**
     * Processes a raw analysis result and adds temporal signals.
     * Returns an enhanced result with lip movement detection applied.
     */
    fun process(raw: VisionAnalysisResult): VisionAnalysisResult {
        if (!raw.faceDetected) {
            recentMouthOpenRatios.clear()
            return raw
        }

        // Track mouth open ratio history
        recentMouthOpenRatios.addLast(raw.lipMovement.mouthOpenRatio)
        if (recentMouthOpenRatios.size > LIP_HISTORY_SIZE) {
            recentMouthOpenRatios.removeFirst()
        }

        val isLipMoving = detectLipOscillation()

        return raw.copy(
            lipMovement = raw.lipMovement.copy(isLipMoving = isLipMoving)
        )
    }

    /**
     * Clears the temporal analysis buffer.
     * Call when analysis is stopped or restarted.
     */
    fun reset() {
        recentMouthOpenRatios.clear()
    }

    /**
     * Detects lip oscillation (speaking-like movement) by checking
     * for direction changes in the mouth open ratio across recent frames.
     */
    private fun detectLipOscillation(): Boolean {
        if (recentMouthOpenRatios.size < 3) return false

        val ratios = recentMouthOpenRatios.toList()
        var directionChanges = 0
        for (i in 2 until ratios.size) {
            val prev = ratios[i - 1] - ratios[i - 2]
            val curr = ratios[i] - ratios[i - 1]
            if (prev * curr < 0 && // Direction changed
                kotlin.math.abs(curr) > LIP_OSCILLATION_THRESHOLD
            ) {
                directionChanges++
            }
        }
        return directionChanges >= 2
    }
}
