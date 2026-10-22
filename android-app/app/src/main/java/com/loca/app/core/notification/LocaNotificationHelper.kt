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

/**
 * Phase 19: Native Android Notification Helper.
 * Handles high-importance emergency channels and general alert channels
 * following Android platform security and notification permission guidelines.
 */
object LocaNotificationHelper {

    const val CHANNEL_EMERGENCY = "loca_emergency_channel"
    const val CHANNEL_GENERAL = "loca_general_channel"
    const val CHANNEL_TRACKING = "loca_tracking_channel"

    private const val EMERGENCY_CHANNEL_NAME = "Emergency & Accident Alerts"
    private const val EMERGENCY_CHANNEL_DESC = "Critical real-time alerts for manual SOS triggers and detected accident events."

    private const val GENERAL_CHANNEL_NAME = "General Updates"
    private const val GENERAL_CHANNEL_DESC = "Updates on places, trips, and circle safety score changes."

    private const val TRACKING_CHANNEL_NAME = "Live Location Sharing"
    private const val TRACKING_CHANNEL_DESC = "Ongoing status displayed while live location sharing is active."

    fun createNotificationChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            // 1. High-importance emergency channel
            val emergencyChannel = NotificationChannel(
                CHANNEL_EMERGENCY,
                EMERGENCY_CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = EMERGENCY_CHANNEL_DESC
                enableVibration(true)
                enableLights(true)
                setShowBadge(true)
            }

            // 2. Default-importance general updates channel
            val generalChannel = NotificationChannel(
                CHANNEL_GENERAL,
                GENERAL_CHANNEL_NAME,
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = GENERAL_CHANNEL_DESC
                setShowBadge(true)
            }

            // 3. Low-importance tracking channel for foreground service
            val trackingChannel = NotificationChannel(
                CHANNEL_TRACKING,
                TRACKING_CHANNEL_NAME,
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = TRACKING_CHANNEL_DESC
                setShowBadge(false)
            }

            notificationManager.createNotificationChannel(emergencyChannel)
            notificationManager.createNotificationChannel(generalChannel)
            notificationManager.createNotificationChannel(trackingChannel)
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
