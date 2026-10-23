package com.loca.app.core.audio

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log

/**
 * Clean injectable abstraction for alert vibration.
 * Decouples system haptic hardware from business logic, allowing strict
 * verification that startup, service restart, navigation, or minor taps
 * produce ZERO unwanted vibrations.
 */
interface AlertVibrator {
    fun vibrateEmergencyAlarm()
    fun vibrateManualTest()
    fun cancelVibration()
    val isVibrating: Boolean
}

class LocaAlertVibrator(private val context: Context?) : AlertVibrator {

    companion object {
        private const val TAG = "LocaAlertVibrator"
        // Emergency cadence: 350ms buzz, 150ms gap, 350ms buzz, 150ms gap, 500ms buzz
        val EMERGENCY_VIBRATION_PATTERN = longArrayOf(0, 350, 150, 350, 150, 500)
        // Manual test feedback: single discrete pulse
        val MANUAL_TEST_PATTERN = longArrayOf(0, 150)
    }

    private val vibrator: Vibrator? by lazy {
        try {
            if (context == null) null
            else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to access system vibrator: ${e.message}")
            null
        }
    }

    private var _isVibrating = false
    override val isVibrating: Boolean get() = _isVibrating

    override fun vibrateEmergencyAlarm() {
        val vib = vibrator ?: return
        if (!vib.hasVibrator()) return
        try {
            _isVibrating = true
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib.vibrate(VibrationEffect.createWaveform(EMERGENCY_VIBRATION_PATTERN, -1))
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(EMERGENCY_VIBRATION_PATTERN, -1)
            }
            Log.i(TAG, "Emergency haptic alert pattern triggered.")
        } catch (e: Exception) {
            Log.w(TAG, "Failed to trigger emergency vibration: ${e.message}")
            _isVibrating = false
        }
    }

    override fun vibrateManualTest() {
        val vib = vibrator ?: return
        if (!vib.hasVibrator()) return
        try {
            _isVibrating = true
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib.vibrate(VibrationEffect.createWaveform(MANUAL_TEST_PATTERN, -1))
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(MANUAL_TEST_PATTERN, -1)
            }
            Log.i(TAG, "Manual test vibration executed.")
        } catch (e: Exception) {
            Log.w(TAG, "Failed to execute manual test vibration: ${e.message}")
        } finally {
            _isVibrating = false
        }
    }

    override fun cancelVibration() {
        try {
            vibrator?.cancel()
            _isVibrating = false
            Log.d(TAG, "Alert vibration cancelled.")
        } catch (e: Exception) {
            Log.w(TAG, "Error cancelling vibration: ${e.message}")
        }
    }
}
