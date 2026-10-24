package com.loca.app.core.detection

import com.loca.app.core.sensor.DeviceMotionContext
import com.loca.app.core.sensor.SensorSample
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Extracted mathematical features from an event window surrounding an impact candidate.
 */
data class ExtractedImpactFeatures(
    val peakRawAccelMagnitude: Float,
    val peakDynamicAccelMagnitude: Float,
    val impulseDurationMs: Float,
    val maxJerk: Float,
    val energyRms: Float,
    val peakToBackgroundRatio: Float,
    val freeFallDurationMs: Float,
    val timeFromFreeFallToImpactMs: Float,
    val peakAngularVelocityRadS: Float,
    val integratedRotationRad: Float,
    val repeatedImpulseCount: Int,
    val postEventStationary: Boolean,
    val preEventSpeedKmh: Float,
    val postEventSpeedKmh: Float,
    val speedDeltaKmh: Float,
    val locationAccuracyM: Float,
    val isLocationFresh: Boolean,
    val isTripActive: Boolean,
    val signalQualityScore: Float,
    val candidateTimestampNanos: Long
)

/**
 * Phase 5: Testable, deterministic feature extraction over rolling sensor windows.
 */
class ImpactFeatureExtractor(
    private val candidateThresholdMs2: Float = 20f,
    private val freeFallThresholdMs2: Float = 3.2f // <0.33g true near-weightlessness free-fall window
) {
    fun extractFeatures(
        samples: List<SensorSample>,
        candidateIndex: Int,
        motionContext: DeviceMotionContext,
        signalQualityScore: Float = 0.95f
    ): ExtractedImpactFeatures {
        if (samples.isEmpty()) {
            return defaultEmptyFeatures(signalQualityScore)
        }

        val safeIndex = candidateIndex.coerceIn(0, samples.size - 1)
        val candidateSample = samples[safeIndex]

        var maxRawMag = 0f
        var maxDynMag = 0f
        var maxGyroMag = 0f
        var maxJerk = 0f
        var sumDynSq = 0.0
        var integratedRotation = 0.0
        var impulseDurationNanos = 0L

        // Background estimation from pre-event samples
        val preSamples = samples.subList(0, safeIndex)
        val backgroundMedian = if (preSamples.isNotEmpty()) {
            val mags = preSamples.map { it.dynamicAccelMagnitude }.sorted()
            mags[mags.size / 2].coerceAtLeast(0.5f)
        } else 1.0f

        // Peak and impulse duration calculations
        var prevSample: SensorSample? = null
        for (sample in samples) {
            maxRawMag = max(maxRawMag, sample.rawAccelMagnitude)
            maxDynMag = max(maxDynMag, sample.dynamicAccelMagnitude)
            sample.gyroMagnitude?.let { maxGyroMag = max(maxGyroMag, it) }

            sumDynSq += (sample.dynamicAccelMagnitude * sample.dynamicAccelMagnitude)

            val sampleDtNanos = when {
                sample.samplingIntervalMs > 0f -> (sample.samplingIntervalMs * 1_000_000f).toLong()
                prevSample != null && sample.timestampNanos > prevSample.timestampNanos -> sample.timestampNanos - prevSample.timestampNanos
                else -> 20_000_000L // 20ms fallback (50Hz)
            }

            if (sample.dynamicAccelMagnitude >= candidateThresholdMs2) {
                impulseDurationNanos += sampleDtNanos
            }

            // Jerk calculation
            if (prevSample != null) {
                val dtSec = (sampleDtNanos.coerceAtLeast(1_000_000L)) / 1_000_000_000f
                val deltaDyn = abs(sample.dynamicAccelMagnitude - prevSample.dynamicAccelMagnitude)
                val jerk = deltaDyn / dtSec
                maxJerk = max(maxJerk, jerk)
            }

            // Integrate rotation if gyro available
            sample.gyroMagnitude?.let {
                val dtSec = sampleDtNanos / 1_000_000_000f
                integratedRotation += (it * dtSec)
            }

            prevSample = sample
        }

        val energyRms = sqrt(sumDynSq / samples.size).toFloat()
        val peakToBackgroundRatio = maxDynMag / backgroundMedian
        val impulseDurationMs = impulseDurationNanos / 1_000_000f

        // Free-fall and microgravity detection in pre-candidate window
        var currentConsecutiveNanos = 0L
        var maxConsecutiveNanos = 0L
        var cumulativeMicrogravityNanos = 0L
        var freeFallEndNanos = 0L
        var prevPreSample: SensorSample? = null

        val candidateTime = candidateSample.timestampNanos
        val preImpactLookbackNanos = 800_000_000L // inspect up to 800ms before impact peak

        for (sample in preSamples) {
            val sampleDuration = when {
                sample.samplingIntervalMs > 0f -> (sample.samplingIntervalMs * 1_000_000f).toLong()
                prevPreSample != null && sample.timestampNanos > prevPreSample.timestampNanos -> sample.timestampNanos - prevPreSample.timestampNanos
                else -> 20_000_000L // 20ms fallback
            }

            val isInPreImpactWindow = (candidateTime - sample.timestampNanos) in 0L..preImpactLookbackNanos

            if (sample.rawAccelMagnitude < freeFallThresholdMs2) {
                currentConsecutiveNanos += sampleDuration
                if (currentConsecutiveNanos > maxConsecutiveNanos) {
                    maxConsecutiveNanos = currentConsecutiveNanos
                    freeFallEndNanos = sample.timestampNanos
                }
                if (isInPreImpactWindow) {
                    cumulativeMicrogravityNanos += sampleDuration
                    if (freeFallEndNanos == 0L || sample.timestampNanos > freeFallEndNanos) {
                        freeFallEndNanos = sample.timestampNanos
                    }
                }
            } else {
                currentConsecutiveNanos = 0L
            }
            prevPreSample = sample
        }

        // Use the stronger of consecutive free-fall or cumulative microgravity in pre-impact window
        val effectiveFreeFallNanos = max(maxConsecutiveNanos, cumulativeMicrogravityNanos)
        val freeFallDurationMs = effectiveFreeFallNanos / 1_000_000f
        val timeFromFreeFallToImpactMs = if (freeFallEndNanos > 0L) {
            ((candidateSample.timestampNanos - freeFallEndNanos).coerceAtLeast(0L)) / 1_000_000f
        } else 0f

        // Repeated impulse counting (peaks with prominence separated by >80ms)
        var repeatedImpulses = 0
        var lastPeakTimeNanos = 0L
        for (sample in samples) {
            if (sample.dynamicAccelMagnitude >= (candidateThresholdMs2 * 0.75f)) {
                val timeSinceLast = sample.timestampNanos - lastPeakTimeNanos
                if (timeSinceLast > 80_000_000L) { // > 80ms
                    repeatedImpulses++
                    lastPeakTimeNanos = sample.timestampNanos
                }
            }
        }

        // Post-event stillness check (evaluated after the initial impact rebound settles)
        val postSamples = if (safeIndex < samples.size - 1) {
            samples.subList(safeIndex + 1, samples.size)
        } else emptyList()

        val steadyStateSamples = if (postSamples.size >= 8) {
            postSamples.drop(postSamples.size.coerceAtMost(6))
        } else postSamples

        val postEventStationary = if (steadyStateSamples.size >= 5) {
            val avg = steadyStateSamples.map { it.dynamicAccelMagnitude }.average()
            val variance = steadyStateSamples.map { (it.dynamicAccelMagnitude - avg) * (it.dynamicAccelMagnitude - avg) }.average()
            val stdDev = sqrt(variance)
            stdDev < 2.0 && avg < 3.5
        } else false

        // Movement context
        val speed = motionContext.speedKmh
        val isFresh = !motionContext.isLocationStale && motionContext.locationAccuracyMeters < 50f
        val speedDelta = if (postEventStationary && speed > 5f) -speed else 0f

        return ExtractedImpactFeatures(
            peakRawAccelMagnitude = maxRawMag,
            peakDynamicAccelMagnitude = maxDynMag,
            impulseDurationMs = impulseDurationMs,
            maxJerk = maxJerk,
            energyRms = energyRms,
            peakToBackgroundRatio = peakToBackgroundRatio,
            freeFallDurationMs = freeFallDurationMs,
            timeFromFreeFallToImpactMs = timeFromFreeFallToImpactMs,
            peakAngularVelocityRadS = maxGyroMag,
            integratedRotationRad = integratedRotation.toFloat(),
            repeatedImpulseCount = repeatedImpulses,
            postEventStationary = postEventStationary,
            preEventSpeedKmh = speed,
            postEventSpeedKmh = if (postEventStationary) 0f else speed,
            speedDeltaKmh = speedDelta,
            locationAccuracyM = motionContext.locationAccuracyMeters,
            isLocationFresh = isFresh,
            isTripActive = motionContext.isTripActive,
            signalQualityScore = signalQualityScore,
            candidateTimestampNanos = candidateSample.timestampNanos
        )
    }

    private fun defaultEmptyFeatures(signalQualityScore: Float): ExtractedImpactFeatures {
        return ExtractedImpactFeatures(
            peakRawAccelMagnitude = 0f,
            peakDynamicAccelMagnitude = 0f,
            impulseDurationMs = 0f,
            maxJerk = 0f,
            energyRms = 0f,
            peakToBackgroundRatio = 1f,
            freeFallDurationMs = 0f,
            timeFromFreeFallToImpactMs = 0f,
            peakAngularVelocityRadS = 0f,
            integratedRotationRad = 0f,
            repeatedImpulseCount = 0,
            postEventStationary = false,
            preEventSpeedKmh = 0f,
            postEventSpeedKmh = 0f,
            speedDeltaKmh = 0f,
            locationAccuracyM = 999f,
            isLocationFresh = false,
            isTripActive = false,
            signalQualityScore = signalQualityScore,
            candidateTimestampNanos = 0L
        )
    }
}
