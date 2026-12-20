package com.loca.app.core.notification

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import android.util.Log

/**
 * Phase 19: Native Android Notification Helper.
 * Handles high-importance emergency channels and general alert channels
 * following Android platform security and notification permission guidelines.
 */
object LocaNotificationHelper {

    const val CHANNEL_EMERGENCY = "loca_emergency_channel"
    const val CHANNEL_GENERAL = "loca_general_channel"
    const val CHANNEL_TRACKING = "loca_tracking_channel"
    const val CHANNEL_SAFETY_MONITORING = "loca_safety_monitoring_channel"

    const val NOTIFICATION_ID_SAFETY_MONITORING = 10100
    const val NOTIFICATION_ID_EMERGENCY_ALERT = 10099

    private const val EMERGENCY_CHANNEL_NAME = "Emergency & Accident Alerts"
    private const val EMERGENCY_CHANNEL_DESC = "Critical real-time alerts for manual SOS triggers and detected accident events."

    private const val SAFETY_MONITORING_CHANNEL_NAME = "Safety & Impact Monitoring"
    private const val SAFETY_MONITORING_CHANNEL_DESC = "Persistent foreground notification displayed while background accident monitoring is active."

    private const val GENERAL_CHANNEL_NAME = "General Updates"
    private const val GENERAL_CHANNEL_DESC = "Updates on places, trips, and circle safety score changes."

    private const val TRACKING_CHANNEL_NAME = "Live Location Sharing"
    private const val TRACKING_CHANNEL_DESC = "Ongoing status displayed while live location sharing is active."

    fun createNotificationChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            // 1. High-importance emergency channel with alarm audio attributes & vibration
            val emergencyChannel = NotificationChannel(
                CHANNEL_EMERGENCY,
                EMERGENCY_CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = EMERGENCY_CHANNEL_DESC
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 300, 150, 300, 150, 450)
                enableLights(true)
                setShowBadge(true)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                setBypassDnd(true)
            }

            // 2. Minimal-importance silent monitoring channel (hidden from status bar)
            val safetyMonitoringChannel = NotificationChannel(
                CHANNEL_SAFETY_MONITORING,
                SAFETY_MONITORING_CHANNEL_NAME,
                NotificationManager.IMPORTANCE_MIN
            ).apply {
                description = SAFETY_MONITORING_CHANNEL_DESC
                setShowBadge(false)
                enableVibration(false)
                vibrationPattern = null
                setSound(null, null)
                lockscreenVisibility = android.app.Notification.VISIBILITY_SECRET
            }

            // 3. Default-importance general updates channel
            val generalChannel = NotificationChannel(
                CHANNEL_GENERAL,
                GENERAL_CHANNEL_NAME,
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = GENERAL_CHANNEL_DESC
                setShowBadge(true)
            }

            // 4. Minimal-importance silent tracking channel (hidden from status bar)
            val trackingChannel = NotificationChannel(
                CHANNEL_TRACKING,
                TRACKING_CHANNEL_NAME,
                NotificationManager.IMPORTANCE_MIN
            ).apply {
                description = TRACKING_CHANNEL_DESC
                setShowBadge(false)
                enableVibration(false)
                vibrationPattern = null
                setSound(null, null)
                lockscreenVisibility = android.app.Notification.VISIBILITY_SECRET
            }

            notificationManager.createNotificationChannel(emergencyChannel)
            notificationManager.createNotificationChannel(safetyMonitoringChannel)
            notificationManager.createNotificationChannel(generalChannel)
            notificationManager.createNotificationChannel(trackingChannel)
        }
    }

    /**
     * Builds the persistent foreground notification required by Android for continuous sensor monitoring.
     */
    fun buildSafetyMonitoringNotification(
        context: Context,
        isDegraded: Boolean = false
    ): android.app.Notification {
        val title = if (isDegraded) {
            "LOCA Safety Monitoring — Degraded"
        } else {
            "LOCA Safety Monitoring — Active"
        }

        val text = if (isDegraded) {
            "Accident protection active with limited hardware sensors."
        } else {
            "Continuous accident and impact sensor monitoring is active."
        }

        val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)?.apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = if (launchIntent != null) {
            PendingIntent.getActivity(
                context,
                0,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        } else null

        val builder = NotificationCompat.Builder(context, CHANNEL_SAFETY_MONITORING)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setSilent(true)
            .setShowWhen(false)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setSilent(true)
            .setVibrate(null)
            .setSound(null)

        if (pendingIntent != null) {
            builder.setContentIntent(pendingIntent)
        }

        return builder.build()
    }

    /**
     * Displays high-priority emergency countdown notification with full-screen intent
     * and lock-screen actionable buttons ("I'M SAFE" and "SEND SOS NOW").
     */
    fun showEmergencyCountdownNotification(
        context: Context,
        eventId: String,
        countdownRemainingSec: Int,
        eventTypeLabel: String = "Possible Accident",
        peakAccelMs2: Float = 0f,
        memberName: String? = null,
        deviceName: String? = null,
        severityLabel: String? = null,
        eventTimeFormatted: String? = null,
        locationText: String? = null,
        locationAccuracyM: Float? = null
    ) {
        if (!hasNotificationPermission(context)) return

        // 1. Full-screen intent pointing to EmergencyCountdownActivity
        val fullScreenIntent = Intent(context, com.loca.app.feature.emergency.EmergencyCountdownActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("EXTRA_EVENT_ID", eventId)
            putExtra("EXTRA_COUNTDOWN_SEC", countdownRemainingSec)
            putExtra("EXTRA_EVENT_LABEL", eventTypeLabel)
            putExtra("EXTRA_PEAK_ACCEL", peakAccelMs2)
            putExtra("EXTRA_MEMBER_NAME", memberName)
            putExtra("EXTRA_DEVICE_NAME", deviceName)
            putExtra("EXTRA_SEVERITY", severityLabel)
        }
        val fullScreenPending = PendingIntent.getActivity(
            context,
            201,
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // 2. Action: "I'M SAFE — CANCEL ALERT"
        val cancelIntent = Intent(context, com.loca.app.core.sensor.LocaSafetyMonitoringService::class.java).apply {
            action = com.loca.app.core.sensor.LocaSafetyMonitoringService.ACTION_CANCEL_ALERT
            putExtra("EXTRA_EVENT_ID", eventId)
        }
        val cancelPending = PendingIntent.getService(
            context,
            202,
            cancelIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // 3. Action: "SEND SOS NOW"
        val sosIntent = Intent(context, com.loca.app.core.sensor.LocaSafetyMonitoringService::class.java).apply {
            action = com.loca.app.core.sensor.LocaSafetyMonitoringService.ACTION_SEND_SOS_NOW
            putExtra("EXTRA_EVENT_ID", eventId)
        }
        val sosPending = PendingIntent.getService(
            context,
            203,
            sosIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = "HIGH IMPACT DETECTED — Are you safe? ($countdownRemainingSec s)"
        val memberDisplay = memberName?.takeIf { it.isNotBlank() } ?: "Circle Member"
        val deviceDisplay = deviceName?.takeIf { it.isNotBlank() } ?: "Registered Device"
        val severityDisplay = severityLabel?.takeIf { it.isNotBlank() } ?: "High"
        val timeDisplay = eventTimeFormatted?.takeIf { it.isNotBlank() } ?: "Just now"
        val locDisplay = when {
            locationText != null && locationAccuracyM != null -> "$locationText (±${locationAccuracyM.toInt()}m)"
            locationText != null -> locationText
            else -> "Not available"
        }

        val bodyShort = "Possible accident detected ($severityDisplay severity). Alerting Circle in $countdownRemainingSec seconds. Tap to respond."
        val bodyLong = buildString {
            appendLine("Possible accident detected.")
            appendLine("Member: $memberDisplay")
            appendLine("Device: $deviceDisplay")
            appendLine("Event: $eventTypeLabel")
            appendLine("Severity: $severityDisplay")
            appendLine("Detected: $timeDisplay")
            appendLine("Location: $locDisplay")
            appendLine("Countdown: Alerting Circle in $countdownRemainingSec seconds.")
            append("Action: Open LOCA to respond, or tap I'M SAFE / SEND SOS NOW.")
        }

        val builder = NotificationCompat.Builder(context, CHANNEL_EMERGENCY)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(title)
            .setContentText(bodyShort)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bodyLong))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setFullScreenIntent(fullScreenPending, true)
            .setContentIntent(fullScreenPending)
            .addAction(android.R.drawable.checkbox_on_background, "✓ I'M SAFE", cancelPending)
            .addAction(android.R.drawable.ic_dialog_alert, "🚨 SEND SOS NOW", sosPending)

        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_EMERGENCY_ALERT, builder.build())
        } catch (_: SecurityException) {
            // Handled
        }
    }

    fun cancelEmergencyAlertNotification(context: Context) {
        try {
            NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID_EMERGENCY_ALERT)
        } catch (_: Exception) {}
    }

    /**
     * Attempts to launch the EmergencyCountdownActivity directly over other apps or the lock screen.
     * On devices where background activity launch is permitted (e.g. keyguard active, screen-off, or overlay granted),
     * this brings the countdown interface up immediately.
     */
    fun launchFullScreenCountdownIfPermitted(
        context: Context,
        eventId: String,
        countdownRemainingSec: Int,
        eventTypeLabel: String = "Possible Accident",
        peakAccelMs2: Float = 0f
    ) {
        try {
            val intent = Intent(context, com.loca.app.feature.emergency.EmergencyCountdownActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra("EXTRA_EVENT_ID", eventId)
                putExtra("EXTRA_COUNTDOWN_SEC", countdownRemainingSec)
                putExtra("EXTRA_EVENT_LABEL", eventTypeLabel)
                putExtra("EXTRA_PEAK_ACCEL", peakAccelMs2)
            }
            context.startActivity(intent)
            Log.i("LocaNotificationHelper", "Emergency full-screen activity requested for event $eventId")
        } catch (e: Exception) {
            Log.w("LocaNotificationHelper", "Direct activity start restricted by platform (heads-up notification displays): ${e.message}")
        }
    }

    fun hasFullScreenIntentPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            notificationManager?.canUseFullScreenIntent() ?: true
        } else {
            true
        }
    }

    fun buildTrackingNotification(
        context: Context,
        circleName: String = "",
        isPaused: Boolean = false,
        modeLabel: String = "Balanced"
    ): android.app.Notification {
        val title = if (isPaused) {
            "Loca · Location Sharing Paused"
        } else if (circleName.isNotBlank()) {
            "Loca · Sharing with $circleName ($modeLabel)"
        } else {
            "Loca · Live Location Active ($modeLabel)"
        }

        val text = if (isPaused) {
            "Location sharing is paused. Circle members cannot see live GPS updates."
        } else {
            "Continuous real-time GPS sharing is active for your circle."
        }

        val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)?.apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = if (launchIntent != null) {
            PendingIntent.getActivity(
                context,
                0,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        } else null

        val builder = NotificationCompat.Builder(context, CHANNEL_TRACKING)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setSilent(true)
            .setVibrate(null)
            .setSound(null)

        if (pendingIntent != null) {
            builder.setContentIntent(pendingIntent)
        }

        // Stop Sharing Action
        val stopIntent = Intent(context, com.loca.app.core.location.LocaLocationService::class.java).apply {
            action = com.loca.app.core.location.LocaLocationService.ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            context,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        if (isPaused) {
            // Resume Sharing Action
            val resumeIntent = Intent(context, com.loca.app.core.location.LocaLocationService::class.java).apply {
                action = com.loca.app.core.location.LocaLocationService.ACTION_RESUME
            }
            val resumePending = PendingIntent.getService(
                context,
                2,
                resumeIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(android.R.drawable.ic_media_play, "Resume", resumePending)
        } else {
            // Pause Sharing Action
            val pauseIntent = Intent(context, com.loca.app.core.location.LocaLocationService::class.java).apply {
                action = com.loca.app.core.location.LocaLocationService.ACTION_PAUSE
            }
            val pausePending = PendingIntent.getService(
                context,
                3,
                pauseIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(android.R.drawable.ic_media_pause, "Pause", pausePending)
        }

        builder.addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", stopPending)

        return builder.build()
    }

    fun showEmergencyAlert(
        context: Context,
        notificationId: Int,
        title: String,
        body: String
    ) {
        if (!hasNotificationPermission(context)) return

        val builder = NotificationCompat.Builder(context, CHANNEL_EMERGENCY)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)

        try {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
        } catch (_: SecurityException) {
            // Permission revoked or not granted
        }
    }

    fun showGeneralAlert(
        context: Context,
        notificationId: Int,
        title: String,
        body: String
    ) {
        if (!hasNotificationPermission(context)) return

        val builder = NotificationCompat.Builder(context, CHANNEL_GENERAL)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)

        try {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
        } catch (_: SecurityException) {
            // Permission revoked or not granted
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }
}
