package com.loca.app.core.diagnostics

import com.loca.app.core.detection.ImpactEventType
import com.loca.app.core.detection.ImpactSeverity

/**
 * High-level status of the diagnostic center.
 */
enum class DiagnosticOverallStatus {
    NOT_TESTED,
    RUNNING,
    PASS,
    WARNING,
    FAIL,
    UNSUPPORTED
}

/**
 * Result of testing an individual sensor.
 */
enum class SensorTestStatus {
    NOT_TESTED,
    TESTING,
    PASS,
    WARNING,
    FAIL,
    UNSUPPORTED
}

/**
 * Requirement level for a sensor in LOCA's impact/crash detection architecture.
 */
enum class SensorRequirement {
    REQUIRED,      // Missing -> CRITICAL FAIL (e.g. Accelerometer)
    RECOMMENDED,   // Missing -> WARNING / DEGRADED (e.g. Gyroscope, Linear Acceleration)
    OPTIONAL       // Missing -> UNSUPPORTED info, app operates normally (e.g. Barometer, Magnetometer)
}

/**
 * Real-time reading captured from a hardware sensor listener.
 */
data class LiveSensorReading(
    val sensorType: Int,
    val sensorName: String,
    val values: FloatArray,
    val lastEventTimestampNanos: Long = 0L,
    val lastEventWallClockMillis: Long = 0L,
    val eventCount: Long = 0L,
    val currentSamplingRateHz: Float = 0f,
    val averageIntervalMs: Float = 0f,
    val isFinite: Boolean = true,
    val isStagnant: Boolean = false,
    val lastResultTimeMillis: Long? = null
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false
        other as LiveSensorReading
        return sensorType == other.sensorType &&
                eventCount == other.eventCount &&
                lastEventTimestampNanos == other.lastEventTimestampNanos &&
                values.contentEquals(other.values)
    }

    override fun hashCode(): Int {
        var result = sensorType
        result = 31 * result + values.contentHashCode()
        result = 31 * result + eventCount.hashCode()
        return result
    }
}

/**
 * Detailed diagnostic state and specification for an individual sensor.
 */
data class SensorDiagnosticItem(
    val sensorType: Int,
    val typeName: String,
    val name: String,
    val vendor: String,
    val version: Int,
    val powerMa: Float,
    val maxRange: Float,
    val resolution: Float,
    val minDelayMicros: Int,
    val requirement: SensorRequirement,
    val isAvailable: Boolean,
    val registrationResult: String = "NOT_ATTEMPTED", // SUCCESS, FAILED, UNSUPPORTED, NOT_ATTEMPTED
    val testStatus: SensorTestStatus = SensorTestStatus.NOT_TESTED,
    val statusExplanation: String = "Not yet tested.",
    val lastTestedMillis: Long? = null,
    val liveReading: LiveSensorReading? = null,
    val safeTestInstruction: String = ""
)

/**
 * Status of an individual pipeline stage in LOCA's detection architecture.
 */
enum class PipelineStageStatus {
    NOT_TESTED,
    RUNNING,
    PASS,
    WARNING,
    FAIL,
    NOT_IMPLEMENTED,
    NOT_VERIFIED
}

/**
 * Report for a single stage in the impact detection pipeline.
 */
data class PipelineStageReport(
    val stageId: String,
    val stageName: String,
    val description: String,
    val status: PipelineStageStatus,
    val details: String,
    val executionTimeMs: Long? = null
)

/**
 * Outcome of a safe synthetic simulated impact test.
 */
data class SimulatedScenarioResult(
    val scenarioName: String,
    val simulationLabel: String = "SIMULATION - TEST ONLY",
    val timestampMillis: Long = System.currentTimeMillis(),
    val totalSamples: Int,
    val candidateDetected: Boolean,
    val freeFallObserved: Boolean,
    val classifiedEvent: ImpactEventType,
    val expectedEvent: ImpactEventType,
    val severity: ImpactSeverity,
    val confidenceScore: Float,
    val primaryReason: String,
    val stageReports: List<PipelineStageReport>,
    val passed: Boolean,
    val disclaimer: String = "Diagnostic simulation only. Real emergency dispatch and network alerts were strictly prevented."
)
