package com.example.sentinel.vision.camera

import android.content.Context
import android.util.Log
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.example.sentinel.vision.util.CameraUnavailableException
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Manages CameraX lifecycle, front-camera preview binding, and frame dispatch.
 *
 * Enforces [CameraSelector.DEFAULT_FRONT_CAMERA] strictly and never silently
 * substitutes a rear camera when the front camera is unavailable.
 *
 * Uses [ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST] with
 * [ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888] and guarantees [ImageProxy.close]
 * in a `finally` block on every frame.
 */
class SentinelCameraManager(private val context: Context) {

    companion object {
        private const val TAG = "SentinelCameraManager"
    }

    private var cameraProvider: ProcessCameraProvider? = null
    private val analysisExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    @Volatile
    private var isBound = false

    /**
     * Binds front-camera [Preview] and [ImageAnalysis] use cases to [lifecycleOwner].
     *
     * @param lifecycleOwner Activity or composable lifecycle owner.
     * @param previewView Target [PreviewView] for camera display.
     * @param onFrame Background-thread callback for each frame. Guaranteed to close [ImageProxy].
     * @param onCameraReady Invoked once binding succeeds with `isFrontCamera = true`.
     * @param onError Invoked if front camera is missing or binding fails.
     */
    fun startCamera(
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        onFrame: (ImageProxy) -> Unit,
        onCameraReady: (isFrontCamera: Boolean) -> Unit,
        onError: (Throwable) -> Unit
    ) {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        cameraProviderFuture.addListener({
            try {
                val provider = cameraProviderFuture.get()
                cameraProvider = provider

                if (!provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)) {
                    isBound = false
                    onError(
                        CameraUnavailableException(
                            "Front camera hardware is unavailable on this device or emulator."
                        )
                    )
                    return@addListener
                }

                val resolutionSelector = ResolutionSelector.Builder()
                    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                    .build()

                val preview = Preview.Builder()
                    .setResolutionSelector(resolutionSelector)
                    .build()
                    .also { it.surfaceProvider = previewView.surfaceProvider }

                val imageAnalysis = ImageAnalysis.Builder()
                    .setResolutionSelector(resolutionSelector)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                    .build()
                    .also { analysis ->
                        analysis.setAnalyzer(analysisExecutor) { imageProxy ->
                            try {
                                onFrame(imageProxy)
                            } finally {
                                imageProxy.close()
                            }
                        }
                    }

                provider.unbindAll()
                provider.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_FRONT_CAMERA,
                    preview,
                    imageAnalysis
                )
                isBound = true
                Log.i(TAG, "Front camera bound successfully")
                onCameraReady(true)
            } catch (e: Exception) {
                isBound = false
                Log.e(TAG, "Front camera binding failed", e)
                onError(e)
            }
        }, ContextCompat.getMainExecutor(context))
    }

    /**
     * Unbinds all CameraX use cases cleanly.
     */
    fun stopCamera() {
        try {
            cameraProvider?.unbindAll()
            isBound = false
            Log.i(TAG, "Camera unbound")
        } catch (e: Exception) {
            Log.e(TAG, "Error stopping camera", e)
        }
    }

    /**
     * Unbinds camera and shuts down the background analysis executor.
     */
    fun shutdown() {
        stopCamera()
        if (!analysisExecutor.isShutdown) {
            analysisExecutor.shutdown()
        }
    }

    /** Whether CameraX is currently bound to a lifecycle. */
    fun isCameraBound(): Boolean = isBound
}
