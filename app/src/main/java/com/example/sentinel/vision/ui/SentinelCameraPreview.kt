package com.example.sentinel.vision.ui

import android.view.ViewGroup
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.viewinterop.AndroidView
import com.example.sentinel.vision.model.NormalizedLandmark
import com.example.ui.theme.CyberPrimary
import com.example.ui.theme.CyberTertiary

/**
 * Composable wrapper around CameraX [PreviewView].
 *
 * Uses [PreviewView.ImplementationMode.COMPATIBLE] and
 * [PreviewView.ScaleType.FIT_CENTER] for predictable emulator compatibility
 * and accurate coordinate projection in [FaceLandmarkOverlay].
 */
@Composable
fun SentinelCameraPreview(
    modifier: Modifier = Modifier,
    onPreviewViewCreated: (PreviewView) -> Unit
) {
    AndroidView(
        factory = { ctx ->
            PreviewView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                scaleType = PreviewView.ScaleType.FIT_CENTER
                onPreviewViewCreated(this)
            }
        },
        modifier = modifier
            .fillMaxSize()
            .testTag("sentinel_camera_preview")
    )
}

/**
 * Renders detected MediaPipe facial landmarks directly over [SentinelCameraPreview].
 *
 * Mirrors X coordinates horizontally when [isFrontCamera] is true to match
 * Android front-camera preview mirroring. Uses FIT_CENTER aspect scaling
 * matching [PreviewView.ScaleType.FIT_CENTER].
 */
@Composable
fun FaceLandmarkOverlay(
    landmarks: List<NormalizedLandmark>,
    frameWidth: Int,
    frameHeight: Int,
    isFrontCamera: Boolean,
    modifier: Modifier = Modifier
) {
    if (landmarks.isEmpty()) return

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .testTag("sentinel_landmark_overlay")
    ) {
        val srcW = if (frameWidth > 0) frameWidth.toFloat() else size.width
        val srcH = if (frameHeight > 0) frameHeight.toFloat() else size.height
        val scale = minOf(size.width / srcW, size.height / srcH)
        val drawnW = srcW * scale
        val drawnH = srcH * scale
        val offsetX = (size.width - drawnW) / 2f
        val offsetY = (size.height - drawnH) / 2f

        for (index in landmarks.indices) {
            val lm = landmarks[index]
            val normX = if (isFrontCamera) 1f - lm.x else lm.x
            val x = offsetX + normX * drawnW
            val y = offsetY + lm.y * drawnH
            val isKeyFeature = index in KEY_FEATURE_INDICES
            drawCircle(
                color = if (isKeyFeature) CyberPrimary else CyberTertiary.copy(alpha = 0.55f),
                radius = if (isKeyFeature) 3.2f else 1.7f,
                center = Offset(x, y)
            )
        }
    }
}

private val KEY_FEATURE_INDICES = setOf(
    1, 13, 14, 33, 61, 133, 145, 159, 263, 291, 362, 374, 386, 468, 473
)
