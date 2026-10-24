package com.loca.app.feature.safety

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.loca.app.LocaApplication
import com.loca.app.core.detection.*
import com.loca.app.core.diagnostics.ImpactDiagnosticsManager
import com.loca.app.core.sensor.SensorCapabilityReport
import com.loca.app.data.model.AccidentSensitivity
import com.loca.app.data.model.Incident
import com.loca.app.data.model.SafetyScore
import com.loca.app.data.repository.ImpactRepository
import com.loca.app.data.repository.SafetyRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class RealSensorTestStage(val label: String) {
    IDLE("Ready"),
    SENSOR_NOT_REGISTERED("Sensor Not Registered"),
    WAITING_FOR_SAMPLES("Waiting for Samples"),
    BASELINE("Collecting Baseline"),
    MONITORING("Monitoring Stream"),
    RECORDING("Recording Movement"),
    CANDIDATE_DETECTED("Candidate Detected"),
    EVENT_CLASSIFIED("Event Classified"),
    NO_IMPACT_DETECTED("No Impact Detected"),
    MONITORING_STOPPED("Monitoring Stopped"),
    DETECTION_ERROR("Detection Error"),
    COMPLETED("Test Completed")
}

data class SafetyUiState(
    val safetyScore: SafetyScore = SafetyScore(),
    val accidentProtectionActive: Boolean = true,
    val selectedIncident: Incident? = null,
    val isImpactMonitoring: Boolean = false,
    val impactMonitoringState: ImpactMonitoringState = ImpactMonitoringState.DISABLED,
    val capabilityReport: SensorCapabilityReport? = null,
    val recentImpactEvents: List<ImpactEvent> = emptyList(),
    val activeSafetyCheckEvent: ImpactEvent? = null,
    val sensitivity: AccidentSensitivity = AccidentSensitivity.BALANCED,
    val diagnosticReport: ImpactDiagnosticsManager.DiagnosticReplayReport? = null,
    val isDiagnosticsOpen: Boolean = false,
    val liveSample: com.loca.app.core.sensor.SensorSample? = null,
    val liveStats: com.loca.app.core.sensor.PhoneImpactSensorEngine.LiveEngineStats = com.loca.app.core.sensor.PhoneImpactSensorEngine.LiveEngineStats(),
    val labTestResults: List<com.loca.app.core.diagnostics.LabTestResult> = emptyList(),
    val isLabRunning: Boolean = false,
    val activeTestDetail: com.loca.app.core.diagnostics.LabTestResult? = null,
    val realSensorTestStage: RealSensorTestStage = RealSensorTestStage.IDLE,
    val realSensorTestCountdown: Int = 0,
    val realSensorTestResult: com.loca.app.core.sensor.PhoneImpactSensorEngine.RealSensorTestResult? = null,
    val pipelineTraces: List<com.loca.app.core.diagnostics.PipelineTraceEntry> = emptyList(),
    val generatedReportText: String? = null,
    val audioDiagnostics: com.loca.app.core.audio.AudioDiagnosticsInfo? = null,
    val audioPlaybackResult: com.loca.app.core.audio.AudioPlaybackResult? = null,
    val isTestingAudio: Boolean = false,
    val countdownDurationSec: Int = 15,
    val isTestingEmergencyAlarm: Boolean = false
) {
    val monitoringStatus: String
        get() = when {
            !accidentProtectionActive || !isImpactMonitoring -> "STOPPED"
            capabilityReport?.isDegraded == true || impactMonitoringState == ImpactMonitoringState.DEGRADED -> "DEGRADED"
            else -> "ACTIVE"
        }
}

class SafetyViewModel(
    private val safetyRepository: SafetyRepository = LocaApplication.instance.safetyRepository,
    private val impactRepository: ImpactRepository = LocaApplication.instance.impactRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(SafetyUiState())
    val uiState: StateFlow<SafetyUiState> = _uiState.asStateFlow()

    private val labRunner = com.loca.app.core.diagnostics.ImpactTestLabRunner(LocaApplication.instance)

    init {
        viewModelScope.launch {
            safetyRepository.safetyScore.collect { score ->
                _uiState.update { it.copy(safetyScore = score) }
            }
        }
        viewModelScope.launch {
            safetyRepository.accidentProtectionActive.collect { active ->
                _uiState.update { it.copy(accidentProtectionActive = active) }
            }
        }
        viewModelScope.launch {
            impactRepository.isMonitoring.collect { monitoring ->
                _uiState.update { it.copy(isImpactMonitoring = monitoring) }
            }
        }
        viewModelScope.launch {
            impactRepository.monitoringState.collect { state ->
                _uiState.update { it.copy(impactMonitoringState = state) }
            }
        }
        viewModelScope.launch {
            impactRepository.capabilityReport.collect { report ->
                _uiState.update { it.copy(capabilityReport = report) }
            }
        }
        viewModelScope.launch {
            impactRepository.recentImpactEvents.collect { events ->
                _uiState.update { it.copy(recentImpactEvents = events) }
            }
        }
        viewModelScope.launch {
            impactRepository.activeSafetyCheckEvent.collect { event ->
                _uiState.update { it.copy(activeSafetyCheckEvent = event) }
            }
        }
        viewModelScope.launch {
            impactRepository.sensitivity.collect { sens ->
                _uiState.update { it.copy(sensitivity = sens) }
            }
        }
        viewModelScope.launch {
            impactRepository.liveSample.collect { sample ->
                _uiState.update { it.copy(liveSample = sample) }
            }
        }
        viewModelScope.launch {
            impactRepository.liveStats.collect { stats ->
                _uiState.update { it.copy(liveStats = stats) }
            }
        }
        viewModelScope.launch {
            com.loca.app.core.diagnostics.ImpactPipelineLogger.liveTrace.collect { traces ->
                _uiState.update { it.copy(pipelineTraces = traces) }
            }
        }
        viewModelScope.launch {
            impactRepository.alertAudioPlayer.lastPlaybackResult.collect { result ->
                _uiState.update { it.copy(audioPlaybackResult = result) }
            }
        }

        viewModelScope.launch {
            safetyRepository.refreshSafetyScore()
            impactRepository.syncPendingEvents()
            initLabTests()
            refreshAudioDiagnostics()
            val initialSec = try {
                LocaApplication.instance.locaPreferences.emergencyCountdownDurationSec
            } catch (_: Throwable) { 15 }
            _uiState.update { it.copy(countdownDurationSec = initialSec) }
        }
    }

    fun setCountdownDuration(seconds: Int) {
        val clamped = seconds.coerceIn(5, 60)
        try {
            LocaApplication.instance.locaPreferences.emergencyCountdownDurationSec = clamped
        } catch (_: Throwable) {}
        _uiState.update { it.copy(countdownDurationSec = clamped) }
    }

    fun testEmergencyAlarm(durationSec: Int = 4) {
        _uiState.update { it.copy(isTestingEmergencyAlarm = true) }
        viewModelScope.launch {
            try {
                val res = impactRepository.alertAudioPlayer.startEmergencyAlarm(durationSec, isTest = true)
                _uiState.update { it.copy(audioPlaybackResult = res) }
                kotlinx.coroutines.delay((durationSec * 1000L) + 500L)
            } finally {
                _uiState.update { it.copy(isTestingEmergencyAlarm = false) }
                refreshAudioDiagnostics()
            }
        }
    }

    fun stopEmergencyAlarm() {
        impactRepository.alertAudioPlayer.stopEmergencyAlarm()
        _uiState.update { it.copy(isTestingEmergencyAlarm = false) }
        refreshAudioDiagnostics()
    }

    private fun initLabTests() {
        val initialTests = listOf(
            "stationary_phone" to "Stationary Phone",
            "normal_walking" to "Normal Walking & Motion",
            "pickup_placement" to "Phone Pickup & Placement",
            "gentle_desk_tap" to "Gentle Desk Tap",
            "strong_desk_tap" to "Strong Desk Tap",
            "simulated_free_fall" to "Simulated Free-Fall & Drop Impact",
            "impact_no_freefall" to "Impact Without Free-Fall Phase",
            "short_accel_spike" to "Short Acceleration Spike Handling",
            "noisy_sensor" to "Noisy Sensor Input Rejection",
            "missing_gyro" to "Missing Optional Gyroscope Fallback",
            "optional_sensor_fallback" to "Optional Sensor Fallback",
            "stale_samples" to "Stale Sensor Sample Protection",
            "duplicate_events" to "Duplicate Sensor Event Filtering",
            "cooldown_repeated" to "Cooldown & Repeated Impact Suppression",
            "stop_restart" to "Monitoring Stop & Restart Lifecycle",
            "confidence_unknown" to "Confidence Estimation on Unknown Events",
            "event_persistence" to "Event Persistence & SQLite Integrity",
            "ui_state_propagation" to "UI State Flow Propagation",
            "safety_confirmation" to "Safety Confirmation Flow ('I'm Safe')",
            "simulation_isolation" to "Simulation Isolation from Emergency Dispatch"
        ).map { (id, name) ->
            com.loca.app.core.diagnostics.LabTestResult(
                id = id,
                name = name,
                description = "Executes $name scenario through production pipeline.",
                isSynthetic = true,
                expectedResult = "PASS",
                actualResult = "Not yet run",
                status = com.loca.app.core.diagnostics.LabTestStatus.NOT_RUN,
                passed = false,
                measuredValues = emptyMap()
            )
        }
        _uiState.update { it.copy(labTestResults = initialTests) }
    }

    fun toggleImpactMonitoring() {
        viewModelScope.launch {
            if (_uiState.value.isImpactMonitoring) {
                impactRepository.stopMonitoring()
            } else {
                impactRepository.startMonitoring()
            }
        }
    }

    fun toggleAccidentProtection() {
        viewModelScope.launch {
            val newState = !_uiState.value.accidentProtectionActive
            safetyRepository.setAccidentProtection(newState)
        }
    }

    fun setSensitivity(sensitivity: AccidentSensitivity) {
        viewModelScope.launch {
            impactRepository.setSensitivity(sensitivity)
            safetyRepository.setSensitivity(sensitivity)
        }
    }

    fun respondToImpactEvent(eventId: String, response: UserSafetyResponse) {
        viewModelScope.launch {
            impactRepository.respondToEvent(eventId, response)
        }
    }

    fun dismissSafetyCheck() {
        impactRepository.dismissActiveSafetyCheck()
    }

    fun runDiagnosticReplay(scenarioType: ImpactEventType) {
        viewModelScope.launch {
            val diagManager = ImpactDiagnosticsManager()
            val samples = diagManager.generateSyntheticTrace(scenarioType)
            val report = impactRepository.runDiagnosticReplay(scenarioType.name, samples)
            _uiState.update { it.copy(diagnosticReport = report) }
        }
    }

    fun setDiagnosticsOpen(open: Boolean) {
        _uiState.update { it.copy(isDiagnosticsOpen = open) }
    }

    fun selectIncident(incident: Incident?) {
        _uiState.update { it.copy(selectedIncident = incident) }
    }

    fun runAllLabTests() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLabRunning = true) }
            val results = labRunner.runAllTests()
            _uiState.update { it.copy(labTestResults = results, isLabRunning = false) }
        }
    }

    fun runSingleLabTest(testId: String) {
        viewModelScope.launch {
            _uiState.update { state ->
                val updated = state.labTestResults.map {
                    if (it.id == testId) it.copy(status = com.loca.app.core.diagnostics.LabTestStatus.RUNNING) else it
                }
                state.copy(labTestResults = updated)
            }
            val result = labRunner.runTestById(testId)
            _uiState.update { state ->
                val updated = state.labTestResults.map {
                    if (it.id == testId) result else it
                }
                state.copy(labTestResults = updated, activeTestDetail = result)
            }
        }
    }

    fun setActiveTestDetail(result: com.loca.app.core.diagnostics.LabTestResult?) {
        _uiState.update { it.copy(activeTestDetail = result) }
    }

    fun startRealSensorTest() {
        viewModelScope.launch {
            val report = _uiState.value.capabilityReport
            if (report != null && !report.hasAccelerometer) {
                _uiState.update {
                    it.copy(
                        realSensorTestStage = RealSensorTestStage.SENSOR_NOT_REGISTERED,
                        realSensorTestResult = com.loca.app.core.sensor.PhoneImpactSensorEngine.RealSensorTestResult(
                            stateName = "SENSOR_NOT_REGISTERED",
                            summary = "Hardware Accelerometer is not available on this device."
                        )
                    )
                }
                return@launch
            }

            if (!_uiState.value.isImpactMonitoring) {
                _uiState.update { it.copy(realSensorTestStage = RealSensorTestStage.WAITING_FOR_SAMPLES) }
                val started = impactRepository.startMonitoring()
                if (!started) {
                    _uiState.update {
                        it.copy(
                            realSensorTestStage = RealSensorTestStage.DETECTION_ERROR,
                            realSensorTestResult = com.loca.app.core.sensor.PhoneImpactSensorEngine.RealSensorTestResult(
                                stateName = "DETECTION_ERROR",
                                summary = "Failed to register sensor listeners with Android SensorManager."
                            )
                        )
                    }
                    return@launch
                }
                // Wait briefly for live stream to start producing samples
                kotlinx.coroutines.delay(600L)
            }

            _uiState.update { it.copy(realSensorTestStage = RealSensorTestStage.MONITORING) }
            kotlinx.coroutines.delay(300L)

            // Phase 1: Baseline collection (2s)
            _uiState.update {
                it.copy(
                    realSensorTestStage = RealSensorTestStage.BASELINE,
                    realSensorTestCountdown = 2,
                    realSensorTestResult = null
                )
            }
            repeat(2) { idx ->
                _uiState.update { it.copy(realSensorTestCountdown = 2 - idx) }
                kotlinx.coroutines.delay(1000L)
            }

            // Phase 2: Recording (3s)
            impactRepository.startRealSensorRecording()
            _uiState.update {
                it.copy(
                    realSensorTestStage = RealSensorTestStage.RECORDING,
                    realSensorTestCountdown = 3
                )
            }
            repeat(3) { idx ->
                _uiState.update { it.copy(realSensorTestCountdown = 3 - idx) }
                kotlinx.coroutines.delay(1000L)
            }

            // Phase 3: Evaluating & classifying against production thresholds
            kotlinx.coroutines.delay(200L)
            val result = impactRepository.stopAndEvaluateRealSensorRecording()

            val finalStage = if (result.detected) {
                RealSensorTestStage.EVENT_CLASSIFIED
            } else if (result.samplesRecorded == 0) {
                RealSensorTestStage.WAITING_FOR_SAMPLES
            } else {
                RealSensorTestStage.NO_IMPACT_DETECTED
            }

            _uiState.update {
                it.copy(
                    realSensorTestStage = finalStage,
                    realSensorTestResult = result
                )
            }
        }
    }

    fun cancelRealSensorTest() {
        impactRepository.stopAndEvaluateRealSensorRecording() // flush buffer
        _uiState.update {
            it.copy(
                realSensorTestStage = RealSensorTestStage.MONITORING_STOPPED,
                realSensorTestCountdown = 0
            )
        }
    }

    fun testAlertBeep() {
        viewModelScope.launch {
            _uiState.update { it.copy(isTestingAudio = true) }
            val result = impactRepository.playTestAlertBeep()
            val diag = impactRepository.alertAudioPlayer.getDiagnostics()
            _uiState.update {
                it.copy(
                    isTestingAudio = false,
                    audioPlaybackResult = result,
                    audioDiagnostics = diag
                )
            }
        }
    }

    fun refreshAudioDiagnostics() {
        val diag = impactRepository.alertAudioPlayer.getDiagnostics()
        _uiState.update { it.copy(audioDiagnostics = diag) }
    }

    fun deleteImpactEvent(eventId: String) {
        viewModelScope.launch {
            impactRepository.deleteEvent(eventId)
        }
    }

    fun clearEventHistory() {
        viewModelScope.launch {
            impactRepository.clearEventHistory()
        }
    }

    fun generateComprehensiveReport(): String {
        val state = _uiState.value
        val dateFormat = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", java.util.Locale.getDefault())
        val timestamp = dateFormat.format(java.util.Date())

        val sb = StringBuilder()
        sb.appendLine("================================================================================")
        sb.appendLine("LOCA IMPACT DETECTION & SENSOR CENTER — COMPREHENSIVE DIAGNOSTIC REPORT")
        sb.appendLine("================================================================================")
        sb.appendLine("Timestamp             : $timestamp")
        sb.appendLine("Device Model          : ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL} (${android.os.Build.DEVICE})")
        sb.appendLine("Android OS Version    : Android ${android.os.Build.VERSION.RELEASE} (API Level ${android.os.Build.VERSION.SDK_INT})")
        sb.appendLine("Application Edition   : LOCA Android Native Kotlin Edition (v2.4.0-prod)")
        sb.appendLine()

        sb.appendLine("--------------------------------------------------------------------------------")
        sb.appendLine("1. SENSOR MONITORING ENGINE LIFECYCLE & LIVE STATS")
        sb.appendLine("--------------------------------------------------------------------------------")
        sb.appendLine("Monitoring Status     : ${state.impactMonitoringState}")
        sb.appendLine("Is Monitoring Active  : ${state.isImpactMonitoring}")
        sb.appendLine("Hardware Accelerometer: ${if (state.capabilityReport?.hasAccelerometer == true) "AVAILABLE" else "UNAVAILABLE"}")
        sb.appendLine("Linear Acceleration   : ${if (state.capabilityReport?.hasLinearAcceleration == true) "AVAILABLE" else "UNAVAILABLE"}")
        sb.appendLine("Gyroscope (Optional)  : ${if (state.capabilityReport?.hasGyroscope == true) "AVAILABLE" else "ABSENT (Optional Fallback Active)"}")
        sb.appendLine("Barometer (Optional)  : ${if (state.capabilityReport?.hasBarometer == true) "AVAILABLE" else "ABSENT (Optional)"}")
        sb.appendLine("Configured Rate       : ${state.capabilityReport?.configuredSamplingRateHz ?: 50} Hz")
        sb.appendLine("Actual Sampling Rate  : ${"%.1f".format(state.liveStats.samplingRateHz)} Hz")
        sb.appendLine("Total Samples Received: ${state.liveStats.samplesReceived}")
        sb.appendLine("Monitoring Uptime     : ${state.liveStats.uptimeMs / 1000}s")
        sb.appendLine("Current Sensitivity   : ${state.sensitivity.name}")
        sb.appendLine("Stream Freshness      : ${if (state.liveStats.isStale) "STALE STREAM DETECTED" else "HEALTHY LIVE STREAM"}")
        sb.appendLine()

        sb.appendLine("--------------------------------------------------------------------------------")
        sb.appendLine("2. IMPACT TEST LAB RESULTS (${state.labTestResults.size} SCENARIOS)")
        sb.appendLine("--------------------------------------------------------------------------------")
        if (state.labTestResults.isEmpty()) {
            sb.appendLine("Impact Test Lab has not been executed yet.")
        } else {
            val passCount = state.labTestResults.count { it.passed }
            sb.appendLine("Summary: $passCount / ${state.labTestResults.size} Passed")
            sb.appendLine()
            state.labTestResults.forEachIndexed { i, test ->
                val num = i + 1
                sb.appendLine("[$num] [${test.status}] ${test.name}")
                sb.appendLine("    Expected : ${test.expectedResult}")
                sb.appendLine("    Actual   : ${test.actualResult}")
                if (test.measuredValues.isNotEmpty()) {
                    sb.appendLine("    Metrics  : ${test.measuredValues.entries.joinToString(", ") { "${it.key}=${it.value}" }}")
                }
                if (test.failureReason != null) {
                    sb.appendLine("    Failure  : ${test.failureReason}")
                }
                sb.appendLine("    Time     : ${test.executionDurationMs}ms (Synthetic=${test.isSynthetic})")
            }
        }
        sb.appendLine()

        sb.appendLine("--------------------------------------------------------------------------------")
        sb.appendLine("3. REAL HARDWARE SENSOR TEST OUTCOME")
        sb.appendLine("--------------------------------------------------------------------------------")
        val realRes = state.realSensorTestResult
        if (realRes == null) {
            sb.appendLine("No physical sensor test executed in this session.")
        } else {
            sb.appendLine("Samples Recorded : ${realRes.samplesRecorded}")
            sb.appendLine("Duration         : ${realRes.durationMs}ms")
            sb.appendLine("Peak Acceleration: ${"%.2f".format(realRes.peakAcceleration)} m/s²")
            sb.appendLine("Verdict          : ${realRes.verdict}")
            if (realRes.detectedEvent != null) {
                sb.appendLine("Classified Event : ${realRes.detectedEvent.eventType} (Severity: ${realRes.detectedEvent.severity})")
                sb.appendLine("Confidence Score : ${"%.2f".format(realRes.detectedEvent.confidenceScore)}")
                sb.appendLine("Primary Reason   : ${realRes.detectedEvent.primaryReason}")
            }
        }
        sb.appendLine()

        sb.appendLine("--------------------------------------------------------------------------------")
        sb.appendLine("4. RECORDED IMPACT EVENT HISTORY (${state.recentImpactEvents.size} EVENTS)")
        sb.appendLine("--------------------------------------------------------------------------------")
        if (state.recentImpactEvents.isEmpty()) {
            sb.appendLine("No impact events recorded in local database.")
        } else {
            state.recentImpactEvents.forEachIndexed { idx, evt ->
                val dt = dateFormat.format(java.util.Date(evt.detectedAtMillis))
                sb.appendLine("[${idx + 1}] $dt | ${evt.eventType} | Peak: ${"%.1f".format(evt.peakAcceleration)} m/s² | Source: ${evt.source}")
                sb.appendLine("    Severity: ${evt.severity} | Conf: ${"%.2f".format(evt.confidenceScore)} | Safe Response: ${evt.userResponse ?: "None"}")
                sb.appendLine("    Reason: ${evt.primaryReason}")
            }
        }
        sb.appendLine()
        sb.appendLine("--------------------------------------------------------------------------------")
        sb.appendLine("5. AUDIO ALERT SUBSYSTEM & TEST BEEP STATUS")
        sb.appendLine("--------------------------------------------------------------------------------")
        val audioDiag = state.audioDiagnostics
        val lastAudio = state.audioPlaybackResult
        if (audioDiag == null) {
            sb.appendLine("Audio diagnostics not loaded.")
        } else {
            sb.appendLine("Ringer Mode           : ${audioDiag.ringerMode}")
            sb.appendLine("Stream Volume         : ${audioDiag.currentVolume} / ${audioDiag.maxVolume} (${if (audioDiag.isVolumeMuted) "MUTED" else "AUDIBLE"})")
            sb.appendLine("Bundled Beep Resource : ${if (audioDiag.bundledResourceValid) "VALID (loca_alert_beep.wav)" else "INVALID / MISSING"}")
            sb.appendLine("Headset / BT Status   : Wired=${audioDiag.isWiredHeadsetOn}, BT-A2DP=${audioDiag.isBluetoothA2dpOn}, Speaker=${audioDiag.isSpeakerphoneOn}")
            sb.appendLine("Last Playback State   : ${lastAudio?.state ?: "IDLE"}")
            sb.appendLine("Last Playback Method  : ${lastAudio?.playbackMethodUsed ?: "NONE"}")
            sb.appendLine("Last Playback Message : ${lastAudio?.message ?: "None"}")
            if (lastAudio?.errorDetails != null) {
                sb.appendLine("Last Audio Error      : ${lastAudio.errorDetails}")
            }
        }
        sb.appendLine()
        sb.appendLine("================================================================================")
        sb.appendLine("END OF LOCA IMPACT CENTER DIAGNOSTIC REPORT")
        sb.appendLine("================================================================================")

        val reportStr = sb.toString()
        _uiState.update { it.copy(generatedReportText = reportStr) }
        return reportStr
    }
}
