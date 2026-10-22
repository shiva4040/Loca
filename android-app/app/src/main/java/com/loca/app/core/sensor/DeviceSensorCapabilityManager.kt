package com.loca.app.core.sensor

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorManager
import android.os.Build

/**
 * Phase 2: Queries Android SensorManager to dynamically discover actual device
 * sensor hardware and capabilities.
 * Never invents sensor specifications. Explicitly reports missing sensors and degraded modes.
 */
class DeviceSensorCapabilityManager(context: Context) {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager

    fun inspectCapabilities(configuredSamplingRateHz: Int = 50, actualSamplingRateHz: Float = 0f): SensorCapabilityReport {
        if (sensorManager == null) {
            return SensorCapabilityReport(
                deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}",
                androidVersion = Build.VERSION.SDK_INT,
                availableSensors = emptyList(),
                hasAccelerometer = false,
                hasLinearAcceleration = false,
                hasGyroscope = false,
                hasGravitySensor = false,
                hasRotationVector = false,
                hasSignificantMotion = false,
                hasBarometer = false,
                configuredSamplingRateHz = configuredSamplingRateHz,
                actualSamplingRateHz = actualSamplingRateHz,
                isDegraded = true,
                degradationReason = "Android SensorManager system service is unavailable on this device."
            )
        }

        val specs = mutableListOf<SensorSpec>()

        val accel = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        accel?.let { specs.add(toSpec(it, "Accelerometer")) }

        val linearAccel = sensorManager.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
        linearAccel?.let { specs.add(toSpec(it, "Linear Acceleration")) }

        val gyro = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
        gyro?.let { specs.add(toSpec(it, "Gyroscope")) }

        val gravity = sensorManager.getDefaultSensor(Sensor.TYPE_GRAVITY)
        gravity?.let { specs.add(toSpec(it, "Gravity Sensor")) }

        val rotationVector = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            ?: sensorManager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
        rotationVector?.let { specs.add(toSpec(it, "Rotation Vector")) }

        val sigMotion = sensorManager.getDefaultSensor(Sensor.TYPE_SIGNIFICANT_MOTION)
        sigMotion?.let { specs.add(toSpec(it, "Significant Motion")) }

        val pressure = sensorManager.getDefaultSensor(Sensor.TYPE_PRESSURE)
        pressure?.let { specs.add(toSpec(it, "Barometer")) }

        val hasAccel = accel != null
        val hasLinear = linearAccel != null
        val hasGyro = gyro != null
        val hasGravity = gravity != null
        val hasRot = rotationVector != null
        val hasSig = sigMotion != null
        val hasPressure = pressure != null

        val isDegraded = !hasAccel || !hasGyro
        val degradationReason = when {
            !hasAccel -> "Critical: Accelerometer hardware is missing or disabled. Impact detection cannot operate."
            !hasGyro && !hasLinear -> "Degraded: Gyroscope and linear acceleration sensors missing. Operating in single-accelerometer mode with software gravity estimation."
            !hasGyro -> "Degraded: Gyroscope missing. Rotational impulse analysis is unavailable; relying on accelerometer features."
            else -> null
        }

        return SensorCapabilityReport(
            deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}",
            androidVersion = Build.VERSION.SDK_INT,
            availableSensors = specs,
            hasAccelerometer = hasAccel,
            hasLinearAcceleration = hasLinear,
            hasGyroscope = hasGyro,
            hasGravitySensor = hasGravity,
            hasRotationVector = hasRot,
            hasSignificantMotion = hasSig,
            hasBarometer = hasPressure,
            configuredSamplingRateHz = configuredSamplingRateHz,
            actualSamplingRateHz = actualSamplingRateHz,
            isDegraded = isDegraded,
            degradationReason = degradationReason
        )
    }

    private fun toSpec(sensor: Sensor, typeName: String): SensorSpec {
        return SensorSpec(
            type = sensor.type,
            typeName = typeName,
            name = sensor.name ?: "Unknown",
            vendor = sensor.vendor ?: "Unknown",
            version = sensor.version,
            resolution = sensor.resolution,
            maximumRange = sensor.maximumRange,
            powerMa = sensor.power,
            minDelayMicros = sensor.minDelay,
            isAvailable = true,
            operationalStatus = "READY"
        )
    }
}
