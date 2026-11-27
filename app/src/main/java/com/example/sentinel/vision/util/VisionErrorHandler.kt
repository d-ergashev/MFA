package com.example.sentinel.vision.util

import android.util.Log

/**
 * Centralized error handler for the SENTINEL X vision pipeline.
 *
 * Maps exceptions to typed [VisionError] instances without logging raw
 * biometric frames, landmarks, or personal user data.
 */
object VisionErrorHandler {

    private const val TAG = "SentinelVision"

    /**
     * Categorizes a vision pipeline [Throwable] into a structured [VisionError].
     */
    fun handleError(throwable: Throwable): VisionError {
        Log.e(TAG, "Vision pipeline error: ${throwable::class.simpleName}")
        val msg = throwable.message.orEmpty()
        return when {
            throwable is CameraUnavailableException ||
                msg.contains("no camera", ignoreCase = true) ||
                msg.contains("unable to resolve", ignoreCase = true) ->
                VisionError.CameraUnavailable(
                    userMessage = "No usable camera hardware detected on this device or emulator.",
                    cause = throwable
                )
            throwable is SecurityException ||
                msg.contains("permission", ignoreCase = true) ->
                VisionError.PermissionDenied(
                    userMessage = "Camera permission is required for live face analysis.",
                    cause = throwable
                )
            msg.contains("camera", ignoreCase = true) ->
                VisionError.CameraBindingError(
                    userMessage = "Camera failed to start. Check emulator camera configuration.",
                    cause = throwable
                )
            msg.contains("model", ignoreCase = true) ||
                msg.contains("asset", ignoreCase = true) ||
                msg.contains("face_landmarker", ignoreCase = true) ->
                VisionError.ModelLoadError(
                    userMessage = "Face Landmarker model asset could not be loaded.",
                    cause = throwable
                )
            else ->
                VisionError.ProcessingError(
                    userMessage = "Vision processing encountered an unexpected error.",
                    cause = throwable
                )
        }
    }
}

/**
 * Thrown when neither a front nor back camera is available via CameraX.
 */
class CameraUnavailableException(message: String) : IllegalStateException(message)

/**
 * Sealed hierarchy of categorized vision pipeline errors.
 */
sealed class VisionError(
    open val userMessage: String,
    open val cause: Throwable? = null
) {
    data class CameraUnavailable(
        override val userMessage: String,
        override val cause: Throwable? = null
    ) : VisionError(userMessage, cause)

    data class CameraBindingError(
        override val userMessage: String,
        override val cause: Throwable? = null
    ) : VisionError(userMessage, cause)

    data class ModelLoadError(
        override val userMessage: String,
        override val cause: Throwable? = null
    ) : VisionError(userMessage, cause)

    data class PermissionDenied(
        override val userMessage: String,
        override val cause: Throwable? = null
    ) : VisionError(userMessage, cause)

    data class ProcessingError(
        override val userMessage: String,
        override val cause: Throwable? = null
    ) : VisionError(userMessage, cause)
}
