package com.example.sentinel.authentication

import com.example.sentinel.vision.verification.VerificationFailureReason
import com.example.sentinel.vision.verification.VerificationStep

/**
 * MFA factors supported by SecureMFA's authentication policy.
 */
enum class MfaFactor {
    BIOMETRIC,
    OTP,
    PUSH
}

/**
 * Outcome status of Stage A credential validation.
 */
enum class CredentialValidationStatus {
    PENDING,
    VALIDATED,
    REJECTED
}

/**
 * Status of Stage B SENTINEL X on-device vision liveness verification
 * attached to an [AuthenticationTransaction].
 */
enum class SentinelVerificationStatus {
    NOT_STARTED,
    IN_PROGRESS,
    PASSED,
    FAILED,
    CANCELLED
}

/**
 * Overall lifecycle status of an ephemeral [AuthenticationTransaction].
 */
enum class TransactionStatus {
    ACTIVE,
    SENTINEL_VERIFIED,
    MFA_PENDING,
    AUTHORIZED,
    REJECTED,
    EXPIRED,
    CANCELLED
}

/**
 * Operating mode under which an [AuthenticationTransaction] executes.
 */
enum class AuthenticationMode {
    /** Standard unified flow: Credentials -> SENTINEL X -> Required MFA -> Authorized. */
    INTEGRATED_PIPELINE,

    /** Explicit recovery path enforcing full traditional MFA factors after SENTINEL X failure/unavailability. */
    RECOVERY_FALLBACK
}

/**
 * Policy governing which checks and MFA factors are required to authorize a session.
 */
data class AuthenticationPolicy(
    val requireSentinelVerification: Boolean = true,
    val isBiometricConfigured: Boolean = true,
    val requireOtp: Boolean = true,
    val requirePush: Boolean = true,
    val allowRecoveryFallback: Boolean = true,
    val transactionTtlMs: Long = DEFAULT_TRANSACTION_TTL_MS,
    val maxResultAgeMs: Long = DEFAULT_MAX_RESULT_AGE_MS
) {
    companion object {
        const val DEFAULT_TRANSACTION_TTL_MS: Long = 5 * 60_000L
        const val DEFAULT_MAX_RESULT_AGE_MS: Long = 60_000L
    }

    /**
     * Resolves required MFA factors in deterministic order for the given [mode].
     * Never silently removes or bypasses configured factors.
     */
    fun resolveRequiredFactors(mode: AuthenticationMode): List<MfaFactor> {
        if (mode == AuthenticationMode.RECOVERY_FALLBACK) {
            // Recovery preserves full multi-factor assurance even when SENTINEL X is unavailable.
            return listOf(MfaFactor.BIOMETRIC, MfaFactor.OTP, MfaFactor.PUSH)
        }
        return buildList {
            if (isBiometricConfigured) add(MfaFactor.BIOMETRIC)
            if (requireOtp) add(MfaFactor.OTP)
            if (requirePush) add(MfaFactor.PUSH)
        }
    }
}

/**
 * Structured result emitted by SENTINEL X upon finishing or failing its 7-step flow
 * and submitted to SecureMFA's [AuthenticationTransactionManager].
 *
 * SECURITY BOUNDARY:
 * Current MediaPipe motion and blendshape checks evaluate camera signal availability
 * and basic temporal movements only. They do NOT establish identity or guarantee
 * production-grade anti-spoofing, and never grant [TransactionStatus.AUTHORIZED] alone.
 */
data class SentinelVerificationResult(
    val transactionId: String,
    val sentinelSessionId: String,
    val passed: Boolean,
    val completedSteps: Set<VerificationStep>,
    val verifiedAtMs: Long,
    val durationMs: Long,
    val signalAvailabilityValid: Boolean,
    val failureReason: VerificationFailureReason = VerificationFailureReason.NONE,
    val isSimulated: Boolean = false
)

/**
 * Ephemeral in-memory authentication transaction uniting Login, SENTINEL X, and MFA.
 *
 * SECURITY REQUIREMENTS:
 * - Never stores plaintext passwords or PINs.
 * - Never stores raw camera frames, landmarks, or blendshape vectors.
 * - Tracks consumed SENTINEL X session IDs to defeat replay and duplicate callbacks.
 * - Enforces short lifetime ([expiresAtMs]) and strict factor completion gating.
 */
data class AuthenticationTransaction(
    val transactionId: String,
    val principalId: String,
    val mode: AuthenticationMode = AuthenticationMode.INTEGRATED_PIPELINE,
    val credentialValidationStatus: CredentialValidationStatus,
    val sentinelVerificationStatus: SentinelVerificationStatus = SentinelVerificationStatus.NOT_STARTED,
    val sentinelSessionId: String? = null,
    val sentinelVerifiedAtMs: Long? = null,
    val requiredMfaFactors: List<MfaFactor>,
    val completedMfaFactors: Set<MfaFactor> = emptySet(),
    val createdAtMs: Long,
    val expiresAtMs: Long,
    val transactionStatus: TransactionStatus = TransactionStatus.ACTIVE,
    val consumedSentinelSessions: Set<String> = emptySet(),
    val lastError: String? = null
) {
    /** Returns true once current wall time reaches or exceeds [expiresAtMs]. */
    fun isExpired(nowMs: Long): Boolean = nowMs >= expiresAtMs

    /** Ordered list of required MFA factors not yet completed. */
    fun remainingFactors(): List<MfaFactor> = requiredMfaFactors.filter { it !in completedMfaFactors }

    /** Next required MFA factor according to policy, or null when all are completed. */
    fun nextRequiredFactor(): MfaFactor? = remainingFactors().firstOrNull()

    /** True only when every policy-required MFA factor has been completed. */
    fun allRequiredMfaCompleted(): Boolean = requiredMfaFactors.all { it in completedMfaFactors }

    /** Non-sensitive diagnostic summary safe for logs and UI metadata badges. */
    fun redactedSummary(): String =
        "tx=${transactionId.take(10)} principal=$principalId status=$transactionStatus sentinel=$sentinelVerificationStatus mfa=${completedMfaFactors.size}/${requiredMfaFactors.size}"
}

/**
 * High-level unified journey step used by UI components to show continuous progress
 * across Login -> SENTINEL X -> Verified -> MFA -> Auth Success -> Dashboard.
 */
enum class UnifiedJourneyStage(val stageNumber: Int) {
    LOGIN(1),
    SENTINEL_X(2),
    VERIFICATION_SUCCESS(3),
    MFA_FACTORS(4),
    AUTH_SUCCESS(5),
    DASHBOARD(6);

    companion object {
        const val TOTAL_STAGES = 6
    }
}
