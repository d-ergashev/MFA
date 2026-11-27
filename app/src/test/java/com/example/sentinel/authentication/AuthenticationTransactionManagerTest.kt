package com.example.sentinel.authentication

import com.example.sentinel.vision.verification.VerificationFailureReason
import com.example.sentinel.vision.verification.VerificationStep
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure JVM security & policy tests for [AuthenticationTransactionManager].
 */
class AuthenticationTransactionManagerTest {

    private val defaultPolicy = AuthenticationPolicy(
        requireSentinelVerification = true,
        isBiometricConfigured = true,
        requireOtp = true,
        requirePush = true,
        allowRecoveryFallback = true,
        transactionTtlMs = 300_000L,
        maxResultAgeMs = 60_000L
    )

    private fun validResult(
        txId: String,
        sessionId: String = "SX-SESSION-1",
        verifiedAtMs: Long = 2_000L,
        passed: Boolean = true,
        isSimulated: Boolean = false,
        steps: Set<VerificationStep> = AuthenticationTransactionManager.REQUIRED_SENTINEL_STEPS
    ) = SentinelVerificationResult(
        transactionId = txId,
        sentinelSessionId = sessionId,
        passed = passed,
        completedSteps = steps,
        verifiedAtMs = verifiedAtMs,
        durationMs = 1_500L,
        signalAvailabilityValid = true,
        failureReason = if (passed) VerificationFailureReason.NONE else VerificationFailureReason.STEP_TIMEOUT,
        isSimulated = isSimulated
    )

    @Test
    fun `valid credentials generate unique non-secret transactions with policy factors`() {
        var counter = 0
        val manager = AuthenticationTransactionManager { "TX-${++counter}" }

        val first = manager.validateCredentialsAndStartTransaction(
            email = "demo@mfa.uz",
            password = "password123",
            pin = "1234",
            policy = defaultPolicy,
            nowMs = 1_000L
        ) as AuthenticationTransactionManager.CredentialStartOutcome.Started

        val second = manager.validateCredentialsAndStartTransaction(
            email = "demo@mfa.uz",
            password = "password123",
            pin = "1234",
            policy = defaultPolicy,
            nowMs = 2_000L
        ) as AuthenticationTransactionManager.CredentialStartOutcome.Started

        assertNotEquals(first.transaction.transactionId, second.transaction.transactionId)
        assertEquals("demo@mfa.uz", first.transaction.principalId)
        assertEquals(listOf(MfaFactor.BIOMETRIC, MfaFactor.OTP, MfaFactor.PUSH), first.transaction.requiredMfaFactors)
        assertFalse(first.transaction.toString().contains("password123"))
        assertFalse(first.transaction.toString().contains("1234"))
    }

    @Test
    fun `policy respects unconfigured biometric factor without dropping OTP and PUSH`() {
        val manager = AuthenticationTransactionManager { "TX-NO-BIO" }
        val noBioPolicy = defaultPolicy.copy(isBiometricConfigured = false)

        val started = (manager.validateCredentialsAndStartTransaction(
            "demo@mfa.uz", "password123", "1234", noBioPolicy, 1_000L
        ) as AuthenticationTransactionManager.CredentialStartOutcome.Started).transaction

        assertEquals(listOf(MfaFactor.OTP, MfaFactor.PUSH), started.requiredMfaFactors)

        val verified = (manager.submitSentinelResult(
            started, validResult("TX-NO-BIO", verifiedAtMs = 2_000L), noBioPolicy, 2_100L
        ) as AuthenticationTransactionManager.SentinelSubmissionOutcome.Verified).transaction

        val next = manager.advanceAfterSentinelVerified(verified, noBioPolicy, 2_200L)
            as AuthenticationTransactionManager.PolicyProgressionOutcome.RequireMfa
        assertEquals(MfaFactor.OTP, next.factor)
    }

    @Test
    fun `rejects simulated, stale, mismatched, and replayed SENTINEL X results`() {
        val manager = AuthenticationTransactionManager { "TX-SEC" }
        val started = (manager.validateCredentialsAndStartTransaction(
            "demo@mfa.uz", "password123", "1234", defaultPolicy, 10_000L
        ) as AuthenticationTransactionManager.CredentialStartOutcome.Started).transaction

        // Simulated Demo Mode result rejected
        val simOutcome = manager.submitSentinelResult(
            started, validResult("TX-SEC", verifiedAtMs = 11_000L, isSimulated = true), defaultPolicy, 12_000L
        )
        assertTrue(simOutcome is AuthenticationTransactionManager.SentinelSubmissionOutcome.Rejected)

        // Mismatched transaction ID rejected
        val mismatchOutcome = manager.submitSentinelResult(
            started, validResult("TX-OTHER", verifiedAtMs = 11_000L), defaultPolicy, 12_000L
        )
        assertTrue(mismatchOutcome is AuthenticationTransactionManager.SentinelSubmissionOutcome.Rejected)

        // Stale verification result older than maxResultAgeMs rejected
        val staleOutcome = manager.submitSentinelResult(
            started, validResult("TX-SEC", verifiedAtMs = 11_000L), defaultPolicy, 80_000L
        )
        assertTrue(staleOutcome is AuthenticationTransactionManager.SentinelSubmissionOutcome.Rejected)

        // Pre-transaction timestamp rejected
        val preTxOutcome = manager.submitSentinelResult(
            started, validResult("TX-SEC", verifiedAtMs = 5_000L), defaultPolicy, 12_000L
        )
        assertTrue(preTxOutcome is AuthenticationTransactionManager.SentinelSubmissionOutcome.Rejected)

        // Incomplete step set triggers failure
        val incompleteOutcome = manager.submitSentinelResult(
            started,
            validResult("TX-SEC", sessionId = "SX-PARTIAL", verifiedAtMs = 12_000L, steps = setOf(VerificationStep.CAMERA_INIT)),
            defaultPolicy,
            13_000L
        )
        assertTrue(incompleteOutcome is AuthenticationTransactionManager.SentinelSubmissionOutcome.Failed)

        // Valid fresh result passes, and replay of same sessionId is rejected
        val passed = manager.submitSentinelResult(
            started, validResult("TX-SEC", sessionId = "SX-FRESH", verifiedAtMs = 14_000L), defaultPolicy, 15_000L
        ) as AuthenticationTransactionManager.SentinelSubmissionOutcome.Verified

        val replayed = manager.submitSentinelResult(
            passed.transaction, validResult("TX-SEC", sessionId = "SX-FRESH", verifiedAtMs = 16_000L), defaultPolicy, 17_000L
        )
        assertTrue(replayed is AuthenticationTransactionManager.SentinelSubmissionOutcome.Rejected)
    }

    @Test
    fun `blocks out-of-order factors, direct authorization shortcut, and expired transactions`() {
        val manager = AuthenticationTransactionManager { "TX-ORDER" }
        val started = (manager.validateCredentialsAndStartTransaction(
            "demo@mfa.uz", "password123", "1234", defaultPolicy, 1_000L
        ) as AuthenticationTransactionManager.CredentialStartOutcome.Started).transaction

        // Cannot finalize directly after SENTINEL X pass when MFA factors remain
        val verified = (manager.submitSentinelResult(
            started, validResult("TX-ORDER", verifiedAtMs = 2_000L), defaultPolicy, 2_500L
        ) as AuthenticationTransactionManager.SentinelSubmissionOutcome.Verified).transaction

        assertTrue(manager.finalizeAuthorization(verified, defaultPolicy, 2_600L)
            is AuthenticationTransactionManager.PolicyProgressionOutcome.Blocked)

        // Skipping BIOMETRIC directly to OTP is blocked
        val skipBio = manager.recordMfaFactorResult(verified, MfaFactor.OTP, true, defaultPolicy, 2_700L)
        assertTrue(skipBio is AuthenticationTransactionManager.PolicyProgressionOutcome.Blocked)

        // Advancing cleanly reaches BIOMETRIC -> OTP -> PUSH -> AUTHORIZED
        val mfa1 = (manager.advanceAfterSentinelVerified(verified, defaultPolicy, 2_800L)
            as AuthenticationTransactionManager.PolicyProgressionOutcome.RequireMfa).transaction
        val mfa2 = (manager.recordMfaFactorResult(mfa1, MfaFactor.BIOMETRIC, true, defaultPolicy, 2_900L)
            as AuthenticationTransactionManager.PolicyProgressionOutcome.RequireMfa).transaction
        val mfa3 = (manager.recordMfaFactorResult(mfa2, MfaFactor.OTP, true, defaultPolicy, 3_000L)
            as AuthenticationTransactionManager.PolicyProgressionOutcome.RequireMfa).transaction

        // Expiry right before final push approval rejects
        val expiredOutcome = manager.recordMfaFactorResult(mfa3, MfaFactor.PUSH, true, defaultPolicy, 500_000L)
        assertTrue(expiredOutcome is AuthenticationTransactionManager.PolicyProgressionOutcome.Expired)
    }

    @Test
    fun `recovery fallback blocked when disabled by policy and preserves all factors when allowed`() {
        val strictPolicy = defaultPolicy.copy(allowRecoveryFallback = false)
        val manager = AuthenticationTransactionManager { "TX-REC" }
        val started = (manager.validateCredentialsAndStartTransaction(
            "demo@mfa.uz", "password123", "1234", strictPolicy, 1_000L
        ) as AuthenticationTransactionManager.CredentialStartOutcome.Started).transaction

        val strictBlocked = manager.activateRecoveryFallback(started, strictPolicy, 2_000L)
        assertTrue(strictBlocked is AuthenticationTransactionManager.PolicyProgressionOutcome.Blocked)

        val allowedPolicy = defaultPolicy.copy(allowRecoveryFallback = true)
        val recoveryReq = manager.activateRecoveryFallback(started, allowedPolicy, 2_000L)
            as AuthenticationTransactionManager.PolicyProgressionOutcome.RequireMfa
        assertEquals(MfaFactor.BIOMETRIC, recoveryReq.factor)
        assertEquals(AuthenticationMode.RECOVERY_FALLBACK, recoveryReq.transaction.mode)
        assertEquals(listOf(MfaFactor.BIOMETRIC, MfaFactor.OTP, MfaFactor.PUSH), recoveryReq.transaction.requiredMfaFactors)
    }

    @Test
    fun `rejects sentinel submission during MFA_PENDING without mutating transaction`() {
        val manager = AuthenticationTransactionManager { "TX-MFA-SUBMIT" }
        val started = (manager.validateCredentialsAndStartTransaction(
            "demo@mfa.uz", "password123", "1234", defaultPolicy, 1_000L
        ) as AuthenticationTransactionManager.CredentialStartOutcome.Started).transaction

        val verified = (manager.submitSentinelResult(
            started, validResult("TX-MFA-SUBMIT", sessionId = "SX-1", verifiedAtMs = 2_000L), defaultPolicy, 2_100L
        ) as AuthenticationTransactionManager.SentinelSubmissionOutcome.Verified).transaction

        val mfaPending = (manager.advanceAfterSentinelVerified(verified, defaultPolicy, 2_200L)
            as AuthenticationTransactionManager.PolicyProgressionOutcome.RequireMfa).transaction

        val lateSubmit = manager.submitSentinelResult(
            mfaPending,
            validResult("TX-MFA-SUBMIT", sessionId = "SX-2", verifiedAtMs = 2_300L),
            defaultPolicy,
            2_400L
        )
        assertTrue(lateSubmit is AuthenticationTransactionManager.SentinelSubmissionOutcome.Rejected)
        val rejected = lateSubmit as AuthenticationTransactionManager.SentinelSubmissionOutcome.Rejected
        assertEquals(mfaPending, rejected.transaction)
        assertEquals(TransactionStatus.MFA_PENDING, rejected.transaction?.transactionStatus)
    }

    @Test
    fun `rejects sentinel retry after SENTINEL_VERIFIED, MFA_PENDING, AUTHORIZED, CANCELLED, and EXPIRED`() {
        val manager = AuthenticationTransactionManager { "TX-RETRY-GUARD" }
        val started = (manager.validateCredentialsAndStartTransaction(
            "demo@mfa.uz", "password123", "1234", defaultPolicy, 1_000L
        ) as AuthenticationTransactionManager.CredentialStartOutcome.Started).transaction

        val verified = (manager.submitSentinelResult(
            started, validResult("TX-RETRY-GUARD", sessionId = "SX-OK", verifiedAtMs = 2_000L), defaultPolicy, 2_100L
        ) as AuthenticationTransactionManager.SentinelSubmissionOutcome.Verified).transaction

        val mfa1 = (manager.advanceAfterSentinelVerified(verified, defaultPolicy, 2_200L)
            as AuthenticationTransactionManager.PolicyProgressionOutcome.RequireMfa).transaction
        val mfa2 = (manager.recordMfaFactorResult(mfa1, MfaFactor.BIOMETRIC, true, defaultPolicy, 2_300L)
            as AuthenticationTransactionManager.PolicyProgressionOutcome.RequireMfa).transaction
        val mfa3 = (manager.recordMfaFactorResult(mfa2, MfaFactor.OTP, true, defaultPolicy, 2_400L)
            as AuthenticationTransactionManager.PolicyProgressionOutcome.RequireMfa).transaction
        val authorized = (manager.recordMfaFactorResult(mfa3, MfaFactor.PUSH, true, defaultPolicy, 2_500L)
            as AuthenticationTransactionManager.PolicyProgressionOutcome.Authorized).transaction

        val cancelled = manager.cancelTransaction(started)!!
        val expired = started.copy(expiresAtMs = 1_500L)

        listOf(verified, mfa1, authorized, cancelled).forEach { tx ->
            val outcome = manager.retrySentinelStep(tx, 2_600L)
            assertTrue(outcome is AuthenticationTransactionManager.SentinelRetryOutcome.Rejected)
            assertEquals(tx, (outcome as AuthenticationTransactionManager.SentinelRetryOutcome.Rejected).transaction)
        }

        val expiredOutcome = manager.retrySentinelStep(expired, 2_600L)
        assertTrue(expiredOutcome is AuthenticationTransactionManager.SentinelRetryOutcome.Expired)
    }

    @Test
    fun `rejects MFA factor before MFA_PENDING and duplicate factor callbacks without mutation`() {
        val manager = AuthenticationTransactionManager { "TX-PRE-MFA" }
        val started = (manager.validateCredentialsAndStartTransaction(
            "demo@mfa.uz", "password123", "1234", defaultPolicy, 1_000L
        ) as AuthenticationTransactionManager.CredentialStartOutcome.Started).transaction

        // Before SENTINEL pass (ACTIVE)
        val duringActive = manager.recordMfaFactorResult(started, MfaFactor.BIOMETRIC, true, defaultPolicy, 1_500L)
        assertTrue(duringActive is AuthenticationTransactionManager.PolicyProgressionOutcome.Blocked)
        assertEquals(started, (duringActive as AuthenticationTransactionManager.PolicyProgressionOutcome.Blocked).transaction)

        // While SENTINEL_VERIFIED (before advanceAfterSentinelVerified)
        val verified = (manager.submitSentinelResult(
            started, validResult("TX-PRE-MFA", verifiedAtMs = 2_000L), defaultPolicy, 2_100L
        ) as AuthenticationTransactionManager.SentinelSubmissionOutcome.Verified).transaction

        val duringVerified = manager.recordMfaFactorResult(verified, MfaFactor.BIOMETRIC, true, defaultPolicy, 2_150L)
        assertTrue(duringVerified is AuthenticationTransactionManager.PolicyProgressionOutcome.Blocked)
        assertEquals(verified, (duringVerified as AuthenticationTransactionManager.PolicyProgressionOutcome.Blocked).transaction)

        // Duplicate completed factor callback during MFA_PENDING
        val mfa1 = (manager.advanceAfterSentinelVerified(verified, defaultPolicy, 2_200L)
            as AuthenticationTransactionManager.PolicyProgressionOutcome.RequireMfa).transaction
        val mfa2 = (manager.recordMfaFactorResult(mfa1, MfaFactor.BIOMETRIC, true, defaultPolicy, 2_300L)
            as AuthenticationTransactionManager.PolicyProgressionOutcome.RequireMfa).transaction

        val duplicateBio = manager.recordMfaFactorResult(mfa2, MfaFactor.BIOMETRIC, true, defaultPolicy, 2_400L)
        assertTrue(duplicateBio is AuthenticationTransactionManager.PolicyProgressionOutcome.Blocked)
        assertEquals(mfa2, (duplicateBio as AuthenticationTransactionManager.PolicyProgressionOutcome.Blocked).transaction)
    }
}
