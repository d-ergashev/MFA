package com.example.sentinel.demo

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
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
 * SENTINEL X Presentation / Demo Mode screen.
 *
 * Plays deterministic scripted scenarios (Success, Failure, Spoofing Attempt,
 * MFA Recovery) with a simulated security dashboard and event timeline.
 * Every metric and outcome is visibly labeled DEMO / SIMULATED and never mixes
 * with real CameraX + MediaPipe vision inference.
 */
@Composable
fun SentinelDemoScreen(
    viewModel: SentinelDemoViewModel,
    onFallbackToTraditionalMfa: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.state.collectAsState()
    val animatedScore by animateFloatAsState(
        targetValue = state.simulatedLivenessScore.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 450),
        label = "demoLivenessGauge"
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(CyberBg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        // Persistent SIMULATED Mode Banner
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(CyberTertiary.copy(alpha = 0.16f))
                .border(1.5.dp, CyberTertiary, RoundedCornerShape(8.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .testTag("demo_mode_banner")
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = null,
                    tint = CyberTertiary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.sentinel_demo_banner),
                    color = CyberTertiary,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 11.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = stringResource(R.string.sentinel_demo_subtitle),
            color = CyberTextSecondary,
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            lineHeight = 15.sp
        )

        Spacer(modifier = Modifier.height(14.dp))

        // Scenario Picker
        Text(
            text = stringResource(R.string.sentinel_demo_scenarios_title),
            color = CyberTertiary,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            letterSpacing = 1.sp,
            modifier = Modifier.padding(bottom = 8.dp)
        )

        ScenarioCard(
            title = stringResource(R.string.sentinel_demo_scenario_success_title),
            description = stringResource(R.string.sentinel_demo_scenario_success_desc),
            selected = state.selectedScenario == DemoScenarioType.SUCCESS,
            accentColor = CyberSecondary,
            tag = "demo_scenario_success",
            onClick = { viewModel.runScenario(DemoScenarioType.SUCCESS) }
        )

        ScenarioCard(
            title = stringResource(R.string.sentinel_demo_scenario_failure_title),
            description = stringResource(R.string.sentinel_demo_scenario_failure_desc),
            selected = state.selectedScenario == DemoScenarioType.FAILURE,
            accentColor = CyberTertiary,
            tag = "demo_scenario_failure",
            onClick = { viewModel.runScenario(DemoScenarioType.FAILURE) }
        )

        ScenarioCard(
            title = stringResource(R.string.sentinel_demo_scenario_spoof_title),
            description = stringResource(R.string.sentinel_demo_scenario_spoof_desc),
            selected = state.selectedScenario == DemoScenarioType.SPOOFING_ATTEMPT,
            accentColor = CyberError,
            tag = "demo_scenario_spoof",
            onClick = { viewModel.runScenario(DemoScenarioType.SPOOFING_ATTEMPT) }
        )

        ScenarioCard(
            title = stringResource(R.string.sentinel_demo_scenario_recovery_title),
            description = stringResource(R.string.sentinel_demo_scenario_recovery_desc),
            selected = state.selectedScenario == DemoScenarioType.RECOVERY,
            accentColor = CyberPrimary,
            tag = "demo_scenario_recovery",
            onClick = { viewModel.runScenario(DemoScenarioType.RECOVERY) }
        )

        Spacer(modifier = Modifier.height(14.dp))

        // Simulated Security Dashboard Card
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, CyberTertiary.copy(alpha = 0.25f), RoundedCornerShape(14.dp)),
            colors = CardDefaults.cardColors(containerColor = CyberSurface),
            shape = RoundedCornerShape(14.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.sentinel_demo_monitor_title),
                        color = CyberTertiary,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp
                    )
                    Text(
                        text = stringResource(R.string.sentinel_demo_simulated_tag),
                        color = CyberTertiary,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Liveness Score Gauge
                val gaugeColor = when (state.outcome) {
                    DemoOutcome.AUTHENTICATED_SIMULATED -> CyberSecondary
                    DemoOutcome.SPOOFING_BLOCKED_SIMULATED,
                    DemoOutcome.DENIED_SIMULATED,
                    DemoOutcome.RECOVERY_READY_SIMULATED -> CyberError
                    DemoOutcome.RUNNING -> CyberPrimary
                    DemoOutcome.IDLE -> CyberTextSecondary
                }

                Box(
                    modifier = Modifier.size(136.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val strokePx = 11.dp.toPx()
                        drawArc(
                            color = Color.White.copy(alpha = 0.08f),
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            style = Stroke(width = strokePx, cap = StrokeCap.Round)
                        )
                        drawArc(
                            color = gaugeColor,
                            startAngle = -90f,
                            sweepAngle = 360f * animatedScore,
                            useCenter = false,
                            style = Stroke(width = strokePx, cap = StrokeCap.Round)
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "${(animatedScore * 100).toInt()}%",
                            color = gaugeColor,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 26.sp
                        )
                        Text(
                            text = stringResource(R.string.sentinel_demo_liveness_label),
                            color = CyberTextSecondary,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 8.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Outcome Banner
                val outcomeTextRes = when (state.outcome) {
                    DemoOutcome.IDLE -> R.string.sentinel_demo_outcome_idle
                    DemoOutcome.RUNNING -> R.string.sentinel_demo_outcome_running
                    DemoOutcome.AUTHENTICATED_SIMULATED -> R.string.sentinel_demo_outcome_auth
                    DemoOutcome.DENIED_SIMULATED -> R.string.sentinel_demo_outcome_denied
                    DemoOutcome.SPOOFING_BLOCKED_SIMULATED -> R.string.sentinel_demo_outcome_spoof
                    DemoOutcome.RECOVERY_READY_SIMULATED -> R.string.sentinel_demo_outcome_recovery
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(gaugeColor.copy(alpha = 0.14f))
                        .border(1.dp, gaugeColor.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                        .padding(10.dp)
                ) {
                    Text(
                        text = stringResource(outcomeTextRes),
                        color = gaugeColor,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Simulated Telemetry Rows
                DemoMetricRow(
                    label = stringResource(R.string.sentinel_demo_face_label),
                    value = if (state.simulatedFaceDetected) {
                        stringResource(R.string.sentinel_demo_face_locked)
                    } else {
                        stringResource(R.string.sentinel_val_none)
                    },
                    valueColor = if (state.simulatedFaceDetected) CyberSecondary else CyberTextSecondary
                )
                DemoMetricRow(
                    label = stringResource(R.string.sentinel_demo_challenge_label),
                    value = state.currentChallengeRes?.let { stringResource(it) } ?: "—",
                    valueColor = if (state.currentChallengeRes != null) CyberPrimary else CyberTextSecondary
                )
                DemoMetricRow(
                    label = stringResource(R.string.sentinel_demo_blink_label),
                    value = String.format(Locale.US, "%.2f", state.simulatedBlinkScore),
                    valueColor = if (state.simulatedBlinkScore > 0.5f) CyberTertiary else CyberTextSecondary
                )
                DemoMetricRow(
                    label = stringResource(R.string.sentinel_demo_mouth_label),
                    value = String.format(Locale.US, "%.2f", state.simulatedMouthScore),
                    valueColor = if (state.simulatedMouthScore > 0.5f) CyberTertiary else CyberTextSecondary
                )
                DemoMetricRow(
                    label = stringResource(R.string.sentinel_demo_yaw_label),
                    value = "${String.format(Locale.US, "%.0f", state.simulatedYawDegrees)}°",
                    valueColor = if (kotlin.math.abs(state.simulatedYawDegrees) > 10f) CyberTertiary else CyberTextSecondary
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Replay & Reset Controls
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { viewModel.replayScenario() },
                        enabled = state.selectedScenario != null,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CyberPrimary,
                            contentColor = CyberTextOnPrimary
                        ),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .testTag("demo_replay_button")
                    ) {
                        Icon(Icons.Default.Replay, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.sentinel_demo_replay),
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp
                        )
                    }

                    OutlinedButton(
                        onClick = { viewModel.resetDemo() },
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .testTag("demo_reset_button")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, tint = CyberTertiary, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.sentinel_demo_reset),
                            color = CyberTertiary,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp
                        )
                    }
                }

                if (state.showMfaFallbackAction) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = onFallbackToTraditionalMfa,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CyberSecondary,
                            contentColor = CyberTextOnPrimary
                        ),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .testTag("demo_mfa_fallback_button")
                    ) {
                        Icon(Icons.Default.Security, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.sentinel_fallback_mfa_button),
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Security Event Timeline Card
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, CyberPrimary.copy(alpha = 0.2f), RoundedCornerShape(12.dp)),
            colors = CardDefaults.cardColors(containerColor = CyberSurface),
            shape = RoundedCornerShape(12.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    text = stringResource(R.string.sentinel_demo_timeline_title),
                    color = CyberPrimary,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(bottom = 8.dp)
                )

                if (state.timelineEvents.isEmpty()) {
                    Text(
                        text = stringResource(R.string.sentinel_demo_outcome_idle),
                        color = CyberTextSecondary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                } else {
                    state.timelineEvents.forEachIndexed { idx, event ->
                        TimelineEventRow(event = event)
                        if (idx < state.timelineEvents.lastIndex) {
                            HorizontalDivider(
                                color = CyberSurfaceLight,
                                thickness = 1.dp,
                                modifier = Modifier.padding(vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun ScenarioCard(
    title: String,
    description: String,
    selected: Boolean,
    accentColor: Color,
    tag: String,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) accentColor else accentColor.copy(alpha = 0.25f),
                shape = RoundedCornerShape(10.dp)
            )
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag(tag),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) CyberSurfaceLight else CyberSurface
        ),
        shape = RoundedCornerShape(10.dp)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Shield,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = Color.White,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = description,
                    color = CyberTextSecondary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    lineHeight = 13.sp
                )
            }
        }
    }
}

@Composable
private fun DemoMetricRow(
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
private fun TimelineEventRow(event: DemoTimelineEvent) {
    val (icon, tint) = when (event.status) {
        DemoStepStatus.PASSED -> Icons.Default.CheckCircle to CyberSecondary
        DemoStepStatus.FAILED -> Icons.Default.Block to CyberError
        DemoStepStatus.WARNING -> Icons.Default.Warning to CyberTertiary
        DemoStepStatus.INFO -> Icons.Default.Info to CyberPrimary
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(16.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(event.messageRes),
                color = Color.White,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                lineHeight = 14.sp
            )
            Text(
                text = event.relativeTimeLabel,
                color = CyberTextSecondary,
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp
            )
        }
    }
}
