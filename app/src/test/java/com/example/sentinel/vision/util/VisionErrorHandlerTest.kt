package com.example.sentinel.vision.util

import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Unit tests for [VisionErrorHandler].
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VisionErrorHandlerTest {

    @Test
    fun `CameraUnavailableException maps to CameraUnavailable`() {
        val err = VisionErrorHandler.handleError(
            CameraUnavailableException("No camera on emulator")
        )
        assertTrue(err is VisionError.CameraUnavailable)
    }

    @Test
    fun `SecurityException maps to PermissionDenied`() {
        val err = VisionErrorHandler.handleError(
            SecurityException("Missing permission")
        )
        assertTrue(err is VisionError.PermissionDenied)
    }

    @Test
    fun `Missing model asset maps to ModelLoadError`() {
        val err = VisionErrorHandler.handleError(
            IllegalStateException("Unable to load face_landmarker.task asset")
        )
        assertTrue(err is VisionError.ModelLoadError)
    }

    @Test
    fun `Generic exception maps to ProcessingError`() {
        val err = VisionErrorHandler.handleError(
            RuntimeException("Unexpected buffer failure")
        )
        assertTrue(err is VisionError.ProcessingError)
    }
}
