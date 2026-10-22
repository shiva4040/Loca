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
    val sensorEngine: PhoneImpactSensorEngine = PhoneImpactSensorEngine(context, coroutineScope),
    val diagnosticsManager: ImpactDiagnosticsManager = ImpactDiagnosticsManager()
) : ImpactRepository {

    companion object {
        private const val TAG = "RealImpactRepository"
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

    private fun handleDetectedEvent(event: ImpactEvent) {
        val currentUserId = networkService.currentUserId
        val targetUser = if (currentUserId.isNotBlank()) currentUserId else "local_user"
        val currentCircleId = networkService.currentCircleId

        // 1. Persist locally in SQLite
        dbHelper.saveImpactEvent(event, targetUser, currentCircleId)
        refreshLocalEvents()

        com.loca.app.core.diagnostics.ImpactPipelineLogger.log(
            stage = com.loca.app.core.diagnostics.PipelineStage.REPOSITORY,
            message = "Impact event saved to local database: ${event.eventType.name} (ID: ${event.id.take(8)}...)",
            peakAccelMag = event.peakAcceleration,
            eventType = event.eventType.name,
            confidence = event.confidenceScore,
            severity = event.severity.name
        )

        // 2. Set active safety check for all classified drop and impact events
        if (event.eventType != ImpactEventType.NORMAL_MOTION) {
            _activeSafetyCheckEvent.value = event

            com.loca.app.core.diagnostics.ImpactPipelineLogger.log(
                stage = com.loca.app.core.diagnostics.PipelineStage.VIEWMODEL_UI,
                message = "Active safety confirmation check triggered for ${event.eventType.name}",
                eventType = event.eventType.name
            )

            // Trigger physical haptic feedback (vibration pattern)
            try {
                val vibrator = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                    (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? android.os.VibratorManager)?.defaultVibrator
                } else {
                    @Suppress("DEPRECATION")
                    context.getSystemService(Context.VIBRATOR_SERVICE) as? android.os.Vibrator
                }
                if (vibrator?.hasVibrator() == true) {
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                        vibrator.vibrate(android.os.VibrationEffect.createWaveform(longArrayOf(0, 180, 80, 250), -1))
                    } else {
                        @Suppress("DEPRECATION")
                        vibrator.vibrate(300L)
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Haptic vibration failed: ${e.message}")
            }

            // Trigger system notification
            try {
                com.loca.app.core.notification.LocaNotificationHelper.showGeneralAlert(
                    context = context,
                    notificationId = 10099,
                    title = "LOCA Impact Alert: ${event.eventType.label}",
                    body = "Impact impulse (${event.peakAcceleration.toInt()} m/s²) recorded. Please confirm you are safe."
                )
            } catch (e: Exception) {
                Log.w(TAG, "Notification alert failed: ${e.message}")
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
        }
        return started
    }

    override fun stopMonitoring() {
        sensorEngine.stopMonitoring()
        _isMonitoring.value = false
    }

    override suspend fun setSensitivity(sensitivity: AccidentSensitivity) {
        _sensitivity.value = sensitivity
        sensorEngine.sensitivity = sensitivity
    }

    override suspend fun respondToEvent(eventId: String, response: UserSafetyResponse) {
        val newEscalation = when (response) {
            UserSafetyResponse.USER_SAFE, UserSafetyResponse.NO_DAMAGE, UserSafetyResponse.DISMISSED ->
                ImpactEscalationStatus.CANCELLED
            UserSafetyResponse.NEED_HELP ->
                ImpactEscalationStatus.ALERT_SENT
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
    }

    override fun clear() {
        stopMonitoring()
        _recentImpactEvents.value = emptyList()
        _activeSafetyCheckEvent.value = null
    }
}
