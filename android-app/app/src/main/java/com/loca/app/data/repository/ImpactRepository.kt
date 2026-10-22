package com.loca.app.data.repository

import com.loca.app.core.detection.*
import com.loca.app.core.diagnostics.ImpactDiagnosticsManager
import com.loca.app.core.sensor.PhoneImpactSensorEngine
import com.loca.app.core.sensor.SensorCapabilityReport
import com.loca.app.core.sensor.SensorSample
import com.loca.app.data.model.AccidentSensitivity
import kotlinx.coroutines.flow.StateFlow

interface ImpactRepository {
    val isMonitoring: StateFlow<Boolean>
    val monitoringState: StateFlow<ImpactMonitoringState>
    val capabilityReport: StateFlow<SensorCapabilityReport>
    val recentImpactEvents: StateFlow<List<ImpactEvent>>
    val activeSafetyCheckEvent: StateFlow<ImpactEvent?>
    val sensitivity: StateFlow<AccidentSensitivity>
    val liveSample: StateFlow<SensorSample?>
    val liveStats: StateFlow<PhoneImpactSensorEngine.LiveEngineStats>

    fun startMonitoring(): Boolean
    fun stopMonitoring()
    suspend fun setSensitivity(sensitivity: AccidentSensitivity)
    suspend fun respondToEvent(eventId: String, response: UserSafetyResponse)
    suspend fun syncPendingEvents()
    fun runDiagnosticReplay(scenarioName: String, samples: List<SensorSample>): ImpactDiagnosticsManager.DiagnosticReplayReport
    fun startRealSensorRecording()
    fun stopAndEvaluateRealSensorRecording(): PhoneImpactSensorEngine.RealSensorTestResult
    suspend fun deleteEvent(eventId: String)
    suspend fun clearEventHistory()
    fun dismissActiveSafetyCheck()
    fun clear()
}
