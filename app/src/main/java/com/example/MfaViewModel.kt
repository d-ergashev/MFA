package com.example

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.sentinel.authentication.AuthenticationPolicy
import com.example.sentinel.authentication.AuthenticationTransaction
import com.example.sentinel.authentication.AuthenticationTransactionManager
import com.example.sentinel.authentication.MfaFactor
import com.example.sentinel.authentication.SentinelVerificationResult
import com.example.sentinel.authentication.TransactionStatus
import com.example.sentinel.authentication.UnifiedJourneyStage
import com.example.sentinel.vision.verification.VerificationFailureReason
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Sealed state machine uniting Login, SENTINEL X liveness/motion checks,
 * policy evaluation, MFA factors, failure/expiry branches, and Dashboard access.
 */
sealed interface AuthState {
    object LoggedOut : AuthState
    object CredentialValidation : AuthState
    data class CredentialRejected(val message: String) : AuthState
    object SentinelPending : AuthState
    data class SentinelVerified(
        val transactionId: String,
        val sentinelSessionId: String,
        val nextFactor: MfaFactor?
    ) : AuthState

    data class SentinelFailed(
        val transactionId: String,
        val reason: VerificationFailureReason,
        val message: String,
        val recoveryAvailable: Boolean
    ) : AuthState

    sealed interface MfaPending : AuthState {
        val factor: MfaFactor
    }

    object BiometricPending : MfaPending {
        override val factor: MfaFactor = MfaFactor.BIOMETRIC
    }

    object OtpPending : MfaPending {
        override val factor: MfaFactor = MfaFactor.OTP
    }

    object PushPending : MfaPending {
        override val factor: MfaFactor = MfaFactor.PUSH
    }

    data class MfaRejected(val factor: MfaFactor, val message: String) : AuthState
    data class TransactionExpired(val transactionId: String) : AuthState
    object AuthenticationCancelled : AuthState
    object DemoShowcase : AuthState
    object Authorized : AuthState
}

// Bottom tab destinations
enum class DashboardTab {
    HOME,
    SECURITY,
    DEVICES,
    PERMISSIONS,
    PROFILE
}

// Permission configuration structure
data class SecurityPermission(
    val id: String,
    val name: String,
    val description: String,
    val systemPermission: String,
    val isGranted: Boolean,
    val isCritical: Boolean = true
)

// Device data structure
data class TrustedDevice(
    val id: String,
    val model: String,
    val status: String,
    val isCurrent: Boolean = false
)

// Security log data structure
data class SecurityLog(
    val id: String,
    val time: String,
    val message: String,
    val success: Boolean = true
)

class MfaViewModel(
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val validationDelayMs: Long = 1500L,
    initialPolicy: AuthenticationPolicy = AuthenticationPolicy()
) : ViewModel() {

    constructor() : this({ System.currentTimeMillis() }, 1500L, AuthenticationPolicy())

    private val transactionManager = AuthenticationTransactionManager()

    private val _authPolicy = MutableStateFlow(initialPolicy)
    val authPolicy: StateFlow<AuthenticationPolicy> = _authPolicy.asStateFlow()

    private val _activeTransaction = MutableStateFlow<AuthenticationTransaction?>(null)
    val activeTransaction: StateFlow<AuthenticationTransaction?> = _activeTransaction.asStateFlow()

    private val _lastVerificationResult = MutableStateFlow<SentinelVerificationResult?>(null)
    val lastVerificationResult: StateFlow<SentinelVerificationResult?> = _lastVerificationResult.asStateFlow()

    private val _lastAuthorizedTransaction = MutableStateFlow<AuthenticationTransaction?>(null)
    val lastAuthorizedTransaction: StateFlow<AuthenticationTransaction?> = _lastAuthorizedTransaction.asStateFlow()

    // Auth screen transitions
    private val _authState = MutableStateFlow<AuthState>(AuthState.LoggedOut)
    val authState: StateFlow<AuthState> = _authState.asStateFlow()

    // Bottom Navigation tab status
    private val _activeTab = MutableStateFlow(DashboardTab.HOME)
    val activeTab: StateFlow<DashboardTab> = _activeTab.asStateFlow()

    // Dynamic security assessment status
    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    // Profile settings management
    private val _profileName = MutableStateFlow("Parizoda")
    val profileName: StateFlow<String> = _profileName.asStateFlow()

    // State of system permissions needed for secure operations
    private val _securityPermissions = MutableStateFlow<List<SecurityPermission>>(
        listOf(
            SecurityPermission(
                id = "bio",
                name = "Biometrik Autentifikatsiya",
                description = "Tezkor va xavfsiz tizimga kirish uchun barmoq izi yokida yuz tanish sensori",
                systemPermission = "android.permission.USE_BIOMETRIC",
                isGranted = initialPolicy.isBiometricConfigured
            ),
            SecurityPermission(
                id = "notif",
                name = "Muhim Ogohlantirishlar (Push)",
                description = "Xavfsizlik so'rovlari va noodatiy faollik haqida tezkor bildirishnomalar",
                systemPermission = "android.permission.POST_NOTIFICATIONS",
                isGranted = initialPolicy.requirePush
            ),
            SecurityPermission(
                id = "camera",
                name = "Kamera Tizimi (QR-kod)",
                description = "Ishonchli yangi qurilmalarni QR-kod skanerlash orqali bog'lash",
                systemPermission = "android.permission.CAMERA",
                isGranted = false
            ),
            SecurityPermission(
                id = "loc",
                name = "Geolokatsiya (GPS)",
                description = "G'ayritabiiy joylardan tizimga urinishlarni aniqlash va bloklash",
                systemPermission = "android.permission.ACCESS_FINE_LOCATION",
                isGranted = false
            )
        )
    )
    val securityPermissions: StateFlow<List<SecurityPermission>> = _securityPermissions.asStateFlow()

    // Inputs
    var loginEmail = MutableStateFlow("")
    var loginPassword = MutableStateFlow("")
    var loginPin = MutableStateFlow("")

    // OTP inputs
    private val _otpInputCode = MutableStateFlow("")
    val otpInputCode: StateFlow<String> = _otpInputCode.asStateFlow()

    // Screen feedbacks
    private val _loginError = MutableStateFlow<String?>(null)
    val loginError: StateFlow<String?> = _loginError.asStateFlow()

    private val _otpError = MutableStateFlow<String?>(null)
    val otpError: StateFlow<String?> = _otpError.asStateFlow()

    private val _notificationMessage = MutableStateFlow<String?>(null)
    val notificationMessage: StateFlow<String?> = _notificationMessage.asStateFlow()

    // Mock Database for trusted devices
    private val _trustedDevices = MutableStateFlow<List<TrustedDevice>>(
        listOf(
            TrustedDevice("1", "Samsung Galaxy S23", "Hozirgi", isCurrent = true),
            TrustedDevice("2", "iPhone 13", "2 kun oldin"),
            TrustedDevice("3", "MacBook Pro M2", "Yaqinda, 11:45")
        )
    )
    val trustedDevices: StateFlow<List<TrustedDevice>> = _trustedDevices.asStateFlow()

    // Mock Database for logs (non-sensitive events only)
    private val _securityLogs = MutableStateFlow<List<SecurityLog>>(
        listOf(
            SecurityLog("101", "Bugun, 14:30", "Tizimga muvaffaqiyatli kirish (Toshkent)", success = true),
            SecurityLog("102", "Kecha, 09:15", "Xato parol kiritilgan qurilma aniqlandi", success = false),
            SecurityLog("103", "3 kun oldin", "Xavfsizlik PIN kodi yangilandi", success = true)
        )
    )
    val securityLogs: StateFlow<List<SecurityLog>> = _securityLogs.asStateFlow()

    private var loginJob: Job? = null
    private var smsNotificationJob: Job? = null

    fun currentJourneyStage(): UnifiedJourneyStage = when (_authState.value) {
        is AuthState.LoggedOut,
        is AuthState.CredentialValidation,
        is AuthState.CredentialRejected -> UnifiedJourneyStage.LOGIN
        is AuthState.SentinelPending,
        is AuthState.SentinelFailed -> UnifiedJourneyStage.SENTINEL_X
        is AuthState.SentinelVerified -> UnifiedJourneyStage.VERIFICATION_SUCCESS
        is AuthState.MfaPending,
        is AuthState.MfaRejected -> UnifiedJourneyStage.MFA_FACTORS
        is AuthState.Authorized -> UnifiedJourneyStage.DASHBOARD
        is AuthState.TransactionExpired,
        is AuthState.AuthenticationCancelled,
        is AuthState.DemoShowcase -> UnifiedJourneyStage.LOGIN
    }

    fun updatePolicy(policy: AuthenticationPolicy) {
        _authPolicy.value = policy
    }

    fun clearLoginError() {
        _loginError.value = null
        if (_authState.value is AuthState.CredentialRejected) {
            _authState.value = AuthState.LoggedOut
        }
    }

    fun clearOtpError() {
        _otpError.value = null
    }

    fun clearNotification() {
        _notificationMessage.value = null
    }

    fun onOtpCodeChange(newCode: String) {
        if (newCode.length <= 6) {
            _otpInputCode.value = newCode
        }
    }

    private fun addLog(message: String, isSuccess: Boolean = true) {
        val format = SimpleDateFormat("HH:mm", Locale.getDefault())
        val currentTime = "Bugun, ${format.format(Date(clock()))}"
        val newLog = SecurityLog(
            id = "${clock()}_${_securityLogs.value.size}",
            time = currentTime,
            message = message,
            success = isSuccess
        )
        _securityLogs.update { listOf(newLog) + it }
    }

    /**
     * Stage A: Validates credentials once from [AuthState.LoggedOut] or [AuthState.CredentialRejected],
     * creates an ephemeral [AuthenticationTransaction], clears plaintext secrets immediately,
     * and routes directly into SENTINEL X without re-prompting login.
     */
    fun processLogin() {
        val currentState = _authState.value
        if (_activeTransaction.value != null ||
            (currentState != AuthState.LoggedOut && currentState !is AuthState.CredentialRejected)
        ) {
            addLog("Kirish urinishi bloklandi: faol holat ($currentState)", isSuccess = false)
            return
        }

        val email = loginEmail.value.trim()
        val password = loginPassword.value
        val pin = loginPin.value

        when (
            val outcome = transactionManager.validateCredentialsAndStartTransaction(
                email = email,
                password = password,
                pin = pin,
                policy = _authPolicy.value,
                nowMs = clock()
            )
        ) {
            is AuthenticationTransactionManager.CredentialStartOutcome.Rejected -> {
                _activeTransaction.value = null
                _lastVerificationResult.value = null
                _loginError.value = outcome.reason
                _authState.value = AuthState.CredentialRejected(outcome.reason)
                addLog("Muvaffaqiyatsiz Login urinishi: $email", isSuccess = false)
            }

            is AuthenticationTransactionManager.CredentialStartOutcome.Started -> {
                // Immediately scrub plaintext secret inputs once validated
                loginPassword.value = ""
                loginPin.value = ""
                _loginError.value = null
                _lastVerificationResult.value = null
                _authState.value = AuthState.CredentialValidation

                loginJob?.cancel()
                loginJob = viewModelScope.launch {
                    if (validationDelayMs > 0L) {
                        delay(validationDelayMs)
                    }

                    if (_authState.value == AuthState.CredentialValidation) {
                        _activeTransaction.value = outcome.transaction
                        _authState.value = AuthState.SentinelPending
                        addLog("Kirish tasdiqlandi (${outcome.transaction.redactedSummary()}) — SENTINEL X boshlandi")
                    }
                }
            }
        }
    }

    /**
     * Stage C: Receives structured [SentinelVerificationResult] from SENTINEL X, verifies
     * transaction binding, freshness, session uniqueness, and non-simulation, then transitions
     * into [AuthState.SentinelVerified] or [AuthState.SentinelFailed].
     */
    fun submitSentinelVerificationResult(result: SentinelVerificationResult) {
        when (
            val outcome = transactionManager.submitSentinelResult(
                transaction = _activeTransaction.value,
                result = result,
                policy = _authPolicy.value,
                nowMs = clock()
            )
        ) {
            is AuthenticationTransactionManager.SentinelSubmissionOutcome.Expired -> {
                handleExpiredTransaction(outcome.transaction)
            }

            is AuthenticationTransactionManager.SentinelSubmissionOutcome.Rejected -> {
                addLog("SENTINEL X natijasi rad etildi: ${outcome.message}", isSuccess = false)
            }

            is AuthenticationTransactionManager.SentinelSubmissionOutcome.Failed -> {
                _activeTransaction.value = outcome.transaction
                _lastVerificationResult.value = result
                _authState.value = AuthState.SentinelFailed(
                    transactionId = outcome.transaction.transactionId,
                    reason = outcome.reason,
                    message = outcome.message,
                    recoveryAvailable = _authPolicy.value.allowRecoveryFallback
                )
                addLog("SENTINEL X tekshiruvi muvaffaqiyatsiz: ${outcome.reason}", isSuccess = false)
            }

            is AuthenticationTransactionManager.SentinelSubmissionOutcome.Verified -> {
                _activeTransaction.value = outcome.transaction
                _lastVerificationResult.value = outcome.result
                _authState.value = AuthState.SentinelVerified(
                    transactionId = outcome.transaction.transactionId,
                    sentinelSessionId = outcome.result.sentinelSessionId,
                    nextFactor = outcome.nextFactor
                )
                addLog(
                    "SENTINEL X yakunlandi (${outcome.transaction.redactedSummary()}) — keyingi omillar: ${outcome.transaction.remainingFactors()}"
                )
            }
        }
    }

    /**
     * Retries SENTINEL X within the same active, non-expired transaction.
     */
    fun retrySentinelVerification() {
        when (val outcome = transactionManager.retrySentinelStep(_activeTransaction.value, clock())) {
            is AuthenticationTransactionManager.SentinelRetryOutcome.Expired -> {
                handleExpiredTransaction(outcome.transaction)
            }

            is AuthenticationTransactionManager.SentinelRetryOutcome.Ready -> {
                _activeTransaction.value = outcome.transaction
                _lastVerificationResult.value = null
                _authState.value = AuthState.SentinelPending
                addLog("SENTINEL X qayta ishga tushirildi (${outcome.transaction.transactionId})")
            }

            is AuthenticationTransactionManager.SentinelRetryOutcome.Rejected -> {
                addLog("SENTINEL X qayta urinish rad etildi: ${outcome.message}", isSuccess = false)
            }
        }
    }

    /**
     * Evaluates SecureMFA policy from [AuthState.SentinelVerified] and routes straight into
     * whichever additional MFA factor is required (never back to Login).
     */
    fun proceedFromSentinelVerified() {
        handlePolicyOutcome(
            transactionManager.advanceAfterSentinelVerified(
                transaction = _activeTransaction.value,
                policy = _authPolicy.value,
                nowMs = clock()
            )
        )
    }

    /**
     * Explicit Traditional MFA recovery fallback after SENTINEL X failure or hardware unavailability.
     * Requires prior validated credentials and an active, non-expired transaction.
     */
    fun initiateMfaRecoveryFallback() {
        val outcome = transactionManager.activateRecoveryFallback(
            transaction = _activeTransaction.value,
            policy = _authPolicy.value,
            nowMs = clock()
        )
        if (outcome is AuthenticationTransactionManager.PolicyProgressionOutcome.RequireMfa) {
            addLog("An'anaviy MFA tiklash oqimi faollashtirildi (${outcome.transaction.redactedSummary()})")
        }
        handlePolicyOutcome(outcome)
    }

    // Stage D1: Biometric authentication factor
    fun authenticateBiometrics(success: Boolean) {
        val outcome = transactionManager.recordMfaFactorResult(
            transaction = _activeTransaction.value,
            factor = MfaFactor.BIOMETRIC,
            approved = success,
            policy = _authPolicy.value,
            nowMs = clock(),
            rejectOnFailure = false,
            failureMessage = "Biometrik skanerlash urinishi rad etildi"
        )
        if (success && (outcome is AuthenticationTransactionManager.PolicyProgressionOutcome.RequireMfa ||
                outcome is AuthenticationTransactionManager.PolicyProgressionOutcome.Authorized)
        ) {
            addLog("Biometrik tasdiqlash muvaffaqiyatli yakunlandi")
        } else if (!success && outcome !is AuthenticationTransactionManager.PolicyProgressionOutcome.Expired) {
            addLog("Biometrik skanerlash urinishi rad etildi", isSuccess = false)
        }
        handlePolicyOutcome(outcome)
    }

    // Stage D2: OTP factor
    fun verifyOtp() {
        val currentTx = _activeTransaction.value
        if (currentTx != null && currentTx.isExpired(clock())) {
            handleExpiredTransaction(currentTx.copy(transactionStatus = TransactionStatus.EXPIRED))
            return
        }
        if (currentTx == null ||
            currentTx.transactionStatus != TransactionStatus.MFA_PENDING ||
            currentTx.nextRequiredFactor() != MfaFactor.OTP ||
            (_authPolicy.value.requireSentinelVerification &&
                currentTx.mode == com.example.sentinel.authentication.AuthenticationMode.INTEGRATED_PIPELINE &&
                currentTx.sentinelVerificationStatus != com.example.sentinel.authentication.SentinelVerificationStatus.PASSED)
        ) {
            addLog("OTP tekshiruvi joriy siyosat holati tomonidan bloklandi", isSuccess = false)
            return
        }

        if (_otpInputCode.value == "554433") {
            _otpError.value = null
            _otpInputCode.value = ""
            _notificationMessage.value = null
            addLog("SMS OTP kodi xavfsiz qabul qilindi va tasdiqlandi")
            handlePolicyOutcome(
                transactionManager.recordMfaFactorResult(
                    transaction = _activeTransaction.value,
                    factor = MfaFactor.OTP,
                    approved = true,
                    policy = _authPolicy.value,
                    nowMs = clock()
                )
            )
        } else {
            _otpError.value = "Tasdiqlash kodi xato! Iltimos, qayta urining."
            addLog("Noto'g'ri OTP kodi kiritildi", isSuccess = false)
        }
    }

    // Stage D3 / E: Push verification factor -> final policy authorization decision
    fun handlePushResponse(approved: Boolean) {
        val outcome = transactionManager.recordMfaFactorResult(
            transaction = _activeTransaction.value,
            factor = MfaFactor.PUSH,
            approved = approved,
            policy = _authPolicy.value,
            nowMs = clock(),
            rejectOnFailure = true,
            failureMessage = "Push so'rovi rad etildi. Kirish bloklandi"
        )
        if (approved && outcome is AuthenticationTransactionManager.PolicyProgressionOutcome.Authorized) {
            addLog("Push xabarnomasi foydalanuvchi tomonidan tasdiqlandi")
            addLog("SecureMFA + SENTINEL X to'liq autentifikatsiyasi tasdiqlandi")
        }
        handlePolicyOutcome(outcome)
    }

    private fun handlePolicyOutcome(outcome: AuthenticationTransactionManager.PolicyProgressionOutcome) {
        when (outcome) {
            is AuthenticationTransactionManager.PolicyProgressionOutcome.Expired -> {
                handleExpiredTransaction(outcome.transaction)
            }

            is AuthenticationTransactionManager.PolicyProgressionOutcome.RequireMfa -> {
                _activeTransaction.value = outcome.transaction
                when (outcome.factor) {
                    MfaFactor.BIOMETRIC -> _authState.value = AuthState.BiometricPending
                    MfaFactor.OTP -> {
                        _authState.value = AuthState.OtpPending
                        triggerSimulatedSmsCode()
                    }
                    MfaFactor.PUSH -> _authState.value = AuthState.PushPending
                }
            }

            is AuthenticationTransactionManager.PolicyProgressionOutcome.Authorized -> {
                _activeTransaction.value = outcome.transaction
                _lastAuthorizedTransaction.value = outcome.transaction
                clearTransientSecretInputs()
                _authState.value = AuthState.Authorized
            }

            is AuthenticationTransactionManager.PolicyProgressionOutcome.FactorRejected -> {
                _activeTransaction.value = null
                _lastVerificationResult.value = null
                clearTransientSecretInputs()
                _authState.value = AuthState.MfaRejected(outcome.factor, outcome.message)
                addLog("${outcome.factor.name} bosqichi rad etildi. Tranzaksiya yopildi", isSuccess = false)
            }

            is AuthenticationTransactionManager.PolicyProgressionOutcome.Blocked -> {
                addLog("Autentifikatsiya siyosati blokladi: ${outcome.message}", isSuccess = false)
            }
        }
    }

    private fun triggerSimulatedSmsCode() {
        smsNotificationJob?.cancel()
        smsNotificationJob = viewModelScope.launch {
            delay(1000)
            if (_authState.value == AuthState.OtpPending) {
                _notificationMessage.value = "TASDIQLASH KODI: 554433\nSecureMFA tizimiga kirish uchun parolingiz."
            }
        }
    }

    /**
     * Checks active pending transaction TTL and transitions cleanly to [AuthState.TransactionExpired]
     * if expired.
     */
    fun checkTransactionExpiry(): Boolean {
        val tx = _activeTransaction.value ?: return false
        if (tx.transactionStatus == TransactionStatus.AUTHORIZED) return false
        if (tx.isExpired(clock())) {
            handleExpiredTransaction(tx.copy(transactionStatus = TransactionStatus.EXPIRED))
            return true
        }
        return false
    }

    private fun handleExpiredTransaction(expiredTx: AuthenticationTransaction) {
        _activeTransaction.value = null
        _lastVerificationResult.value = null
        clearTransientSecretInputs()
        _authState.value = AuthState.TransactionExpired(expiredTx.transactionId)
        addLog("Autentifikatsiya tranzaksiyasi muddati tugadi (${expiredTx.transactionId})", isSuccess = false)
    }

    /**
     * Safely cancels the active authentication transaction and clears pending state.
     */
    fun cancelAuthentication() {
        loginJob?.cancel()
        smsNotificationJob?.cancel()
        val cancelled = transactionManager.cancelTransaction(_activeTransaction.value)
        _activeTransaction.value = null
        _lastVerificationResult.value = null
        clearTransientSecretInputs()
        _authState.value = AuthState.AuthenticationCancelled
        addLog("Autentifikatsiya bekor qilindi${cancelled?.let { " (${it.transactionId})" }.orEmpty()}", isSuccess = false)
    }

    /**
     * Returns from terminal failure/cancel/expiry screens cleanly to Login without retaining old transactions.
     */
    fun returnToLogin() {
        loginJob?.cancel()
        smsNotificationJob?.cancel()
        _activeTransaction.value = null
        _lastVerificationResult.value = null
        clearTransientSecretInputs()
        _authState.value = AuthState.LoggedOut
    }

    /** Opens isolated Presentation Demo showcase without creating any real transaction. */
    fun openDemoShowcase() {
        _loginError.value = null
        _authState.value = AuthState.DemoShowcase
    }

    fun closeDemoShowcase() {
        if (_authState.value == AuthState.DemoShowcase) {
            _authState.value = AuthState.LoggedOut
        }
    }

    // Dashboard actions preserved intact
    fun removeDevice(deviceId: String, deviceModel: String) {
        _trustedDevices.update { list ->
            list.filter { it.id != deviceId }
        }
        addLog("$deviceModel qurilmasi ishonchli ro'yxatdan o'chirildi", isSuccess = true)
    }

    fun changeTab(tab: DashboardTab) {
        _activeTab.value = tab
    }

    fun togglePermission(id: String) {
        _securityPermissions.update { list ->
            list.map { p ->
                if (p.id == id) {
                    val nextState = !p.isGranted
                    if (id == "bio") {
                        _authPolicy.update { it.copy(isBiometricConfigured = nextState) }
                    } else if (id == "notif") {
                        _authPolicy.update { it.copy(requirePush = nextState) }
                    }
                    addLog("${p.name} ruxsati ${if (nextState) "faollashtirildi" else "o'chirildi"}", isSuccess = nextState)
                    p.copy(isGranted = nextState)
                } else {
                    p
                }
            }
        }
    }

    fun addMockDevice() {
        val models = listOf("MacBook Pro 14\"", "iPad Pro 12.9\"", "Google Pixel 8 Pro", "iPhone 15 Pro Max", "Xiaomi 14 Ultra")
        val chosen = models.random()
        val newId = clock().toString()
        _trustedDevices.update { it + TrustedDevice(newId, chosen, "Hozirgina faol") }
        addLog("Yangi qurilma xavfsiz bog'landi: $chosen", isSuccess = true)
    }

    fun runSecurityScan() {
        if (_isScanning.value) return
        viewModelScope.launch {
            _isScanning.value = true
            addLog("Tizimli xavfsizlik va shifrlash diagnostikasi boshlandi", isSuccess = true)
            delay(1500)
            _isScanning.value = false
            addLog("Loyihadagi barcha kriptografik algoritmlar va seanslar tekshirildi (XAVFSIZ)", isSuccess = true)
        }
    }

    fun updateProfileName(name: String) {
        if (name.isNotBlank()) {
            _profileName.value = name
            addLog("Foydalanuvchi taxallusi yangilandi: $name", isSuccess = true)
        }
    }

    private fun clearTransientSecretInputs() {
        loginPassword.value = ""
        loginPin.value = ""
        _otpInputCode.value = ""
        _loginError.value = null
        _otpError.value = null
        _notificationMessage.value = null
    }

    /**
     * Full logout resetting authorized session, pending transaction, inputs, and logs event.
     */
    fun logout() {
        loginJob?.cancel()
        smsNotificationJob?.cancel()
        loginEmail.value = ""
        clearTransientSecretInputs()
        _activeTransaction.value = null
        _lastAuthorizedTransaction.value = null
        _lastVerificationResult.value = null
        _activeTab.value = DashboardTab.HOME
        _authState.value = AuthState.LoggedOut
        addLog("Sessiya yopildi / Tizimdan chiqildi")
    }
}
