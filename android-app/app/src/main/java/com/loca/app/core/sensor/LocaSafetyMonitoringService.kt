package com.loca.app.core.sensor

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.ServiceCompat
import com.loca.app.LocaApplication
import com.loca.app.core.notification.LocaNotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Native Android Foreground Service for continuous, reliable background accident monitoring.
 *
 * Complies with Android 8 through 14+ background execution and foreground service requirements:
 * - Uses FOREGROUND_SERVICE_SPECIAL_USE and FOREGROUND_SERVICE_LOCATION types.
 * - Displays a persistent ongoing notification ("LOCA Safety Monitoring — Active").
 * - Acquires a carefully managed partial WakeLock with an auto-release safeguard to keep sensor acquisition alive when screen turns off.
 * - Restarts automatically (START_STICKY) on process recreation if accident protection is enabled.
 * - Exposes notification action receivers to handle "I'M SAFE" and "SEND SOS NOW" from lock screen.
 */
class LocaSafetyMonitoringService : Service() {

    companion object {
        private const val TAG = "LocaSafetyMonitoringSvc"

        const val ACTION_START = "com.loca.app.action.START_SAFETY_MONITORING"
        const val ACTION_STOP = "com.loca.app.action.STOP_SAFETY_MONITORING"
        const val ACTION_CANCEL_ALERT = "com.loca.app.action.CANCEL_ALERT"
        const val ACTION_SEND_SOS_NOW = "com.loca.app.action.SEND_SOS_NOW"

        private val _isServiceRunning = MutableStateFlow(false)
        val isServiceRunning: StateFlow<Boolean> = _isServiceRunning.asStateFlow()

        fun start(context: Context) {
            try {
                val intent = Intent(context, LocaSafetyMonitoringService::class.java).apply {
                    action = ACTION_START
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start LocaSafetyMonitoringService: ${e.message}", e)
            }
        }

        fun stop(context: Context) {
            try {
                val intent = Intent(context, LocaSafetyMonitoringService::class.java).apply {
                    action = ACTION_STOP
                }
                context.startService(intent)
            } catch (e: Exception) {
                Log.w(TAG, "Failed to stop LocaSafetyMonitoringService: ${e.message}")
            }
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Log.i(TAG, "LocaSafetyMonitoringService onCreate")
        LocaNotificationHelper.createNotificationChannels(this)

        val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
        try {
            wakeLock = powerManager?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Loca:SafetyMonitoringFgsWakeLock")?.apply {
                setReferenceCounted(false)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not create WakeLock: ${e.message}")
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: ACTION_START
        Log.d(TAG, "onStartCommand action=$action")

        when (action) {
            ACTION_STOP -> {
                stopMonitoringSession()
                stopSelf()
                return START_NOT_STICKY
            }

            ACTION_CANCEL_ALERT -> {
                serviceScope.launch {
                    try {
                        LocaApplication.instance.emergencyRepository.markSafe()
                        LocaApplication.instance.impactRepository.dismissActiveSafetyCheck()
                        Log.i(TAG, "Alert cancelled via notification action: User marked safe")
                    } catch (e: Exception) {
                        Log.e(TAG, "Error marking safe from notification action: ${e.message}")
                    }
                }
                return START_STICKY
            }

            ACTION_SEND_SOS_NOW -> {
                serviceScope.launch {
                    try {
                        LocaApplication.instance.emergencyRepository.triggerSOS("User (Fast Escalate)")
                        Log.w(TAG, "Immediate SOS triggered via notification action")
                    } catch (e: Exception) {
                        Log.e(TAG, "Error triggering SOS from notification action: ${e.message}")
                    }
                }
                return START_STICKY
            }

            ACTION_START -> {
                startMonitoringSession()
                return START_STICKY
            }

            else -> {
                startMonitoringSession()
                return START_STICKY
            }
        }
    }

    private fun startMonitoringSession() {
        val app = LocaApplication.instance

        // Check if accident protection is enabled in preferences
        if (!app.locaPreferences.isAccidentProtectionEnabled) {
            Log.i(TAG, "Accident protection disabled in preferences. Halting service.")
            stopSelf()
            return
        }

        val capabilities = app.impactRepository.capabilityReport.value
        val isDegraded = capabilities.isDegraded

        // 1. Start foreground service with persistent notification
        val notification = LocaNotificationHelper.buildSafetyMonitoringNotification(
            context = this,
            isDegraded = isDegraded
        )

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceCompat.startForeground(
                    this,
                    LocaNotificationHelper.NOTIFICATION_ID_SAFETY_MONITORING,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE or ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
                )
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceCompat.startForeground(
                    this,
                    LocaNotificationHelper.NOTIFICATION_ID_SAFETY_MONITORING,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
                )
            } else {
                startForeground(LocaNotificationHelper.NOTIFICATION_ID_SAFETY_MONITORING, notification)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error starting foreground service: ${e.message}", e)
        }

        // 2. Acquire partial WakeLock to prevent CPU sleep when phone screen is turned off
        try {
            wakeLock?.let { wl ->
                if (!wl.isHeld) {
                    // Rolling 12-hour timeout safeguard
                    wl.acquire(12 * 60 * 60 * 1000L)
                    Log.d(TAG, "Safety monitoring partial WakeLock acquired.")
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "WakeLock acquisition warning: ${e.message}")
        }

        // 3. Start sensor engine if not already running
        try {
            app.impactRepository.startMonitoring()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start sensor monitoring: ${e.message}", e)
        }

        _isServiceRunning.value = true
        Log.i(TAG, "LocaSafetyMonitoringService is ACTIVE (Degraded: $isDegraded)")
    }

    private fun stopMonitoringSession() {
        _isServiceRunning.value = false

        // Release WakeLock
        try {
            wakeLock?.let { wl ->
                if (wl.isHeld) {
                    wl.release()
                    Log.d(TAG, "Safety monitoring partial WakeLock released.")
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error releasing WakeLock: ${e.message}")
        }

        // Stop sensor engine
        try {
            LocaApplication.instance.impactRepository.stopMonitoring()
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping impact monitoring: ${e.message}")
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        Log.i(TAG, "LocaSafetyMonitoringService STOPPED cleanly.")
    }

    override fun onDestroy() {
        super.onDestroy()
        stopMonitoringSession()
        serviceScope.cancel()
        Log.i(TAG, "LocaSafetyMonitoringService onDestroy")
    }
}
