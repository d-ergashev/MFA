package com.example

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.sentinel.authentication.TransactionStatus
import com.example.sentinel.ui.AuthenticationCancelledTerminalScreen
import com.example.sentinel.ui.MfaRejectedTerminalScreen
import com.example.sentinel.ui.SentinelFailedScreen
import com.example.sentinel.ui.SentinelHubScreen
import com.example.sentinel.ui.SentinelVerifiedScreen
import com.example.sentinel.ui.TransactionExpiredTerminalScreen
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.delay

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                val mfaViewModel: MfaViewModel = viewModel()
                val currentAuthState by mfaViewModel.authState.collectAsState()
                val activeTransaction by mfaViewModel.activeTransaction.collectAsState()

                // Enforce ephemeral transaction TTL automatically while user is authenticating.
                LaunchedEffect(activeTransaction?.transactionId, activeTransaction?.transactionStatus) {
                    val tx = activeTransaction
                    if (tx != null && tx.transactionStatus != TransactionStatus.AUTHORIZED) {
                        while (!mfaViewModel.checkTransactionExpiry()) {
                            delay(1_000L)
                            val latest = mfaViewModel.activeTransaction.value
                            if (latest == null || latest.transactionId != tx.transactionId ||
                                latest.transactionStatus == TransactionStatus.AUTHORIZED
                            ) {
                                break
                            }
                        }
                    }
                }

                Scaffold(
                    modifier = Modifier.fillMaxSize()
                ) { innerPadding ->
                    val screenModifier = Modifier.padding(innerPadding)

                    when (val state = currentAuthState) {
                        is AuthState.LoggedOut,
                        is AuthState.CredentialValidation,
                        is AuthState.CredentialRejected -> {
                            MfaLoginScreen(viewModel = mfaViewModel, modifier = screenModifier)
                        }

                        is AuthState.SentinelPending -> {
                            SentinelHubScreen(
                                activeTransaction = activeTransaction,
                                onSentinelResult = { result ->
                                    mfaViewModel.submitSentinelVerificationResult(result)
                                },
                                onCancelAuthentication = { mfaViewModel.cancelAuthentication() },
                                isShowcaseOnly = false,
                                modifier = screenModifier
                            )
                        }

                        is AuthState.SentinelVerified -> {
                            SentinelVerifiedScreen(
                                state = state,
                                transaction = activeTransaction,
                                onProceed = { mfaViewModel.proceedFromSentinelVerified() },
                                onCancel = { mfaViewModel.cancelAuthentication() },
                                modifier = screenModifier
                            )
                        }

                        is AuthState.SentinelFailed -> {
                            SentinelFailedScreen(
                                state = state,
                                transaction = activeTransaction,
                                onRetrySentinel = { mfaViewModel.retrySentinelVerification() },
                                onStartRecovery = { mfaViewModel.initiateMfaRecoveryFallback() },
                                onCancel = { mfaViewModel.cancelAuthentication() },
                                modifier = screenModifier
                            )
                        }

                        is AuthState.BiometricPending -> {
                            MfaBiometricScreen(viewModel = mfaViewModel, modifier = screenModifier)
                        }

                        is AuthState.OtpPending -> {
                            MfaOtpScreen(viewModel = mfaViewModel, modifier = screenModifier)
                        }

                        is AuthState.PushPending -> {
                            MfaPushScreen(viewModel = mfaViewModel, modifier = screenModifier)
                        }

                        is AuthState.MfaRejected -> {
                            MfaRejectedTerminalScreen(
                                state = state,
                                onReturnToLogin = { mfaViewModel.returnToLogin() },
                                modifier = screenModifier
                            )
                        }

                        is AuthState.TransactionExpired -> {
                            TransactionExpiredTerminalScreen(
                                state = state,
                                onReturnToLogin = { mfaViewModel.returnToLogin() },
                                modifier = screenModifier
                            )
                        }

                        is AuthState.AuthenticationCancelled -> {
                            AuthenticationCancelledTerminalScreen(
                                onReturnToLogin = { mfaViewModel.returnToLogin() },
                                modifier = screenModifier
                            )
                        }

                        is AuthState.DemoShowcase -> {
                            SentinelHubScreen(
                                activeTransaction = null,
                                onSentinelResult = {},
                                onCancelAuthentication = { mfaViewModel.closeDemoShowcase() },
                                isShowcaseOnly = true,
                                modifier = screenModifier
                            )
                        }

                        is AuthState.Authorized -> {
                            MfaDashboardScreen(viewModel = mfaViewModel, modifier = screenModifier)
                        }
                    }
                }
            }
        }
    }
}
