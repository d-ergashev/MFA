package com.example.sentinel

import com.example.AuthState
import com.example.MfaViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Integration tests ensuring SENTINEL X login entry integrates cleanly
 * without breaking existing Traditional MFA state transitions.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MfaViewModelIntegrationTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `initial state is LoggedOut`() {
        val vm = MfaViewModel()
        assertEquals(AuthState.LoggedOut, vm.authState.value)
    }

    @Test
    fun `startSentinelFlow transitions to SentinelPending and return restores LoggedOut`() {
        val vm = MfaViewModel()
        val initialLogCount = vm.securityLogs.value.size

        vm.startSentinelFlow()
        assertEquals(AuthState.SentinelPending, vm.authState.value)
        assertEquals(initialLogCount + 1, vm.securityLogs.value.size)

        vm.returnFromSentinelToLogin()
        assertEquals(AuthState.LoggedOut, vm.authState.value)
    }

    @Test
    fun `invalid login sets error and preserves LoggedOut`() = runTest {
        val vm = MfaViewModel()
        vm.loginEmail.value = "wrong@mfa.uz"
        vm.loginPassword.value = "bad"
        vm.loginPin.value = "0000"

        vm.processLogin()
        advanceUntilIdle()

        assertEquals(AuthState.LoggedOut, vm.authState.value)
        assertNotNull(vm.loginError.value)
    }

    @Test
    fun `full Traditional MFA login through Authorized and push rejection recovery work`() = runTest {
        val vm = MfaViewModel()
        vm.loginEmail.value = "demo@mfa.uz"
        vm.loginPassword.value = "password123"
        vm.loginPin.value = "1234"

        vm.processLogin()
        advanceTimeBy(2100)
        assertNull(vm.loginError.value)
        assertEquals(AuthState.BiometricPending, vm.authState.value)

        // Biometric rejection stays on BiometricPending
        vm.authenticateBiometrics(success = false)
        assertEquals(AuthState.BiometricPending, vm.authState.value)

        // Biometric success advances to OtpPending and delivers simulated SMS
        vm.authenticateBiometrics(success = true)
        assertEquals(AuthState.OtpPending, vm.authState.value)
        advanceTimeBy(1100)
        assertNotNull(vm.notificationMessage.value)

        // Invalid OTP fails safely
        vm.onOtpCodeChange("000000")
        vm.verifyOtp()
        assertNotNull(vm.otpError.value)
        assertEquals(AuthState.OtpPending, vm.authState.value)

        // Valid OTP advances to PushPending
        vm.onOtpCodeChange("554433")
        vm.verifyOtp()
        assertEquals(AuthState.PushPending, vm.authState.value)

        // Push rejection resets back to LoggedOut (recovery)
        vm.handlePushResponse(approved = false)
        assertEquals(AuthState.LoggedOut, vm.authState.value)

        // Complete full second login pass through Authorized and verify logout
        vm.loginEmail.value = "demo@mfa.uz"
        vm.loginPassword.value = "password123"
        vm.loginPin.value = "1234"
        vm.processLogin()
        advanceTimeBy(2100)
        vm.authenticateBiometrics(success = true)
        vm.onOtpCodeChange("554433")
        vm.verifyOtp()
        vm.handlePushResponse(approved = true)
        assertEquals(AuthState.Authorized, vm.authState.value)

        vm.logout()
        assertEquals(AuthState.LoggedOut, vm.authState.value)
        assertTrue(vm.otpInputCode.value.isEmpty())
    }
}
