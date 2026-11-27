package com.example.sentinel.vision.camera

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

/**
 * Represents runtime camera permission state including permanent denial.
 */
enum class CameraPermissionState {
    /** Initial state before user request or permission verification. */
    NOT_REQUESTED,
    /** CAMERA permission is granted. */
    GRANTED,
    /** Denied once; rationale can still be shown and system prompt can be requested again. */
    DENIED_CAN_RETRY,
    /** Denied with "Don't ask again" or OS-level block; user must open App Settings. */
    PERMANENTLY_DENIED
}

/**
 * Utility for checking camera permission status, resolving permanent denial,
 * and opening App Settings cleanly.
 */
object CameraPermissionHandler {

    /**
     * Checks whether the CAMERA permission is currently granted.
     */
    fun isCameraPermissionGranted(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * Resolves the appropriate [CameraPermissionState] after a permission prompt
     * returns or during lifecycle resume checks.
     */
    fun resolvePermissionState(
        context: Context,
        activity: Activity?,
        hasRequestedBefore: Boolean
    ): CameraPermissionState {
        if (isCameraPermissionGranted(context)) {
            return CameraPermissionState.GRANTED
        }
        if (!hasRequestedBefore) {
            return CameraPermissionState.NOT_REQUESTED
        }
        val canShowRationale = activity != null &&
            ActivityCompat.shouldShowRequestPermissionRationale(
                activity,
                Manifest.permission.CAMERA
            )
        return if (canShowRationale) {
            CameraPermissionState.DENIED_CAN_RETRY
        } else {
            CameraPermissionState.PERMANENTLY_DENIED
        }
    }

    /**
     * Opens this application's system Settings page so the user can manually
     * grant Camera permission after permanent denial.
     */
    fun openAppSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
