package com.example.sentinel.vision.processing

import com.example.sentinel.vision.model.FaceDetectionStatus
import com.example.sentinel.vision.model.LipMovementResult
import com.example.sentinel.vision.model.VisionAnalysisResult
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests for [VisionFrameProcessor].
 *
 * Verifies temporal lip oscillation detection across consecutive frames
 * and clean state reset when faces disappear or analysis stops.
 */
class VisionFrameProcessorTest {

    private fun frameWithMouthRatio(ratio: Float, faceDetected: Boolean = true): VisionAnalysisResult {
        return VisionAnalysisResult(
            faceDetected = faceDetected,
            faceCount = if (faceDetected) 1 else 0,
            detectionStatus = if (faceDetected) FaceDetectionStatus.FACE_DETECTED
            else FaceDetectionStatus.NO_FACE_DETECTED,
            lipMovement = LipMovementResult(mouthOpenRatio = ratio, isMouthOpen = ratio > 0.25f)
        )
    }

    @Test
    fun `lip oscillation is detected when mouth ratio alternates across consecutive frames`() {
        val processor = VisionFrameProcessor()

        val r1 = processor.process(frameWithMouthRatio(0.05f))
        val r2 = processor.process(frameWithMouthRatio(0.18f))
        val r3 = processor.process(frameWithMouthRatio(0.06f))
        val r4 = processor.process(frameWithMouthRatio(0.20f))

        assertFalse(r1.lipMovement.isLipMoving)
        assertFalse(r2.lipMovement.isLipMoving)
        assertFalse(r3.lipMovement.isLipMoving)
        assertTrue(r4.lipMovement.isLipMoving)
    }

    @Test
    fun `static mouth ratio does not trigger lip movement`() {
        val processor = VisionFrameProcessor()

        repeat(5) {
            val out = processor.process(frameWithMouthRatio(0.10f))
            assertFalse(out.lipMovement.isLipMoving)
        }
    }

    @Test
    fun `no face frame clears temporal history`() {
        val processor = VisionFrameProcessor()
        processor.process(frameWithMouthRatio(0.05f))
        processor.process(frameWithMouthRatio(0.18f))
        processor.process(frameWithMouthRatio(0.06f))

        // Face lost resets window
        val lost = processor.process(frameWithMouthRatio(0f, faceDetected = false))
        assertFalse(lost.faceDetected)
        assertFalse(lost.lipMovement.isLipMoving)

        // Single frame after face returns must not carry stale oscillation
        val resumed = processor.process(frameWithMouthRatio(0.20f))
        assertFalse(resumed.lipMovement.isLipMoving)
    }
}
