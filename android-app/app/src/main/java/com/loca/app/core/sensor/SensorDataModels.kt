package com.loca.app.core.sensor

import com.loca.app.data.model.ActivityState
import com.loca.app.data.model.LocationData

/**
 * Immutable measurement representing an individual sensor sample with monotonic
 * and wall-clock timestamps, raw and derived vectors, and signal quality flags.
 */
data class SensorSample(
    val timestampNanos: Long,
    val wallClockMillis: Long,
    val rawAccelX: Float,
    val rawAccelY: Float,
    val rawAccelZ: Float,
    val rawAccelMagnitude: Float,
    val dynamicAccelX: Float = 0f,
    val dynamicAccelY: Float = 0f,
    val dynamicAccelZ: Float = 0f,
    val dynamicAccelMagnitude: Float = 0f,
    val gyroX: Float? = null,
    val gyroY: Float? = null,
    val gyroZ: Float? = null,
    val gyroMagnitude: Float? = null,
    val gravityX: Float = 0f,
    val gravityY: Float = 0f,
    val gravityZ: Float = 9.80665f,
    val rotationVector: FloatArray? = null,
    val pressureHpa: Float? = null,
    val proximityCm: Float? = null,
    val isSaturated: Boolean = false,
    val isMissingSample: Boolean = false,
    val samplingIntervalMs: Float = 0f
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as SensorSample
        return timestampNanos == other.timestampNanos &&
                rawAccelX == other.rawAccelX &&
                rawAccelY == other.rawAccelY &&
                rawAccelZ == other.rawAccelZ
    }

    override fun hashCode(): Int {
        var result = timestampNanos.hashCode()
        result = 31 * result + rawAccelX.hashCode()
        result = 31 * result + rawAccelY.hashCode()
        result = 31 * result + rawAccelZ.hashCode()
        return result
    }
}

/**
 * Detailed specification of an available hardware sensor.
 */
data class SensorSpec(
    val type: Int,
    val typeName: String,
    val name: String,
    val vendor: String,
    val version: Int,
    val resolution: Float,
    val maximumRange: Float,
    val powerMa: Float,
    val minDelayMicros: Int,
    val isAvailable: Boolean,
    val operationalStatus: String = "ACTIVE"
)

/**
 * Dynamic sensor capability report produced from actual Android SensorManager queries.
 */
data class SensorCapabilityReport(
    val deviceModel: String,
    val androidVersion: Int,
    val availableSensors: List<SensorSpec>,
    val hasAccelerometer: Boolean,
    val hasLinearAcceleration: Boolean,
    val hasGyroscope: Boolean,
    val hasGravitySensor: Boolean,
    val hasRotationVector: Boolean,
    val hasSignificantMotion: Boolean,
    val hasBarometer: Boolean,
    val configuredSamplingRateHz: Int,
    val actualSamplingRateHz: Float,
    val isDegraded: Boolean,
    val degradationReason: String? = null
)

/**
 * Signal quality metrics computed from rolling sensor stream.
 */
data class SignalQualityMetrics(
    val averageIntervalMs: Float,
    val intervalJitterMs: Float,
    val missingSampleCount: Int,
    val missingSampleRatio: Float,
    val saturatedSampleCount: Int,
    val invalidValueCount: Int,
    val qualityScore: Float // 0.0 (unusable) to 1.0 (pristine)
)

/**
 * Snapshot of device environmental and movement context.
 */
data class DeviceMotionContext(
    val location: LocationData? = null,
    val speedKmh: Float = 0f,
    val locationAccuracyMeters: Float = 999f,
    val isLocationStale: Boolean = true,
    val activityState: ActivityState = ActivityState.UNKNOWN,
    val activityConfidence: Float = 0.5f,
    val isTripActive: Boolean = false,
    val isScreenOn: Boolean = true,
    val isDeviceStationary: Boolean = false,
    val batteryLevel: Int = 100,
    val isCharging: Boolean = false
)
