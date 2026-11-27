package com.example.sentinel.vision.ui

import android.Manifest
import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.example.sentinel.vision.camera.CameraPermissionState
import com.example.sentinel.vision.verification.VerificationState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

/**
 * Robolectric lifecycle tests exercising [SentinelVisionViewModel]'s asynchronous
 * camera ready/error handlers against delayed callbacks arriving after release or cancellation.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SentinelVisionViewModelRaceTest {

    @Test
    fun `delayed camera ready and error callbacks are rejected after releaseCamera`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.CAMERA)

        val vm = SentinelVisionViewModel(app)
        vm.refreshPermissionState(activity = null)
        assertEquals(CameraPermissionState.GRANTED, vm.permissionState.value)
        assertEquals(VerificationState.CAMERA_INITIALIZING, vm.verificationState.value.state)

        val sessionId = vm.verificationState.value.sessionId
        // Cancel / release before any delayed async camera callback completes
        vm.releaseCamera(markInterrupted = false)

        val readyAccepted = vm.handleAsyncCameraReady(
            attemptGeneration = 1L,
            expectedSessionId = sessionId,
            front = true
        )
        assertFalse(readyAccepted)
        assertFalse(vm.isCameraBound.value)

        val errorAccepted = vm.handleAsyncCameraError(
            attemptGeneration = 1L,
            expectedSessionId = sessionId,
            throwable = IllegalStateException("Delayed failure after release")
        )
        assertFalse(errorAccepted)
        assertEquals(null, vm.cameraUnavailableError.value)
    }
}
