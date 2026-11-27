package com.example.sentinel.vision.ui

import com.example.sentinel.vision.camera.CameraPermissionState
import com.example.sentinel.vision.verification.SequentialVerificationEngine
import com.example.sentinel.vision.verification.VerificationState
import com.example.sentinel.vision.verification.VerificationUiState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests verifying [CameraBindLifecycleGuard] prevents delayed async CameraX
 * callbacks from mutating state or binding the camera after cancellation, release,
 * session reset, or completion of camera-dependent steps.
 */
class SentinelVisionCameraLifecycleTest {

    @Test
    fun `delayed callback rejected after cancellation or releaseCamera invalidates attempt`() {
        val guard = CameraBindLifecycleGuard()
        val engine = SequentialVerificationEngine()
        val initial = engine.resetSession(0L).let {
            engine.onPermissionChanged(CameraPermissionState.GRANTED, 10L)
        }

        val attemptGen = guard.beginAttempt()
        assertTrue(
            guard.shouldAcceptCallback(
                attemptGeneration = attemptGen,
                expectedSessionId = initial.sessionId,
                currentState = initial,
                permissionState = CameraPermissionState.GRANTED
            )
        )

        // Simulate user cancelling / leaving screen before async camera callback fires
        guard.invalidatePending()
        assertFalse(
            guard.shouldAcceptCallback(
                attemptGeneration = attemptGen,
                expectedSessionId = initial.sessionId,
                currentState = initial,
                permissionState = CameraPermissionState.GRANTED
            )
        )
    }

    @Test
    fun `delayed callback rejected once verification moves past camera-dependent steps or fails`() {
        val guard = CameraBindLifecycleGuard()
        val attemptGen = guard.beginAttempt()

        listOf(
            VerificationState.VERIFICATION_SUMMARY,
            VerificationState.MFA_CONTINUATION,
            VerificationState.FAILED,
            VerificationState.CAMERA_PERMISSION
        ).forEach { nonCameraState ->
            val state = VerificationUiState(state = nonCameraState, sessionId = 1L)
            assertFalse(
                "Delayed camera callback must be rejected in $nonCameraState",
                guard.shouldAcceptCallback(
                    attemptGeneration = attemptGen,
                    expectedSessionId = 1L,
                    currentState = state,
                    permissionState = CameraPermissionState.GRANTED
                )
            )
        }
    }

    @Test
    fun `delayed callback rejected when sessionId changes or permission is revoked`() {
        val guard = CameraBindLifecycleGuard()
        val attemptGen = guard.beginAttempt()
        val activeState = VerificationUiState(
            state = VerificationState.CAMERA_INITIALIZING,
            sessionId = 2L
        )

        // Stale sessionId from older attempt
        assertFalse(
            guard.shouldAcceptCallback(
                attemptGeneration = attemptGen,
                expectedSessionId = 1L,
                currentState = activeState,
                permissionState = CameraPermissionState.GRANTED
            )
        )

        // Permission revoked in Settings before async callback arrives
        assertFalse(
            guard.shouldAcceptCallback(
                attemptGeneration = attemptGen,
                expectedSessionId = 2L,
                currentState = activeState,
                permissionState = CameraPermissionState.DENIED_CAN_RETRY
            )
        )

        // Matching attempt, session, granted permission, and camera state succeeds
        assertTrue(
            guard.shouldAcceptCallback(
                attemptGeneration = attemptGen,
                expectedSessionId = 2L,
                currentState = activeState,
                permissionState = CameraPermissionState.GRANTED
            )
        )
    }
}
