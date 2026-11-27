package com.example.sentinel.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.HourglassDisabled
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.AuthState
import com.example.R
import com.example.sentinel.authentication.AuthenticationMode
import com.example.sentinel.authentication.AuthenticationTransaction
import com.example.sentinel.authentication.MfaFactor
import com.example.sentinel.authentication.UnifiedJourneyStage
import com.example.ui.theme.CyberBg
import com.example.ui.theme.CyberError
import com.example.ui.theme.CyberPrimary
import com.example.ui.theme.CyberSecondary
import com.example.ui.theme.CyberSurface
import com.example.ui.theme.CyberSurfaceLight
import com.example.ui.theme.CyberTertiary
import com.example.ui.theme.CyberTextOnPrimary
import com.example.ui.theme.CyberTextSecondary

/**
 * Persistent continuous authentication progress indicator rendered across Login,
 * SENTINEL X, Verification Success, MFA Factors, and Approval.
 */
@Composable
fun UnifiedAuthJourneyBar(
    currentStage: UnifiedJourneyStage,
    transaction: AuthenticationTransaction?,
    onCancel: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, CyberPrimary.copy(alpha = 0.28f), RoundedCornerShape(12.dp))
            .testTag("unified_auth_journey_bar"),
        colors = CardDefaults.cardColors(containerColor = CyberSurface),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(
                        R.string.auth_journey_stage_counter,
                        currentStage.stageNumber,
                        UnifiedJourneyStage.TOTAL_STAGES
                    ),
                    color = CyberPrimary,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 10.sp,
                    letterSpacing = 0.8.sp
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (transaction != null) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(CyberTertiary.copy(alpha = 0.14f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.auth_tx_badge, transaction.transactionId.takeLast(6)),
                                color = CyberTertiary,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                fontSize = 9.sp
                            )
                        }
                    }
                    if (onCancel != null) {
                        Spacer(modifier = Modifier.width(6.dp))
                        TextButton(
                            onClick = onCancel,
                            modifier = Modifier.testTag("journey_cancel_button")
                        ) {
                            Text(
                                text = stringResource(R.string.auth_cancel_button),
                                color = CyberError,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            LinearProgressIndicator(
                progress = {
                    currentStage.stageNumber.toFloat() / UnifiedJourneyStage.TOTAL_STAGES.toFloat()
                },
                color = CyberSecondary,
                trackColor = CyberSurfaceLight,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(4.dp))
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                UnifiedJourneyStage.entries.forEach { stage ->
                    val passed = stage.stageNumber < currentStage.stageNumber
                    val active = stage == currentStage
                    val dotColor = when {
                        passed -> CyberSecondary
                        active -> CyberPrimary
                        else -> CyberSurfaceLight
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                                .border(
                                    width = if (active) 1.5.dp else 0.dp,
                                    color = if (active) CyberTertiary else Color.Transparent,
                                    shape = CircleShape
                                )
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = stringResource(journeyStageLabelRes(stage)),
                            color = when {
                                passed -> CyberSecondary
                                active -> Color.White
                                else -> CyberTextSecondary
                            },
                            fontFamily = FontFamily.Monospace,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                            fontSize = 8.sp,
                            maxLines = 1,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

/**
 * Compact banner shown on MFA factor screens confirming prior SENTINEL X pass
 * or Recovery Mode and displaying the current required policy factor index.
 */
@Composable
fun MfaPolicyContextBanner(
    transaction: AuthenticationTransaction?,
    currentFactor: MfaFactor,
    modifier: Modifier = Modifier
) {
    if (transaction == null) return
    val total = transaction.requiredMfaFactors.size.coerceAtLeast(1)
    val index = (transaction.requiredMfaFactors.indexOf(currentFactor) + 1).coerceIn(1, total)
    val isRecovery = transaction.mode == AuthenticationMode.RECOVERY_FALLBACK
    val accent = if (isRecovery) CyberTertiary else CyberSecondary

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(accent.copy(alpha = 0.12f))
            .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 7.dp)
    ) {
        Text(
            text = if (isRecovery) {
                stringResource(R.string.auth_mfa_recovery_note, transaction.transactionId.takeLast(6), index, total)
            } else {
                stringResource(R.string.auth_mfa_sentinel_verified_note, transaction.transactionId.takeLast(6), index, total)
            },
            color = accent,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 10.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/**
 * Stage 3 Screen: Explicitly celebrates SENTINEL X verification completion as distinct
 * from final login authorization, shows evaluated MFA policy factors, and routes cleanly
 * into the next required MFA factor without returning to Login.
 */
@Composable
fun SentinelVerifiedScreen(
    state: AuthState.SentinelVerified,
    transaction: AuthenticationTransaction?,
    onProceed: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val nextFactorLabel = factorDisplayName(state.nextFactor)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(CyberBg)
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        UnifiedAuthJourneyBar(
            currentStage = UnifiedJourneyStage.VERIFICATION_SUCCESS,
            transaction = transaction,
            onCancel = onCancel
        )

        Spacer(modifier = Modifier.height(20.dp))

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.5.dp, CyberSecondary, RoundedCornerShape(16.dp))
                .testTag("sentinel_verified_card"),
            colors = CardDefaults.cardColors(containerColor = CyberSurface),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(CyberSecondary.copy(alpha = 0.16f))
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = stringResource(R.string.auth_sentinel_verified_badge),
                        color = CyberSecondary,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.sp,
                        textAlign = TextAlign.Center
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Icon(
                    imageVector = Icons.Default.VerifiedUser,
                    contentDescription = null,
                    tint = CyberSecondary,
                    modifier = Modifier.size(64.dp)
                )

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = stringResource(R.string.auth_sentinel_verified_title),
                    color = Color.White,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 18.sp,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = if (state.nextFactor != null) {
                        stringResource(R.string.auth_sentinel_verified_desc)
                    } else {
                        stringResource(R.string.auth_sentinel_no_mfa_desc)
                    },
                    color = CyberTextSecondary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(16.dp))
                HorizontalDivider(color = CyberSurfaceLight)
                Spacer(modifier = Modifier.height(12.dp))

                MetaInfoRow(
                    label = stringResource(R.string.auth_transaction_id_label),
                    value = state.transactionId,
                    valueColor = CyberPrimary
                )
                MetaInfoRow(
                    label = stringResource(R.string.auth_sentinel_session_label),
                    value = state.sentinelSessionId.takeLast(16),
                    valueColor = CyberTertiary
                )
                MetaInfoRow(
                    label = stringResource(R.string.auth_required_factors_label),
                    value = transaction?.remainingFactors()?.joinToString(" -> ") { it.name } ?: "NONE",
                    valueColor = CyberSecondary
                )

                Spacer(modifier = Modifier.height(20.dp))

                Button(
                    onClick = onProceed,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CyberSecondary,
                        contentColor = CyberTextOnPrimary
                    ),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("proceed_after_sentinel_button")
                ) {
                    Icon(Icons.Default.Security, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (nextFactorLabel != null) {
                            stringResource(R.string.auth_proceed_to_factor_button, nextFactorLabel)
                        } else {
                            stringResource(R.string.auth_proceed_authorize_button)
                        },
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedButton(
                    onClick = onCancel,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                ) {
                    Text(
                        text = stringResource(R.string.auth_cancel_button),
                        color = CyberError,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp
                    )
                }
            }
        }
    }
}

/**
 * Policy failure screen shown when SENTINEL X fails for an active transaction.
 * Blocks MFA progression unless explicit Traditional MFA Recovery is allowed by policy.
 */
@Composable
fun SentinelFailedScreen(
    state: AuthState.SentinelFailed,
    transaction: AuthenticationTransaction?,
    onRetrySentinel: () -> Unit,
    onStartRecovery: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(CyberBg)
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        UnifiedAuthJourneyBar(
            currentStage = UnifiedJourneyStage.SENTINEL_X,
            transaction = transaction,
            onCancel = onCancel
        )

        Spacer(modifier = Modifier.height(20.dp))

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.5.dp, CyberError, RoundedCornerShape(16.dp))
                .testTag("sentinel_failed_card"),
            colors = CardDefaults.cardColors(containerColor = CyberSurface),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(CyberError.copy(alpha = 0.16f))
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = stringResource(R.string.auth_sentinel_failed_badge),
                        color = CyberError,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.sp
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Icon(
                    imageVector = Icons.Default.Error,
                    contentDescription = null,
                    tint = CyberError,
                    modifier = Modifier.size(56.dp)
                )

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = stringResource(R.string.auth_sentinel_failed_title),
                    color = Color.White,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 17.sp,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "${stringResource(R.string.auth_sentinel_failed_desc)}\n\n${state.message}",
                    color = CyberTextSecondary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(18.dp))

                Button(
                    onClick = onRetrySentinel,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CyberTertiary,
                        contentColor = CyberTextOnPrimary
                    ),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("retry_sentinel_flow_button")
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.auth_retry_sentinel_button),
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (state.recoveryAvailable) {
                    OutlinedButton(
                        onClick = onStartRecovery,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("start_mfa_recovery_button")
                    ) {
                        Icon(Icons.Default.Security, contentDescription = null, tint = CyberPrimary, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.auth_recovery_mfa_button),
                            color = CyberPrimary,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp
                        )
                    }
                } else {
                    Text(
                        text = stringResource(R.string.auth_recovery_disabled_note),
                        color = CyberError,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        textAlign = TextAlign.Center
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                TextButton(
                    onClick = onCancel,
                    modifier = Modifier.testTag("sentinel_failed_cancel_button")
                ) {
                    Text(
                        text = stringResource(R.string.auth_cancel_button),
                        color = CyberError,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp
                    )
                }
            }
        }
    }
}

/**
 * Shared terminal outcome card for [AuthState.MfaRejected], [AuthState.TransactionExpired],
 * and [AuthState.AuthenticationCancelled].
 */
@Composable
fun TerminalAuthOutcomeScreen(
    icon: ImageVector,
    accentColor: Color,
    title: String,
    description: String,
    detailText: String?,
    onReturnToLogin: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(CyberBg)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.5.dp, accentColor.copy(alpha = 0.7f), RoundedCornerShape(16.dp)),
            colors = CardDefaults.cardColors(containerColor = CyberSurface),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(58.dp)
                )
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = title,
                    color = Color.White,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 17.sp,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = description,
                    color = CyberTextSecondary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    textAlign = TextAlign.Center
                )
                if (!detailText.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = detailText,
                        color = accentColor,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        textAlign = TextAlign.Center
                    )
                }
                Spacer(modifier = Modifier.height(20.dp))
                Button(
                    onClick = onReturnToLogin,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CyberPrimary,
                        contentColor = CyberTextOnPrimary
                    ),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("terminal_return_login_button")
                ) {
                    Text(
                        text = stringResource(R.string.auth_return_login_button),
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp
                    )
                }
            }
        }
    }
}

@Composable
fun MfaRejectedTerminalScreen(
    state: AuthState.MfaRejected,
    onReturnToLogin: () -> Unit,
    modifier: Modifier = Modifier
) {
    TerminalAuthOutcomeScreen(
        icon = Icons.Default.Block,
        accentColor = CyberError,
        title = stringResource(R.string.auth_mfa_rejected_title),
        description = stringResource(R.string.auth_mfa_rejected_desc),
        detailText = "${state.factor.name}: ${state.message}",
        onReturnToLogin = onReturnToLogin,
        modifier = modifier
    )
}

@Composable
fun TransactionExpiredTerminalScreen(
    state: AuthState.TransactionExpired,
    onReturnToLogin: () -> Unit,
    modifier: Modifier = Modifier
) {
    TerminalAuthOutcomeScreen(
        icon = Icons.Default.HourglassDisabled,
        accentColor = CyberTertiary,
        title = stringResource(R.string.auth_tx_expired_title),
        description = stringResource(R.string.auth_tx_expired_desc),
        detailText = state.transactionId,
        onReturnToLogin = onReturnToLogin,
        modifier = modifier
    )
}

@Composable
fun AuthenticationCancelledTerminalScreen(
    onReturnToLogin: () -> Unit,
    modifier: Modifier = Modifier
) {
    TerminalAuthOutcomeScreen(
        icon = Icons.Default.Cancel,
        accentColor = CyberWarningFallbackColor,
        title = stringResource(R.string.auth_cancelled_title),
        description = stringResource(R.string.auth_cancelled_desc),
        detailText = null,
        onReturnToLogin = onReturnToLogin,
        modifier = modifier
    )
}

/** Stage 5 approval banner rendered inside Dashboard [HomeTabContent]. */
@Composable
fun Stage5AuthorizationBanner(
    transaction: AuthenticationTransaction?,
    modifier: Modifier = Modifier
) {
    if (transaction == null) return
    Card(
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, CyberSecondary.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
            .testTag("auth_success_stage_banner"),
        colors = CardDefaults.cardColors(containerColor = CyberSecondary.copy(alpha = 0.1f)),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = null,
                tint = CyberSecondary,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.auth_success_stage_badge),
                    color = CyberSecondary,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 10.sp
                )
                Text(
                    text = stringResource(R.string.auth_success_banner_subtitle, transaction.transactionId),
                    color = Color.White,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp
                )
            }
        }
    }
}

private val CyberWarningFallbackColor: Color = CyberTertiary

@Composable
private fun factorDisplayName(factor: MfaFactor?): String? = when (factor) {
    MfaFactor.BIOMETRIC -> stringResource(R.string.auth_factor_biometric)
    MfaFactor.OTP -> stringResource(R.string.auth_factor_otp)
    MfaFactor.PUSH -> stringResource(R.string.auth_factor_push)
    null -> null
}

@Composable
private fun MetaInfoRow(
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

private fun journeyStageLabelRes(stage: UnifiedJourneyStage): Int = when (stage) {
    UnifiedJourneyStage.LOGIN -> R.string.auth_journey_stage_1
    UnifiedJourneyStage.SENTINEL_X -> R.string.auth_journey_stage_2
    UnifiedJourneyStage.VERIFICATION_SUCCESS -> R.string.auth_journey_stage_3
    UnifiedJourneyStage.MFA_FACTORS -> R.string.auth_journey_stage_4
    UnifiedJourneyStage.AUTH_SUCCESS -> R.string.auth_journey_stage_5
    UnifiedJourneyStage.DASHBOARD -> R.string.auth_journey_stage_6
}
