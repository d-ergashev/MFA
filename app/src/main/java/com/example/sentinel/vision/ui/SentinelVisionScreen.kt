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
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import com.example.sentinel.authentication.SentinelVerificationResult
import com.example.sentinel.vision.camera.CameraPermissionHandler
import com.example.sentinel.vision.camera.CameraPermissionState
import com.example.sentinel.vision.model.FaceDetectionStatus
import com.example.sentinel.vision.model.VisionAnalysisResult
import com.example.sentinel.vision.verification.HeadMovementSubStep
import com.example.sentinel.vision.verification.MouthMovementSubStep
import com.example.sentinel.vision.verification.SignalAnalysisSnapshot
import com.example.sentinel.vision.verification.StepUiStatus
import com.example.sentinel.vision.verification.VerificationFailureReason
import com.example.sentinel.vision.verification.VerificationState
import com.example.sentinel.vision.verification.VerificationStep
import com.example.sentinel.vision.verification.VerificationUiState
import com.example.ui.theme.CyberBg
import com.example.ui.theme.CyberError
import com.example.ui.theme.CyberPrimary
import com.example.ui.theme.CyberSecondary
import com.example.ui.theme.CyberSurface
import com.example.ui.theme.CyberSurfaceLight
import com.example.ui.theme.CyberTertiary
import com.example.ui.theme.CyberTextOnPrimary
import com.example.ui.theme.CyberTextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Guided 7-step sequential biometric verification wizard for SENTINEL X Real Vision Mode.
 *
 * Enforces sequential progression from camera permission/init -> face detection ->
 * eye blink -> head movement -> mouth movement -> facial signal analysis -> verification summary.
 * Keeps raw technical diagnostics collapsed inside an expandable "Technical Details" section.
 */
@Composable
fun SentinelVisionScreen(
    viewModel: SentinelVisionViewModel,
    onSentinelResultReady: (SentinelVerificationResult) -> Unit,
    onCancelAuthentication: () -> Unit,
    onSwitchToDemoMode: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val lifecycleOwner = LocalLifecycleOwner.current

    val wizardState by viewModel.verificationState.collectAsState()
    val analysisResult by viewModel.analysisResult.collectAsState()
    val isModelLoaded by viewModel.isModelLoaded.collectAsState()
    val permissionState by viewModel.permissionState.collectAsState()
    val isCameraBound by viewModel.isCameraBound.collectAsState()
    val isFrontCamera by viewModel.isFrontCamera.collectAsState()
    val cameraUnavailableError by viewModel.cameraUnavailableError.collectAsState()
    val errorMessage by viewModel.errorMessage.collectAsState()

    var previewView by remember { mutableStateOf<PreviewView?>(null) }
    var showTechnicalDetails by rememberSaveable { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.onPermissionPromptResult(granted, activity)
    }

    LaunchedEffect(Unit) {
        viewModel.initializeModel()
        viewModel.refreshPermissionState(activity)
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshPermissionState(activity)
        val pv = previewView
        if (pv != null &&
            viewModel.permissionState.value == CameraPermissionState.GRANTED &&
            !viewModel.isCameraBound.value &&
            viewModel.cameraUnavailableError.value == null &&
            viewModel.verificationState.value.state != VerificationState.FAILED &&
            viewModel.verificationState.value.state != VerificationState.VERIFICATION_SUMMARY &&
            viewModel.verificationState.value.state != VerificationState.MFA_CONTINUATION
        ) {
            viewModel.bindCamera(lifecycleOwner, pv)
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        viewModel.releaseCamera(markInterrupted = true)
    }

    LaunchedEffect(
        permissionState,
        previewView,
        isModelLoaded,
        cameraUnavailableError,
        wizardState.state
    ) {
        val pv = previewView
        if (permissionState == CameraPermissionState.GRANTED &&
            pv != null &&
            !isCameraBound &&
            cameraUnavailableError == null &&
            wizardState.state != VerificationState.FAILED &&
            wizardState.state != VerificationState.VERIFICATION_SUMMARY &&
            wizardState.state != VerificationState.MFA_CONTINUATION
        ) {
            viewModel.bindCamera(lifecycleOwner, pv)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            viewModel.releaseCamera(markInterrupted = false)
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
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            // Privacy Banner
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(CyberPrimary.copy(alpha = 0.09f))
                    .border(1.dp, CyberPrimary.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.sentinel_real_mode_badge),
                    color = CyberPrimary,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.sp,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(statusColor(wizardState.stepStatus))
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Prominent Current Step Header & Instruction Card
            WizardHeaderCard(wizardState = wizardState)

            Spacer(modifier = Modifier.height(10.dp))

            // Either Live Camera Preview (Steps 1-6 / Failed) or Dedicated Step 7 Summary Screen
            if (wizardState.state == VerificationState.VERIFICATION_SUMMARY) {
                VerificationSummaryCard(
                    wizardState = wizardState,
                    onContinueToMfa = {
                        viewModel.confirmContinueToMfa(onSentinelResultReady)
                    },
                    onRestart = {
                        previewView = null
                        viewModel.restartVerification()
                    }
                )
            } else {
                // Camera Preview / Permission / Unavailable / Interruption Container
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(270.dp)
                        .border(
                            width = 1.5.dp,
                            color = statusColor(wizardState.stepStatus).copy(alpha = 0.55f),
                            shape = RoundedCornerShape(16.dp)
                        ),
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
                                        viewModel.retryCurrentOrFailedStep()
                                    },
                                    onSwitchToDemo = onSwitchToDemoMode
                                )
                            }

                            else -> {
                                SentinelCameraPreview(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(16.dp)),
                                    onPreviewViewCreated = { pv -> previewView = pv }
                                )

                                if (analysisResult.landmarks.isNotEmpty() &&
                                    wizardState.state != VerificationState.CAMERA_INITIALIZING &&
                                    wizardState.state != VerificationState.FAILED
                                ) {
                                    FaceLandmarkOverlay(
                                        landmarks = analysisResult.landmarks,
                                        frameWidth = analysisResult.frameWidth,
                                        frameHeight = analysisResult.frameHeight,
                                        isFrontCamera = isFrontCamera,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }

                                // Top-Left Camera State Pill
                                val camBadgeText = when {
                                    wizardState.cameraFramesStreaming ->
                                        stringResource(R.string.sentinel_inst_camera_ready)
                                    isCameraBound ->
                                        stringResource(R.string.sentinel_inst_camera_initializing)
                                    else ->
                                        stringResource(R.string.sentinel_inst_camera_initializing)
                                }
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(8.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(CyberBg.copy(alpha = 0.8f))
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = camBadgeText,
                                        color = if (wizardState.cameraFramesStreaming) CyberSecondary else CyberTertiary,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                // Top-Right Face Count Pill
                                if (wizardState.currentStep.stepNumber >= 2) {
                                    val faceBadgeColor = when (analysisResult.faceCount) {
                                        1 -> CyberSecondary
                                        0 -> CyberTertiary
                                        else -> CyberError
                                    }
                                    val faceBadgeText = when (analysisResult.faceCount) {
                                        1 -> stringResource(R.string.sentinel_val_detected, 1)
                                        0 -> stringResource(R.string.sentinel_val_no_face)
                                        else -> stringResource(R.string.sentinel_val_multiple, analysisResult.faceCount)
                                    }
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(8.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(faceBadgeColor.copy(alpha = 0.88f))
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = faceBadgeText,
                                            color = Color.Black,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 9.sp
                                        )
                                    }
                                }

                                // Loading model overlay during Step 1 if needed
                                if (!isModelLoaded) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .padding(8.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(CyberBg.copy(alpha = 0.85f))
                                            .padding(horizontal = 10.dp, vertical = 5.dp)
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            CircularProgressIndicator(
                                                color = CyberTertiary,
                                                modifier = Modifier.size(12.dp),
                                                strokeWidth = 2.dp
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = stringResource(R.string.sentinel_loading_model),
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
                }

                // Sub-step Indicators (Step 4 Head Movement / Step 5 Mouth Movement / Step 6 Signal Snapshot)
                if (wizardState.state == VerificationState.HEAD_MOVEMENT) {
                    Spacer(modifier = Modifier.height(10.dp))
                    HeadSubStepIndicators(activeSubStep = wizardState.headSubStep)
                } else if (wizardState.state == VerificationState.MOUTH_MOVEMENT) {
                    Spacer(modifier = Modifier.height(10.dp))
                    MouthSubStepIndicators(activeSubStep = wizardState.mouthSubStep)
                } else if (wizardState.state == VerificationState.FACIAL_SIGNAL_ANALYSIS &&
                    wizardState.signalSnapshot != null
                ) {
                    Spacer(modifier = Modifier.height(10.dp))
                    SignalAnalysisCard(snapshot = wizardState.signalSnapshot!!)
                }

                // Failure Explanation & Retry Controls
                if (wizardState.attentionOrFailureReason != VerificationFailureReason.NONE) {
                    Spacer(modifier = Modifier.height(10.dp))
                    AttentionOrFailureBanner(
                        reason = wizardState.attentionOrFailureReason,
                        faceCount = wizardState.detectedFaceCount,
                        isFailure = wizardState.state == VerificationState.FAILED
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Action Row: Retry (when failed/retry) + Restart
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (wizardState.state == VerificationState.FAILED ||
                        wizardState.stepStatus == StepUiStatus.RETRY
                    ) {
                        Button(
                            onClick = {
                                if (wizardState.attentionOrFailureReason ==
                                    VerificationFailureReason.PERMISSION_PERMANENTLY_DENIED
                                ) {
                                    CameraPermissionHandler.openAppSettings(context)
                                } else if (wizardState.attentionOrFailureReason ==
                                    VerificationFailureReason.PERMISSION_DENIED ||
                                    wizardState.attentionOrFailureReason ==
                                    VerificationFailureReason.PERMISSION_REQUIRED
                                ) {
                                    permissionLauncher.launch(Manifest.permission.CAMERA)
                                } else {
                                    if (cameraUnavailableError != null) {
                                        previewView = null
                                    }
                                    viewModel.retryCurrentOrFailedStep()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CyberTertiary,
                                contentColor = CyberTextOnPrimary
                            ),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .testTag("retry_step_button")
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.sentinel_retry_step),
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            previewView = null
                            viewModel.restartVerification()
                        },
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                            .testTag("restart_verification_button")
                    ) {
                        Text(
                            text = stringResource(R.string.sentinel_restart_flow),
                            color = CyberPrimary,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Vertical 7-Step Checklist
            SequentialChecklistCard(wizardState = wizardState)

            Spacer(modifier = Modifier.height(12.dp))

            // Collapsible Technical Details Section (hidden by default)
            TechnicalDetailsSection(
                expanded = showTechnicalDetails,
                onToggle = { showTechnicalDetails = !showTechnicalDetails },
                analysisResult = analysisResult,
                permissionState = permissionState
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Disclaimer Card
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

            // Failure / Policy Recovery Action (evaluates SentinelFailed policy + recovery on active tx)
            if (wizardState.state == VerificationState.FAILED || cameraUnavailableError != null) {
                OutlinedButton(
                    onClick = {
                        viewModel.submitFailureResult(onSentinelResultReady)
                    },
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .testTag("vision_report_failure_button")
                ) {
                    Text(
                        text = stringResource(R.string.sentinel_report_failure_recovery),
                        color = CyberTertiary,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            // Cancel Active Transaction
            OutlinedButton(
                onClick = {
                    viewModel.releaseCamera(markInterrupted = false)
                    onCancelAuthentication()
                },
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .testTag("vision_cancel_auth_button")
            ) {
                Text(
                    text = stringResource(R.string.auth_cancel_button),
                    color = CyberError,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp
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
private fun WizardHeaderCard(wizardState: VerificationUiState) {
    val activeColor = statusColor(wizardState.stepStatus)
    val instructionText = when (wizardState.state) {
        VerificationState.CAMERA_PERMISSION ->
            stringResource(R.string.sentinel_inst_permission_required)
        VerificationState.CAMERA_INITIALIZING ->
            if (wizardState.cameraFramesStreaming) {
                stringResource(R.string.sentinel_inst_camera_ready)
            } else {
                stringResource(R.string.sentinel_inst_camera_initializing)
            }
        VerificationState.FACE_DETECTION ->
            stringResource(R.string.sentinel_inst_face_detection)
        VerificationState.EYE_BLINK ->
            stringResource(R.string.sentinel_inst_eye_blink)
        VerificationState.HEAD_MOVEMENT -> when (wizardState.headSubStep) {
            HeadMovementSubStep.TURN_LEFT -> stringResource(R.string.sentinel_inst_head_left)
            HeadMovementSubStep.TURN_RIGHT -> stringResource(R.string.sentinel_inst_head_right)
            HeadMovementSubStep.LOOK_STRAIGHT,
            HeadMovementSubStep.COMPLETED -> stringResource(R.string.sentinel_inst_head_straight)
        }
        VerificationState.MOUTH_MOVEMENT -> when (wizardState.mouthSubStep) {
            MouthMovementSubStep.OPEN_MOUTH -> stringResource(R.string.sentinel_inst_mouth_open)
            MouthMovementSubStep.CLOSE_MOUTH,
            MouthMovementSubStep.COMPLETED -> stringResource(R.string.sentinel_inst_mouth_close)
        }
        VerificationState.FACIAL_SIGNAL_ANALYSIS ->
            stringResource(R.string.sentinel_inst_signal_analysis)
        VerificationState.VERIFICATION_SUMMARY,
        VerificationState.MFA_CONTINUATION ->
            stringResource(R.string.sentinel_inst_summary_passed)
        VerificationState.FAILED ->
            stringResource(R.string.sentinel_inst_failed_retry)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, activeColor.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
            .testTag("wizard_header_card"),
        colors = CardDefaults.cardColors(containerColor = CyberSurface),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(
                        R.string.sentinel_step_counter,
                        wizardState.currentStep.stepNumber,
                        VerificationStep.entries.size
                    ),
                    color = CyberTertiary,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    letterSpacing = 1.sp
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (wizardState.remainingStepSeconds > 0 &&
                        wizardState.state != VerificationState.VERIFICATION_SUMMARY &&
                        wizardState.state != VerificationState.FAILED &&
                        wizardState.state != VerificationState.CAMERA_PERMISSION
                    ) {
                        Text(
                            text = "${wizardState.remainingStepSeconds}s",
                            color = CyberTextSecondary,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    StatusPill(status = wizardState.stepStatus)
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = stringResource(stepTitleRes(wizardState.currentStep)),
                color = Color.White,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = instructionText,
                color = activeColor,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                modifier = Modifier.testTag("wizard_instruction_text")
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Current Step Progress Bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(CyberSurfaceLight)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(wizardState.stepProgress.coerceIn(0f, 1f))
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(3.dp))
                        .background(activeColor)
                )
            }
        }
    }
}

@Composable
private fun HeadSubStepIndicators(activeSubStep: HeadMovementSubStep) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        SubStepChip(
            label = stringResource(R.string.sentinel_head_sub_left),
            status = when {
                activeSubStep == HeadMovementSubStep.TURN_LEFT -> StepUiStatus.IN_PROGRESS
                activeSubStep.ordinal > HeadMovementSubStep.TURN_LEFT.ordinal -> StepUiStatus.PASS
                else -> StepUiStatus.WAITING
            },
            modifier = Modifier.weight(1f)
        )
        SubStepChip(
            label = stringResource(R.string.sentinel_head_sub_right),
            status = when {
                activeSubStep == HeadMovementSubStep.TURN_RIGHT -> StepUiStatus.IN_PROGRESS
                activeSubStep.ordinal > HeadMovementSubStep.TURN_RIGHT.ordinal -> StepUiStatus.PASS
                else -> StepUiStatus.WAITING
            },
            modifier = Modifier.weight(1f)
        )
        SubStepChip(
            label = stringResource(R.string.sentinel_head_sub_straight),
            status = when {
                activeSubStep == HeadMovementSubStep.LOOK_STRAIGHT -> StepUiStatus.IN_PROGRESS
                activeSubStep == HeadMovementSubStep.COMPLETED -> StepUiStatus.PASS
                else -> StepUiStatus.WAITING
            },
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun MouthSubStepIndicators(activeSubStep: MouthMovementSubStep) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SubStepChip(
            label = stringResource(R.string.sentinel_mouth_sub_open),
            status = when {
                activeSubStep == MouthMovementSubStep.OPEN_MOUTH -> StepUiStatus.IN_PROGRESS
                activeSubStep.ordinal > MouthMovementSubStep.OPEN_MOUTH.ordinal -> StepUiStatus.PASS
                else -> StepUiStatus.WAITING
            },
            modifier = Modifier.weight(1f)
        )
        SubStepChip(
            label = stringResource(R.string.sentinel_mouth_sub_close),
            status = when {
                activeSubStep == MouthMovementSubStep.CLOSE_MOUTH -> StepUiStatus.IN_PROGRESS
                activeSubStep == MouthMovementSubStep.COMPLETED -> StepUiStatus.PASS
                else -> StepUiStatus.WAITING
            },
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun SubStepChip(
    label: String,
    status: StepUiStatus,
    modifier: Modifier = Modifier
) {
    val color = statusColor(status)
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(color.copy(alpha = 0.14f))
            .border(1.dp, color.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
            .padding(vertical = 8.dp, horizontal = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = color,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 9.sp,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun SignalAnalysisCard(snapshot: SignalAnalysisSnapshot) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, CyberPrimary.copy(alpha = 0.3f), RoundedCornerShape(12.dp)),
        colors = CardDefaults.cardColors(containerColor = CyberSurface),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = stringResource(R.string.sentinel_signal_measured_header),
                color = CyberTertiary,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp
            )
            Spacer(modifier = Modifier.height(6.dp))
            BlendshapeMeterRow("eyeBlinkLeft", snapshot.eyeBlinkLeft)
            BlendshapeMeterRow("eyeBlinkRight", snapshot.eyeBlinkRight)
            BlendshapeMeterRow("jawOpen", snapshot.jawOpen)
            BlendshapeMeterRow("mouthSmileLeft", snapshot.mouthSmileLeft)
            BlendshapeMeterRow("mouthSmileRight", snapshot.mouthSmileRight)
            BlendshapeMeterRow("browInnerUp", snapshot.browInnerUp)

            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider(color = CyberSurfaceLight)
            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = stringResource(R.string.sentinel_signal_interp_header),
                color = CyberPrimary,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp
            )
            Spacer(modifier = Modifier.height(4.dp))
            SignalInterpretationRow(
                label = stringResource(R.string.sentinel_signal_eye_closure),
                active = snapshot.eyeBlinkLeft > 0.35f || snapshot.eyeBlinkRight > 0.35f
            )
            SignalInterpretationRow(
                label = stringResource(R.string.sentinel_signal_jaw_opening),
                active = snapshot.jawOpen > 0.25f
            )
            SignalInterpretationRow(
                label = stringResource(R.string.sentinel_signal_smile_muscle),
                active = snapshot.mouthSmileLeft > 0.35f || snapshot.mouthSmileRight > 0.35f
            )
            SignalInterpretationRow(
                label = stringResource(R.string.sentinel_signal_brow_lift),
                active = snapshot.browInnerUp > 0.35f
            )
        }
    }
}

@Composable
private fun SignalInterpretationRow(label: String, active: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            color = CyberTextSecondary,
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp
        )
        Text(
            text = stringResource(if (active) R.string.sentinel_signal_active else R.string.sentinel_signal_rest),
            color = if (active) CyberPrimary else CyberSecondary,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 10.sp
        )
    }
}

@Composable
private fun VerificationSummaryCard(
    wizardState: VerificationUiState,
    onContinueToMfa: () -> Unit,
    onRestart: () -> Unit
) {
    val completedFormatted = remember(wizardState.sessionCompletedTimeMs) {
        SimpleDateFormat("HH:mm:ss", Locale.getDefault())
            .format(Date(wizardState.sessionCompletedTimeMs))
    }
    val durationSec = String.format(Locale.US, "%.1fs", wizardState.sessionDurationMs / 1000f)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.5.dp, CyberSecondary, RoundedCornerShape(16.dp))
            .testTag("verification_summary_card"),
        colors = CardDefaults.cardColors(containerColor = CyberSurface),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = null,
                tint = CyberSecondary,
                modifier = Modifier.size(44.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            if (wizardState.allChecksPassed) {
                Text(
                    text = stringResource(R.string.sentinel_inst_summary_passed),
                    color = CyberSecondary,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 15.sp,
                    textAlign = TextAlign.Center
                )
            }
            Spacer(modifier = Modifier.height(10.dp))

            listOf(
                VerificationStep.CAMERA_INIT,
                VerificationStep.FACE_DETECTION,
                VerificationStep.EYE_BLINK,
                VerificationStep.HEAD_MOVEMENT,
                VerificationStep.MOUTH_MOVEMENT,
                VerificationStep.FACIAL_SIGNAL_ANALYSIS
            ).forEach { step ->
                val status = wizardState.stepResults[step] ?: StepUiStatus.WAITING
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(stepTitleRes(step)),
                        color = Color.White,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        modifier = Modifier.weight(1f)
                    )
                    StatusPill(status = status)
                }
            }

            wizardState.signalSnapshot?.let { snap ->
                Spacer(modifier = Modifier.height(10.dp))
                SignalAnalysisCard(snapshot = snap)
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = CyberSurfaceLight)
            Spacer(modifier = Modifier.height(8.dp))

            SummaryMetaRow(
                label = stringResource(R.string.sentinel_summary_overall),
                value = if (wizardState.allChecksPassed) {
                    stringResource(R.string.sentinel_status_pass)
                } else {
                    stringResource(R.string.sentinel_status_failed)
                },
                valueColor = if (wizardState.allChecksPassed) CyberSecondary else CyberError
            )
            SummaryMetaRow(
                label = stringResource(R.string.sentinel_summary_timestamp),
                value = completedFormatted,
                valueColor = CyberPrimary
            )
            SummaryMetaRow(
                label = stringResource(R.string.sentinel_summary_duration),
                value = durationSec,
                valueColor = CyberTertiary
            )

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.sentinel_summary_mfa_note),
                color = CyberTextSecondary,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                lineHeight = 14.sp,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(14.dp))

            Button(
                onClick = onContinueToMfa,
                enabled = wizardState.allChecksPassed,
                colors = ButtonDefaults.buttonColors(
                    containerColor = CyberSecondary,
                    contentColor = CyberTextOnPrimary
                ),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("continue_to_mfa_button")
            ) {
                Icon(Icons.Default.Security, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.sentinel_continue_to_policy),
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                onClick = onRestart,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp)
            ) {
                Text(
                    text = stringResource(R.string.sentinel_restart_flow),
                    color = CyberPrimary,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp
                )
            }
        }
    }
}

@Composable
private fun SequentialChecklistCard(wizardState: VerificationUiState) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, CyberTertiary.copy(alpha = 0.22f), RoundedCornerShape(12.dp)),
        colors = CardDefaults.cardColors(containerColor = CyberSurface),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = stringResource(R.string.sentinel_checklist_title),
                color = CyberTertiary,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                letterSpacing = 1.sp
            )
            Spacer(modifier = Modifier.height(8.dp))

            VerificationStep.entries.forEachIndexed { idx, step ->
                val status = wizardState.stepResults[step] ?: StepUiStatus.WAITING
                val isCurrent = wizardState.currentStep == step
                val color = statusColor(status)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(
                            if (isCurrent) color.copy(alpha = 0.08f) else Color.Transparent
                        )
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = when (status) {
                            StepUiStatus.PASS -> Icons.Default.CheckCircle
                            StepUiStatus.FAILED -> Icons.Default.Error
                            StepUiStatus.IN_PROGRESS -> Icons.Default.PlayArrow
                            StepUiStatus.RETRY -> Icons.Default.Warning
                            StepUiStatus.WAITING -> Icons.Default.HourglassTop
                        },
                        contentDescription = null,
                        tint = color,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "${step.stepNumber}. ${stringResource(stepTitleRes(step))}",
                        color = if (isCurrent || status == StepUiStatus.PASS) Color.White else CyberTextSecondary,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                        fontSize = 11.sp,
                        modifier = Modifier.weight(1f)
                    )
                    StatusPill(status = status)
                }
                if (idx < VerificationStep.entries.lastIndex) {
                    HorizontalDivider(color = CyberSurfaceLight.copy(alpha = 0.6f))
                }
            }
        }
    }
}

@Composable
private fun TechnicalDetailsSection(
    expanded: Boolean,
    onToggle: () -> Unit,
    analysisResult: VisionAnalysisResult,
    permissionState: CameraPermissionState
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, CyberPrimary.copy(alpha = 0.2f), RoundedCornerShape(12.dp)),
        colors = CardDefaults.cardColors(containerColor = CyberSurface),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggle)
                    .padding(vertical = 4.dp)
                    .testTag("technical_details_toggle"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.sentinel_tech_details_title),
                        color = CyberPrimary,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp
                    )
                    Text(
                        text = stringResource(
                            if (expanded) R.string.sentinel_tech_details_hide
                            else R.string.sentinel_tech_details_show
                        ),
                        color = CyberTextSecondary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.sp
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null,
                    tint = CyberPrimary
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(modifier = Modifier.padding(top = 8.dp)) {
                    HorizontalDivider(color = CyberSurfaceLight)
                    Spacer(modifier = Modifier.height(8.dp))

                    SummaryMetaRow(
                        label = stringResource(R.string.sentinel_permission_status_label),
                        value = permissionState.name,
                        valueColor = if (permissionState == CameraPermissionState.GRANTED) CyberSecondary else CyberError
                    )
                    SummaryMetaRow(
                        label = stringResource(R.string.sentinel_face_detection),
                        value = when (analysisResult.detectionStatus) {
                            FaceDetectionStatus.FACE_DETECTED -> stringResource(R.string.sentinel_val_detected, analysisResult.faceCount)
                            FaceDetectionStatus.MULTIPLE_FACES_DETECTED -> stringResource(R.string.sentinel_val_multiple, analysisResult.faceCount)
                            FaceDetectionStatus.NO_FACE_DETECTED -> stringResource(R.string.sentinel_val_no_face)
                            else -> analysisResult.detectionStatus.name
                        },
                        valueColor = CyberPrimary
                    )
                    SummaryMetaRow(
                        label = stringResource(R.string.sentinel_landmarks),
                        value = if (analysisResult.landmarks.isNotEmpty()) {
                            stringResource(R.string.sentinel_val_points, analysisResult.landmarks.size)
                        } else stringResource(R.string.sentinel_val_none),
                        valueColor = CyberSecondary
                    )
                    SummaryMetaRow(
                        label = stringResource(R.string.sentinel_head_pose),
                        value = if (analysisResult.faceDetected) {
                            val h = analysisResult.headPose
                            "${h.direction.name} (Y:${String.format(Locale.US, "%.1f", h.yawDegrees)}° P:${String.format(Locale.US, "%.1f", h.pitchDegrees)}°)"
                        } else stringResource(R.string.sentinel_val_none),
                        valueColor = CyberTertiary
                    )
                    SummaryMetaRow(
                        label = stringResource(R.string.sentinel_eye_movement),
                        value = if (analysisResult.faceDetected) {
                            val e = analysisResult.eyeMovement
                            "L:${String.format(Locale.US, "%.2f", e.leftEyeBlinkScore)} R:${String.format(Locale.US, "%.2f", e.rightEyeBlinkScore)}"
                        } else stringResource(R.string.sentinel_val_none),
                        valueColor = CyberPrimary
                    )
                    SummaryMetaRow(
                        label = stringResource(R.string.sentinel_lip_movement),
                        value = if (analysisResult.faceDetected) {
                            val l = analysisResult.lipMovement
                            "jaw=${String.format(Locale.US, "%.2f", l.jawOpenScore)} ratio=${String.format(Locale.US, "%.2f", l.mouthOpenRatio)}"
                        } else stringResource(R.string.sentinel_val_none),
                        valueColor = CyberPrimary
                    )
                    SummaryMetaRow(
                        label = stringResource(R.string.sentinel_processing_time),
                        value = if (analysisResult.processingTimeMs > 0) "${analysisResult.processingTimeMs} ms" else "—",
                        valueColor = CyberSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun AttentionOrFailureBanner(
    reason: VerificationFailureReason,
    faceCount: Int,
    isFailure: Boolean
) {
    val color = if (isFailure) CyberError else CyberTertiary
    val msg = when (reason) {
        VerificationFailureReason.PERMISSION_REQUIRED,
        VerificationFailureReason.PERMISSION_DENIED ->
            stringResource(R.string.sentinel_err_permission_denied)
        VerificationFailureReason.PERMISSION_PERMANENTLY_DENIED ->
            stringResource(R.string.sentinel_err_permission_permanent)
        VerificationFailureReason.CAMERA_UNAVAILABLE ->
            stringResource(R.string.sentinel_err_camera_unavailable)
        VerificationFailureReason.CAMERA_TIMEOUT ->
            stringResource(R.string.sentinel_err_camera_timeout)
        VerificationFailureReason.NO_FACE_DETECTED ->
            stringResource(R.string.sentinel_err_no_face)
        VerificationFailureReason.MULTIPLE_FACES_DETECTED ->
            stringResource(R.string.sentinel_err_multiple_faces, faceCount)
        VerificationFailureReason.STEP_TIMEOUT ->
            stringResource(R.string.sentinel_err_step_timeout)
        VerificationFailureReason.CAMERA_INTERRUPTED ->
            stringResource(R.string.sentinel_err_camera_interrupted)
        VerificationFailureReason.SIGNAL_DATA_INVALID ->
            stringResource(R.string.sentinel_err_signal_invalid)
        VerificationFailureReason.MODEL_LOAD_FAILED ->
            stringResource(R.string.sentinel_err_model_failed)
        VerificationFailureReason.NONE -> ""
    }

    if (msg.isNotBlank()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(color.copy(alpha = 0.14f))
                .border(1.dp, color.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                .padding(10.dp)
                .testTag("wizard_reason_banner")
        ) {
            Text(
                text = msg,
                color = color,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                lineHeight = 15.sp
            )
        }
    }
}

@Composable
private fun StatusPill(status: StepUiStatus) {
    val color = statusColor(status)
    val labelRes = when (status) {
        StepUiStatus.WAITING -> R.string.sentinel_status_waiting
        StepUiStatus.IN_PROGRESS -> R.string.sentinel_status_in_progress
        StepUiStatus.PASS -> R.string.sentinel_status_pass
        StepUiStatus.RETRY -> R.string.sentinel_status_retry
        StepUiStatus.FAILED -> R.string.sentinel_status_failed
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(color.copy(alpha = 0.16f))
            .border(1.dp, color.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
            .padding(horizontal = 7.dp, vertical = 2.dp)
    ) {
        Text(
            text = stringResource(labelRes),
            color = color,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 9.sp
        )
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
        modifier = Modifier.padding(18.dp)
    ) {
        Icon(
            imageVector = if (isPermanent) Icons.Default.Settings else Icons.Default.CameraAlt,
            contentDescription = null,
            tint = CyberTertiary,
            modifier = Modifier.size(40.dp)
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(messageRes),
            color = CyberTextSecondary,
            fontFamily = FontFamily.Monospace,
            textAlign = TextAlign.Center,
            fontSize = 11.sp,
            lineHeight = 15.sp
        )
        Spacer(modifier = Modifier.height(12.dp))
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
            .padding(18.dp)
            .testTag("camera_unavailable_card")
    ) {
        Icon(
            imageVector = Icons.Default.VideocamOff,
            contentDescription = null,
            tint = CyberError,
            modifier = Modifier.size(40.dp)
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
            fontSize = 10.sp,
            lineHeight = 14.sp,
            textAlign = TextAlign.Center
        )
        if (errorDetail.isNotBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = errorDetail,
                color = CyberTertiary,
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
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
private fun SummaryMetaRow(
    label: String,
    value: String,
    valueColor: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            color = CyberTextSecondary,
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp
        )
        Text(
            text = value,
            color = valueColor,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 10.sp
        )
    }
}

@Composable
private fun BlendshapeMeterRow(name: String, score: Float) {
    val clamped = score.coerceIn(0f, 1f)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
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

private fun statusColor(status: StepUiStatus): Color = when (status) {
    StepUiStatus.PASS -> CyberSecondary
    StepUiStatus.IN_PROGRESS -> CyberPrimary
    StepUiStatus.WAITING, StepUiStatus.RETRY -> CyberTertiary
    StepUiStatus.FAILED -> CyberError
}

private fun stepTitleRes(step: VerificationStep): Int = when (step) {
    VerificationStep.CAMERA_INIT -> R.string.sentinel_step1_title
    VerificationStep.FACE_DETECTION -> R.string.sentinel_step2_title
    VerificationStep.EYE_BLINK -> R.string.sentinel_step3_title
    VerificationStep.HEAD_MOVEMENT -> R.string.sentinel_step4_title
    VerificationStep.MOUTH_MOVEMENT -> R.string.sentinel_step5_title
    VerificationStep.FACIAL_SIGNAL_ANALYSIS -> R.string.sentinel_step6_title
    VerificationStep.VERIFICATION_SUMMARY -> R.string.sentinel_step7_title
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
