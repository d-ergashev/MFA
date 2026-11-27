package com.example.sentinel.vision.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.RemoveRedEye
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.sentinel.vision.camera.CameraPermissionHandler
import com.example.sentinel.vision.camera.CameraPermissionState
import com.example.sentinel.vision.model.AnalysisStatus
import com.example.sentinel.vision.model.FaceDetectionStatus
import com.example.sentinel.vision.model.HeadDirection
import com.example.ui.theme.CyberBg
import com.example.ui.theme.CyberError
import com.example.ui.theme.CyberPrimary
import com.example.ui.theme.CyberSecondary
import com.example.ui.theme.CyberSurface
import com.example.ui.theme.CyberSurfaceLight
import com.example.ui.theme.CyberTertiary
import com.example.ui.theme.CyberTextOnPrimary
import com.example.ui.theme.CyberTextSecondary
import java.util.Locale

/**
 * Real Vision Mode screen displaying live CameraX preview, MediaPipe Face
 * Landmarker overlay, real-time diagnostics, and permission/camera states.
 *
 * Strictly uses real camera inference only — never fabricates vision metrics.
 */
@Composable
fun SentinelVisionScreen(
    viewModel: SentinelVisionViewModel,
    onFallbackToTraditionalMfa: () -> Unit,
    onSwitchToDemoMode: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val lifecycleOwner = LocalLifecycleOwner.current

    val analysisResult by viewModel.analysisResult.collectAsState()
    val isAnalyzing by viewModel.isAnalyzing.collectAsState()
    val isModelLoaded by viewModel.isModelLoaded.collectAsState()
    val permissionState by viewModel.permissionState.collectAsState()
    val isCameraBound by viewModel.isCameraBound.collectAsState()
    val isFrontCamera by viewModel.isFrontCamera.collectAsState()
    val cameraUnavailableError by viewModel.cameraUnavailableError.collectAsState()
    val errorMessage by viewModel.errorMessage.collectAsState()

    var previewView by remember { mutableStateOf<PreviewView?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.onPermissionPromptResult(granted, activity)
    }

    LaunchedEffect(Unit) {
        viewModel.initializeModel()
        viewModel.refreshPermissionState(activity)
    }

    // Re-check permission if user returned from App Settings and bind camera if needed
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshPermissionState(activity)
        val pv = previewView
        if (pv != null && viewModel.permissionState.value == CameraPermissionState.GRANTED &&
            viewModel.isModelLoaded.value && !viewModel.isCameraBound.value &&
            viewModel.cameraUnavailableError.value == null
        ) {
            viewModel.bindCamera(lifecycleOwner, pv)
        }
    }

    // Release camera resources cleanly when backgrounded or stopped
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        viewModel.releaseCamera()
    }

    LaunchedEffect(permissionState, previewView, isModelLoaded, cameraUnavailableError) {
        val pv = previewView
        if (permissionState == CameraPermissionState.GRANTED &&
            pv != null &&
            isModelLoaded &&
            !isCameraBound &&
            cameraUnavailableError == null
        ) {
            viewModel.bindCamera(lifecycleOwner, pv)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            viewModel.releaseCamera()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(CyberBg)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            // Mode Badge
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(CyberPrimary.copy(alpha = 0.1f))
                    .border(1.dp, CyberPrimary.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.sentinel_real_mode_badge),
                    color = CyberPrimary,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                isAnalyzing && analysisResult.faceDetected -> CyberSecondary
                                isAnalyzing -> CyberTertiary
                                cameraUnavailableError != null -> CyberError
                                else -> CyberTextSecondary
                            }
                        )
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Camera Preview Container
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(290.dp)
                    .border(1.dp, CyberTertiary.copy(alpha = 0.35f), RoundedCornerShape(16.dp)),
                colors = CardDefaults.cardColors(containerColor = CyberSurface),
                shape = RoundedCornerShape(16.dp)
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        permissionState != CameraPermissionState.GRANTED -> {
                            PermissionStateCard(
                                permissionState = permissionState,
                                onRequestPermission = {
                                    permissionLauncher.launch(Manifest.permission.CAMERA)
                                },
                                onOpenSettings = {
                                    CameraPermissionHandler.openAppSettings(context)
                                },
                                onSwitchToDemo = onSwitchToDemoMode
                            )
                        }

                        cameraUnavailableError != null -> {
                            CameraUnavailableCard(
                                errorDetail = cameraUnavailableError.orEmpty(),
                                onRetry = {
                                    previewView = null
                                    viewModel.retryCameraSetup()
                                },
                                onSwitchToDemo = onSwitchToDemoMode
                            )
                        }

                        !isModelLoaded -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(24.dp)
                            ) {
                                CircularProgressIndicator(
                                    color = CyberTertiary,
                                    modifier = Modifier.size(36.dp),
                                    strokeWidth = 3.dp
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = stringResource(R.string.sentinel_loading_model),
                                    color = CyberTertiary,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.sp,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }

                        else -> {
                            SentinelCameraPreview(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(16.dp)),
                                onPreviewViewCreated = { pv -> previewView = pv }
                            )

                            if (isAnalyzing && analysisResult.landmarks.isNotEmpty()) {
                                FaceLandmarkOverlay(
                                    landmarks = analysisResult.landmarks,
                                    frameWidth = analysisResult.frameWidth,
                                    frameHeight = analysisResult.frameHeight,
                                    isFrontCamera = isFrontCamera,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }

                            // Active camera source chip
                            if (isCameraBound) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(8.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(CyberBg.copy(alpha = 0.78f))
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = stringResource(
                                            if (isFrontCamera) R.string.sentinel_camera_active_front
                                            else R.string.sentinel_camera_active_back
                                        ),
                                        color = CyberPrimary,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            // Detection status overlay
                            if (isAnalyzing) {
                                val badgeColor = when (analysisResult.detectionStatus) {
                                    FaceDetectionStatus.FACE_DETECTED -> CyberSecondary
                                    FaceDetectionStatus.MULTIPLE_FACES_DETECTED -> CyberTertiary
                                    else -> CyberError
                                }
                                val badgeText = when (analysisResult.detectionStatus) {
                                    FaceDetectionStatus.FACE_DETECTED ->
                                        stringResource(R.string.sentinel_overlay_face_detected)
                                    FaceDetectionStatus.MULTIPLE_FACES_DETECTED ->
                                        stringResource(R.string.sentinel_overlay_multiple_faces)
                                    else ->
                                        stringResource(R.string.sentinel_overlay_no_face)
                                }
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(8.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(badgeColor.copy(alpha = 0.85f))
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = badgeText,
                                        color = Color.Black,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 9.sp
                                    )
                                }
                            }

                            if (isAnalyzing && analysisResult.processingTimeMs > 0) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(8.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(CyberBg.copy(alpha = 0.78f))
                                        .padding(horizontal = 6.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        text = "${analysisResult.processingTimeMs} ms",
                                        color = CyberTertiary,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 10.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Start / Stop Analysis Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = { viewModel.startAnalysis() },
                    enabled = isModelLoaded &&
                        permissionState == CameraPermissionState.GRANTED &&
                        cameraUnavailableError == null &&
                        !isAnalyzing,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CyberSecondary,
                        contentColor = CyberTextOnPrimary
                    ),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("start_analysis_button")
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.sentinel_start),
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp
                    )
                }

                Button(
                    onClick = { viewModel.stopAnalysis() },
                    enabled = isAnalyzing,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CyberError,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("stop_analysis_button")
                ) {
                    Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.sentinel_stop),
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Real-Time Diagnostics Card
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, CyberTertiary.copy(alpha = 0.2f), RoundedCornerShape(12.dp)),
                colors = CardDefaults.cardColors(containerColor = CyberSurface),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = stringResource(R.string.sentinel_diagnostics),
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Bold,
                            color = CyberTertiary,
                            letterSpacing = 1.sp,
                            fontFamily = FontFamily.Monospace
                        ),
                        modifier = Modifier.padding(bottom = 8.dp)
                    )

                    DiagnosticRow(
                        icon = Icons.Default.Lock,
                        label = stringResource(R.string.sentinel_permission_status_label),
                        value = when (permissionState) {
                            CameraPermissionState.GRANTED -> stringResource(R.string.sentinel_permission_granted)
                            CameraPermissionState.PERMANENTLY_DENIED -> stringResource(R.string.sentinel_permission_permanent_short)
                            else -> stringResource(R.string.sentinel_permission_denied)
                        },
                        valueColor = if (permissionState == CameraPermissionState.GRANTED) CyberSecondary else CyberError
                    )

                    DiagnosticRow(
                        icon = Icons.Default.Face,
                        label = stringResource(R.string.sentinel_face_detection),
                        value = when (analysisResult.detectionStatus) {
                            FaceDetectionStatus.IDLE -> stringResource(R.string.sentinel_status_idle)
                            FaceDetectionStatus.NO_FACE_DETECTED -> stringResource(R.string.sentinel_val_no_face)
                            FaceDetectionStatus.FACE_DETECTED ->
                                stringResource(R.string.sentinel_val_detected, analysisResult.faceCount)
                            FaceDetectionStatus.MULTIPLE_FACES_DETECTED ->
                                stringResource(R.string.sentinel_val_multiple, analysisResult.faceCount)
                            FaceDetectionStatus.ERROR -> stringResource(R.string.sentinel_status_error)
                        },
                        valueColor = when (analysisResult.detectionStatus) {
                            FaceDetectionStatus.FACE_DETECTED -> CyberSecondary
                            FaceDetectionStatus.NO_FACE_DETECTED -> CyberTertiary
                            FaceDetectionStatus.ERROR -> CyberError
                            else -> CyberTextSecondary
                        }
                    )

                    DiagnosticRow(
                        icon = Icons.Default.Face,
                        label = stringResource(R.string.sentinel_landmarks),
                        value = if (analysisResult.landmarks.isNotEmpty()) {
                            stringResource(R.string.sentinel_val_points, analysisResult.landmarks.size)
                        } else {
                            stringResource(R.string.sentinel_val_none)
                        },
                        valueColor = if (analysisResult.landmarks.isNotEmpty()) CyberSecondary else CyberTextSecondary
                    )

                    DiagnosticRow(
                        icon = Icons.Default.Face,
                        label = stringResource(R.string.sentinel_blendshapes),
                        value = if (analysisResult.blendshapes.isNotEmpty()) {
                            stringResource(R.string.sentinel_val_shapes, analysisResult.blendshapes.size)
                        } else {
                            stringResource(R.string.sentinel_val_none)
                        },
                        valueColor = if (analysisResult.blendshapes.isNotEmpty()) CyberSecondary else CyberTextSecondary
                    )

                    DiagnosticRow(
                        icon = Icons.Default.RemoveRedEye,
                        label = stringResource(R.string.sentinel_eye_movement),
                        value = if (analysisResult.faceDetected) {
                            val e = analysisResult.eyeMovement
                            if (e.bothEyesBlinking) {
                                stringResource(R.string.sentinel_val_blinking)
                            } else {
                                "${e.approximateDirection.name} (L:${String.format(Locale.US, "%.2f", e.leftEyeHorizontalRatio)} R:${String.format(Locale.US, "%.2f", e.rightEyeHorizontalRatio)})"
                            }
                        } else {
                            stringResource(R.string.sentinel_val_none)
                        },
                        valueColor = when {
                            analysisResult.eyeMovement.bothEyesBlinking -> CyberTertiary
                            analysisResult.faceDetected -> CyberPrimary
                            else -> CyberTextSecondary
                        }
                    )

                    DiagnosticRow(
                        icon = Icons.Default.RecordVoiceOver,
                        label = stringResource(R.string.sentinel_lip_movement),
                        value = if (analysisResult.faceDetected) {
                            val l = analysisResult.lipMovement
                            when {
                                l.isLipMoving -> stringResource(R.string.sentinel_val_moving)
                                l.isMouthOpen -> stringResource(R.string.sentinel_val_open)
                                else -> stringResource(R.string.sentinel_val_closed)
                            }
                        } else {
                            stringResource(R.string.sentinel_val_none)
                        },
                        valueColor = when {
                            analysisResult.lipMovement.isLipMoving -> CyberTertiary
                            analysisResult.lipMovement.isMouthOpen -> CyberPrimary
                            analysisResult.faceDetected -> CyberSecondary
                            else -> CyberTextSecondary
                        }
                    )

                    DiagnosticRow(
                        icon = Icons.Default.Face,
                        label = stringResource(R.string.sentinel_head_pose),
                        value = if (analysisResult.faceDetected) {
                            val h = analysisResult.headPose
                            "${h.direction.name} (Y:${String.format(Locale.US, "%.0f", h.yawDegrees)}° P:${String.format(Locale.US, "%.0f", h.pitchDegrees)}° R:${String.format(Locale.US, "%.0f", h.rollDegrees)}°)"
                        } else {
                            stringResource(R.string.sentinel_val_none)
                        },
                        valueColor = when {
                            analysisResult.faceDetected && analysisResult.headPose.direction != HeadDirection.CENTER -> CyberTertiary
                            analysisResult.faceDetected -> CyberSecondary
                            else -> CyberTextSecondary
                        }
                    )

                    DiagnosticRow(
                        icon = Icons.Default.Speed,
                        label = stringResource(R.string.sentinel_processing_time),
                        value = if (analysisResult.processingTimeMs > 0) {
                            "${analysisResult.processingTimeMs} ms"
                        } else {
                            stringResource(R.string.sentinel_val_none)
                        },
                        valueColor = when {
                            analysisResult.processingTimeMs > 200 -> CyberError
                            analysisResult.processingTimeMs > 100 -> CyberTertiary
                            analysisResult.processingTimeMs > 0 -> CyberSecondary
                            else -> CyberTextSecondary
                        }
                    )

                    DiagnosticRow(
                        icon = Icons.Default.PlayArrow,
                        label = stringResource(R.string.sentinel_status),
                        value = when (analysisResult.analysisStatus) {
                            AnalysisStatus.IDLE -> stringResource(R.string.sentinel_status_idle)
                            AnalysisStatus.INITIALIZING -> stringResource(R.string.sentinel_status_initializing)
                            AnalysisStatus.ANALYZING -> stringResource(R.string.sentinel_status_analyzing)
                            AnalysisStatus.PAUSED -> stringResource(R.string.sentinel_status_paused)
                            AnalysisStatus.CAMERA_UNAVAILABLE -> stringResource(R.string.sentinel_status_unavailable)
                            AnalysisStatus.PERMISSION_REQUIRED -> stringResource(R.string.sentinel_status_permission)
                            AnalysisStatus.ERROR -> stringResource(R.string.sentinel_status_error)
                        },
                        valueColor = when (analysisResult.analysisStatus) {
                            AnalysisStatus.ANALYZING -> CyberSecondary
                            AnalysisStatus.ERROR, AnalysisStatus.CAMERA_UNAVAILABLE -> CyberError
                            AnalysisStatus.INITIALIZING, AnalysisStatus.PERMISSION_REQUIRED -> CyberTertiary
                            else -> CyberTextSecondary
                        }
                    )
                }
            }

            // Key Blendshape Diagnostics Bars (only when real blendshapes are detected)
            if (analysisResult.blendshapes.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, CyberTertiary.copy(alpha = 0.2f), RoundedCornerShape(12.dp)),
                    colors = CardDefaults.cardColors(containerColor = CyberSurface),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = stringResource(R.string.sentinel_key_blendshapes),
                            color = CyberTertiary,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                        val keyShapes = listOf(
                            "eyeBlinkLeft", "eyeBlinkRight",
                            "jawOpen", "mouthSmileLeft",
                            "mouthSmileRight", "browInnerUp"
                        )
                        keyShapes.forEach { name ->
                            val score = analysisResult.blendshapes[name]
                            if (score != null) {
                                BlendshapeMeterRow(name = name, score = score)
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Security Disclaimer Card
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, CyberTertiary.copy(alpha = 0.25f), RoundedCornerShape(10.dp)),
                colors = CardDefaults.cardColors(containerColor = CyberSurface),
                shape = RoundedCornerShape(10.dp)
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = null,
                        tint = CyberTertiary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.sentinel_disclaimer),
                        color = CyberTextSecondary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        lineHeight = 14.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Fallback to Traditional MFA
            OutlinedButton(
                onClick = {
                    viewModel.releaseCamera()
                    onFallbackToTraditionalMfa()
                },
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .testTag("vision_fallback_mfa_button")
            ) {
                Text(
                    text = stringResource(R.string.sentinel_fallback_mfa_button),
                    color = CyberPrimary,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                )
            }

            Spacer(modifier = Modifier.height(24.dp))
        }

        AnimatedVisibility(
            visible = errorMessage != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(16.dp)
        ) {
            errorMessage?.let { msg ->
                Snackbar(
                    action = {
                        TextButton(onClick = { viewModel.clearError() }) {
                            Text(stringResource(R.string.sentinel_ok), color = CyberTertiary)
                        }
                    },
                    containerColor = CyberSurfaceLight,
                    contentColor = CyberError,
                    modifier = Modifier.border(1.dp, CyberError.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                ) {
                    Text(msg, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
private fun PermissionStateCard(
    permissionState: CameraPermissionState,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    onSwitchToDemo: () -> Unit
) {
    val isPermanent = permissionState == CameraPermissionState.PERMANENTLY_DENIED
    val messageRes = when (permissionState) {
        CameraPermissionState.NOT_REQUESTED -> R.string.sentinel_camera_permission_needed
        CameraPermissionState.DENIED_CAN_RETRY -> R.string.sentinel_camera_permission_denied
        CameraPermissionState.PERMANENTLY_DENIED -> R.string.sentinel_camera_permission_permanent
        CameraPermissionState.GRANTED -> R.string.sentinel_camera_permission_needed
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier.padding(20.dp)
    ) {
        Icon(
            imageVector = if (isPermanent) Icons.Default.Settings else Icons.Default.CameraAlt,
            contentDescription = null,
            tint = CyberTertiary,
            modifier = Modifier.size(44.dp)
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = stringResource(messageRes),
            color = CyberTextSecondary,
            fontFamily = FontFamily.Monospace,
            textAlign = TextAlign.Center,
            fontSize = 12.sp,
            lineHeight = 16.sp
        )
        Spacer(modifier = Modifier.height(14.dp))
        Button(
            onClick = if (isPermanent) onOpenSettings else onRequestPermission,
            colors = ButtonDefaults.buttonColors(
                containerColor = CyberTertiary,
                contentColor = CyberTextOnPrimary
            ),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.testTag(
                if (isPermanent) "open_settings_permission_button"
                else "grant_camera_permission_button"
            )
        ) {
            Text(
                text = stringResource(
                    if (isPermanent) R.string.sentinel_open_settings
                    else R.string.sentinel_grant_permission
                ),
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp
            )
        }
        TextButton(onClick = onSwitchToDemo) {
            Text(
                text = stringResource(R.string.sentinel_mode_demo),
                color = CyberPrimary,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp
            )
        }
    }
}

@Composable
private fun CameraUnavailableCard(
    errorDetail: String,
    onRetry: () -> Unit,
    onSwitchToDemo: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .padding(20.dp)
            .testTag("camera_unavailable_card")
    ) {
        Icon(
            imageVector = Icons.Default.VideocamOff,
            contentDescription = null,
            tint = CyberError,
            modifier = Modifier.size(44.dp)
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.sentinel_camera_unavailable_title),
            color = CyberError,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.sentinel_camera_unavailable_hint),
            color = CyberTextSecondary,
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            lineHeight = 15.sp,
            textAlign = TextAlign.Center
        )
        if (errorDetail.isNotBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = errorDetail,
                color = CyberTertiary,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                textAlign = TextAlign.Center
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onRetry, shape = RoundedCornerShape(8.dp)) {
                Text(
                    text = stringResource(R.string.sentinel_retry),
                    color = CyberPrimary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp
                )
            }
            Button(
                onClick = onSwitchToDemo,
                colors = ButtonDefaults.buttonColors(
                    containerColor = CyberTertiary,
                    contentColor = CyberTextOnPrimary
                ),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.sentinel_mode_demo),
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp
                )
            }
        }
    }
}

@Composable
private fun DiagnosticRow(
    icon: ImageVector,
    label: String,
    value: String,
    valueColor: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = CyberTertiary.copy(alpha = 0.65f),
            modifier = Modifier.size(15.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = label,
            color = CyberTextSecondary,
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value,
            color = valueColor,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            textAlign = TextAlign.End
        )
    }
}

@Composable
private fun BlendshapeMeterRow(name: String, score: Float) {
    val clamped = score.coerceIn(0f, 1f)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = name,
                color = CyberTextSecondary,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp
            )
            Text(
                text = String.format(Locale.US, "%.3f", clamped),
                color = if (clamped > 0.5f) CyberTertiary else CyberPrimary,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp
            )
        }
        Spacer(modifier = Modifier.height(2.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(CyberSurfaceLight)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(clamped)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (clamped > 0.5f) CyberTertiary else CyberPrimary)
            )
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
