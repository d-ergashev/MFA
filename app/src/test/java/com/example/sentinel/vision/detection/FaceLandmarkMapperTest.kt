package com.example.sentinel.vision.detection

import com.example.sentinel.vision.model.EyeGazeDirection
import com.example.sentinel.vision.model.HeadDirection
import com.example.sentinel.vision.model.HeadPoseSource
import com.example.sentinel.vision.model.NormalizedLandmark
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests for [FaceLandmarkMapper].
 *
 * Covers empty/no-face inputs, blink estimation (blendshape & EAR fallback),
 * lip opening estimation, and head pose estimation (transformation matrix &
 * landmark geometry fallback).
 */
class FaceLandmarkMapperTest {

    private fun blankLandmarks(count: Int = 478): MutableList<NormalizedLandmark> {
        return MutableList(count) { NormalizedLandmark(0.5f, 0.5f, 0f) }
    }

    @Test
    fun `empty landmarks return safe defaults for all estimators`() {
        val eye = FaceLandmarkMapper.estimateEyeMovement(emptyList(), emptyMap())
        val lip = FaceLandmarkMapper.estimateLipMovement(emptyList(), emptyMap())
        val pose = FaceLandmarkMapper.estimateHeadPose(emptyList(), null)

        assertFalse(eye.bothEyesBlinking)
        assertEquals(0.5f, eye.leftEyeHorizontalRatio, 0.001f)
        assertFalse(lip.isMouthOpen)
        assertEquals(0f, lip.mouthOpenRatio, 0.001f)
        assertEquals(HeadDirection.CENTER, pose.direction)
        assertEquals(HeadPoseSource.UNAVAILABLE, pose.source)
    }

    @Test
    fun `blink detection triggers when eyeBlink blendshapes exceed threshold`() {
        val landmarks = blankLandmarks()
        val blendshapes = mapOf("eyeBlinkLeft" to 0.78f, "eyeBlinkRight" to 0.82f)

        val result = FaceLandmarkMapper.estimateEyeMovement(landmarks, blendshapes)

        assertTrue(result.leftEyeBlinking)
        assertTrue(result.rightEyeBlinking)
        assertTrue(result.bothEyesBlinking)
        assertEquals(EyeGazeDirection.BLINKING, result.approximateDirection)
    }

    @Test
    fun `approximate iris gaze ratio classifies left and right shifts`() {
        val landmarks = blankLandmarks()
        // Left eye corners: 33 (0.2), 133 (0.4); open eyelids 159/145 (EAR = 0.40 >= 0.18)
        landmarks[33] = NormalizedLandmark(0.20f, 0.40f, 0f)
        landmarks[133] = NormalizedLandmark(0.40f, 0.40f, 0f)
        landmarks[159] = NormalizedLandmark(0.30f, 0.36f, 0f)
        landmarks[145] = NormalizedLandmark(0.30f, 0.44f, 0f)
        landmarks[468] = NormalizedLandmark(0.22f, 0.40f, 0f) // ratio = ~0.10 (left)

        // Right eye corners: 362 (0.6), 263 (0.8); open eyelids 386/374 (EAR = 0.40 >= 0.18)
        landmarks[362] = NormalizedLandmark(0.60f, 0.40f, 0f)
        landmarks[263] = NormalizedLandmark(0.80f, 0.40f, 0f)
        landmarks[386] = NormalizedLandmark(0.70f, 0.36f, 0f)
        landmarks[374] = NormalizedLandmark(0.70f, 0.44f, 0f)
        landmarks[473] = NormalizedLandmark(0.62f, 0.40f, 0f) // ratio = ~0.10 (left)

        val leftResult = FaceLandmarkMapper.estimateEyeMovement(landmarks, emptyMap())

        assertFalse(leftResult.bothEyesBlinking)
        assertTrue(leftResult.leftEyeHorizontalRatio < 0.3f)
        assertEquals(EyeGazeDirection.LEFT, leftResult.approximateDirection)

        // Shift both irises toward the right corner of each eye span (~0.90)
        landmarks[468] = NormalizedLandmark(0.38f, 0.40f, 0f)
        landmarks[473] = NormalizedLandmark(0.78f, 0.40f, 0f)

        val rightResult = FaceLandmarkMapper.estimateEyeMovement(landmarks, emptyMap())

        assertFalse(rightResult.bothEyesBlinking)
        assertTrue(rightResult.leftEyeHorizontalRatio > 0.7f)
        assertEquals(EyeGazeDirection.RIGHT, rightResult.approximateDirection)
    }

    @Test
    fun `lip estimator marks mouth open when jawOpen blendshape exceeds threshold`() {
        val landmarks = blankLandmarks()
        landmarks[61] = NormalizedLandmark(0.4f, 0.7f, 0f)
        landmarks[291] = NormalizedLandmark(0.6f, 0.7f, 0f)
        landmarks[13] = NormalizedLandmark(0.5f, 0.68f, 0f)
        landmarks[14] = NormalizedLandmark(0.5f, 0.76f, 0f)

        val result = FaceLandmarkMapper.estimateLipMovement(landmarks, mapOf("jawOpen" to 0.65f))

        assertTrue(result.isMouthOpen)
        assertEquals(0.65f, result.jawOpenScore, 0.001f)
        assertFalse(result.isLipMoving)
    }

    @Test
    fun `head pose uses transformation matrix when provided`() {
        // Identity column-major 4x4 matrix where camera fzX = -0.5f -> negated user-facing yaw = +30 deg (RIGHT)
        val matrix = floatArrayOf(
            0.866f, 0f, 0.5f, 0f,
            0f, 1f, 0f, 0f,
            -0.5f, 0f, 0.866f, 0f,
            0f, 0f, 0f, 1f
        )

        val result = FaceLandmarkMapper.estimateHeadPose(emptyList(), matrix)

        assertEquals(HeadPoseSource.TRANSFORMATION_MATRIX, result.source)
        assertEquals(30f, result.yawDegrees, 1.0f)
        assertEquals(HeadDirection.RIGHT, result.direction)
    }

    @Test
    fun `head pose falls back to landmark geometry when matrix is null`() {
        val landmarks = blankLandmarks()
        landmarks[234] = NormalizedLandmark(0.2f, 0.5f, 0f) // viewer-left / user-right tragion
        landmarks[454] = NormalizedLandmark(0.8f, 0.5f, 0f) // viewer-right / user-left tragion
        landmarks[10] = NormalizedLandmark(0.5f, 0.2f, 0f)  // forehead
        landmarks[152] = NormalizedLandmark(0.5f, 0.8f, 0f) // chin
        landmarks[1] = NormalizedLandmark(0.68f, 0.5f, 0f)  // nose toward x=1.0 -> user turned LEFT

        val result = FaceLandmarkMapper.estimateHeadPose(landmarks, null)

        assertEquals(HeadPoseSource.LANDMARK_GEOMETRY, result.source)
        assertTrue(result.yawDegrees < -11f)
        assertEquals(HeadDirection.LEFT, result.direction)
    }
}
