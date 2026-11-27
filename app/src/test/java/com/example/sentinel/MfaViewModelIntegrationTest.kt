package com.example.sentinel

import com.example.AuthState
import com.example.MfaViewModel
import com.example.sentinel.authentication.AuthenticationMode
import com.example.sentinel.authentication.AuthenticationPolicy
import com.example.sentinel.authentication.AuthenticationTransactionManager
import com.example.sentinel.authentication.CredentialValidationStatus
import com.example.sentinel.authentication.MfaFactor
import com.example.sentinel.authentication.SentinelVerificationResult
import com.example.sentinel.authentication.SentinelVerificationStatus
import com.example.sentinel.authentication.TransactionStatus
import com.example.sentinel.demo.DemoOutcome
import com.example.sentinel.demo.DemoScenarioType
import com.example.sentinel.demo.SentinelDemoViewModel
import com.example.sentinel.vision.verification.VerificationFailureReason
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * End-to-end integration tests verifying all 14 unified SecureMFA + SENTINEL X
 * transaction, state machine, security, expiry, recovery, and Demo isolation requirements.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MfaViewModelIntegrationTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun sentinelResult(
        vm: MfaViewModel,
        nowMs: Long,
        passed: Boolean = true,
        sessionId: String = "SX-SESSION-$nowMs",
        isSimulated: Boolean = false
    ): SentinelVerificationResult {
        val txId = vm.activeTransaction.value?.transactionId ?: "MISSING-TX"
        return SentinelVerificationResult(
            transactionId = txId,
            sentinelSessionId = sessionId,
            passed = passed,
            completedSteps = AuthenticationTransactionManager.REQUIRED_SENTINEL_STEPS,
            verifiedAtMs = nowMs,
            durationMs = 1_200L,
            signalAvailabilityValid = passed,
            failureReason = if (passed) VerificationFailureReason.NONE else VerificationFailureReason.STEP_TIMEOUT,
            isSimulated = isSimulated
        )
    }

    private fun signInToSentinelPending(vm: MfaViewModel, schedulerAdvance: Long = 2100L) {
        vm.loginEmail.value = "demo@mfa.uz"
        vm.loginPassword.value = "password123"
        vm.loginPin.value = "1234"
        vm.processLogin()
    }

    @Test
    fun `initial state is LoggedOut with no active transaction`() {
        val vm = MfaViewModel()
        assertEquals(AuthState.LoggedOut, vm.authState.value)
        assertNull(vm.activeTransaction.value)
    }

    @Test
    fun `1 and 2 - valid credentials start one transaction and invalid credentials never enter SENTINEL X`() = runTest {
        var nowMs = 10_000L
        val vm = MfaViewModel(clock = { nowMs }, validationDelayMs = 1_500L)

        // Criterion 2: Invalid credentials stay rejected with zero transactions and never enter SENTINEL X
        vm.loginEmail.value = "wrong@mfa.uz"
        vm.loginPassword.value = "badpass"
        vm.loginPin.value = "0000"
        vm.processLogin()
        advanceUntilIdle()

        assertTrue(vm.authState.value is AuthState.CredentialRejected)
        assertNotNull(vm.loginError.value)
        assertNull(vm.activeTransaction.value)

        // Criterion 1: Valid credentials enter CredentialValidation -> single transaction -> SentinelPending
        vm.loginEmail.value = "demo@mfa.uz"
        vm.loginPassword.value = "password123"
        vm.loginPin.value = "1234"
        vm.processLogin()
        advanceTimeBy(100L)
        assertEquals(AuthState.CredentialValidation, vm.authState.value)
        // Plaintext secret inputs cleared immediately once validated
        assertTrue(vm.loginPassword.value.isEmpty())
        assertTrue(vm.loginPin.value.isEmpty())

        nowMs += 1_500L
        advanceTimeBy(1_600L)

        assertEquals(AuthState.SentinelPending, vm.authState.value)
        val tx = vm.activeTransaction.value
        assertNotNull(tx)
        assertEquals(CredentialValidationStatus.VALIDATED, tx?.credentialValidationStatus)
        assertEquals(SentinelVerificationStatus.IN_PROGRESS, tx?.sentinelVerificationStatus)
        assertEquals(TransactionStatus.ACTIVE, tx?.transactionStatus)
    }

    @Test
    fun `3, 4, 5, 6, 7 and 14 - unified journey completes SENTINEL X and required MFA without second login`() = runTest {
        var nowMs = 20_000L
        val vm = MfaViewModel(clock = { nowMs }, validationDelayMs = 1_500L)

        signInToSentinelPending(vm)
        advanceTimeBy(1_600L)
        nowMs += 1_600L

        assertEquals(AuthState.SentinelPending, vm.authState.value)
        val originalTxId = vm.activeTransaction.value!!.transactionId

        // Submit passed SENTINEL X result -> advances same transaction to SentinelVerified (never LoggedOut or Authorized)
        vm.submitSentinelVerificationResult(sentinelResult(vm, nowMs = nowMs, passed = true))
        assertTrue(vm.authState.value is AuthState.SentinelVerified)
        assertEquals(originalTxId, vm.activeTransaction.value?.transactionId)
        assertEquals(SentinelVerificationStatus.PASSED, vm.activeTransaction.value?.sentinelVerificationStatus)

        // Criterion 4: Advancing after SENTINEL X proceeds directly to BiometricPending, never back to LoggedOut
        vm.proceedFromSentinelVerified()
        assertEquals(AuthState.BiometricPending, vm.authState.value)
        assertEquals(originalTxId, vm.activeTransaction.value?.transactionId)

        // Criterion 6: Attempting to skip BIOMETRIC by calling verifyOtp early must be blocked
        vm.onOtpCodeChange("554433")
        vm.verifyOtp()
        assertEquals(AuthState.BiometricPending, vm.authState.value)
        assertEquals(TransactionStatus.MFA_PENDING, vm.activeTransaction.value?.transactionStatus)

        // Criterion 5 & 14: Biometric rejection stays on BiometricPending; biometric success -> OtpPending + SMS code
        vm.authenticateBiometrics(success = false)
        assertEquals(AuthState.BiometricPending, vm.authState.value)

        vm.authenticateBiometrics(success = true)
        assertEquals(AuthState.OtpPending, vm.authState.value)
        assertEquals(originalTxId, vm.activeTransaction.value?.transactionId)
        advanceTimeBy(1_100L)
        assertNotNull(vm.notificationMessage.value)

        // Invalid OTP rejected cleanly without losing transaction
        vm.onOtpCodeChange("000000")
        vm.verifyOtp()
        assertNotNull(vm.otpError.value)
        assertEquals(AuthState.OtpPending, vm.authState.value)

        // Criterion 6: Attempting Push before OTP completion is blocked
        vm.handlePushResponse(approved = true)
        assertEquals(AuthState.OtpPending, vm.authState.value)

        // Valid OTP advances to PushPending
        vm.onOtpCodeChange("554433")
        vm.verifyOtp()
        assertEquals(AuthState.PushPending, vm.authState.value)

        // Criterion 14: Push rejection enters MfaRejected and clears pending transaction cleanly
        vm.handlePushResponse(approved = false)
        assertTrue(vm.authState.value is AuthState.MfaRejected)
        assertNull(vm.activeTransaction.value)
        vm.returnToLogin()
        assertEquals(AuthState.LoggedOut, vm.authState.value)

        // Criterion 7: Complete second full unified journey through Authorized
        signInToSentinelPending(vm)
        advanceTimeBy(1_600L)
        nowMs += 2_000L
        val tx2Id = vm.activeTransaction.value!!.transactionId
        vm.submitSentinelVerificationResult(sentinelResult(vm, nowMs = nowMs, passed = true, sessionId = "SX-PASS-2"))
        vm.proceedFromSentinelVerified()
        assertEquals(AuthState.BiometricPending, vm.authState.value)
        vm.authenticateBiometrics(success = true)
        assertEquals(AuthState.OtpPending, vm.authState.value)
        vm.onOtpCodeChange("554433")
        vm.verifyOtp()
        assertEquals(AuthState.PushPending, vm.authState.value)
        vm.handlePushResponse(approved = true)

        assertEquals(AuthState.Authorized, vm.authState.value)
        assertEquals(TransactionStatus.AUTHORIZED, vm.lastAuthorizedTransaction.value?.transactionStatus)
        assertEquals(tx2Id, vm.lastAuthorizedTransaction.value?.transactionId)
        assertEquals(setOf(MfaFactor.BIOMETRIC, MfaFactor.OTP, MfaFactor.PUSH), vm.lastAuthorizedTransaction.value?.completedMfaFactors)
    }

    @Test
    fun `8 - SENTINEL X failure blocks normal MFA progression while explicit recovery respects policy`() = runTest {
        var nowMs = 30_000L
        val strictPolicy = AuthenticationPolicy(
            requireSentinelVerification = true,
            allowRecoveryFallback = false
        )
        val vm = MfaViewModel(clock = { nowMs }, validationDelayMs = 0L, initialPolicy = strictPolicy)

        signInToSentinelPending(vm)
        advanceUntilIdle()
        assertEquals(AuthState.SentinelPending, vm.authState.value)

        // Failure moves to SentinelFailed and blocks normal progression & factors
        vm.submitSentinelVerificationResult(sentinelResult(vm, nowMs = nowMs, passed = false, sessionId = "SX-FAIL-1"))
        val failedState = vm.authState.value as AuthState.SentinelFailed
        assertFalse(failedState.recoveryAvailable)

        vm.proceedFromSentinelVerified()
        assertTrue(vm.authState.value is AuthState.SentinelFailed)
        vm.authenticateBiometrics(success = true)
        assertTrue(vm.authState.value is AuthState.SentinelFailed)

        // Recovery bypass also blocked when allowRecoveryFallback = false
        vm.initiateMfaRecoveryFallback()
        assertTrue(vm.authState.value is AuthState.SentinelFailed)

        // When policy permits explicit Traditional MFA Recovery, full 3-factor recovery runs on same TX
        vm.updatePolicy(strictPolicy.copy(allowRecoveryFallback = true))
        val txIdBeforeRecovery = vm.activeTransaction.value?.transactionId
        vm.initiateMfaRecoveryFallback()
        assertEquals(AuthState.BiometricPending, vm.authState.value)
        assertEquals(txIdBeforeRecovery, vm.activeTransaction.value?.transactionId)
        assertEquals(AuthenticationMode.RECOVERY_FALLBACK, vm.activeTransaction.value?.mode)
    }

    @Test
    fun `9 - expired transactions are rejected during SENTINEL X and MFA stages`() = runTest {
        var nowMs = 1_000L
        val shortTtlPolicy = AuthenticationPolicy(transactionTtlMs = 5_000L, maxResultAgeMs = 10_000L)
        val vm = MfaViewModel(clock = { nowMs }, validationDelayMs = 0L, initialPolicy = shortTtlPolicy)

        signInToSentinelPending(vm)
        advanceUntilIdle()
        val txId = vm.activeTransaction.value!!.transactionId

        // Advance clock past 5_000ms TTL
        nowMs = 7_000L
        vm.submitSentinelVerificationResult(sentinelResult(vm, nowMs = 6_500L, passed = true))

        assertEquals(AuthState.TransactionExpired(txId), vm.authState.value)
        assertNull(vm.activeTransaction.value)
    }

    @Test
    fun `10 and 11 - stale, mismatched, replayed results and duplicate authorization callbacks are rejected`() = runTest {
        var nowMs = 50_000L
        val policy = AuthenticationPolicy(transactionTtlMs = 300_000L, maxResultAgeMs = 5_000L)
        val vm = MfaViewModel(clock = { nowMs }, validationDelayMs = 0L, initialPolicy = policy)

        signInToSentinelPending(vm)
        advanceUntilIdle()
        val txId = vm.activeTransaction.value!!.transactionId

        // Criterion 10a: Mismatched transactionId rejected
        vm.submitSentinelVerificationResult(
            SentinelVerificationResult(
                transactionId = "TX-WRONG",
                sentinelSessionId = "SX-WRONG",
                passed = true,
                completedSteps = AuthenticationTransactionManager.REQUIRED_SENTINEL_STEPS,
                verifiedAtMs = nowMs,
                durationMs = 500L,
                signalAvailabilityValid = true
            )
        )
        assertEquals(AuthState.SentinelPending, vm.authState.value)

        // Criterion 10b: Stale verification timestamp rejected
        val staleTs = nowMs - 10_000L
        vm.submitSentinelVerificationResult(sentinelResult(vm, nowMs = staleTs, passed = true, sessionId = "SX-STALE"))
        assertEquals(AuthState.SentinelPending, vm.authState.value)

        // Accept valid fresh result
        val freshSession = "SX-VALID-ONCE"
        vm.submitSentinelVerificationResult(sentinelResult(vm, nowMs = nowMs, passed = true, sessionId = freshSession))
        assertTrue(vm.authState.value is AuthState.SentinelVerified)

        // Criterion 10c / 11a: Replaying identical sessionId cannot double-verify or mutate transaction
        val logCountBeforeReplay = vm.securityLogs.value.size
        vm.submitSentinelVerificationResult(sentinelResult(vm, nowMs = nowMs, passed = true, sessionId = freshSession))
        assertTrue(vm.authState.value is AuthState.SentinelVerified)
        assertEquals(logCountBeforeReplay + 1, vm.securityLogs.value.size)

        // Complete MFA through Authorized
        vm.proceedFromSentinelVerified()
        vm.authenticateBiometrics(success = true)
        vm.onOtpCodeChange("554433")
        vm.verifyOtp()
        vm.handlePushResponse(approved = true)
        assertEquals(AuthState.Authorized, vm.authState.value)

        // Criterion 11b: Duplicate push callback after Authorized does not authorize a second time
        val logsAtAuth = vm.securityLogs.value.size
        vm.handlePushResponse(approved = true)
        assertEquals(AuthState.Authorized, vm.authState.value)
        assertEquals(logsAtAuth + 1, vm.securityLogs.value.size)
        assertFalse(vm.securityLogs.value.first().success)
        assertEquals(txId, vm.lastAuthorizedTransaction.value?.transactionId)
    }

    @Test
    fun `12 - cancellation and logout clear all pending authentication state and credentials`() = runTest {
        val nowMs = 40_000L
        val vm = MfaViewModel(clock = { nowMs }, validationDelayMs = 0L)

        // Cancellation clears active transaction
        signInToSentinelPending(vm)
        advanceUntilIdle()
        assertNotNull(vm.activeTransaction.value)

        vm.cancelAuthentication()
        assertEquals(AuthState.AuthenticationCancelled, vm.authState.value)
        assertNull(vm.activeTransaction.value)
        assertNull(vm.lastVerificationResult.value)
        assertTrue(vm.otpInputCode.value.isEmpty())

        // Logout after Authorized clears session and transaction
        vm.returnToLogin()
        signInToSentinelPending(vm)
        advanceUntilIdle()
        vm.submitSentinelVerificationResult(sentinelResult(vm, nowMs = nowMs, passed = true))
        vm.proceedFromSentinelVerified()
        vm.authenticateBiometrics(success = true)
        vm.onOtpCodeChange("554433")
        vm.verifyOtp()
        vm.handlePushResponse(approved = true)
        assertEquals(AuthState.Authorized, vm.authState.value)

        vm.logout()
        assertEquals(AuthState.LoggedOut, vm.authState.value)
        assertNull(vm.activeTransaction.value)
        assertNull(vm.lastAuthorizedTransaction.value)
        assertTrue(vm.loginEmail.value.isEmpty())
        assertTrue(vm.otpInputCode.value.isEmpty())
    }

    @Test
    fun `13 - Demo Mode results cannot advance transaction and DemoShowcase cannot grant Authorized`() = runTest {
        val nowMs = 60_000L
        val mfaVm = MfaViewModel(clock = { nowMs }, validationDelayMs = 0L)
        val demoVm = SentinelDemoViewModel()

        // Running Demo Mode SUCCESS completes simulation with isSimulated = true, leaving MFA LoggedOut
        demoVm.runScenario(DemoScenarioType.SUCCESS)
        advanceUntilIdle()
        assertEquals(DemoOutcome.AUTHENTICATED_SIMULATED, demoVm.state.value.outcome)
        assertTrue(demoVm.state.value.isSimulated)
        assertEquals(AuthState.LoggedOut, mfaVm.authState.value)

        // Opening DemoShowcase creates zero transactions
        mfaVm.openDemoShowcase()
        assertEquals(AuthState.DemoShowcase, mfaVm.authState.value)
        assertNull(mfaVm.activeTransaction.value)
        mfaVm.closeDemoShowcase()
        assertEquals(AuthState.LoggedOut, mfaVm.authState.value)

        // Even if a simulated result is injected into an active real transaction, engine rejects it
        signInToSentinelPending(mfaVm)
        advanceUntilIdle()
        assertEquals(AuthState.SentinelPending, mfaVm.authState.value)

        mfaVm.submitSentinelVerificationResult(
            sentinelResult(mfaVm, nowMs = nowMs, passed = true, isSimulated = true)
        )
        assertEquals(AuthState.SentinelPending, mfaVm.authState.value)
        assertEquals(SentinelVerificationStatus.IN_PROGRESS, mfaVm.activeTransaction.value?.sentinelVerificationStatus)
    }

    @Test
    fun `retrySentinelVerification re-arms same transaction and accepts new verification session`() = runTest {
        var nowMs = 70_000L
        val vm = MfaViewModel(clock = { nowMs }, validationDelayMs = 0L)

        signInToSentinelPending(vm)
        advanceUntilIdle()
        val txId = vm.activeTransaction.value!!.transactionId

        vm.submitSentinelVerificationResult(
            sentinelResult(vm, nowMs = nowMs, passed = false, sessionId = "SX-FAIL-RETRY")
        )
        assertTrue(vm.authState.value is AuthState.SentinelFailed)

        vm.retrySentinelVerification()
        assertEquals(AuthState.SentinelPending, vm.authState.value)
        assertEquals(txId, vm.activeTransaction.value?.transactionId)
        assertEquals(SentinelVerificationStatus.IN_PROGRESS, vm.activeTransaction.value?.sentinelVerificationStatus)

        nowMs += 500L
        vm.submitSentinelVerificationResult(
            sentinelResult(vm, nowMs = nowMs, passed = true, sessionId = "SX-PASS-AFTER-RETRY")
        )
        assertTrue(vm.authState.value is AuthState.SentinelVerified)
        assertEquals(txId, vm.activeTransaction.value?.transactionId)
    }

    @Test
    fun `checkTransactionExpiry expires active MFA transaction and clears secrets`() = runTest {
        var nowMs = 80_000L
        val policy = AuthenticationPolicy(transactionTtlMs = 5_000L, maxResultAgeMs = 10_000L)
        val vm = MfaViewModel(clock = { nowMs }, validationDelayMs = 0L, initialPolicy = policy)

        signInToSentinelPending(vm)
        advanceUntilIdle()
        val txId = vm.activeTransaction.value!!.transactionId

        vm.submitSentinelVerificationResult(sentinelResult(vm, nowMs = nowMs, passed = true, sessionId = "SX-TTL"))
        vm.proceedFromSentinelVerified()
        vm.authenticateBiometrics(success = true)
        assertEquals(AuthState.OtpPending, vm.authState.value)

        nowMs = 86_000L
        assertTrue(vm.checkTransactionExpiry())
        assertEquals(AuthState.TransactionExpired(txId), vm.authState.value)
        assertNull(vm.activeTransaction.value)
        assertTrue(vm.otpInputCode.value.isEmpty())
    }

    @Test
    fun `unconfigured biometric policy advances directly from SentinelVerified to OtpPending`() = runTest {
        val nowMs = 90_000L
        val noBioPolicy = AuthenticationPolicy(
            requireSentinelVerification = true,
            isBiometricConfigured = false,
            requireOtp = true,
            requirePush = true
        )
        val vm = MfaViewModel(clock = { nowMs }, validationDelayMs = 0L, initialPolicy = noBioPolicy)

        signInToSentinelPending(vm)
        advanceUntilIdle()
        vm.submitSentinelVerificationResult(sentinelResult(vm, nowMs = nowMs, passed = true, sessionId = "SX-NOBIO"))
        vm.proceedFromSentinelVerified()

        assertEquals(AuthState.OtpPending, vm.authState.value)
        vm.onOtpCodeChange("554433")
        vm.verifyOtp()
        assertEquals(AuthState.PushPending, vm.authState.value)
        vm.handlePushResponse(approved = true)
        assertEquals(AuthState.Authorized, vm.authState.value)
    }

    @Test
    fun `processLogin rejected when active transaction exists in Sentinel or MFA stages`() = runTest {
        val nowMs = 100_000L
        val vm = MfaViewModel(clock = { nowMs }, validationDelayMs = 0L)

        signInToSentinelPending(vm)
        advanceUntilIdle()
        val activeTx = vm.activeTransaction.value!!
        assertEquals(AuthState.SentinelPending, vm.authState.value)

        // Programmatic login during SentinelPending must not replace active transaction
        vm.loginEmail.value = "demo@mfa.uz"
        vm.loginPassword.value = "password123"
        vm.loginPin.value = "1234"
        vm.processLogin()
        advanceUntilIdle()
        assertEquals(AuthState.SentinelPending, vm.authState.value)
        assertEquals(activeTx, vm.activeTransaction.value)

        // Advance to MFA_PENDING (BiometricPending) and attempt login again
        vm.submitSentinelVerificationResult(sentinelResult(vm, nowMs = nowMs, passed = true, sessionId = "SX-GUARD"))
        assertTrue(vm.authState.value is AuthState.SentinelVerified)
        vm.processLogin()
        advanceUntilIdle()
        assertTrue(vm.authState.value is AuthState.SentinelVerified)
        assertEquals(activeTx.transactionId, vm.activeTransaction.value?.transactionId)

        vm.proceedFromSentinelVerified()
        assertEquals(AuthState.BiometricPending, vm.authState.value)
        vm.processLogin()
        advanceUntilIdle()
        assertEquals(AuthState.BiometricPending, vm.authState.value)
        assertEquals(activeTx.transactionId, vm.activeTransaction.value?.transactionId)
    }

    @Test
    fun `sentinel result and retry during MFA_PENDING are rejected without mutating state`() = runTest {
        var nowMs = 110_000L
        val vm = MfaViewModel(clock = { nowMs }, validationDelayMs = 0L)

        signInToSentinelPending(vm)
        advanceUntilIdle()
        vm.submitSentinelVerificationResult(sentinelResult(vm, nowMs = nowMs, passed = true, sessionId = "SX-FIRST"))
        vm.proceedFromSentinelVerified()
        assertEquals(AuthState.BiometricPending, vm.authState.value)
        val mfaTxBefore = vm.activeTransaction.value!!

        // Submitting new SENTINEL result during MFA_PENDING must reject and keep BiometricPending unchanged
        nowMs += 500L
        vm.submitSentinelVerificationResult(sentinelResult(vm, nowMs = nowMs, passed = true, sessionId = "SX-LATE-2"))
        assertEquals(AuthState.BiometricPending, vm.authState.value)
        assertEquals(mfaTxBefore, vm.activeTransaction.value)

        // Calling retrySentinelVerification during MFA_PENDING must reject and keep BiometricPending unchanged
        vm.retrySentinelVerification()
        assertEquals(AuthState.BiometricPending, vm.authState.value)
        assertEquals(mfaTxBefore, vm.activeTransaction.value)
    }

    @Test
    fun `MFA factor callbacks before MFA_PENDING and duplicate factor callbacks are rejected`() = runTest {
        val nowMs = 120_000L
        val vm = MfaViewModel(clock = { nowMs }, validationDelayMs = 0L)

        signInToSentinelPending(vm)
        advanceUntilIdle()
        val pendingTx = vm.activeTransaction.value!!

        // Attempt Biometric / OTP / Push before SENTINEL completes -> blocked, zero mutation
        vm.authenticateBiometrics(success = true)
        vm.onOtpCodeChange("554433")
        vm.verifyOtp()
        vm.handlePushResponse(approved = true)
        assertEquals(AuthState.SentinelPending, vm.authState.value)
        assertEquals(pendingTx, vm.activeTransaction.value)

        // Complete SENTINEL X -> SentinelVerified (still BEFORE MFA_PENDING)
        vm.submitSentinelVerificationResult(sentinelResult(vm, nowMs = nowMs, passed = true, sessionId = "SX-EARLY"))
        val verifiedState = vm.authState.value as AuthState.SentinelVerified
        val verifiedTx = vm.activeTransaction.value!!

        // Attempt Biometric before proceedFromSentinelVerified() -> blocked, zero mutation
        vm.authenticateBiometrics(success = true)
        assertEquals(verifiedState, vm.authState.value)
        assertEquals(verifiedTx, vm.activeTransaction.value)

        // Proceed cleanly to MFA_PENDING -> complete Biometric -> duplicate Biometric must block
        vm.proceedFromSentinelVerified()
        assertEquals(AuthState.BiometricPending, vm.authState.value)
        vm.authenticateBiometrics(success = true)
        assertEquals(AuthState.OtpPending, vm.authState.value)
        val otpTx = vm.activeTransaction.value!!

        vm.authenticateBiometrics(success = true)
        assertEquals(AuthState.OtpPending, vm.authState.value)
        assertEquals(otpTx, vm.activeTransaction.value)
    }
}
