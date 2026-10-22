package com.loca.app.feature.diagnostics

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.loca.app.core.diagnostics.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SensorDiagnosticsUiState(
    val overallStatus: DiagnosticOverallStatus = DiagnosticOverallStatus.NOT_TESTED,
    val sensorItems: List<SensorDiagnosticItem> = emptyList(),
    val pipelineStages: List<PipelineStageReport> = emptyList(),
    val simulationResults: List<SimulatedScenarioResult> = emptyList(),
    val isLiveTesting: Boolean = false,
    val isPipelineRunning: Boolean = false,
    val isSimulating: Boolean = false,
    val selectedSensorType: Int? = null,
    val expandedSensorTypes: Set<Int> = emptySet(),
    val permissionsStatus: Map<String, Boolean> = emptyMap(),
    val exportedReport: String? = null,
    val toastMessage: String? = null,
    val selectedTab: Int = 0 // 0: Sensors, 1: Pipeline, 2: Simulation, 3: Summary & Export
)

class SensorDiagnosticsViewModel(
    application: Application
) : AndroidViewModel(application) {

    private val prober = SensorHardwareProber(application)
    private val verifier = PipelineDiagnosticVerifier(application)
    private val simRunner = SafeImpactSimulationRunner()
    private val reportExporter = DiagnosticReportExporter()

    private val _uiState = MutableStateFlow(SensorDiagnosticsUiState())
    val uiState: StateFlow<SensorDiagnosticsUiState> = _uiState.asStateFlow()

    init {
        // Collect sensor updates from prober
        viewModelScope.launch {
            prober.sensorItems.collect { items ->
                _uiState.update { current ->
                    val newOverall = computeOverallStatus(
                        current.isLiveTesting,
                        current.isPipelineRunning,
                        current.isSimulating,
                        items,
                        current.pipelineStages,
                        current.simulationResults
                    )
                    current.copy(sensorItems = items, overallStatus = newOverall)
                }
            }
        }

        viewModelScope.launch {
            prober.isTestingActive.collect { active ->
                _uiState.update { current ->
                    val newOverall = computeOverallStatus(
                        active,
                        current.isPipelineRunning,
                        current.isSimulating,
                        current.sensorItems,
                        current.pipelineStages,
                        current.simulationResults
                    )
                    current.copy(isLiveTesting = active, overallStatus = newOverall)
                }
            }
        }

        checkPermissions()
        refreshSensorAvailability()
    }

    fun checkPermissions() {
        val app = getApplication<Application>()
        val perms = mutableMapOf<String, Boolean>()

        perms["High Sampling Rate Sensors"] = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(app, Manifest.permission.HIGH_SAMPLING_RATE_SENSORS) == PackageManager.PERMISSION_GRANTED
        } else true

        perms["Activity Recognition"] = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContextCompat.checkSelfPermission(app, Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED
        } else true

        perms["Fine Location"] = ContextCompat.checkSelfPermission(app, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms["Post Notifications"] = ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        }

        _uiState.update { it.copy(permissionsStatus = perms) }
    }

    fun refreshSensorAvailability() {
        val items = prober.refreshSensorAvailability()
        _uiState.update { current ->
            current.copy(
                sensorItems = items,
                toastMessage = "Sensor availability refreshed (${items.count { it.isAvailable }} present)"
            )
        }
    }

    fun startAllTests() {
        val success = prober.startAllSensorTests()
        _uiState.update { current ->
            current.copy(
                toastMessage = if (success) "Started live listeners for all sensors." else "Failed to start sensor listeners."
            )
        }
    }

    fun stopAllTests() {
        prober.stopAllSensorTests()
        _uiState.update { it.copy(toastMessage = "Stopped all sensor listeners.") }
    }

    fun testSelectedSensor(sensorType: Int) {
        val success = prober.testSelectedSensor(sensorType)
        _uiState.update { current ->
            current.copy(
                selectedSensorType = sensorType,
                toastMessage = if (success) "Testing sensor #$sensorType" else "Could not start sensor #$sensorType"
            )
        }
    }

    fun runImpactDetectionDiagnostic() {
        viewModelScope.launch {
            _uiState.update { it.copy(isPipelineRunning = true, selectedTab = 1) }
            val stages = verifier.verifyPipeline()
            _uiState.update { current ->
                val newOverall = computeOverallStatus(
                    current.isLiveTesting,
                    false,
                    current.isSimulating,
                    current.sensorItems,
                    stages,
                    current.simulationResults
                )
                current.copy(
                    pipelineStages = stages,
                    isPipelineRunning = false,
                    overallStatus = newOverall,
                    toastMessage = "Pipeline diagnostic finished (${stages.count { it.status == PipelineStageStatus.PASS }} stages passed)"
                )
            }
        }
    }

    fun runSafeSimulatedImpactTest() {
        viewModelScope.launch {
            _uiState.update { it.copy(isSimulating = true, selectedTab = 2) }
            val results = simRunner.runAllScenarios()
            _uiState.update { current ->
                val newOverall = computeOverallStatus(
                    current.isLiveTesting,
                    current.isPipelineRunning,
                    false,
                    current.sensorItems,
                    current.pipelineStages,
                    results
                )
                current.copy(
                    simulationResults = results,
                    isSimulating = false,
                    overallStatus = newOverall,
                    toastMessage = "Simulated tests completed (${results.count { it.passed }}/${results.size} passed)"
                )
            }
        }
    }

    fun clearTestResults() {
        prober.clearTestResults()
        _uiState.update { current ->
            current.copy(
                pipelineStages = emptyList(),
                simulationResults = emptyList(),
                exportedReport = null,
                overallStatus = DiagnosticOverallStatus.NOT_TESTED,
                toastMessage = "Test results cleared."
            )
        }
    }

    fun exportDiagnosticReport(): String {
        val state = _uiState.value
        val report = reportExporter.generateReport(
            context = getApplication(),
            overallStatus = state.overallStatus,
            sensorItems = state.sensorItems,
            pipelineReports = state.pipelineStages,
            simulationResults = state.simulationResults,
            permissionsStatus = state.permissionsStatus
        )
        _uiState.update { it.copy(exportedReport = report, toastMessage = "Report generated successfully.") }
        return report
    }

    fun toggleSensorExpanded(sensorType: Int) {
        _uiState.update { current ->
            val set = current.expandedSensorTypes.toMutableSet()
            if (set.contains(sensorType)) set.remove(sensorType) else set.add(sensorType)
            current.copy(expandedSensorTypes = set)
        }
    }

    fun setSelectedTab(index: Int) {
        _uiState.update { it.copy(selectedTab = index) }
    }

    fun dismissToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }

    override fun onCleared() {
        super.onCleared()
        prober.stopAllSensorTests()
    }

    private fun computeOverallStatus(
        isLiveTesting: Boolean,
        isPipelineRunning: Boolean,
        isSimulating: Boolean,
        sensors: List<SensorDiagnosticItem>,
        pipeline: List<PipelineStageReport>,
        simulations: List<SimulatedScenarioResult>
    ): DiagnosticOverallStatus {
        if (isLiveTesting || isPipelineRunning || isSimulating) {
            return DiagnosticOverallStatus.RUNNING
        }

        val hasAnyTested = sensors.any { it.testStatus != SensorTestStatus.NOT_TESTED } ||
                pipeline.isNotEmpty() ||
                simulations.isNotEmpty()

        if (!hasAnyTested) {
            return DiagnosticOverallStatus.NOT_TESTED
        }

        // 1. Critical Failure Check: missing required sensor or failed pipeline stage
        val requiredSensorFailed = sensors.any { it.requirement == SensorRequirement.REQUIRED && it.testStatus == SensorTestStatus.FAIL }
        val pipelineFailed = pipeline.any { it.status == PipelineStageStatus.FAIL }
        val simulationFailed = simulations.any { !it.passed }

        if (requiredSensorFailed || pipelineFailed || simulationFailed) {
            return DiagnosticOverallStatus.FAIL
        }

        // 2. Warning Check: missing recommended sensor or pipeline warning
        val recommendedWarning = sensors.any { it.requirement == SensorRequirement.RECOMMENDED && (it.testStatus == SensorTestStatus.WARNING || !it.isAvailable) }
        val pipelineWarning = pipeline.any { it.status == PipelineStageStatus.WARNING }

        if (recommendedWarning || pipelineWarning) {
            return DiagnosticOverallStatus.WARNING
        }

        // 3. Check if all required items passed
        val requiredPassed = sensors.filter { it.requirement == SensorRequirement.REQUIRED }.all { it.testStatus == SensorTestStatus.PASS || it.isAvailable }
        if (requiredPassed && (pipeline.isNotEmpty() || sensors.any { it.testStatus == SensorTestStatus.PASS })) {
            return DiagnosticOverallStatus.PASS
        }

        return DiagnosticOverallStatus.UNSUPPORTED
    }
}
