package com.example.sentinel.vision.ui

import android.app.Activity
import android.app.Application
import androidx.camera.core.ImageProxy
import androidx.camera.view.PreviewView
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.viewModelScope
import com.example.sentinel.authentication.SentinelVerificationResult
import com.example.sentinel.vision.camera.CameraPermissionHandler
import com.example.sentinel.vision.camera.CameraPermissionState
import com.example.sentinel.vision.camera.SentinelCameraManager
import com.example.sentinel.vision.detection.FaceLandmarkerAnalyzer
import com.example.sentinel.vision.model.AnalysisStatus
import com.example.sentinel.vision.model.VisionAnalysisResult
import com.example.sentinel.vision.util.VisionError
import com.example.sentinel.vision.util.VisionErrorHandler
import com.example.sentinel.vision.verification.SequentialVerificationEngine
import com.example.sentinel.vision.verification.VerificationFailureReason
import com.example.sentinel.vision.verification.VerificationState
import com.example.sentinel.vision.verification.VerificationStep
import com.example.sentinel.vision.verification.VerificationUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * ViewModel orchestrating SENTINEL X Real Vision Mode as a guided,
 * sequential 7-step verification wizard.
 *
 * Bridges CameraX frame streaming, MediaPipe Face Landmarker live-stream
 * inference, and [SequentialVerificationEngine] with strict thread safety
 * and stale-callback isolation.
 */
class SentinelVisionViewModel(application: Application) : AndroidViewModel(application) {

    private val cameraManager = SentinelCameraManager(application)
    private val faceAnalyzer = FaceLandmarkerAnalyzer(application)
    private val engine = SequentialVerificationEngine()
    private val engineLock = Any()

    private val _verificationState = MutableStateFlow(engine.currentState())
    val verificationState: StateFlow<VerificationUiState> = _verificationState.asStateFlow()

    private val _analysisResult = MutableStateFlow(VisionAnalysisResult())
    val analysisResult: StateFlow<VisionAnalysisResult> = _analysisResult.asStateFlow()

    private val _isModelLoaded = MutableStateFlow(false)
    val isModelLoaded: StateFlow<Boolean> = _isModelLoaded.asStateFlow()

    private val _permissionState = MutableStateFlow(CameraPermissionState.NOT_REQUESTED)
    val permissionState: StateFlow<CameraPermissionState> = _permissionState.asStateFlow()

    private val _isCameraBound = MutableStateFlow(false)
    val isCameraBound: StateFlow<Boolean> = _isCameraBound.asStateFlow()

    private val _isFrontCamera = MutableStateFlow(true)
    val isFrontCamera: StateFlow<Boolean> = _isFrontCamera.asStateFlow()

    private val _cameraUnavailableError = MutableStateFlow<String?>(null)
    val cameraUnavailableError: StateFlow<String?> = _cameraUnavailableError.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private var hasRequestedPermissionBefore = false
    private var boundTransactionId: String = ""
    private val cameraCallbackGate = CameraBindLifecycleGuard()
    @Volatile
    private var isBindingInProgress = false
    private var tickerJob: Job? = null

    init {
        val initialPerm = CameraPermissionHandler.resolvePermissionState(
            context = getApplication(),
            activity = null,
            hasRequestedBefore = false
        )
        _permissionState.value = initialPerm
        synchronized(engineLock) {
            engine.onPermissionChanged(initialPerm, System.currentTimeMillis())
            _verificationState.value = engine.resetSession(System.currentTimeMillis())
        }

        viewModelScope.launch {
            faceAnalyzer.latestResult.collect { result ->
                onAnalyzerResult(result)
            }
        }
    }

    /**
     * Checks current camera permission state and updates Step 1 state machine.
     */
    fun refreshPermissionState(activity: Activity?) {
        val state = CameraPermissionHandler.resolvePermissionState(
            context = getApplication(),
            activity = activity,
            hasRequestedBefore = hasRequestedPermissionBefore
        )
        _permissionState.value = state
        synchronized(engineLock) {
            _verificationState.value = engine.onPermissionChanged(state, System.currentTimeMillis())
        }
        ensureTickerRunning()
    }

    /**
     * Handles the runtime camera permission prompt outcome.
     */
    fun onPermissionPromptResult(granted: Boolean, activity: Activity?) {
        hasRequestedPermissionBefore = true
        val resolved = if (granted) {
            CameraPermissionState.GRANTED
        } else {
            CameraPermissionHandler.resolvePermissionState(
                context = getApplication(),
                activity = activity,
                hasRequestedBefore = true
            )
        }
        _permissionState.value = resolved
        if (granted) _errorMessage.value = null
        synchronized(engineLock) {
            _verificationState.value = engine.onPermissionChanged(resolved, System.currentTimeMillis())
        }
        ensureTickerRunning()
    }

    /**
     * Loads the MediaPipe Face Landmarker model asynchronously on [Dispatchers.IO].
     */
    fun initializeModel() {
        if (_isModelLoaded.value) return
        viewModelScope.launch(Dispatchers.IO) {
            val success = faceAnalyzer.initialize()
            _isModelLoaded.value = success
            val now = System.currentTimeMillis()
            synchronized(engineLock) {
                _verificationState.value = engine.onModelLoadChanged(
                    loaded = success,
                    failed = !success,
                    nowMs = now
                )
            }
            if (!success) {
                _errorMessage.value = faceAnalyzer.latestResult.value.errorMessage
                    ?: "Failed to initialize Face Landmarker model."
            }
        }
    }

    /**
     * Binds front-camera CameraX preview & frame analysis to [lifecycleOwner].
     */
    fun bindCamera(lifecycleOwner: LifecycleOwner, previewView: PreviewView) {
        if (_permissionState.value != CameraPermissionState.GRANTED) return
        if (_cameraUnavailableError.value != null) return
        if (_isCameraBound.value || isBindingInProgress) return

        val snapshot = synchronized(engineLock) { engine.currentState() }
        if (!CameraBindLifecycleGuard.isCameraDependentState(snapshot.state)) {
            return
        }

        val attemptGeneration = cameraCallbackGate.beginAttempt()
        val expectedSessionId = snapshot.sessionId
        isBindingInProgress = true

        cameraManager.startCamera(
            lifecycleOwner = lifecycleOwner,
            previewView = previewView,
            onFrame = { imageProxy -> onCameraFrame(imageProxy) },
            onCameraReady = { front ->
                handleAsyncCameraReady(attemptGeneration, expectedSessionId, front)
            },
            onError = { throwable ->
                handleAsyncCameraError(attemptGeneration, expectedSessionId, throwable)
            }
        )
    }

    internal fun handleAsyncCameraReady(
        attemptGeneration: Long,
        expectedSessionId: Long,
        front: Boolean
    ): Boolean {
        val accepted = synchronized(engineLock) {
            val cur = engine.currentState()
            if (!cameraCallbackGate.shouldAcceptCallback(
                    attemptGeneration = attemptGeneration,
                    expectedSessionId = expectedSessionId,
                    currentState = cur,
                    permissionState = _permissionState.value
                )
            ) {
                isBindingInProgress = false
                _isCameraBound.value = false
                false
            } else {
                isBindingInProgress = false
                _isFrontCamera.value = front
                _isCameraBound.value = true
                _cameraUnavailableError.value = null
                _verificationState.value = engine.onCameraBound(System.currentTimeMillis())
                true
            }
        }
        if (!accepted) {
            // Delayed callback arrived after cancellation, release, or session completion: release camera safely
            cameraManager.stopCamera()
            return false
        }
        ensureTickerRunning()
        return true
    }

    internal fun handleAsyncCameraError(
        attemptGeneration: Long,
        expectedSessionId: Long,
        throwable: Throwable
    ): Boolean {
        val shouldReport = synchronized(engineLock) {
            val cur = engine.currentState()
            isBindingInProgress = false
            cameraCallbackGate.shouldAcceptCallback(
                attemptGeneration = attemptGeneration,
                expectedSessionId = expectedSessionId,
                currentState = cur,
                permissionState = _permissionState.value
            )
        }
        if (!shouldReport) return false
        handleCameraFailure(throwable)
        return true
    }

    private fun onCameraFrame(imageProxy: ImageProxy) {
        val now = System.currentTimeMillis()
        val currentSessionId: Long
        val shouldRunLandmarker: Boolean

        synchronized(engineLock) {
            val updated = engine.onCameraStreamFrameReceived(now)
            _verificationState.value = updated
            currentSessionId = updated.sessionId
            shouldRunLandmarker = _isModelLoaded.value && (
                updated.state == VerificationState.FACE_DETECTION ||
                    updated.state == VerificationState.EYE_BLINK ||
                    updated.state == VerificationState.HEAD_MOVEMENT ||
                    updated.state == VerificationState.MOUTH_MOVEMENT ||
                    updated.state == VerificationState.FACIAL_SIGNAL_ANALYSIS
                )
        }

        if (shouldRunLandmarker) {
            faceAnalyzer.analyzeFrame(imageProxy, sessionId = currentSessionId)
        }
    }

    private fun onAnalyzerResult(result: VisionAnalysisResult) {
        if (result.analysisStatus == AnalysisStatus.ERROR) {
            _analysisResult.value = result
            return
        }
        val now = System.currentTimeMillis()
        synchronized(engineLock) {
            if (result.sessionId != engine.currentState().sessionId) {
                return
            }
            _analysisResult.value = result
            val next = engine.onVisionResult(
                result = result,
                nowMs = now,
                frameSessionId = result.sessionId
            )
            _verificationState.value = next

            if (next.state == VerificationState.VERIFICATION_SUMMARY) {
                stopCameraStreamOnCompletion()
            }
        }
    }

    private fun stopCameraStreamOnCompletion() {
        cameraCallbackGate.invalidatePending()
        tickerJob?.cancel()
        tickerJob = null
        isBindingInProgress = false
        _isCameraBound.value = false
        faceAnalyzer.resetTemporalState()
        cameraManager.stopCamera()
    }

    private fun handleCameraFailure(throwable: Throwable) {
        _isCameraBound.value = false
        when (val err = VisionErrorHandler.handleError(throwable)) {
            is VisionError.CameraUnavailable -> {
                _cameraUnavailableError.value = err.userMessage
                synchronized(engineLock) {
                    _verificationState.value = engine.onCameraUnavailable()
                }
            }
            is VisionError.PermissionDenied -> {
                _permissionState.value = CameraPermissionState.DENIED_CAN_RETRY
                _errorMessage.value = err.userMessage
                synchronized(engineLock) {
                    _verificationState.value = engine.onPermissionChanged(
                        CameraPermissionState.DENIED_CAN_RETRY,
                        System.currentTimeMillis()
                    )
                }
            }
            else -> {
                _cameraUnavailableError.value = err.userMessage
                _errorMessage.value = err.userMessage
                synchronized(engineLock) {
                    _verificationState.value = engine.onCameraUnavailable()
                }
            }
        }
    }

    /**
     * Retries the failed or active step cleanly, resetting temporal measurements.
     */
    fun retryCurrentOrFailedStep() {
        _cameraUnavailableError.value = null
        _errorMessage.value = null
        faceAnalyzer.resetTemporalState()
        _analysisResult.value = VisionAnalysisResult(timestampMs = System.currentTimeMillis())
        val now = System.currentTimeMillis()
        var restartedCameraInit = false
        synchronized(engineLock) {
            val retried = engine.retryFailedOrCurrentStep(now)
            _verificationState.value = if (
                retried.currentStep == VerificationStep.CAMERA_INIT && _isModelLoaded.value
            ) {
                engine.onModelLoadChanged(
                    loaded = true,
                    failed = false,
                    nowMs = now
                )
            } else {
                retried
            }
            restartedCameraInit =
                _verificationState.value.currentStep == VerificationStep.CAMERA_INIT
        }
        if (restartedCameraInit) {
            cameraCallbackGate.invalidatePending()
            isBindingInProgress = false
            _isCameraBound.value = false
            cameraManager.stopCamera()
            if (!_isModelLoaded.value) {
                initializeModel()
            }
        }
        ensureTickerRunning()
    }

    /**
     * Restarts the full 7-step sequential verification from Step 1.
     */
    fun restartVerification() {
        cameraCallbackGate.invalidatePending()
        _cameraUnavailableError.value = null
        _errorMessage.value = null
        isBindingInProgress = false
        _isCameraBound.value = false
        faceAnalyzer.resetTemporalState()
        cameraManager.stopCamera()
        _analysisResult.value = VisionAnalysisResult(timestampMs = System.currentTimeMillis())

        val now = System.currentTimeMillis()
        synchronized(engineLock) {
            _verificationState.value = engine.resetSession(now)
            if (_isModelLoaded.value) {
                _verificationState.value = engine.onModelLoadChanged(
                    loaded = true,
                    failed = false,
                    nowMs = now
                )
            }
        }
        ensureTickerRunning()
    }

    /**
     * Releases camera resources cleanly on lifecycle stop or mode switch.
     * Marks active steps 2-6 interrupted so stale callbacks never advance on resume.
     */
    fun releaseCamera(markInterrupted: Boolean = true) {
        cameraCallbackGate.invalidatePending()
        tickerJob?.cancel()
        tickerJob = null
        isBindingInProgress = false
        _isCameraBound.value = false
        faceAnalyzer.resetTemporalState()
        cameraManager.stopCamera()
        _analysisResult.value = VisionAnalysisResult(
            timestampMs = System.currentTimeMillis(),
            analysisStatus = AnalysisStatus.PAUSED
        )
        if (markInterrupted) {
            synchronized(engineLock) {
                _verificationState.value = engine.onCameraInterrupted()
            }
        }
    }

    /**
     * Binds this vision session to a SecureMFA [transactionId]. Switching to a new
     * transaction ID automatically starts a clean verification session so previous
     * session state cannot leak across transactions.
     */
    fun bindTransaction(transactionId: String) {
        if (transactionId.isBlank()) return
        val curState = _verificationState.value.state
        val needsReset = transactionId != boundTransactionId ||
            curState == VerificationState.FAILED ||
            curState == VerificationState.MFA_CONTINUATION
        if (!needsReset) return
        boundTransactionId = transactionId
        restartVerification()
    }

    /**
     * Confirms Step 7 completed and emits a structured [SentinelVerificationResult]
     * bound to the active transaction ONLY if all checks passed.
     */
    fun confirmContinueToMfa(onAllowed: (SentinelVerificationResult) -> Unit) {
        val now = System.currentTimeMillis()
        val result: SentinelVerificationResult? = synchronized(engineLock) {
            val next = engine.proceedToMfaContinuation()
            _verificationState.value = next
            if (next.state == VerificationState.MFA_CONTINUATION && boundTransactionId.isNotBlank()) {
                engine.buildVerificationResult(
                    transactionId = boundTransactionId,
                    nowMs = now
                )
            } else {
                null
            }
        }
        if (result != null) {
            releaseCamera(markInterrupted = false)
            onAllowed(result)
        }
    }

    /**
     * Emits a failed [SentinelVerificationResult] when verification cannot proceed so the
     * SecureMFA policy engine can record the failure, block unsafe progression, or offer recovery.
     */
    fun submitFailureResult(onResult: (SentinelVerificationResult) -> Unit) {
        val now = System.currentTimeMillis()
        val txId = boundTransactionId.ifBlank { return }
        val result = synchronized(engineLock) {
            val built = engine.buildVerificationResult(transactionId = txId, nowMs = now)
            val fallbackReason = if (built.failureReason != VerificationFailureReason.NONE) {
                built.failureReason
            } else if (_cameraUnavailableError.value != null) {
                VerificationFailureReason.CAMERA_UNAVAILABLE
            } else {
                VerificationFailureReason.STEP_TIMEOUT
            }
            built.copy(passed = false, failureReason = fallbackReason)
        }
        releaseCamera(markInterrupted = false)
        onResult(result)
    }

    fun clearError() {
        _errorMessage.value = null
    }

    private fun ensureTickerRunning() {
        if (tickerJob?.isActive == true) return
        tickerJob = viewModelScope.launch {
            while (true) {
                delay(250L)
                val next = synchronized(engineLock) {
                    val updated = engine.onTick(System.currentTimeMillis())
                    _verificationState.value = updated
                    updated
                }
                if (next.state == VerificationState.FAILED ||
                    next.state == VerificationState.VERIFICATION_SUMMARY ||
                    next.state == VerificationState.MFA_CONTINUATION
                ) {
                    break
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        cameraCallbackGate.invalidatePending()
        tickerJob?.cancel()
        cameraManager.shutdown()
        faceAnalyzer.close()
    }
}

/**
 * Thread-safe generation gate preventing delayed async CameraX callbacks from marking
 * the camera as bound or mutating state after cancellation, release, session reset,
 * or completion of camera-dependent steps.
 */
internal class CameraBindLifecycleGuard {
    private val lock = Any()
    private var generation: Long = 0L
    private var activeAttemptGeneration: Long? = null

    fun beginAttempt(): Long = synchronized(lock) {
        val next = ++generation
        activeAttemptGeneration = next
        next
    }

    fun invalidatePending(): Long = synchronized(lock) {
        activeAttemptGeneration = null
        ++generation
    }

    fun shouldAcceptCallback(
        attemptGeneration: Long,
        expectedSessionId: Long,
        currentState: VerificationUiState,
        permissionState: CameraPermissionState
    ): Boolean = synchronized(lock) {
        val active = activeAttemptGeneration ?: return false
        if (attemptGeneration != active) return false
        if (currentState.sessionId != expectedSessionId) return false
        if (permissionState != CameraPermissionState.GRANTED) return false
        isCameraDependentState(currentState.state)
    }

    companion object {
        fun isCameraDependentState(state: VerificationState): Boolean = when (state) {
            VerificationState.CAMERA_INITIALIZING,
            VerificationState.FACE_DETECTION,
            VerificationState.EYE_BLINK,
            VerificationState.HEAD_MOVEMENT,
            VerificationState.MOUTH_MOVEMENT,
            VerificationState.FACIAL_SIGNAL_ANALYSIS -> true
            VerificationState.CAMERA_PERMISSION,
            VerificationState.VERIFICATION_SUMMARY,
            VerificationState.MFA_CONTINUATION,
            VerificationState.FAILED -> false
        }
    }
}
