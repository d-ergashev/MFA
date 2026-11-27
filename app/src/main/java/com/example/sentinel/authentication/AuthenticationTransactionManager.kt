package com.example.sentinel.authentication

import com.example.sentinel.vision.verification.VerificationFailureReason
import com.example.sentinel.vision.verification.VerificationStep
import java.util.UUID

/**
 * Pure Kotlin transaction & policy engine responsible for credential validation,
 * ephemeral transaction management, SENTINEL X result verification, MFA policy enforcement,
 * replay/expiry checks, and final access authorization decisions.
 *
 * Security principle: SENTINEL X supplies verification telemetry; only this engine
 * evaluates overall policy and permits transitioning to an authorized session.
 */
class AuthenticationTransactionManager(
    private val transactionIdGenerator: () -> String = { "TX-${UUID.randomUUID().toString().take(12).uppercase()}" }
) {

    companion object {
        private const val DEMO_EMAIL = "demo@mfa.uz"
        private const val DEMO_PASSWORD = "password123"
        private const val DEMO_PIN = "1234"
        private const val CLOCK_SKEW_TOLERANCE_MS = 5_000L

        val REQUIRED_SENTINEL_STEPS: Set<VerificationStep> = setOf(
            VerificationStep.CAMERA_INIT,
            VerificationStep.FACE_DETECTION,
            VerificationStep.EYE_BLINK,
            VerificationStep.HEAD_MOVEMENT,
            VerificationStep.MOUTH_MOVEMENT,
            VerificationStep.FACIAL_SIGNAL_ANALYSIS
        )
    }

    sealed interface CredentialStartOutcome {
        data class Started(val transaction: AuthenticationTransaction) : CredentialStartOutcome
        data class Rejected(val reason: String) : CredentialStartOutcome
    }

    sealed interface SentinelSubmissionOutcome {
        data class Verified(
            val transaction: AuthenticationTransaction,
            val nextFactor: MfaFactor?,
            val result: SentinelVerificationResult
        ) : SentinelSubmissionOutcome

        data class Failed(
            val transaction: AuthenticationTransaction,
            val reason: VerificationFailureReason,
            val message: String
        ) : SentinelSubmissionOutcome

        data class Expired(val transaction: AuthenticationTransaction) : SentinelSubmissionOutcome

        data class Rejected(val message: String, val transaction: AuthenticationTransaction? = null) :
            SentinelSubmissionOutcome
    }

    sealed interface SentinelRetryOutcome {
        data class Ready(val transaction: AuthenticationTransaction) : SentinelRetryOutcome
        data class Expired(val transaction: AuthenticationTransaction) : SentinelRetryOutcome
        data class Rejected(val message: String, val transaction: AuthenticationTransaction? = null) :
            SentinelRetryOutcome
    }

    sealed interface PolicyProgressionOutcome {
        data class RequireMfa(
            val factor: MfaFactor,
            val transaction: AuthenticationTransaction
        ) : PolicyProgressionOutcome

        data class Authorized(val transaction: AuthenticationTransaction) : PolicyProgressionOutcome
        data class Expired(val transaction: AuthenticationTransaction) : PolicyProgressionOutcome
        data class FactorRejected(
            val transaction: AuthenticationTransaction,
            val factor: MfaFactor,
            val message: String
        ) : PolicyProgressionOutcome

        data class Blocked(
            val message: String,
            val transaction: AuthenticationTransaction? = null
        ) : PolicyProgressionOutcome
    }

    /**
     * Stage A: Validates login credentials and creates an ephemeral transaction on success.
     * Never stores [password] or [pin] in the returned [AuthenticationTransaction].
     */
    fun validateCredentialsAndStartTransaction(
        email: String,
        password: String,
        pin: String,
        policy: AuthenticationPolicy,
        nowMs: Long
    ): CredentialStartOutcome {
        val normalizedEmail = email.trim()
        if (normalizedEmail != DEMO_EMAIL || password != DEMO_PASSWORD || pin != DEMO_PIN) {
            return CredentialStartOutcome.Rejected(
                "Kiritilgan ma'lumotlar noto'g'ri! (Email: demo@mfa.uz, Parol: password123, PIN: 1234)"
            )
        }

        val tx = AuthenticationTransaction(
            transactionId = transactionIdGenerator(),
            principalId = normalizedEmail,
            mode = AuthenticationMode.INTEGRATED_PIPELINE,
            credentialValidationStatus = CredentialValidationStatus.VALIDATED,
            sentinelVerificationStatus = SentinelVerificationStatus.IN_PROGRESS,
            requiredMfaFactors = policy.resolveRequiredFactors(AuthenticationMode.INTEGRATED_PIPELINE),
            createdAtMs = nowMs,
            expiresAtMs = nowMs + policy.transactionTtlMs,
            transactionStatus = TransactionStatus.ACTIVE
        )
        return CredentialStartOutcome.Started(tx)
    }

    /**
     * Stage C: Validates a SENTINEL X [result] against the active [transaction], accepting
     * submissions ONLY when [transactionStatus] == [TransactionStatus.ACTIVE] and
     * [sentinelVerificationStatus] == [SentinelVerificationStatus.IN_PROGRESS].
     * Rejected callbacks never mutate [transaction].
     */
    fun submitSentinelResult(
        transaction: AuthenticationTransaction?,
        result: SentinelVerificationResult,
        policy: AuthenticationPolicy,
        nowMs: Long
    ): SentinelSubmissionOutcome {
        if (transaction == null) {
            return SentinelSubmissionOutcome.Rejected("No active authentication transaction.")
        }
        if (result.isSimulated) {
            return SentinelSubmissionOutcome.Rejected(
                "Simulated Demo Mode outputs cannot advance a real authentication transaction.",
                transaction
            )
        }
        if (transaction.credentialValidationStatus != CredentialValidationStatus.VALIDATED) {
            return SentinelSubmissionOutcome.Rejected(
                "Credentials have not been validated for this transaction.",
                transaction
            )
        }
        if (transaction.transactionStatus != TransactionStatus.ACTIVE) {
            return SentinelSubmissionOutcome.Rejected(
                "Transaction is not in active SENTINEL state (${transaction.transactionStatus}).",
                transaction
            )
        }
        if (transaction.sentinelVerificationStatus == SentinelVerificationStatus.PASSED) {
            return SentinelSubmissionOutcome.Rejected(
                "SENTINEL X verification was already completed for this transaction.",
                transaction
            )
        }
        if (transaction.sentinelVerificationStatus != SentinelVerificationStatus.IN_PROGRESS) {
            return SentinelSubmissionOutcome.Rejected(
                "SENTINEL X is not awaiting verification (${transaction.sentinelVerificationStatus}).",
                transaction
            )
        }
        if (transaction.isExpired(nowMs)) {
            val expired = transaction.copy(
                transactionStatus = TransactionStatus.EXPIRED,
                lastError = "Transaction expired before SENTINEL X completion."
            )
            return SentinelSubmissionOutcome.Expired(expired)
        }
        if (result.transactionId != transaction.transactionId) {
            return SentinelSubmissionOutcome.Rejected(
                "Verification result belongs to a different transaction.",
                transaction
            )
        }
        if (result.sentinelSessionId.isBlank() || result.sentinelSessionId in transaction.consumedSentinelSessions) {
            return SentinelSubmissionOutcome.Rejected(
                "Replayed or duplicate SENTINEL X verification session rejected.",
                transaction
            )
        }
        // Freshness checks (evaluated before mutating consumed session set)
        if (result.passed && (
                result.verifiedAtMs < transaction.createdAtMs ||
                    result.verifiedAtMs > nowMs + CLOCK_SKEW_TOLERANCE_MS ||
                    (nowMs - result.verifiedAtMs) > policy.maxResultAgeMs
                )
        ) {
            return SentinelSubmissionOutcome.Rejected(
                "Stale or out-of-window SENTINEL X verification result rejected.",
                transaction
            )
        }

        val updatedSessions = transaction.consumedSentinelSessions + result.sentinelSessionId

        if (!result.passed || !result.signalAvailabilityValid) {
            val reason = if (result.failureReason != VerificationFailureReason.NONE) {
                result.failureReason
            } else {
                VerificationFailureReason.SIGNAL_DATA_INVALID
            }
            val failedTx = transaction.copy(
                sentinelVerificationStatus = SentinelVerificationStatus.FAILED,
                sentinelSessionId = result.sentinelSessionId,
                consumedSentinelSessions = updatedSessions,
                lastError = "SENTINEL X verification failed: $reason"
            )
            return SentinelSubmissionOutcome.Failed(
                transaction = failedTx,
                reason = reason,
                message = "SENTINEL X checks did not complete (${reason.name})."
            )
        }

        if (!result.completedSteps.containsAll(REQUIRED_SENTINEL_STEPS)) {
            val incompleteTx = transaction.copy(
                sentinelVerificationStatus = SentinelVerificationStatus.FAILED,
                sentinelSessionId = result.sentinelSessionId,
                consumedSentinelSessions = updatedSessions,
                lastError = "Incomplete SENTINEL X verification steps."
            )
            return SentinelSubmissionOutcome.Failed(
                transaction = incompleteTx,
                reason = VerificationFailureReason.SIGNAL_DATA_INVALID,
                message = "Incomplete SENTINEL X sequential checks."
            )
        }

        val verifiedTx = transaction.copy(
            sentinelVerificationStatus = SentinelVerificationStatus.PASSED,
            sentinelSessionId = result.sentinelSessionId,
            sentinelVerifiedAtMs = result.verifiedAtMs,
            transactionStatus = TransactionStatus.SENTINEL_VERIFIED,
            consumedSentinelSessions = updatedSessions,
            lastError = null
        )
        return SentinelSubmissionOutcome.Verified(
            transaction = verifiedTx,
            nextFactor = verifiedTx.nextRequiredFactor(),
            result = result
        )
    }

    /**
     * Re-arms SENTINEL X within the same active, non-expired transaction ONLY when currently
     * in [TransactionStatus.ACTIVE] and [SentinelVerificationStatus.FAILED].
     */
    fun retrySentinelStep(
        transaction: AuthenticationTransaction?,
        nowMs: Long
    ): SentinelRetryOutcome {
        if (transaction == null) {
            return SentinelRetryOutcome.Rejected("No active transaction to retry.")
        }
        if (transaction.transactionStatus != TransactionStatus.ACTIVE) {
            return SentinelRetryOutcome.Rejected(
                "SENTINEL X retry is blocked during ${transaction.transactionStatus}.",
                transaction
            )
        }
        if (transaction.credentialValidationStatus != CredentialValidationStatus.VALIDATED) {
            return SentinelRetryOutcome.Rejected("Credentials not validated.", transaction)
        }
        if (transaction.isExpired(nowMs)) {
            return SentinelRetryOutcome.Expired(
                transaction.copy(transactionStatus = TransactionStatus.EXPIRED)
            )
        }
        if (transaction.sentinelVerificationStatus != SentinelVerificationStatus.FAILED) {
            return SentinelRetryOutcome.Rejected(
                "SENTINEL X retry requires FAILED status (current=${transaction.sentinelVerificationStatus}).",
                transaction
            )
        }
        val activeTx = transaction.copy(
            sentinelVerificationStatus = SentinelVerificationStatus.IN_PROGRESS,
            transactionStatus = TransactionStatus.ACTIVE,
            lastError = null
        )
        return SentinelRetryOutcome.Ready(activeTx)
    }

    /**
     * Evaluates SecureMFA policy after [TransactionStatus.SENTINEL_VERIFIED] and routes
     * directly to the next required MFA factor, or finalizes authorization if none are required.
     */
    fun advanceAfterSentinelVerified(
        transaction: AuthenticationTransaction?,
        policy: AuthenticationPolicy,
        nowMs: Long
    ): PolicyProgressionOutcome {
        if (transaction == null) {
            return PolicyProgressionOutcome.Blocked("No active transaction.")
        }
        if (transaction.transactionStatus != TransactionStatus.SENTINEL_VERIFIED) {
            return PolicyProgressionOutcome.Blocked(
                "Transaction is not in SENTINEL_VERIFIED state (${transaction.transactionStatus}).",
                transaction
            )
        }
        if (transaction.isExpired(nowMs)) {
            return PolicyProgressionOutcome.Expired(
                transaction.copy(transactionStatus = TransactionStatus.EXPIRED)
            )
        }
        if (transaction.credentialValidationStatus != CredentialValidationStatus.VALIDATED) {
            return PolicyProgressionOutcome.Blocked("Credentials not validated.", transaction)
        }
        if (policy.requireSentinelVerification &&
            transaction.mode == AuthenticationMode.INTEGRATED_PIPELINE &&
            transaction.sentinelVerificationStatus != SentinelVerificationStatus.PASSED
        ) {
            return PolicyProgressionOutcome.Blocked(
                "SENTINEL X verification is required before advancing to MFA.",
                transaction
            )
        }

        val next = transaction.nextRequiredFactor()
        return if (next != null) {
            val mfaTx = transaction.copy(transactionStatus = TransactionStatus.MFA_PENDING)
            PolicyProgressionOutcome.RequireMfa(next, mfaTx)
        } else {
            finalizeAuthorization(transaction, policy, nowMs)
        }
    }

    /**
     * Activates explicit Traditional MFA Recovery fallback when SENTINEL X cannot complete
     * (e.g., unavailable camera, accessibility fallback), preserving the credential-validated
     * non-expired transaction while enforcing ALL recovery factors ([BIOMETRIC, OTP, PUSH]).
     */
    fun activateRecoveryFallback(
        transaction: AuthenticationTransaction?,
        policy: AuthenticationPolicy,
        nowMs: Long
    ): PolicyProgressionOutcome {
        if (transaction == null) {
            return PolicyProgressionOutcome.Blocked("No validated login transaction for recovery.")
        }
        if (transaction.transactionStatus in setOf(
                TransactionStatus.AUTHORIZED,
                TransactionStatus.CANCELLED,
                TransactionStatus.REJECTED,
                TransactionStatus.EXPIRED,
                TransactionStatus.MFA_PENDING
            )
        ) {
            return PolicyProgressionOutcome.Blocked(
                "Recovery fallback is invalid in state ${transaction.transactionStatus}.",
                transaction
            )
        }
        if (transaction.isExpired(nowMs)) {
            return PolicyProgressionOutcome.Expired(
                transaction.copy(transactionStatus = TransactionStatus.EXPIRED)
            )
        }
        if (!policy.allowRecoveryFallback) {
            return PolicyProgressionOutcome.Blocked(
                "Authentication policy requires SENTINEL X completion and disables recovery bypass.",
                transaction
            )
        }
        if (transaction.credentialValidationStatus != CredentialValidationStatus.VALIDATED) {
            return PolicyProgressionOutcome.Blocked("Credentials must be validated before recovery.", transaction)
        }

        val recoveryFactors = policy.resolveRequiredFactors(AuthenticationMode.RECOVERY_FALLBACK)
        val updated = transaction.copy(
            mode = AuthenticationMode.RECOVERY_FALLBACK,
            requiredMfaFactors = recoveryFactors,
            transactionStatus = TransactionStatus.MFA_PENDING,
            lastError = null
        )
        val first = updated.nextRequiredFactor()
            ?: return PolicyProgressionOutcome.Blocked("Recovery policy requires at least one MFA factor.", updated)
        return PolicyProgressionOutcome.RequireMfa(first, updated)
    }

    /**
     * Stage D & Stage E: Records completion/rejection of an individual MFA [factor],
     * strictly requiring [TransactionStatus.MFA_PENDING] and preventing out-of-order steps,
     * duplicate completions, expired tokens, or policy bypass.
     */
    fun recordMfaFactorResult(
        transaction: AuthenticationTransaction?,
        factor: MfaFactor,
        approved: Boolean,
        policy: AuthenticationPolicy,
        nowMs: Long,
        rejectOnFailure: Boolean = true,
        failureMessage: String = "MFA factor rejected."
    ): PolicyProgressionOutcome {
        if (transaction == null) {
            return PolicyProgressionOutcome.Blocked("No active MFA transaction.")
        }
        if (transaction.transactionStatus == TransactionStatus.AUTHORIZED) {
            return PolicyProgressionOutcome.Blocked("Duplicate MFA callback rejected after authorization.", transaction)
        }
        if (transaction.transactionStatus != TransactionStatus.MFA_PENDING) {
            return PolicyProgressionOutcome.Blocked(
                "MFA factor $factor rejected: transaction status is ${transaction.transactionStatus}, expected MFA_PENDING.",
                transaction
            )
        }
        if (transaction.isExpired(nowMs)) {
            return PolicyProgressionOutcome.Expired(
                transaction.copy(transactionStatus = TransactionStatus.EXPIRED)
            )
        }
        if (transaction.credentialValidationStatus != CredentialValidationStatus.VALIDATED) {
            return PolicyProgressionOutcome.Blocked("Credentials not validated.", transaction)
        }
        if (policy.requireSentinelVerification &&
            transaction.mode == AuthenticationMode.INTEGRATED_PIPELINE &&
            transaction.sentinelVerificationStatus != SentinelVerificationStatus.PASSED
        ) {
            return PolicyProgressionOutcome.Blocked(
                "SENTINEL X check failed or missing; MFA progression blocked.",
                transaction
            )
        }

        val expectedFactor = transaction.nextRequiredFactor()
        if (expectedFactor == null) {
            return PolicyProgressionOutcome.Blocked("All MFA factors already recorded; duplicate callback rejected.", transaction)
        }
        if (factor in transaction.completedMfaFactors || factor != expectedFactor) {
            return PolicyProgressionOutcome.Blocked(
                "Expected $expectedFactor before completing $factor.",
                transaction
            )
        }

        if (!approved) {
            return if (rejectOnFailure) {
                val rejected = transaction.copy(
                    transactionStatus = TransactionStatus.REJECTED,
                    lastError = failureMessage
                )
                PolicyProgressionOutcome.FactorRejected(rejected, factor, failureMessage)
            } else {
                PolicyProgressionOutcome.Blocked(failureMessage, transaction)
            }
        }

        val updated = transaction.copy(
            completedMfaFactors = transaction.completedMfaFactors + factor,
            transactionStatus = TransactionStatus.MFA_PENDING,
            lastError = null
        )

        val next = updated.nextRequiredFactor()
        return if (next != null) {
            PolicyProgressionOutcome.RequireMfa(next, updated)
        } else {
            finalizeAuthorization(updated, policy, nowMs)
        }
    }

    /**
     * Stage E: Only point permitted to grant [TransactionStatus.AUTHORIZED].
     */
    fun finalizeAuthorization(
        transaction: AuthenticationTransaction?,
        policy: AuthenticationPolicy,
        nowMs: Long
    ): PolicyProgressionOutcome {
        if (transaction == null) {
            return PolicyProgressionOutcome.Blocked("No active transaction.")
        }
        if (transaction.transactionStatus == TransactionStatus.AUTHORIZED) {
            return PolicyProgressionOutcome.Blocked("Already authorized.", transaction)
        }
        if (transaction.transactionStatus !in setOf(
                TransactionStatus.SENTINEL_VERIFIED,
                TransactionStatus.MFA_PENDING
            )
        ) {
            return PolicyProgressionOutcome.Blocked(
                "Authorization blocked in state ${transaction.transactionStatus}.",
                transaction
            )
        }
        if (transaction.isExpired(nowMs)) {
            return PolicyProgressionOutcome.Expired(
                transaction.copy(transactionStatus = TransactionStatus.EXPIRED)
            )
        }
        if (transaction.credentialValidationStatus != CredentialValidationStatus.VALIDATED) {
            return PolicyProgressionOutcome.Blocked("Credentials not validated.", transaction)
        }
        if (policy.requireSentinelVerification &&
            transaction.mode == AuthenticationMode.INTEGRATED_PIPELINE &&
            transaction.sentinelVerificationStatus != SentinelVerificationStatus.PASSED
        ) {
            return PolicyProgressionOutcome.Blocked("Required SENTINEL X verification not passed.", transaction)
        }
        if (!transaction.allRequiredMfaCompleted()) {
            return PolicyProgressionOutcome.Blocked(
                "Required MFA factors incomplete: remaining=${transaction.remainingFactors()}.",
                transaction
            )
        }
        val authorizedTx = transaction.copy(
            transactionStatus = TransactionStatus.AUTHORIZED,
            lastError = null
        )
        return PolicyProgressionOutcome.Authorized(authorizedTx)
    }

    /** Marks a transaction cancelled safely. */
    fun cancelTransaction(transaction: AuthenticationTransaction?): AuthenticationTransaction? =
        transaction?.copy(
            sentinelVerificationStatus = if (transaction.sentinelVerificationStatus == SentinelVerificationStatus.PASSED) {
                SentinelVerificationStatus.PASSED
            } else {
                SentinelVerificationStatus.CANCELLED
            },
            transactionStatus = TransactionStatus.CANCELLED,
            lastError = "Cancelled by user."
        )
}
