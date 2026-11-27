package com.example.sentinel.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.sentinel.authentication.AuthenticationTransaction
import com.example.sentinel.authentication.SentinelVerificationResult
import com.example.sentinel.authentication.UnifiedJourneyStage
import com.example.sentinel.demo.SentinelDemoScreen
import com.example.sentinel.demo.SentinelDemoViewModel
import com.example.sentinel.vision.ui.SentinelVisionScreen
import com.example.sentinel.vision.ui.SentinelVisionViewModel
import com.example.ui.theme.CyberBg
import com.example.ui.theme.CyberPrimary
import com.example.ui.theme.CyberSurface
import com.example.ui.theme.CyberSurfaceLight
import com.example.ui.theme.CyberTertiary
import com.example.ui.theme.CyberTextOnPrimary
import com.example.ui.theme.CyberTextSecondary

/**
 * Available operating modes inside SENTINEL X.
 * Kept strictly separated at both data and ViewModel layers.
 */
enum class SentinelMode {
    REAL_VISION,
    PRESENTATION_DEMO
}

/**
 * Host container for SENTINEL X within the unified SecureMFA authentication pipeline.
 *
 * When [isShowcaseOnly] is true (`AuthState.DemoShowcase`), only isolated simulated demo
 * scenarios are shown with zero access to real transactions or authorization.
 * Otherwise, binds Real Vision checks directly to [activeTransaction] and returns structured
 * [SentinelVerificationResult] objects to SecureMFA without routing back to Login.
 */
@Composable
fun SentinelHubScreen(
    activeTransaction: AuthenticationTransaction?,
    onSentinelResult: (SentinelVerificationResult) -> Unit,
    onCancelAuthentication: () -> Unit,
    isShowcaseOnly: Boolean = false,
    modifier: Modifier = Modifier,
    visionViewModel: SentinelVisionViewModel = viewModel(),
    demoViewModel: SentinelDemoViewModel = viewModel()
) {
    var activeMode by rememberSaveable(isShowcaseOnly) {
        mutableStateOf(if (isShowcaseOnly) SentinelMode.PRESENTATION_DEMO else SentinelMode.REAL_VISION)
    }

    LaunchedEffect(activeTransaction?.transactionId, isShowcaseOnly) {
        val txId = activeTransaction?.transactionId
        if (!isShowcaseOnly && !txId.isNullOrBlank()) {
            visionViewModel.bindTransaction(txId)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(CyberBg)
    ) {
        // Top Brand Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    visionViewModel.releaseCamera(markInterrupted = false)
                    demoViewModel.pausePlayback()
                    onCancelAuthentication()
                },
                modifier = Modifier.testTag("sentinel_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.sentinel_back),
                    tint = CyberTertiary
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = stringResource(R.string.sentinel_brand),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.ExtraBold,
                    color = CyberTertiary,
                    letterSpacing = 2.5.sp,
                    fontFamily = FontFamily.Monospace
                )
            )
            Spacer(modifier = Modifier.weight(1f))
            Spacer(modifier = Modifier.width(48.dp))
        }

        if (!isShowcaseOnly) {
            UnifiedAuthJourneyBar(
                currentStage = UnifiedJourneyStage.SENTINEL_X,
                transaction = activeTransaction,
                onCancel = {
                    visionViewModel.releaseCamera(markInterrupted = false)
                    demoViewModel.pausePlayback()
                    onCancelAuthentication()
                },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )

            // Real Mode vs Presentation Demo Mode Switcher
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(CyberSurface)
                    .border(1.dp, CyberTertiary.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                ModeTabButton(
                    label = stringResource(R.string.sentinel_mode_real),
                    selected = activeMode == SentinelMode.REAL_VISION,
                    accentColor = CyberPrimary,
                    testTag = "mode_tab_real",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        if (activeMode != SentinelMode.REAL_VISION) {
                            demoViewModel.pausePlayback()
                            activeMode = SentinelMode.REAL_VISION
                        }
                    }
                )
                ModeTabButton(
                    label = stringResource(R.string.sentinel_mode_demo),
                    selected = activeMode == SentinelMode.PRESENTATION_DEMO,
                    accentColor = CyberTertiary,
                    testTag = "mode_tab_demo",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        if (activeMode != SentinelMode.PRESENTATION_DEMO) {
                            visionViewModel.releaseCamera(markInterrupted = false)
                            activeMode = SentinelMode.PRESENTATION_DEMO
                        }
                    }
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(CyberTertiary.copy(alpha = 0.14f))
                    .border(1.dp, CyberTertiary.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 7.dp)
            ) {
                Text(
                    text = stringResource(R.string.auth_demo_showcase_badge),
                    color = CyberTertiary,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Render active mode with strict isolation
        when (activeMode) {
            SentinelMode.REAL_VISION -> {
                SentinelVisionScreen(
                    viewModel = visionViewModel,
                    onSentinelResultReady = { result ->
                        visionViewModel.releaseCamera(markInterrupted = false)
                        onSentinelResult(result)
                    },
                    onCancelAuthentication = {
                        visionViewModel.releaseCamera(markInterrupted = false)
                        onCancelAuthentication()
                    },
                    onSwitchToDemoMode = {
                        visionViewModel.releaseCamera(markInterrupted = false)
                        activeMode = SentinelMode.PRESENTATION_DEMO
                    },
                    modifier = Modifier.weight(1f)
                )
            }
            SentinelMode.PRESENTATION_DEMO -> {
                SentinelDemoScreen(
                    viewModel = demoViewModel,
                    onExitDemoShowcase = {
                        demoViewModel.pausePlayback()
                        if (isShowcaseOnly) {
                            onCancelAuthentication()
                        } else {
                            activeMode = SentinelMode.REAL_VISION
                        }
                    },
                    isStandaloneShowcase = isShowcaseOnly,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun ModeTabButton(
    label: String,
    selected: Boolean,
    accentColor: androidx.compose.ui.graphics.Color,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) accentColor else CyberSurfaceLight.copy(alpha = 0.35f))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 8.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) CyberTextOnPrimary else CyberTextSecondary,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 10.sp,
            textAlign = TextAlign.Center,
            maxLines = 1
        )
    }
}
