package com.example.sentinel.vision.ui

import android.app.Activity
import android.app.Application
import androidx.camera.core.ImageProxy
import androidx.camera.view.PreviewView
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.viewModelScope
import com.example.sentinel.vision.camera.CameraPermissionHandler
import com.example.sentinel.vision.camera.CameraPermissionState
import com.example.sentinel.vision.camera.SentinelCameraManager
import com.example.sentinel.vision.detection.FaceLandmarkerAnalyzer
import com.example.sentinel.vision.model.AnalysisStatus
import com.example.sentinel.vision.model.VisionAnalysisResult
import com.example.sentinel.vision.util.VisionError
import com.example.sentinel.vision.util.VisionErrorHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * ViewModel for SENTINEL X Real Vision Mode.
 *
 * Coordinates CameraX lifecycle binding, runtime camera permission state,
 * MediaPipe Face Landmarker model loading, and live-stream inference results.
 * Completely isolated from Demo Mode state.
 */
class SentinelVisionViewModel(application: Application) : AndroidViewModel(application) {

    private val cameraManager = SentinelCameraManager(application)
    private val faceAnalyzer = FaceLandmarkerAnalyzer(application)

    private val _analysisResult = MutableStateFlow(VisionAnalysisResult())
    val analysisResult: StateFlow<VisionAnalysisResult> = _analysisResult.asStateFlow()

    private val _isAnalyzing = MutableStateFlow(false)
    val isAnalyzing: StateFlow<Boolean> = _isAnalyzing.asStateFlow()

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
    @Volatile
    private var isBindingInProgress = false

    init {
        refreshPermissionState(activity = null)
        viewModelScope.launch {
            faceAnalyzer.latestResult.collect { result ->
                if (_isAnalyzing.value || result.analysisStatus == AnalysisStatus.ERROR) {
                    _analysisResult.value = result
                }
            }
        }
    }

    /**
     * Checks current camera permission state, resolving permanent denial if applicable.
     */
    fun refreshPermissionState(activity: Activity?) {
        val state = CameraPermissionHandler.resolvePermissionState(
            context = getApplication(),
            activity = activity,
            hasRequestedBefore = hasRequestedPermissionBefore
        )
        _permissionState.value = state
        if (state == CameraPermissionState.GRANTED &&
            _analysisResult.value.analysisStatus == AnalysisStatus.PERMISSION_REQUIRED
        ) {
            _analysisResult.value = _analysisResult.value.copy(
                analysisStatus = AnalysisStatus.IDLE,
                errorMessage = null
            )
        }
    }

    /**
     * Handles result from the Android runtime camera permission launcher.
     */
    fun onPermissionPromptResult(granted: Boolean, activity: Activity?) {
        hasRequestedPermissionBefore = true
        if (granted) {
            _permissionState.value = CameraPermissionState.GRANTED
            _errorMessage.value = null
            if (_analysisResult.value.analysisStatus == AnalysisStatus.PERMISSION_REQUIRED) {
                _analysisResult.value = _analysisResult.value.copy(
                    analysisStatus = AnalysisStatus.IDLE,
                    errorMessage = null
                )
            }
        } else {
            _permissionState.value = CameraPermissionHandler.resolvePermissionState(
                context = getApplication(),
                activity = activity,
                hasRequestedBefore = true
            )
            _analysisResult.value = VisionAnalysisResult(
                timestampMs = System.currentTimeMillis(),
                analysisStatus = AnalysisStatus.PERMISSION_REQUIRED
            )
        }
    }

    /**
     * Initializes MediaPipe Face Landmarker asynchronously off the main thread.
     */
    fun initializeModel() {
        if (_isModelLoaded.value) return
        viewModelScope.launch(Dispatchers.IO) {
            _analysisResult.value = VisionAnalysisResult(
                timestampMs = System.currentTimeMillis(),
                analysisStatus = AnalysisStatus.INITIALIZING
            )
            val success = faceAnalyzer.initialize()
            _isModelLoaded.value = success
            if (success) {
                _analysisResult.value = VisionAnalysisResult(
                    timestampMs = System.currentTimeMillis(),
                    analysisStatus = AnalysisStatus.IDLE
                )
            } else {
                val msg = faceAnalyzer.latestResult.value.errorMessage
                    ?: "Failed to initialize Face Landmarker model."
                _errorMessage.value = msg
                _analysisResult.value = VisionAnalysisResult(
                    timestampMs = System.currentTimeMillis(),
                    analysisStatus = AnalysisStatus.ERROR,
                    errorMessage = msg
                )
            }
        }
    }

    /**
     * Binds CameraX preview + image analysis to [lifecycleOwner].
     */
    fun bindCamera(lifecycleOwner: LifecycleOwner, previewView: PreviewView) {
        if (_permissionState.value != CameraPermissionState.GRANTED) return
        if (_cameraUnavailableError.value != null) return
        if (_isCameraBound.value || isBindingInProgress) return

        isBindingInProgress = true
        cameraManager.startCamera(
            lifecycleOwner = lifecycleOwner,
            previewView = previewView,
            onFrame = { imageProxy -> onCameraFrame(imageProxy) },
            onCameraReady = { front ->
                isBindingInProgress = false
                _isFrontCamera.value = front
                _isCameraBound.value = true
                _cameraUnavailableError.value = null
            },
            onError = { throwable ->
                isBindingInProgress = false
                handleCameraFailure(throwable)
            }
        )
    }

    private fun onCameraFrame(imageProxy: ImageProxy) {
        if (!_isAnalyzing.value || !_isModelLoaded.value) return
        faceAnalyzer.analyzeFrame(imageProxy)
    }

    private fun handleCameraFailure(throwable: Throwable) {
        _isCameraBound.value = false
        _isAnalyzing.value = false
        when (val err = VisionErrorHandler.handleError(throwable)) {
            is VisionError.CameraUnavailable -> {
                _cameraUnavailableError.value = err.userMessage
                _analysisResult.value = VisionAnalysisResult(
                    timestampMs = System.currentTimeMillis(),
                    analysisStatus = AnalysisStatus.CAMERA_UNAVAILABLE,
                    errorMessage = err.userMessage
                )
            }
            is VisionError.PermissionDenied -> {
                _permissionState.value = CameraPermissionState.DENIED_CAN_RETRY
                _errorMessage.value = err.userMessage
                _analysisResult.value = VisionAnalysisResult(
                    timestampMs = System.currentTimeMillis(),
                    analysisStatus = AnalysisStatus.PERMISSION_REQUIRED,
                    errorMessage = err.userMessage
                )
            }
            else -> {
                _cameraUnavailableError.value = err.userMessage
                _errorMessage.value = err.userMessage
                _analysisResult.value = VisionAnalysisResult(
                    timestampMs = System.currentTimeMillis(),
                    analysisStatus = AnalysisStatus.ERROR,
                    errorMessage = err.userMessage
                )
            }
        }
    }

    /**
     * Starts real-time MediaPipe Face Landmarker inference on camera frames.
     */
    fun startAnalysis() {
        if (_permissionState.value != CameraPermissionState.GRANTED) {
            _analysisResult.value = VisionAnalysisResult(
                timestampMs = System.currentTimeMillis(),
                analysisStatus = AnalysisStatus.PERMISSION_REQUIRED
            )
            return
        }
        if (_cameraUnavailableError.value != null) return
        if (!_isModelLoaded.value) {
            _errorMessage.value = "Face Landmarker model is still loading."
            return
        }

        faceAnalyzer.resetTemporalState()
        _errorMessage.value = null
        _isAnalyzing.value = true
        _analysisResult.value = _analysisResult.value.copy(
            analysisStatus = AnalysisStatus.ANALYZING,
            errorMessage = null
        )
    }

    /**
     * Pauses live inference while preserving camera preview binding.
     */
    fun stopAnalysis() {
        _isAnalyzing.value = false
        faceAnalyzer.resetTemporalState()
        _analysisResult.value = VisionAnalysisResult(
            timestampMs = System.currentTimeMillis(),
            analysisStatus = AnalysisStatus.PAUSED
        )
    }

    /**
     * Unbinds camera cleanly when leaving Real Vision Mode or stopping lifecycle.
     */
    fun releaseCamera() {
        isBindingInProgress = false
        _isAnalyzing.value = false
        _isCameraBound.value = false
        faceAnalyzer.resetTemporalState()
        cameraManager.stopCamera()
        if (_cameraUnavailableError.value == null &&
            _permissionState.value == CameraPermissionState.GRANTED
        ) {
            _analysisResult.value = VisionAnalysisResult(
                timestampMs = System.currentTimeMillis(),
                analysisStatus = AnalysisStatus.PAUSED
            )
        }
    }

    /**
     * Allows retrying camera detection if emulator virtual camera was toggled on.
     */
    fun retryCameraSetup() {
        _cameraUnavailableError.value = null
        _errorMessage.value = null
        _analysisResult.value = VisionAnalysisResult(
            timestampMs = System.currentTimeMillis(),
            analysisStatus = AnalysisStatus.IDLE
        )
    }

    /**
     * Clears the transient error snackbar.
     */
    fun clearError() {
        _errorMessage.value = null
    }

    override fun onCleared() {
        super.onCleared()
        cameraManager.shutdown()
        faceAnalyzer.close()
    }
}
