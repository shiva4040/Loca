package com.loca.app.data.repository

import android.content.Context
import android.util.Log
import com.loca.app.core.detection.*
import com.loca.app.core.diagnostics.ImpactDiagnosticsManager
import com.loca.app.core.sensor.DeviceMotionContext
import com.loca.app.core.sensor.PhoneImpactSensorEngine
import com.loca.app.core.sensor.SensorCapabilityReport
import com.loca.app.core.sensor.SensorSample
import com.loca.app.data.local.OfflineQueueDbHelper
import com.loca.app.data.model.AccidentSensitivity
import com.loca.app.data.network.LocaNetworkService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * Phase 13 & 14: Real production-oriented implementation of ImpactRepository.
 * Manages sensor engine lifecycle, local SQLite event persistence,
 * offline queue synchronization, user safety responses, and developer replay.
 */
class RealImpactRepository(
    private val context: Context,
    private val networkService: LocaNetworkService,
    private val coroutineScope: CoroutineScope,
    override val alertAudioPlayer: com.loca.app.core.audio.AlertAudioPlayer = com.loca.app.core.audio.LocaAlertAudioPlayer(context),
    override val alertVibrator: com.loca.app.core.audio.AlertVibrator = com.loca.app.core.audio.LocaAlertVibrator(context),
    val sensorEngine: PhoneImpactSensorEngine = PhoneImpactSensorEngine(context, coroutineScope),
    val diagnosticsManager: ImpactDiagnosticsManager = ImpactDiagnosticsManager()
) : ImpactRepository {

    companion object {
        private const val TAG = "RealImpactRepository"
        const val STARTUP_GRACE_PERIOD_MILLIS: Long = 2500L
        const val AUDIO_ALERT_COOLDOWN_MILLIS: Long = 8000L

        fun isQualifyingRealImpact(
            event: ImpactEvent,
            appStartTimeMillis: Long = 0L,
            lastAlertTimestampMillis: Long = 0L,
            now: Long = System.currentTimeMillis()
        ): Boolean {
            // 1. Must be real physical sensor data, never synthetic, simulation, or replay
            if (event.source != EventSource.REAL_SENSOR) {
                return false
            }

            // 2. Exclude normal motion, gentle desk taps (MINOR_IMPACT), moderate bumps (MODERATE_IMPACT), braking, and noise
            val excludedTypes = setOf(
                ImpactEventType.NORMAL_MOTION,
                ImpactEventType.MINOR_IMPACT,
                ImpactEventType.MODERATE_IMPACT,
                ImpactEventType.HARD_BRAKING,
                ImpactEventType.INDETERMINATE
            )
            if (event.eventType in excludedTypes) {
                return false
            }

            // 3. Severity-based alert gating: Only HIGH or CRITICAL severity qualify for emergency alert/countdown
            if (!event.severity.isEmergencyWarranted) {
                return false
            }

            // 3. Minimum confidence requirement
            if (event.confidenceScore < 0.70f) {
                return false
            }

            // 4. Timestamp freshness: reject stale events (>3.0s old)
            if (now - event.detectedAtMillis > 3000L) {
                return false
            }

            // 5. Startup grace period: ignore events detected during initial app launch / sensor settling (first 2.5s)
            if (event.detectedAtMillis - appStartTimeMillis < STARTUP_GRACE_PERIOD_MILLIS) {
                return false
            }

            // 6. Cooldown deduplication: prevent continuous beeping on repeated impulses/bounces
            if (now - lastAlertTimestampMillis < AUDIO_ALERT_COOLDOWN_MILLIS) {
                return false
            }

            return true
        }
    }

    private val dbHelper = OfflineQueueDbHelper.getInstance(context)

    private val _isMonitoring = MutableStateFlow(false)
    override val isMonitoring: StateFlow<Boolean> = _isMonitoring.asStateFlow()

    private val _monitoringState = MutableStateFlow(ImpactMonitoringState.DISABLED)
    override val monitoringState: StateFlow<ImpactMonitoringState> = _monitoringState.asStateFlow()

    private val _capabilityReport = MutableStateFlow(sensorEngine.capabilityReport.value)
    override val capabilityReport: StateFlow<SensorCapabilityReport> = _capabilityReport.asStateFlow()

    private val _recentImpactEvents = MutableStateFlow<List<ImpactEvent>>(emptyList())
    override val recentImpactEvents: StateFlow<List<ImpactEvent>> = _recentImpactEvents.asStateFlow()

    private val _activeSafetyCheckEvent = MutableStateFlow<ImpactEvent?>(null)
    override val activeSafetyCheckEvent: StateFlow<ImpactEvent?> = _activeSafetyCheckEvent.asStateFlow()

    private val _sensitivity = MutableStateFlow(AccidentSensitivity.BALANCED)
    override val sensitivity: StateFlow<AccidentSensitivity> = _sensitivity.asStateFlow()

    override val liveSample: StateFlow<SensorSample?> = sensorEngine.liveSample
    override val liveStats: StateFlow<PhoneImpactSensorEngine.LiveEngineStats> = sensorEngine.liveStats

    init {
        // Collect sensor engine state
        coroutineScope.launch {
            sensorEngine.monitoringState.collect { state ->
                _monitoringState.value = state
            }
        }
        coroutineScope.launch {
            sensorEngine.isMonitoring.collect { monitoring ->
                _isMonitoring.value = monitoring
            }
        }
        coroutineScope.launch {
            sensorEngine.capabilityReport.collect { report ->
                _capabilityReport.value = report
            }
        }

        // Listen for detected impact events from engine
        coroutineScope.launch {
            sensorEngine.impactEvents.collect { event ->
                handleDetectedEvent(event)
            }
        }

        // Initial load of local events
        refreshLocalEvents()
    }

    private fun refreshLocalEvents() {
        val currentUserId = networkService.currentUserId
        val targetUser = if (currentUserId.isNotBlank()) currentUserId else "local_user"
        val events = dbHelper.getRecentImpactEvents(targetUser)
        _recentImpactEvents.value = events
    }

    private val appStartTimeMillis: Long = System.currentTimeMillis()
    private var lastAudioAlertTimestampMillis: Long = 0L
    private val audioAlertCooldownMillis: Long = 8000L // 8.0s cooldown between real impact audio alerts

    internal fun isQualifyingRealImpactForAudio(
        event: ImpactEvent,
        now: Long = System.currentTimeMillis()
    ): Boolean {
        val qualifies = isQualifyingRealImpact(
            event = event,
            appStartTimeMillis = appStartTimeMillis,
            lastAlertTimestampMillis = lastAudioAlertTimestampMillis,
            now = now
        )
        if (!qualifies) {
            Log.d(TAG, "Audio alert suppressed for event ${event.eventType.name}: source=${event.source}, conf=${event.confidenceScore}")
        }
        return qualifies
    }


    private fun handleDetectedEvent(event: ImpactEvent) {
        val currentUserId = networkService.currentUserId
        val targetUser = if (currentUserId.isNotBlank()) currentUserId else "local_user"
        val currentCircleId = networkService.currentCircleId
        val currentUserName = try {
            com.loca.app.LocaApplication.instance.authRepository.currentUser.value?.name ?: "Circle Member"
        } catch (_: Exception) { "Circle Member" }
        val deviceName = "${android.os.Build.MANUFACTURER.replaceFirstChar { if (it.isLowerCase()) it.titlecase(java.util.Locale.getDefault()) else it.toString() }} ${android.os.Build.MODEL}"
        val deviceId = try {
            android.provider.Settings.Secure.getString(context.contentResolver, android.provider.Settings.Secure.ANDROID_ID) ?: "device-main"
        } catch (_: Exception) { "device-main" }

        val enrichedEvent = event.copy(
            circleId = currentCircleId.takeIf { it.isNotBlank() },
            detectedByUserId = targetUser,
            detectedByUserName = currentUserName,
            detectedByDeviceId = deviceId,
            detectedByDeviceName = deviceName,
            affectedUserId = targetUser,
            affectedUserName = currentUserName
        )

        // 1. Persist locally in SQLite
        dbHelper.saveImpactEvent(enrichedEvent, targetUser, currentCircleId)
        refreshLocalEvents()

        com.loca.app.core.diagnostics.ImpactPipelineLogger.log(
            stage = com.loca.app.core.diagnostics.PipelineStage.REPOSITORY,
            message = "Impact event saved to local database: ${enrichedEvent.eventType.name} (Member: $currentUserName, Device: $deviceName)",
            peakAccelMag = enrichedEvent.peakAcceleration,
            eventType = enrichedEvent.eventType.name,
            confidence = enrichedEvent.confidenceScore,
            severity = enrichedEvent.severity.name
        )

        // 2. Set active safety check ONLY for validated qualifying dangerous impacts (HIGH_IMPACT or SEVERE_IMPACT / HIGH or CRITICAL severity)
        // NORMAL_MOTION, MINOR_IMPACT, and MODERATE_IMPACT are saved for review/diagnostics, but NEVER trigger emergency warnings, sirens, countdowns, or SOS
        val requiresSafetyConfirmation = enrichedEvent.severity.isEmergencyWarranted &&
            enrichedEvent.confidenceScore >= 0.70f &&
            enrichedEvent.eventType !in setOf(
                ImpactEventType.NORMAL_MOTION,
                ImpactEventType.MINOR_IMPACT,
                ImpactEventType.MODERATE_IMPACT,
                ImpactEventType.HARD_BRAKING,
                ImpactEventType.INDETERMINATE
            )

        if (requiresSafetyConfirmation) {
            _activeSafetyCheckEvent.value = enrichedEvent
        } else if (
            enrichedEvent.eventType == ImpactEventType.POSSIBLE_PHONE_DROP &&
            enrichedEvent.confidenceScore >= 0.70f &&
            runCatching { com.loca.app.LocaApplication.instance.locaPreferences.phoneDropAlertEnabled }.getOrDefault(true)
        ) {
            // Surface Life360-style check-in & local notification when a high-confidence phone drop is recorded
            _activeSafetyCheckEvent.value = enrichedEvent
            runCatching {
                com.loca.app.core.notification.LocaNotificationHelper.showGeneralAlert(
                    context = context,
                    notificationId = (enrichedEvent.detectedAtMillis % 100000).toInt() + 2000,
                    title = "Phone Drop Detected",
                    body = "Possible impact recorded (${(enrichedEvent.confidenceScore * 100).toInt()}% confidence). Open Loca to confirm you're safe."
                )
            }
            com.loca.app.core.diagnostics.ImpactPipelineLogger.log(
                stage = com.loca.app.core.diagnostics.PipelineStage.VIEWMODEL_UI,
                message = "Phone drop recorded, notification posted & safety check surfaced (${(enrichedEvent.confidenceScore * 100).toInt()}%)",
                eventType = enrichedEvent.eventType.name,
                severity = enrichedEvent.severity.name
            )
        }
        if (requiresSafetyConfirmation) {

            com.loca.app.core.diagnostics.ImpactPipelineLogger.log(
                stage = com.loca.app.core.diagnostics.PipelineStage.VIEWMODEL_UI,
                message = "Active safety confirmation check triggered for ${enrichedEvent.eventType.name} (${enrichedEvent.severity.name})",
                eventType = enrichedEvent.eventType.name,
                severity = enrichedEvent.severity.name
            )

            // Trigger physical audible alert tone, notification, and emergency countdown ONLY for qualifying real-world impacts
            if (isQualifyingRealImpactForAudio(enrichedEvent)) {
                lastAudioAlertTimestampMillis = System.currentTimeMillis()
                val durationSec = try {
                    com.loca.app.LocaApplication.instance.locaPreferences.emergencyCountdownDurationSec
                } catch (_: Throwable) { 15 }

                // Initiate Emergency Countdown and Loud Repeating Alarm
                coroutineScope.launch {
                    try {
                        com.loca.app.LocaApplication.instance.emergencyRepository.startAccidentCountdown(enrichedEvent, durationSec)
                    } catch (e: Exception) {
                        Log.e(TAG, "Failed to start emergency countdown: ${e.message}")
                    }
                }

                // Trigger physical haptic feedback ONLY for qualifying emergency impacts
                try {
                    alertVibrator.vibrateEmergencyAlarm()
                } catch (e: Exception) {
                    Log.w(TAG, "Haptic vibration failed: ${e.message}")
                }

                sensorEngine.decisionEngine.stateMachine.transitionTo(ImpactMonitoringState.COUNTDOWN_ACTIVE, enrichedEvent.id)
                _monitoringState.value = ImpactMonitoringState.COUNTDOWN_ACTIVE
            }
        }

        // 3. Sync to backend asynchronously if user is authenticated and this is a real sensor event
        if (currentUserId.isNotBlank() && event.source == EventSource.REAL_SENSOR) {
            coroutineScope.launch(Dispatchers.IO) {
                uploadEventToBackend(event, currentUserId, currentCircleId)
            }
        }
    }

    private suspend fun uploadEventToBackend(event: ImpactEvent, userId: String, circleId: String) {
        if (circleId.isBlank()) return

        try {
            val payload = JSONObject().apply {
                put("id", event.id)
                put("circleId", circleId)
                put("eventType", event.eventType.name)
                put("detectedAt", event.detectedAtMillis)
                put("confidenceScore", event.confidenceScore)
                put("confidenceKind", event.confidenceKind.name)
                put("severity", event.severity.name)
                put("evidenceSummary", JSONObject(event.evidenceSummary))
                event.latitude?.let { put("latitude", it) }
                event.longitude?.let { put("longitude", it) }
                event.locationAccuracyM?.let { put("accuracy", it) }
                event.locationTimestampMillis?.let { put("locationTimestamp", it) }
            }

            networkService.apiPost("/impact/events", payload)
            dbHelper.markImpactEventSynced(event.id)
            Log.i(TAG, "Impact event ${event.id} synchronized with backend")
            refreshLocalEvents()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to sync impact event ${event.id} (offline queue retained): ${e.message}")
            // Retain unsynced in local SQLite for subsequent retry
        }
    }

    override fun startMonitoring(): Boolean {
        val started = sensorEngine.startMonitoring()
        if (started) {
            _isMonitoring.value = true
            try {
                com.loca.app.core.sensor.LocaSafetyMonitoringService.start(context)
            } catch (e: Exception) {
                Log.w(TAG, "Could not start LocaSafetyMonitoringService: ${e.message}")
            }
        }
        return started
    }

    override fun stopMonitoring() {
        try {
            com.loca.app.core.sensor.LocaSafetyMonitoringService.stop(context)
        } catch (e: Exception) {
            Log.w(TAG, "Could not stop LocaSafetyMonitoringService: ${e.message}")
        }
        sensorEngine.stopMonitoring()
        _isMonitoring.value = false
    }

    override suspend fun setSensitivity(sensitivity: AccidentSensitivity) {
        _sensitivity.value = sensitivity
        sensorEngine.sensitivity = sensitivity
    }

    override suspend fun respondToEvent(eventId: String, response: UserSafetyResponse) {
        val newEscalation = when (response) {
            UserSafetyResponse.USER_SAFE, UserSafetyResponse.NO_DAMAGE, UserSafetyResponse.DISMISSED -> {
                // Cancel active emergency countdown & siren immediately
                try {
                    com.loca.app.LocaApplication.instance.emergencyRepository.markSafe()
                    sensorEngine.decisionEngine.stateMachine.transitionTo(ImpactMonitoringState.USER_CONFIRMED_SAFE, eventId)
                } catch (_: Exception) {}
                ImpactEscalationStatus.CANCELLED
            }
            UserSafetyResponse.NEED_HELP -> {
                try {
                    com.loca.app.LocaApplication.instance.emergencyRepository.triggerSOS("User Response")
                } catch (_: Exception) {}
                ImpactEscalationStatus.ALERT_SENT
            }
            else -> ImpactEscalationStatus.NONE
        }

        // 1. Update SQLite
        dbHelper.updateImpactUserResponse(eventId, response, newEscalation)
        if (_activeSafetyCheckEvent.value?.id == eventId) {
            _activeSafetyCheckEvent.value = null
        }
        refreshLocalEvents()

        // 2. Post response to backend
        coroutineScope.launch(Dispatchers.IO) {
            try {
                val payload = JSONObject().apply {
                    put("response", response.name)
                }
                networkService.apiPost("/impact/events/$eventId/respond", payload)
                dbHelper.markImpactEventSynced(eventId)
                Log.i(TAG, "Impact response for $eventId synchronized")
            } catch (e: Exception) {
                Log.w(TAG, "Failed to submit impact response online: ${e.message}")
            }
        }
    }

    override suspend fun syncPendingEvents() {
        val currentUserId = networkService.currentUserId
        val currentCircleId = networkService.currentCircleId
        if (currentUserId.isBlank() || currentCircleId.isBlank()) return

        val unsynced = dbHelper.getUnsyncedImpactEvents(currentUserId)
        for (event in unsynced) {
            uploadEventToBackend(event, currentUserId, currentCircleId)
        }
    }

    override fun runDiagnosticReplay(
        scenarioName: String,
        samples: List<SensorSample>
    ): ImpactDiagnosticsManager.DiagnosticReplayReport {
        return diagnosticsManager.replaySampleSequence(scenarioName, samples, sensorEngine.motionContext)
    }

    override fun startRealSensorRecording() {
        sensorEngine.startRealSensorRecording()
    }

    override fun stopAndEvaluateRealSensorRecording(): PhoneImpactSensorEngine.RealSensorTestResult {
        val result = sensorEngine.stopAndEvaluateRealSensorRecording()
        if (result.detected) {
            val event = ImpactEvent(
                id = java.util.UUID.randomUUID().toString(),
                eventType = result.classifiedEvent,
                detectedAtMillis = System.currentTimeMillis(),
                confidenceScore = result.confidence,
                confidenceKind = ConfidenceKind.RULE_BASED,
                severity = result.severity,
                evidenceSummary = mapOf(
                    "source" to "REAL_SENSOR_TEST",
                    "peakDynamicAccelMs2" to result.peakDynamicAccel,
                    "peakRawAccelMs2" to result.peakRawAccel,
                    "freeFallDurationMs" to result.freeFallDurationMs,
                    "summary" to result.summary
                ),
                source = EventSource.REAL_SENSOR,
                userResponse = UserSafetyResponse.PENDING
            )
            handleDetectedEvent(event)
        }
        return result
    }

    override suspend fun deleteEvent(eventId: String) {
        dbHelper.deleteImpactEvent(eventId)
        refreshLocalEvents()
    }

    override suspend fun clearEventHistory() {
        val currentUserId = networkService.currentUserId
        dbHelper.clearImpactEvents(currentUserId)
        refreshLocalEvents()
    }

    override fun dismissActiveSafetyCheck() {
        _activeSafetyCheckEvent.value = null
        try {
            alertVibrator.cancelVibration()
        } catch (_: Exception) {}
        coroutineScope.launch {
            try {
                com.loca.app.LocaApplication.instance.emergencyRepository.markSafe()
            } catch (_: Exception) {}
        }
    }

    override fun playTestAlertBeep(): com.loca.app.core.audio.AudioPlaybackResult {
        return alertAudioPlayer.playAlertTone(isTest = true)
    }

    override fun clear() {
        stopMonitoring()
        try {
            alertVibrator.cancelVibration()
        } catch (_: Exception) {}
        _recentImpactEvents.value = emptyList()
        _activeSafetyCheckEvent.value = null
    }
}
