package com.example.sentinel.vision.detection

import com.example.sentinel.vision.model.EyeGazeDirection
import com.example.sentinel.vision.model.EyeMovementResult
import com.example.sentinel.vision.model.HeadDirection
import com.example.sentinel.vision.model.HeadPoseResult
import com.example.sentinel.vision.model.HeadPoseSource
import com.example.sentinel.vision.model.LipMovementResult
import com.example.sentinel.vision.model.NormalizedLandmark
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sqrt

/**
 * Pure Kotlin mapper that converts raw MediaPipe Face Landmarker outputs
 * (landmarks, blendshapes, and optional 4x4 transformation matrix) into
 * structured SENTINEL X telemetry.
 *
 * All outputs are approximate movement signals and must NOT be treated
 * as calibrated eye-tracking, emotion detection, speech recognition,
 * or identity authentication.
 */
object FaceLandmarkMapper {

    // Eye landmark indices (MediaPipe 468-478 mesh)
    private const val LEFT_EYE_OUTER = 33
    private const val LEFT_EYE_INNER = 133
    private const val LEFT_EYE_TOP = 159
    private const val LEFT_EYE_BOTTOM = 145
    private const val RIGHT_EYE_OUTER = 263
    private const val RIGHT_EYE_INNER = 362
    private const val RIGHT_EYE_TOP = 386
    private const val RIGHT_EYE_BOTTOM = 374
    private const val LEFT_IRIS_CENTER = 468
    private const val RIGHT_IRIS_CENTER = 473

    // Lip landmark indices
    private const val UPPER_LIP_TOP = 13
    private const val LOWER_LIP_BOTTOM = 14
    private const val MOUTH_LEFT = 61
    private const val MOUTH_RIGHT = 291

    // Head pose fallback landmark indices
    private const val NOSE_TIP = 1
    private const val FOREHEAD_TOP = 10
    private const val CHIN_BOTTOM = 152
    private const val LEFT_TRAGION = 234
    private const val RIGHT_TRAGION = 454

    // Detection thresholds
    private const val EAR_BLINK_THRESHOLD = 0.18f
    private const val BLENDSHAPE_BLINK_THRESHOLD = 0.50f
    private const val MOUTH_OPEN_RATIO_THRESHOLD = 0.25f
    private const val BLENDSHAPE_JAW_OPEN_THRESHOLD = 0.35f
    private const val HEAD_YAW_THRESHOLD = 11f
    private const val HEAD_PITCH_THRESHOLD = 10f
    private const val GAZE_LEFT_THRESHOLD = 0.38f
    private const val GAZE_RIGHT_THRESHOLD = 0.62f

    /**
     * Estimates approximate eye movement and blink state from landmarks and blendshapes.
     *
     * Clearly labeled as an approximation — not calibrated gaze tracking.
     */
    fun estimateEyeMovement(
        landmarks: List<NormalizedLandmark>,
        blendshapes: Map<String, Float>
    ): EyeMovementResult {
        if (landmarks.size <= RIGHT_EYE_TOP) return EyeMovementResult()

        val leftBlinkScore = blendshapes["eyeBlinkLeft"] ?: 0f
        val rightBlinkScore = blendshapes["eyeBlinkRight"] ?: 0f

        val leftBlink = if ("eyeBlinkLeft" in blendshapes) {
            leftBlinkScore > BLENDSHAPE_BLINK_THRESHOLD
        } else {
            isEyeBlinking(landmarks, LEFT_EYE_TOP, LEFT_EYE_BOTTOM, LEFT_EYE_OUTER, LEFT_EYE_INNER)
        }

        val rightBlink = if ("eyeBlinkRight" in blendshapes) {
            rightBlinkScore > BLENDSHAPE_BLINK_THRESHOLD
        } else {
            isEyeBlinking(landmarks, RIGHT_EYE_TOP, RIGHT_EYE_BOTTOM, RIGHT_EYE_OUTER, RIGHT_EYE_INNER)
        }

        val leftHRatio = computeHorizontalGazeRatio(
            landmarks, LEFT_IRIS_CENTER, LEFT_EYE_OUTER, LEFT_EYE_INNER
        )
        val rightHRatio = computeHorizontalGazeRatio(
            landmarks, RIGHT_IRIS_CENTER, RIGHT_EYE_OUTER, RIGHT_EYE_INNER
        )
        val avgRatio = (leftHRatio + rightHRatio) / 2f

        val approxDirection = when {
            leftBlink && rightBlink -> EyeGazeDirection.BLINKING
            avgRatio < GAZE_LEFT_THRESHOLD -> EyeGazeDirection.LEFT
            avgRatio > GAZE_RIGHT_THRESHOLD -> EyeGazeDirection.RIGHT
            else -> EyeGazeDirection.CENTER
        }

        return EyeMovementResult(
            leftEyeHorizontalRatio = leftHRatio,
            rightEyeHorizontalRatio = rightHRatio,
            leftEyeBlinkScore = leftBlinkScore,
            rightEyeBlinkScore = rightBlinkScore,
            leftEyeBlinking = leftBlink,
            rightEyeBlinking = rightBlink,
            bothEyesBlinking = leftBlink && rightBlink,
            approximateDirection = approxDirection
        )
    }

    /**
     * Estimates lip opening and prepares metrics for temporal lip oscillation tracking.
     *
     * Visual-only signal: does not record audio or perform speech recognition.
     */
    fun estimateLipMovement(
        landmarks: List<NormalizedLandmark>,
        blendshapes: Map<String, Float>
    ): LipMovementResult {
        if (landmarks.size <= MOUTH_RIGHT) return LipMovementResult()

        val jawOpenScore = blendshapes["jawOpen"] ?: blendshapes["mouthOpen"] ?: 0f

        val upperLip = landmarks[UPPER_LIP_TOP]
        val lowerLip = landmarks[LOWER_LIP_BOTTOM]
        val mouthLeft = landmarks[MOUTH_LEFT]
        val mouthRight = landmarks[MOUTH_RIGHT]

        val mouthWidth = distance2D(mouthLeft, mouthRight).coerceAtLeast(0.001f)
        val mouthOpenDistance = distance2D(upperLip, lowerLip)
        val mouthOpenRatio = mouthOpenDistance / mouthWidth

        val isMouthOpen = if ("jawOpen" in blendshapes || "mouthOpen" in blendshapes) {
            jawOpenScore > BLENDSHAPE_JAW_OPEN_THRESHOLD
        } else {
            mouthOpenRatio > MOUTH_OPEN_RATIO_THRESHOLD
        }

        return LipMovementResult(
            mouthOpenRatio = mouthOpenRatio,
            jawOpenScore = jawOpenScore,
            isMouthOpen = isMouthOpen,
            isLipMoving = false // Updated temporally by VisionFrameProcessor
        )
    }

    /**
     * Estimates approximate head pose (yaw, pitch, roll) using MediaPipe's 4x4
     * facial transformation matrix when available, falling back to geometric
     * landmark estimation otherwise.
     */
    fun estimateHeadPose(
        landmarks: List<NormalizedLandmark>,
        transformationMatrix: FloatArray? = null
    ): HeadPoseResult {
        if (transformationMatrix != null && transformationMatrix.size >= 16) {
            // Column-major 4x4 matrix:
            // col0 (right): [0, 1, 2], col1 (up): [4, 5, 6], col2 (forward): [8, 9, 10]
            // Negate fzX so user-facing front-camera head turns map intuitively:
            // user turning LEFT -> negative yawDeg; user turning RIGHT -> positive yawDeg.
            val fzX = transformationMatrix[8].toDouble()
            val fzY = transformationMatrix[9].toDouble()
            val fzZ = abs(transformationMatrix[10].toDouble()).coerceAtLeast(1e-5)

            val yawDeg = -Math.toDegrees(atan2(fzX, fzZ)).toFloat()
            val pitchDeg = Math.toDegrees(atan2(fzY, hypot(fzX, fzZ))).toFloat()
            val rollDeg = Math.toDegrees(
                atan2(transformationMatrix[1].toDouble(), transformationMatrix[0].toDouble())
            ).toFloat()

            return HeadPoseResult(
                yawDegrees = yawDeg,
                pitchDegrees = pitchDeg,
                rollDegrees = rollDeg,
                direction = classifyHeadDirection(yawDeg, pitchDeg),
                source = HeadPoseSource.TRANSFORMATION_MATRIX
            )
        }

        if (landmarks.size <= RIGHT_TRAGION) return HeadPoseResult()

        val noseTip = landmarks[NOSE_TIP]
        val leftTragion = landmarks[LEFT_TRAGION]
        val rightTragion = landmarks[RIGHT_TRAGION]
        val forehead = landmarks[FOREHEAD_TOP]
        val chin = landmarks[CHIN_BOTTOM]

        val earMidX = (leftTragion.x + rightTragion.x) / 2f
        val earWidth = abs(rightTragion.x - leftTragion.x).coerceAtLeast(0.001f)
        // Negate raw image X offset for unmirrored front-camera frame:
        // user turning LEFT moves nose toward x=1.0 -> negative yawDeg (HeadDirection.LEFT).
        val yawDeg = -((noseTip.x - earMidX) / earWidth) * 90f

        val faceMidY = (forehead.y + chin.y) / 2f
        val faceHeight = abs(chin.y - forehead.y).coerceAtLeast(0.001f)
        val pitchDeg = ((noseTip.y - faceMidY) / faceHeight) * -60f

        val rollRad = atan2(
            (rightTragion.y - leftTragion.y).toDouble(),
            (rightTragion.x - leftTragion.x).toDouble()
        )
        val rollDeg = Math.toDegrees(rollRad).toFloat()

        return HeadPoseResult(
            yawDegrees = yawDeg,
            pitchDegrees = pitchDeg,
            rollDegrees = rollDeg,
            direction = classifyHeadDirection(yawDeg, pitchDeg),
            source = HeadPoseSource.LANDMARK_GEOMETRY
        )
    }

    private fun classifyHeadDirection(yawDeg: Float, pitchDeg: Float): HeadDirection = when {
        yawDeg < -HEAD_YAW_THRESHOLD -> HeadDirection.LEFT
        yawDeg > HEAD_YAW_THRESHOLD -> HeadDirection.RIGHT
        pitchDeg > HEAD_PITCH_THRESHOLD -> HeadDirection.UP
        pitchDeg < -HEAD_PITCH_THRESHOLD -> HeadDirection.DOWN
        else -> HeadDirection.CENTER
    }

    private fun isEyeBlinking(
        landmarks: List<NormalizedLandmark>,
        top: Int,
        bottom: Int,
        outer: Int,
        inner: Int
    ): Boolean {
        val vertical = distance2D(landmarks[top], landmarks[bottom])
        val horizontal = distance2D(landmarks[outer], landmarks[inner]).coerceAtLeast(0.001f)
        val ear = vertical / horizontal
        return ear < EAR_BLINK_THRESHOLD
    }

    private fun computeHorizontalGazeRatio(
        landmarks: List<NormalizedLandmark>,
        irisIdx: Int,
        outerIdx: Int,
        innerIdx: Int
    ): Float {
        if (irisIdx >= landmarks.size) return 0.5f
        val iris = landmarks[irisIdx]
        val outer = landmarks[outerIdx]
        val inner = landmarks[innerIdx]
        val minX = minOf(outer.x, inner.x)
        val maxX = maxOf(outer.x, inner.x)
        val span = (maxX - minX).coerceAtLeast(0.001f)
        return ((iris.x - minX) / span).coerceIn(0f, 1f)
    }

    private fun distance2D(a: NormalizedLandmark, b: NormalizedLandmark): Float {
        val dx = a.x - b.x
        val dy = a.y - b.y
        return sqrt(dx * dx + dy * dy)
    }
}
