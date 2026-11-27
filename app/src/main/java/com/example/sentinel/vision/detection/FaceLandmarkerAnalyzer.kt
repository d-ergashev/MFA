package com.example.sentinel.vision.detection

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.SystemClock
import android.util.Log
import androidx.camera.core.ImageProxy
import com.example.sentinel.vision.model.AnalysisStatus
import com.example.sentinel.vision.model.FaceDetectionStatus
import com.example.sentinel.vision.model.NormalizedLandmark
import com.example.sentinel.vision.model.VisionAnalysisResult
import com.example.sentinel.vision.processing.VisionFrameProcessor
import com.example.sentinel.vision.util.VisionErrorHandler
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.framework.image.MPImage
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarkerResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

/**
 * Performs live-stream face landmark inference on CameraX frames using
 * MediaPipe Tasks Vision [FaceLandmarker] (`RunningMode.LIVE_STREAM`).
 *
 * Frame inference runs asynchronously on MediaPipe's internal worker while
 * callers retain full responsibility for closing [ImageProxy] in a `finally` block.
 * No raw frames or landmarks are persisted or uploaded externally.
 */
class FaceLandmarkerAnalyzer(
    private val context: Context,
    private val frameProcessor: VisionFrameProcessor = VisionFrameProcessor()
) {

    companion object {
        private const val TAG = "FaceLandmarkerAnalyzer"
        private const val MODEL_ASSET = "face_landmarker.task"
        private const val NUM_FACES = 2
        private const val MIN_CONFIDENCE = 0.5f
    }

    private data class InFlightFrameMeta(
        val startNanos: Long,
        val width: Int,
        val height: Int,
        val generation: Long,
        val sessionId: Long
    )

    private var faceLandmarker: FaceLandmarker? = null
    @Volatile
    private var isInitialized = false
    @Volatile
    private var isClosed = false
    @Volatile
    private var sessionGeneration = 0L

    private val landmarkerLock = Any()
    private val timestampLock = Any()
    private var lastFrameTimestampMs = 0L
    private val inFlightFrames = ConcurrentHashMap<Long, InFlightFrameMeta>()

    private val _latestResult = MutableStateFlow(VisionAnalysisResult())
    /** Latest processed analysis result emitted by MediaPipe live-stream callbacks. */
    val latestResult: StateFlow<VisionAnalysisResult> = _latestResult.asStateFlow()

    /**
     * Initializes MediaPipe [FaceLandmarker] in [RunningMode.LIVE_STREAM] mode.
     *
     * Must be invoked on a background thread (e.g. `Dispatchers.IO`).
     * Returns `true` if model initialization succeeded, `false` otherwise.
     */
    fun initialize(): Boolean = synchronized(landmarkerLock) {
        if (isInitialized && !isClosed) return true
        return try {
            isClosed = false
            val baseOptions = BaseOptions.builder()
                .setModelAssetPath(MODEL_ASSET)
                .build()

            val options = FaceLandmarker.FaceLandmarkerOptions.builder()
                .setBaseOptions(baseOptions)
                .setRunningMode(RunningMode.LIVE_STREAM)
                .setNumFaces(NUM_FACES)
                .setOutputFaceBlendshapes(true)
                .setOutputFacialTransformationMatrixes(true)
                .setMinFaceDetectionConfidence(MIN_CONFIDENCE)
                .setMinFacePresenceConfidence(MIN_CONFIDENCE)
                .setMinTrackingConfidence(MIN_CONFIDENCE)
                .setResultListener { result, inputImage ->
                    onLandmarkerResult(result, inputImage)
                }
                .setErrorListener { error ->
                    onLandmarkerError(error)
                }
                .build()

            faceLandmarker = FaceLandmarker.createFromOptions(context, options)
            isInitialized = true
            Log.i(TAG, "FaceLandmarker LIVE_STREAM initialized")
            true
        } catch (e: Exception) {
            isInitialized = false
            val mapped = VisionErrorHandler.handleError(e)
            _latestResult.value = VisionAnalysisResult(
                timestampMs = System.currentTimeMillis(),
                analysisStatus = AnalysisStatus.ERROR,
                errorMessage = mapped.userMessage
            )
            false
        }
    }

    /**
     * Converts a CameraX RGBA [ImageProxy] to an upright [Bitmap] and dispatches
     * asynchronous inference via [FaceLandmarker.detectAsync].
     *
     * Callers are responsible for closing [imageProxy] in a `finally` block.
     */
    fun analyzeFrame(imageProxy: ImageProxy, sessionId: Long = 0L) {
        if (isClosed || !isInitialized) return

        try {
            val rawBitmap = imageProxy.toBitmap()
            val rotationDegrees = imageProxy.imageInfo.rotationDegrees
            val uprightBitmap = rotateBitmapIfNeeded(rawBitmap, rotationDegrees)
            if (uprightBitmap !== rawBitmap) {
                rawBitmap.recycle()
            }

            val mpImage = BitmapImageBuilder(uprightBitmap).build()
            val frameTimestampMs = nextMonotonicTimestampMs()

            synchronized(landmarkerLock) {
                val landmarker = faceLandmarker
                if (isClosed || !isInitialized || landmarker == null) return

                // Trim stale entries if MediaPipe dropped frames internally
                if (inFlightFrames.size > 16) {
                    inFlightFrames.clear()
                }
                inFlightFrames[frameTimestampMs] = InFlightFrameMeta(
                    startNanos = System.nanoTime(),
                    width = uprightBitmap.width,
                    height = uprightBitmap.height,
                    generation = sessionGeneration,
                    sessionId = sessionId
                )

                landmarker.detectAsync(mpImage, frameTimestampMs)
            }
        } catch (e: Exception) {
            val mapped = VisionErrorHandler.handleError(e)
            _latestResult.value = VisionAnalysisResult(
                timestampMs = System.currentTimeMillis(),
                analysisStatus = AnalysisStatus.ERROR,
                errorMessage = mapped.userMessage
            )
        }
    }

    /**
     * Resets temporal frame smoothing state when analysis pauses or stops.
     */
    fun resetTemporalState() {
        sessionGeneration++
        frameProcessor.reset()
        inFlightFrames.clear()
    }

    /**
     * Releases MediaPipe resources cleanly.
     */
    fun close() = synchronized(landmarkerLock) {
        isClosed = true
        isInitialized = false
        inFlightFrames.clear()
        frameProcessor.reset()
        try {
            faceLandmarker?.close()
            faceLandmarker = null
            Log.i(TAG, "FaceLandmarker closed")
        } catch (e: Exception) {
            Log.e(TAG, "Error closing FaceLandmarker", e)
        }
    }

    private fun onLandmarkerResult(result: FaceLandmarkerResult, inputImage: MPImage) {
        if (isClosed) return

        val meta = inFlightFrames.remove(result.timestampMs()) ?: return
        if (meta.generation != sessionGeneration) return

        val elapsedMs = ((System.nanoTime() - meta.startNanos) / 1_000_000L).coerceAtLeast(1L)
        val frameWidth = meta.width
        val frameHeight = meta.height

        val rawVision = mapResultToVisionAnalysis(
            result = result,
            timestampMs = System.currentTimeMillis(),
            processingTimeMs = elapsedMs,
            frameWidth = frameWidth,
            frameHeight = frameHeight,
            sessionId = meta.sessionId
        )
        _latestResult.value = frameProcessor.process(rawVision)
    }

    private fun onLandmarkerError(error: RuntimeException) {
        if (isClosed) return
        val mapped = VisionErrorHandler.handleError(error)
        _latestResult.value = VisionAnalysisResult(
            timestampMs = System.currentTimeMillis(),
            detectionStatus = FaceDetectionStatus.ERROR,
            analysisStatus = AnalysisStatus.ERROR,
            errorMessage = mapped.userMessage
        )
    }

    private fun nextMonotonicTimestampMs(): Long = synchronized(timestampLock) {
        val now = SystemClock.uptimeMillis()
        val next = if (now <= lastFrameTimestampMs) lastFrameTimestampMs + 1 else now
        lastFrameTimestampMs = next
        next
    }

    private fun rotateBitmapIfNeeded(source: Bitmap, rotationDegrees: Int): Bitmap {
        if (rotationDegrees == 0) return source
        val matrix = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
        return Bitmap.createBitmap(
            source,
            0,
            0,
            source.width,
            source.height,
            matrix,
            true
        )
    }

    private fun mapResultToVisionAnalysis(
        result: FaceLandmarkerResult,
        timestampMs: Long,
        processingTimeMs: Long,
        frameWidth: Int,
        frameHeight: Int,
        sessionId: Long
    ): VisionAnalysisResult {
        val faceCount = result.faceLandmarks().size

        if (faceCount == 0) {
            return VisionAnalysisResult(
                timestampMs = timestampMs,
                faceDetected = false,
                faceCount = 0,
                detectionStatus = FaceDetectionStatus.NO_FACE_DETECTED,
                frameWidth = frameWidth,
                frameHeight = frameHeight,
                processingTimeMs = processingTimeMs,
                analysisStatus = AnalysisStatus.ANALYZING,
                sessionId = sessionId
            )
        }

        val mpLandmarks = result.faceLandmarks()[0]
        val landmarks = mpLandmarks.map { lm ->
            NormalizedLandmark(x = lm.x(), y = lm.y(), z = lm.z())
        }

        val blendshapes: Map<String, Float> = if (
            result.faceBlendshapes().isPresent &&
            result.faceBlendshapes().get().isNotEmpty()
        ) {
            result.faceBlendshapes().get()[0]
                .associate { cat -> cat.categoryName() to cat.score() }
        } else {
            emptyMap()
        }

        val transformationMatrix: FloatArray? = if (
            result.facialTransformationMatrixes().isPresent &&
            result.facialTransformationMatrixes().get().isNotEmpty()
        ) {
            result.facialTransformationMatrixes().get()[0]
        } else {
            null
        }

        val eyeMovement = FaceLandmarkMapper.estimateEyeMovement(landmarks, blendshapes)
        val lipMovement = FaceLandmarkMapper.estimateLipMovement(landmarks, blendshapes)
        val headPose = FaceLandmarkMapper.estimateHeadPose(landmarks, transformationMatrix)

        return VisionAnalysisResult(
            timestampMs = timestampMs,
            faceDetected = true,
            faceCount = faceCount,
            detectionStatus = if (faceCount == 1) {
                FaceDetectionStatus.FACE_DETECTED
            } else {
                FaceDetectionStatus.MULTIPLE_FACES_DETECTED
            },
            landmarks = landmarks,
            blendshapes = blendshapes,
            eyeMovement = eyeMovement,
            lipMovement = lipMovement,
            headPose = headPose,
            frameWidth = frameWidth,
            frameHeight = frameHeight,
            processingTimeMs = processingTimeMs,
            analysisStatus = AnalysisStatus.ANALYZING,
            sessionId = sessionId
        )
    }
}
