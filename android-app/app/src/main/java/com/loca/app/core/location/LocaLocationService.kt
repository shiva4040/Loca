package com.loca.app.core.location

import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.Location
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.ServiceCompat
import com.loca.app.LocaApplication
import com.loca.app.core.notification.LocaNotificationHelper
import com.loca.app.data.local.OfflineQueueDbHelper
import com.loca.app.data.model.ActivityState
import com.loca.app.data.model.LocationState
import com.loca.app.data.model.MotionState
import com.loca.app.data.model.TrackingMode
import com.loca.app.feature.home.RealLocationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * Foreground Service for persistent, real-time background location sharing.
 * Fulfills Android foreground service & background location requirements (Android 8 through 14+).
 * Displays a visible ongoing notification and uploads GPS telemetry directly to the backend.
 * Provides Pause, Resume, Stop Sharing actions and adaptive battery/accuracy modes.
 * Automatically halts when the user logs out or revokes permissions.
 */
class LocaLocationService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private var trackingListener: android.location.LocationListener? = null
    private var stationaryPresenceJob: Job? = null
    private val gpsFilter = GpsFilter()
    private val activityClassifier = MemberActivityClassifier()
    private var currentSessionId: String? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Log.i(TAG, "LocaLocationService created")
    }

    private fun reportSessionStart() {
        if (currentSessionId != null) return
        val sessionId = java.util.UUID.randomUUID().toString()
        currentSessionId = sessionId
        _sharingState.value = com.loca.app.data.model.SharingState.SHARING
        val circleId = LocaApplication.instance.circleRepository.currentCircle.value?.id ?: ""
        val now = System.currentTimeMillis()
        serviceScope.launch(Dispatchers.IO) {
            try {
                val payload = JSONObject().apply {
                    put("sessionId", sessionId)
                    put("circleId", circleId)
                    put("startTime", now)
                }
                LocaApplication.instance.networkService.apiPost("/tracking/sessions", payload)
                Log.i(TAG, "Tracking session started on backend: $sessionId")
            } catch (e: Exception) {
                Log.w(TAG, "Failed to record session start on backend: ${e.message}")
            }
        }
    }

    private fun reportSessionEvent(eventType: String) {
        val sId = currentSessionId ?: return
        val now = System.currentTimeMillis()
        serviceScope.launch(Dispatchers.IO) {
            try {
                val payload = JSONObject().apply {
                    put("eventType", eventType)
                    put("timestamp", now)
                    put("lastGpsFixTime", _lastGpsFixTimestamp.value)
                    put("lastUploadTime", _lastSuccessfulUploadTimestamp.value)
                }
                LocaApplication.instance.networkService.apiPost("/tracking/sessions/$sId/events", payload)
                Log.i(TAG, "Tracking session event recorded: $eventType for $sId")
            } catch (e: Exception) {
                Log.w(TAG, "Failed to record session event: ${e.message}")
            }
        }
    }

    private fun reportSessionStop(endReason: String = "USER_STOP") {
        val sId = currentSessionId ?: return
        _sharingState.value = com.loca.app.data.model.SharingState.STOPPED
        val now = System.currentTimeMillis()
        serviceScope.launch(Dispatchers.IO) {
            try {
                val payload = JSONObject().apply {
                    put("stopTime", now)
                    put("endReason", endReason)
                }
                LocaApplication.instance.networkService.apiPost("/tracking/sessions/$sId/stop", payload)
                Log.i(TAG, "Tracking session stopped on backend: $sId ($endReason)")
            } catch (e: Exception) {
                Log.w(TAG, "Failed to record session stop: ${e.message}")
            }
        }
        currentSessionId = null
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: ACTION_START

        when (action) {
            ACTION_STOP -> {
                LocaApplication.instance.locaPreferences.isSharingLocation = false
                LocaApplication.instance.locaPreferences.isSharingPaused = false
                _isPaused.value = false
                _sharingState.value = com.loca.app.data.model.SharingState.STOPPED
                stopTrackingSession()
                stopSelf()
                return START_NOT_STICKY
            }

            ACTION_PAUSE -> {
                pauseTracking()
                return START_STICKY
            }

            ACTION_RESUME -> {
                resumeTracking()
                return START_STICKY
            }

            ACTION_SET_MODE -> {
                val modeStr = intent?.getStringExtra(EXTRA_MODE)
                if (!modeStr.isNullOrBlank()) {
                    val mode = runCatching { TrackingMode.valueOf(modeStr) }.getOrDefault(TrackingMode.BALANCED)
                    setTrackingModeInternal(mode)
                }
                return START_STICKY
            }
        }

        // Check authentication & location permissions
        val app = LocaApplication.instance
        val isAuth = app.authRepository.isAuthenticated.value
        if (!isAuth) {
            Log.w(TAG, "Cannot start LocaLocationService: User is not authenticated")
            _sharingState.value = com.loca.app.data.model.SharingState.STOPPED
            stopSelf()
            return START_NOT_STICKY
        }

        if (!RealLocationHelper.hasLocationPermission(this)) {
            Log.w(TAG, "Cannot start LocaLocationService: Location permissions not granted")
            _sharingState.value = com.loca.app.data.model.SharingState.PERMISSION_REQUIRED
            stopSelf()
            return START_NOT_STICKY
        }

        app.locaPreferences.isSharingLocation = true

        val initialModeStr = app.locaPreferences.trackingMode
        _currentMode.value = runCatching { TrackingMode.valueOf(initialModeStr) }.getOrDefault(TrackingMode.BALANCED)
        _isPaused.value = app.locaPreferences.isSharingPaused

        startForegroundSession()

        if (!_isPaused.value) {
            _sharingState.value = com.loca.app.data.model.SharingState.SHARING
            startGpsTracking()
        } else {
            _sharingState.value = com.loca.app.data.model.SharingState.PAUSED
            Log.i(TAG, "Service started in paused state as per saved user preference")
        }

        return START_STICKY
    }

    private fun startForegroundSession() {
        val circleName = LocaApplication.instance.circleRepository.currentCircle.value?.name ?: ""
        val notification = LocaNotificationHelper.buildTrackingNotification(
            context = this,
            circleName = circleName,
            isPaused = _isPaused.value,
            modeLabel = _currentMode.value.label
        )

        val foregroundServiceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
        } else {
            0
        }

        try {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                foregroundServiceType
            )
            _isServiceRunning.value = true
            Log.i(TAG, "LocaLocationService started in foreground")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start foreground service: ${e.message}")
            stopSelf()
        }
    }

    private fun updateNotification() {
        val circleName = LocaApplication.instance.circleRepository.currentCircle.value?.name ?: ""
        val notification = LocaNotificationHelper.buildTrackingNotification(
            context = this,
            circleName = circleName,
            isPaused = _isPaused.value,
            modeLabel = _currentMode.value.label
        )
        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        notificationManager?.notify(NOTIFICATION_ID, notification)
    }

    private fun startGpsTracking() {
        reportSessionStart()
        RealLocationHelper.stopLocationTracking(this, trackingListener)
        val mode = _currentMode.value
        Log.i(TAG, "Starting continuous GPS tracking with mode: ${mode.label} (${mode.intervalMs}ms, ${mode.displacementMeters}m)")
        trackingListener = RealLocationHelper.startContinuousLocationTracking(
            context = this,
            intervalMs = mode.intervalMs,
            minDistanceMeters = mode.displacementMeters
        ) { location ->
            handleLocationUpdate(location)
        }
        startStationaryPresenceMonitoring()
    }

    private fun startStationaryPresenceMonitoring() {
        stationaryPresenceJob?.cancel()
        stationaryPresenceJob = serviceScope.launch(Dispatchers.IO) {
            while (isActive) {
                delay(45_000L)
                if (_isPaused.value || !_isServiceRunning.value) break
                val now = System.currentTimeMillis()
                val lastFix = _lastGpsFixTimestamp.value
                val elapsedSinceLastFix = if (lastFix > 0L) now - lastFix else 0L

                // If device has been stationary for over 40 seconds (no new GPS fix emitted by OS)
                if (lastFix > 0L && elapsedSinceLastFix >= 40_000L) {
                    val circleId = LocaApplication.instance.circleRepository.currentCircle.value?.id
                    if (!circleId.isNullOrBlank()) {
                        val (batteryPct, _) = RealLocationHelper.getBatteryInfo(this@LocaLocationService)
                        Log.d(TAG, "Device stationary (${elapsedSinceLastFix}ms since last fix). Refreshing presence heartbeat.")
                        LocaApplication.instance.networkService.sendPresenceHeartbeat(circleId, batteryPct)
                    }
                }
            }
        }
    }

    private fun pauseTracking() {
        Log.i(TAG, "Pausing location sharing by user action")
        stationaryPresenceJob?.cancel()
        stationaryPresenceJob = null
        RealLocationHelper.stopLocationTracking(this, trackingListener)
        trackingListener = null
        _isPaused.value = true
        _sharingState.value = com.loca.app.data.model.SharingState.PAUSED
        LocaApplication.instance.locaPreferences.isSharingPaused = true

        val app = LocaApplication.instance
        val currentUser = app.authRepository.currentUser.value
        if (currentUser != null) {
            app.memberRepository.updateMemberLocationState(currentUser.id, LocationState.SHARING_PAUSED)
        }

        reportSessionEvent("PAUSE")
        updateNotification()
    }

    private fun resumeTracking() {
        Log.i(TAG, "Resuming location sharing by user action")
        _isPaused.value = false
        _sharingState.value = com.loca.app.data.model.SharingState.SHARING
        LocaApplication.instance.locaPreferences.isSharingPaused = false
        startGpsTracking()
        reportSessionEvent("RESUME")
        updateNotification()
    }

    private fun setTrackingModeInternal(mode: TrackingMode) {
        _currentMode.value = mode
        LocaApplication.instance.locaPreferences.trackingMode = mode.name
        if (!_isPaused.value && _isServiceRunning.value) {
            startGpsTracking()
        }
        updateNotification()
    }


    private fun handleLocationUpdate(location: Location) {
        if (_isPaused.value) {
            return
        }

        val app = LocaApplication.instance
        val currentUser = app.authRepository.currentUser.value
        if (currentUser == null || !app.authRepository.isAuthenticated.value) {
            Log.i(TAG, "User logged out or null, stopping location service")
            stopTrackingSession()
            stopSelf()
            return
        }

        // Apply GPS validation, jump detection, and accuracy-aware alpha smoothing
        val rawSpeedMps = if (location.hasSpeed()) location.speed else 0f
        val bearing = if (location.hasBearing()) location.bearing else null
        val filtered = gpsFilter.filter(
            rawLat = location.latitude,
            rawLng = location.longitude,
            accuracy = location.accuracy,
            rawSpeedMps = rawSpeedMps,
            bearing = bearing,
            timestampMs = location.time
        )

        if (filtered == null) {
            Log.d(TAG, "GPS sample rejected by GpsFilter (stale, invalid, or jump)")
            return
        }

        val (batteryPct, _) = RealLocationHelper.getBatteryInfo(this)
        val lat = filtered.latitude
        val lng = filtered.longitude
        val accuracy = filtered.accuracy
        val speedKmh = filtered.speedKmh.toInt()
        val altitude = if (location.hasAltitude()) location.altitude else null

        _lastGpsFixTimestamp.value = filtered.timestampMs
        app.locaPreferences.lastGpsFixTimestamp = filtered.timestampMs

        // Confidence-aware activity classification with hysteresis
        val (activity, confidence) = activityClassifier.classify(
            speedKmh = filtered.speedKmh,
            accuracyMeters = filtered.accuracy,
            timestampMs = filtered.timestampMs,
            latitude = lat,
            longitude = lng
        )

        val motion = when (activity) {
            ActivityState.WALKING -> MotionState.WALKING
            ActivityState.RUNNING -> MotionState.RUNNING
            ActivityState.CYCLING -> MotionState.CYCLING
            ActivityState.DRIVING -> MotionState.DRIVING
            ActivityState.STATIONARY -> MotionState.STATIONARY
            ActivityState.UNKNOWN -> MotionState.UNKNOWN
            ActivityState.EMERGENCY -> MotionState.STATIONARY
        }

        // 1. Update local location repository
        app.locationRepository.updateLocation(
            latitude = lat,
            longitude = lng,
            accuracy = accuracy,
            speed = filtered.speedKmh / 3.6f,
            bearing = filtered.bearing,
            altitude = altitude,
            battery = batteryPct,
            motionState = motion,
            address = "Current GPS Location"
        )

        // 2. Update member repository for current user
        app.memberRepository.updateMemberLocation(
            memberId = currentUser.id,
            latitude = lat,
            longitude = lng,
            accuracy = accuracy,
            speedKmh = speedKmh,
            bearing = filtered.bearing,
            battery = batteryPct,
            activity = activity,
            timestamp = filtered.timestampMs,
            address = "Current GPS Location"
        )

        // 2b. Feed motion and trip context into impact sensor fusion engine
        val isTrip = app.tripRepository.activeTrip.value?.isActive == true
        val motionCtx = com.loca.app.core.sensor.DeviceMotionContext(
            location = com.loca.app.data.model.LocationData(
                latitude = lat,
                longitude = lng,
                accuracy = accuracy,
                timestamp = filtered.timestampMs,
                speed = filtered.speedKmh,
                bearing = filtered.bearing,
                altitude = altitude,
                battery = batteryPct,
                motionState = motion
            ),
            speedKmh = filtered.speedKmh,
            locationAccuracyMeters = accuracy,
            isLocationStale = false,
            activityState = activity,
            activityConfidence = confidence,
            isTripActive = isTrip,
            batteryLevel = batteryPct
        )
        (app.impactRepository as? com.loca.app.data.repository.RealImpactRepository)?.sensorEngine?.motionContext = motionCtx

        // 3. Durable Offline Queue persistence (Phase 5: persist before or during delivery)
        val currentCircleId = app.circleRepository.currentCircle.value?.id
        if (!currentCircleId.isNullOrBlank()) {
            val payload = JSONObject().apply {
                put("circleId", currentCircleId)
                put("latitude", lat)
                put("longitude", lng)
                put("accuracy", accuracy.toDouble())
                put("speed", speedKmh)
                put("bearing", filtered.bearing?.toDouble())
                put("battery", batteryPct)
                put("activity", motion.name)
                put("timestamp", filtered.timestampMs)
            }

            serviceScope.launch(Dispatchers.IO) {
                // Enqueue to persistent SQLite queue
                OfflineQueueDbHelper.getInstance(applicationContext).enqueue(
                    userId = currentUser.id,
                    eventType = "LOCATION",
                    payloadJson = payload.toString()
                )

                val prevUploadTimestamp = _lastSuccessfulUploadTimestamp.value
                val elapsedSinceLastUploadMs = if (prevUploadTimestamp > 0L) System.currentTimeMillis() - prevUploadTimestamp else -1L

                Log.d(
                    TAG,
                    "Location upload START: lat=$lat, lng=$lng, circleId=$currentCircleId, elapsedSinceLastUploadMs=$elapsedSinceLastUploadMs"
                )

                try {
                    // Transmit live update over WebSocket and REST
                    app.networkService.sendRealLocationUpdate(
                        latitude = lat,
                        longitude = lng,
                        accuracy = accuracy,
                        speedKmh = speedKmh,
                        bearing = filtered.bearing,
                        battery = batteryPct,
                        activity = motion.name,
                        circleId = currentCircleId
                    )
                } catch (e: Exception) {
                    Log.e(
                        TAG,
                        "Location upload dispatch FAILED: lat=$lat, lng=$lng, error=${e.message}"
                    )
                }
            }
        }
    }

    private fun stopTrackingSession() {
        stationaryPresenceJob?.cancel()
        stationaryPresenceJob = null
        RealLocationHelper.stopLocationTracking(this, trackingListener)
        trackingListener = null
        _isServiceRunning.value = false
        _sharingState.value = com.loca.app.data.model.SharingState.STOPPED
        reportSessionStop("USER_STOP")
        try {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } catch (_: Exception) {}
        Log.i(TAG, "LocaLocationService stopped")
    }

    override fun onDestroy() {
        super.onDestroy()
        if (currentSessionId != null) {
            reportSessionStop("INTERRUPTED")
        }
        stopTrackingSession()
        serviceScope.cancel()
        Log.i(TAG, "LocaLocationService destroyed")
    }

    companion object {
        private const val TAG = "LocaLocationService"
        const val NOTIFICATION_ID = 8881

        const val ACTION_START = "com.loca.app.action.START_TRACKING"
        const val ACTION_STOP = "com.loca.app.action.STOP_TRACKING"
        const val ACTION_PAUSE = "com.loca.app.action.PAUSE_TRACKING"
        const val ACTION_RESUME = "com.loca.app.action.RESUME_TRACKING"
        const val ACTION_SET_MODE = "com.loca.app.action.SET_MODE"

        const val EXTRA_MODE = "extra_tracking_mode"

        private val _isServiceRunning = MutableStateFlow(false)
        val isServiceRunning: StateFlow<Boolean> = _isServiceRunning.asStateFlow()

        private val _isPaused = MutableStateFlow(false)
        val isPaused: StateFlow<Boolean> = _isPaused.asStateFlow()

        private val _sharingState = MutableStateFlow(com.loca.app.data.model.SharingState.STOPPED)
        val sharingState: StateFlow<com.loca.app.data.model.SharingState> = _sharingState.asStateFlow()

        private val _currentMode = MutableStateFlow(TrackingMode.BALANCED)
        val currentMode: StateFlow<TrackingMode> = _currentMode.asStateFlow()

        private val _lastGpsFixTimestamp = MutableStateFlow(0L)
        val lastGpsFixTimestamp: StateFlow<Long> = _lastGpsFixTimestamp.asStateFlow()

        private val _lastSuccessfulUploadTimestamp = MutableStateFlow(0L)
        val lastSuccessfulUploadTimestamp: StateFlow<Long> = _lastSuccessfulUploadTimestamp.asStateFlow()

        fun recordSuccessfulUpload(timestampMs: Long) {
            _lastSuccessfulUploadTimestamp.value = timestampMs
        }


        fun start(context: Context) {
            val intent = Intent(context, LocaLocationService::class.java).apply {
                action = ACTION_START
            }
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start service: ${e.message}")
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, LocaLocationService::class.java).apply {
                action = ACTION_STOP
            }
            try {
                context.startService(intent)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to stop service: ${e.message}")
            }
        }

        fun pause(context: Context) {
            val intent = Intent(context, LocaLocationService::class.java).apply {
                action = ACTION_PAUSE
            }
            try {
                context.startService(intent)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to pause service: ${e.message}")
            }
        }

        fun resume(context: Context) {
            val intent = Intent(context, LocaLocationService::class.java).apply {
                action = ACTION_RESUME
            }
            try {
                context.startService(intent)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to resume service: ${e.message}")
            }
        }

        fun setMode(context: Context, mode: TrackingMode) {
            val intent = Intent(context, LocaLocationService::class.java).apply {
                action = ACTION_SET_MODE
                putExtra(EXTRA_MODE, mode.name)
            }
            try {
                context.startService(intent)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to set tracking mode: ${e.message}")
            }
        }
    }
}
