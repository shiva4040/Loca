package com.loca.app.core.sensor

import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Phase 4: Orientation-independent signal preprocessing, gravity separation,
 * and sensor quality indicators.
 */
class SensorSignalPreprocessor(
    private val expectedSamplingIntervalMs: Float = 20f, // 50Hz nominal
    private val gravityFilterAlpha: Float = 0.85f,
    private val highGSpikeThreshold: Float = 18f
) {
    private var gravityX: Float = 0f
    private var gravityY: Float = 0f
    private var gravityZ: Float = 9.80665f
    private var isGravityInitialized: Boolean = false

    private var hasSeenFirstSample: Boolean = false
    private var lastTimestampNanos: Long = 0L
    var totalSamples: Long = 0L
        private set
    private var missingSamples: Int = 0
    private var saturatedSamples: Int = 0
    private var invalidSamples: Int = 0
    private var totalJitterMs: Float = 0f

    /**
     * Calculates the rotation-invariant 3D vector magnitude: sqrt(x^2 + y^2 + z^2).
     */
    fun vectorMagnitude(x: Float, y: Float, z: Float): Float {
        return sqrt((x * x) + (y * y) + (z * z))
    }

    /**
     * Preprocesses a raw sensor measurement:
     * - Validates numeric sanity (NaN / Infinite)
     * - Estimates gravity using anti-spike low-pass filter
     * - Separates dynamic acceleration from gravity
     * - Tracks sampling interval jitter and missing sample occurrences
     */
    fun processSample(
        timestampNanos: Long,
        wallClockMillis: Long,
        rawX: Float,
        rawY: Float,
        rawZ: Float,
        hardwareLinearX: Float? = null,
        hardwareLinearY: Float? = null,
        hardwareLinearZ: Float? = null,
        hardwareGravityX: Float? = null,
        hardwareGravityY: Float? = null,
        hardwareGravityZ: Float? = null,
        gyroX: Float? = null,
        gyroY: Float? = null,
        gyroZ: Float? = null,
        rotationVector: FloatArray? = null,
        pressureHpa: Float? = null,
        proximityCm: Float? = null,
        maxSensorRange: Float = 78.4f
    ): SensorSample {
        totalSamples++

        // 1. Sanity Check
        val isInvalid = rawX.isNaN() || rawY.isNaN() || rawZ.isNaN() ||
                rawX.isInfinite() || rawY.isInfinite() || rawZ.isInfinite()
        if (isInvalid) {
            invalidSamples++
            return SensorSample(
                timestampNanos = timestampNanos,
                wallClockMillis = wallClockMillis,
                rawAccelX = 0f,
                rawAccelY = 0f,
                rawAccelZ = 0f,
                rawAccelMagnitude = 0f,
                isMissingSample = true
            )
        }

        // 2. Magnitude
        val rawMagnitude = vectorMagnitude(rawX, rawY, rawZ)
        val isSaturated = rawMagnitude >= (maxSensorRange * 0.95f)
        if (isSaturated) saturatedSamples++

        // 3. Sampling timing and missing sample detection
        val rawIntervalMs = if (hasSeenFirstSample) {
            (timestampNanos - lastTimestampNanos) / 1_000_000f
        } else {
            hasSeenFirstSample = true
            expectedSamplingIntervalMs
        }
        lastTimestampNanos = timestampNanos

        val isMissing = rawIntervalMs > (expectedSamplingIntervalMs * 2.5f)
        if (isMissing) {
            missingSamples++
        }

        // Clamp interval to avoid filter divergence on stale samples (>500ms) or divide-by-zero on duplicate/backward events (<=0ms)
        val intervalMs = if (rawIntervalMs <= 0f || rawIntervalMs > 500f) {
            expectedSamplingIntervalMs
        } else {
            rawIntervalMs
        }

        val jitterMs = abs(intervalMs - expectedSamplingIntervalMs)
        totalJitterMs += jitterMs

        // 4. Gravity separation
        val finalGravityX: Float
        val finalGravityY: Float
        val finalGravityZ: Float
        val dynamicX: Float
        val dynamicY: Float
        val dynamicZ: Float
        val dynamicMagnitude: Float

        if (hardwareLinearX != null && hardwareLinearY != null && hardwareLinearZ != null) {
            // Hardware Linear Acceleration sensor available directly from Android HAL
            dynamicX = hardwareLinearX
            dynamicY = hardwareLinearY
            dynamicZ = hardwareLinearZ
            dynamicMagnitude = vectorMagnitude(dynamicX, dynamicY, dynamicZ)

            if (hardwareGravityX != null && hardwareGravityY != null && hardwareGravityZ != null) {
                finalGravityX = hardwareGravityX
                finalGravityY = hardwareGravityY
                finalGravityZ = hardwareGravityZ
            } else {
                finalGravityX = rawX - dynamicX
                finalGravityY = rawY - dynamicY
                finalGravityZ = rawZ - dynamicZ
            }
            gravityX = finalGravityX
            gravityY = finalGravityY
            gravityZ = finalGravityZ
            isGravityInitialized = true
        } else if (hardwareGravityX != null && hardwareGravityY != null && hardwareGravityZ != null) {
            // Hardware gravity sensor available
            finalGravityX = hardwareGravityX
            finalGravityY = hardwareGravityY
            finalGravityZ = hardwareGravityZ
            gravityX = finalGravityX
            gravityY = finalGravityY
            gravityZ = finalGravityZ
            isGravityInitialized = true

            dynamicX = rawX - finalGravityX
            dynamicY = rawY - finalGravityY
            dynamicZ = rawZ - finalGravityZ
            dynamicMagnitude = vectorMagnitude(dynamicX, dynamicY, dynamicZ)
        } else {
            // Software gravity low-pass filter with anti-corruption clamping
            if (!isGravityInitialized) {
                gravityX = rawX
                gravityY = rawY
                gravityZ = rawZ
                isGravityInitialized = true
            } else {
                // Freeze gravity filter during free-fall (<3.5 m/s²) and severe shock (>18 m/s²)
                // so microgravity or impact spikes do not distort baseline gravity
                if (rawMagnitude in 3.5f..highGSpikeThreshold) {
                    val dtSec = intervalMs / 1000f
                    val tau = 1.5f
                    val alpha = (tau / (tau + dtSec)).coerceIn(0.70f, 0.98f)
                    gravityX = (alpha * gravityX) + ((1f - alpha) * rawX)
                    gravityY = (alpha * gravityY) + ((1f - alpha) * rawY)
                    gravityZ = (alpha * gravityZ) + ((1f - alpha) * rawZ)
                }
            }

            finalGravityX = gravityX
            finalGravityY = gravityY
            finalGravityZ = gravityZ

            dynamicX = rawX - finalGravityX
            dynamicY = rawY - finalGravityY
            dynamicZ = rawZ - finalGravityZ
            dynamicMagnitude = vectorMagnitude(dynamicX, dynamicY, dynamicZ)
        }

        // 5. Gyro magnitude if present
        val gyroMagnitude = if (gyroX != null && gyroY != null && gyroZ != null) {
            vectorMagnitude(gyroX, gyroY, gyroZ)
        } else null

        return SensorSample(
            timestampNanos = timestampNanos,
            wallClockMillis = wallClockMillis,
            rawAccelX = rawX,
            rawAccelY = rawY,
            rawAccelZ = rawZ,
            rawAccelMagnitude = rawMagnitude,
            dynamicAccelX = dynamicX,
            dynamicAccelY = dynamicY,
            dynamicAccelZ = dynamicZ,
            dynamicAccelMagnitude = dynamicMagnitude,
            gyroX = gyroX,
            gyroY = gyroY,
            gyroZ = gyroZ,
            gyroMagnitude = gyroMagnitude,
            gravityX = finalGravityX,
            gravityY = finalGravityY,
            gravityZ = finalGravityZ,
            rotationVector = rotationVector,
            pressureHpa = pressureHpa,
            proximityCm = proximityCm,
            isSaturated = isSaturated,
            isMissingSample = isMissing,
            samplingIntervalMs = intervalMs
        )
    }

    fun getQualityMetrics(): SignalQualityMetrics {
        val total = totalSamples.coerceAtLeast(1L).toFloat()
        val avgJitter = totalJitterMs / total
        val missingRatio = (missingSamples / total).coerceIn(0f, 1f)
        val saturationRatio = (saturatedSamples / total).coerceIn(0f, 1f)
        val invalidRatio = (invalidSamples / total).coerceIn(0f, 1f)

        var score = 1.0f - (missingRatio * 2.0f) - (saturationRatio * 1.5f) - (invalidRatio * 5.0f)
        if (avgJitter > 25f) score -= 0.2f
        score = score.coerceIn(0.1f, 1.0f)

        return SignalQualityMetrics(
            averageIntervalMs = expectedSamplingIntervalMs,
            intervalJitterMs = avgJitter,
            missingSampleCount = missingSamples,
            missingSampleRatio = missingRatio,
            saturatedSampleCount = saturatedSamples,
            invalidValueCount = invalidSamples,
            qualityScore = score
        )
    }

    fun reset() {
        gravityX = 0f
        gravityY = 0f
        gravityZ = 9.80665f
        isGravityInitialized = false
        hasSeenFirstSample = false
        lastTimestampNanos = 0L
        totalSamples = 0L
        missingSamples = 0
        saturatedSamples = 0
        invalidSamples = 0
        totalJitterMs = 0f
    }
}
