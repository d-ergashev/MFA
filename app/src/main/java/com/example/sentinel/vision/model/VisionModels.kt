package com.example.sentinel.vision.model

/**
 * Represents the current face detection state.
 */
enum class FaceDetectionStatus {
    /** No analysis has been performed yet. */
    IDLE,
    /** Analysis is running but no face has been found in the current frame. */
    NO_FACE_DETECTED,
    /** A single face has been detected in the current frame. */
    FACE_DETECTED,
    /** Multiple faces detected — only single-face mode is supported. */
    MULTIPLE_FACES_DETECTED,
    /** An error occurred during detection. */
    ERROR
}

/**
 * Indicates how head pose angles were estimated.
 */
enum class HeadPoseSource {
    UNAVAILABLE,
    TRANSFORMATION_MATRIX,
    LANDMARK_GEOMETRY
}

/**
 * Approximate head pose estimated from facial transformation matrix or landmarks.
 *
 * Values are in degrees. These are approximations derived from
 * monocular RGB frames, not from a calibrated depth sensor.
 */
data class HeadPoseResult(
    /** Rotation around the vertical axis (turning left/right). Negative = left, Positive = right. */
    val yawDegrees: Float = 0f,
    /** Rotation around the lateral axis (tilting up/down). Negative = down, Positive = up. */
    val pitchDegrees: Float = 0f,
    /** Rotation around the forward axis (tilting head sideways). */
    val rollDegrees: Float = 0f,
    /** Classified direction based on yaw and pitch thresholds. */
    val direction: HeadDirection = HeadDirection.CENTER,
    /** Source method used for estimation. */
    val source: HeadPoseSource = HeadPoseSource.UNAVAILABLE
)

/**
 * Discrete head direction classification.
 */
enum class HeadDirection {
    CENTER, LEFT, RIGHT, UP, DOWN
}

/**
 * Approximate horizontal eye direction classification.
 */
enum class EyeGazeDirection {
    CENTER, LEFT, RIGHT, BLINKING
}

/**
 * Approximate eye movement status estimated from iris/eye landmarks and blendshapes.
 *
 * This is NOT calibrated gaze tracking. It provides an approximate
 * estimate of relative eye position and blink state.
 */
data class EyeMovementResult(
    /** Approximate horizontal gaze ratio for left eye (0.0=left, 0.5=center, 1.0=right). */
    val leftEyeHorizontalRatio: Float = 0.5f,
    /** Approximate horizontal gaze ratio for right eye. */
    val rightEyeHorizontalRatio: Float = 0.5f,
    /** Left eye blink signal score [0..1] when blendshapes are available. */
    val leftEyeBlinkScore: Float = 0f,
    /** Right eye blink signal score [0..1] when blendshapes are available. */
    val rightEyeBlinkScore: Float = 0f,
    /** Whether the left eye appears to be blinking. */
    val leftEyeBlinking: Boolean = false,
    /** Whether the right eye appears to be blinking. */
    val rightEyeBlinking: Boolean = false,
    /** Whether both eyes are blinking simultaneously. */
    val bothEyesBlinking: Boolean = false,
    /** Approximate coarse gaze classification. */
    val approximateDirection: EyeGazeDirection = EyeGazeDirection.CENTER
)

/**
 * Lip movement status derived from landmark distances and blendshapes.
 *
 * This detects visual mouth movement across consecutive frames; it does
 * NOT record audio and does NOT perform speech recognition.
 */
data class LipMovementResult(
    /** Normalized distance between upper and lower lips divided by mouth width. */
    val mouthOpenRatio: Float = 0f,
    /** Jaw/mouth open blendshape score [0..1] when available. */
    val jawOpenScore: Float = 0f,
    /** Whether the mouth appears open beyond the threshold. */
    val isMouthOpen: Boolean = false,
    /** Whether lip movement oscillation was detected across recent frames. */
    val isLipMoving: Boolean = false
)

/**
 * Complete result of a single frame of vision analysis.
 *
 * All facial measurements are approximations derived from MediaPipe
 * Face Landmarker output. They do NOT prove emotion, identity, or
 * production-grade anti-spoofing.
 */
data class VisionAnalysisResult(
    /** System timestamp when this result was produced. */
    val timestampMs: Long = 0L,
    /** Whether at least one face was detected. */
    val faceDetected: Boolean = false,
    /** Number of faces detected in the frame. */
    val faceCount: Int = 0,
    /** Current detection status. */
    val detectionStatus: FaceDetectionStatus = FaceDetectionStatus.IDLE,
    /** Normalized landmark positions as (x, y, z) triples. Empty if no face detected. */
    val landmarks: List<NormalizedLandmark> = emptyList(),
    /** Blendshape movement signal scores keyed by ARKit-compatible name. Empty if unavailable. */
    val blendshapes: Map<String, Float> = emptyMap(),
    /** Approximate eye movement estimation. */
    val eyeMovement: EyeMovementResult = EyeMovementResult(),
    /** Lip movement estimation (visual only, no audio). */
    val lipMovement: LipMovementResult = LipMovementResult(),
    /** Approximate head pose estimation. */
    val headPose: HeadPoseResult = HeadPoseResult(),
    /** Width of the rotated frame analyzed by MediaPipe (used only for overlay aspect mapping). */
    val frameWidth: Int = 0,
    /** Height of the rotated frame analyzed by MediaPipe (used only for overlay aspect mapping). */
    val frameHeight: Int = 0,
    /** Time taken to process this frame in milliseconds. */
    val processingTimeMs: Long = 0L,
    /** Current analysis pipeline status. */
    val analysisStatus: AnalysisStatus = AnalysisStatus.IDLE,
    /** Verification session ID associated with the frame that produced this result. */
    val sessionId: Long = 0L,
    /** Error message if analysis failed. */
    val errorMessage: String? = null
)

/**
 * A single normalized 3D facial landmark in [0, 1] image coordinates.
 */
data class NormalizedLandmark(
    val x: Float,
    val y: Float,
    val z: Float
)

/**
 * Overall status of the vision analysis pipeline.
 */
enum class AnalysisStatus {
    /** Pipeline not started or stopped. */
    IDLE,
    /** Pipeline is initializing (loading model, binding camera). */
    INITIALIZING,
    /** Pipeline is actively analyzing frames. */
    ANALYZING,
    /** Pipeline has been paused by the user or lifecycle event. */
    PAUSED,
    /** No usable camera hardware available on this device/emulator. */
    CAMERA_UNAVAILABLE,
    /** Camera permission not granted. */
    PERMISSION_REQUIRED,
    /** Pipeline encountered an error. */
    ERROR
}
