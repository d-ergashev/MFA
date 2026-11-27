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
 * Host container for SENTINEL X providing navigation back to Traditional MFA
 * and a clean mode switcher between Real Vision Mode and Presentation Demo Mode.
 */
@Composable
fun SentinelHubScreen(
    onExitToLogin: () -> Unit,
    onFallbackToTraditionalMfa: () -> Unit,
    modifier: Modifier = Modifier,
    visionViewModel: SentinelVisionViewModel = viewModel(),
    demoViewModel: SentinelDemoViewModel = viewModel()
) {
    var activeMode by rememberSaveable { mutableStateOf(SentinelMode.REAL_VISION) }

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
                    visionViewModel.releaseCamera()
                    demoViewModel.pausePlayback()
                    onExitToLogin()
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
                        visionViewModel.releaseCamera()
                        activeMode = SentinelMode.PRESENTATION_DEMO
                    }
                }
            )
        }

        // Render active mode with strict isolation
        when (activeMode) {
            SentinelMode.REAL_VISION -> {
                SentinelVisionScreen(
                    viewModel = visionViewModel,
                    onFallbackToTraditionalMfa = {
                        visionViewModel.releaseCamera()
                        onFallbackToTraditionalMfa()
                    },
                    onSwitchToDemoMode = {
                        visionViewModel.releaseCamera()
                        activeMode = SentinelMode.PRESENTATION_DEMO
                    },
                    modifier = Modifier.weight(1f)
                )
            }
            SentinelMode.PRESENTATION_DEMO -> {
                SentinelDemoScreen(
                    viewModel = demoViewModel,
                    onFallbackToTraditionalMfa = {
                        demoViewModel.pausePlayback()
                        onFallbackToTraditionalMfa()
                    },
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
