package com.loca.app.core.location

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.loca.app.core.preferences.LocaPreferences
import com.loca.app.core.security.SecureTokenStorage
import com.loca.app.feature.home.RealLocationHelper

/**
 * Phase 3: Reboot and Application Update Recovery.
 * Restores eligible background location sharing after device restart or app update
 * in strict compliance with Android background service restrictions.
 * Validates authentication, sharing consent, and runtime permissions before restarting.
 */
class LocaBootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        Log.i(TAG, "LocaBootReceiver received action: $action")

        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED &&
            action != "android.intent.action.QUICKBOOT_POWERON"
        ) {
            return
        }

        // 1. Verify Authentication
        val tokenStorage = SecureTokenStorage(context)
        val token = tokenStorage.getAccessToken()
        if (token.isNullOrBlank()) {
            Log.i(TAG, "Automatic recovery skipped: User is not authenticated")
            return
        }

        // 2. Verify Explicit User Consent for Sharing
        val preferences = LocaPreferences(context)
        if (!preferences.isSharingLocation) {
            Log.i(TAG, "Automatic recovery skipped: User explicitly disabled location sharing")
            return
        }

        // 3. Verify Hardware and Runtime Location Permissions
        if (!RealLocationHelper.hasLocationPermission(context)) {
            Log.w(TAG, "Automatic recovery skipped: Location permissions not granted")
            return
        }

        // 4. Restart Foreground Tracking Service if enabled
        try {
            Log.i(TAG, "Pre-conditions met. Restoring LocaLocationService after reboot/update...")
            LocaLocationService.start(context)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to restore LocaLocationService after boot: ${e.message}")
        }

        // 5. Restart Background Accident Monitoring Service if enabled
        if (preferences.isAccidentProtectionEnabled) {
            try {
                Log.i(TAG, "Restoring LocaSafetyMonitoringService after reboot/update...")
                com.loca.app.core.sensor.LocaSafetyMonitoringService.start(context)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to restore LocaSafetyMonitoringService after boot: ${e.message}")
            }
        }
    }

    companion object {
        private const val TAG = "LocaBootReceiver"
    }
}
