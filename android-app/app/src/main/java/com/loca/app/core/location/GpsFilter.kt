package com.loca.app.core.location

import android.location.Location
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Accuracy-aware GPS filter that suppresses noise, validates coordinates,
 * rejects stale/out-of-order timestamps, detects impossible teleport jumps,
 * and performs alpha-beta smoothing.
 */
class GpsFilter {

    data class FilteredFix(
        val latitude: Double,
        val longitude: Double,
        val accuracy: Float,
        val speedKmh: Float,
        val bearing: Float?,
        val timestampMs: Long,
        val isSmoothed: Boolean
    )

    private var lastFix: FilteredFix? = null
    private var consecutiveRejections: Int = 0

    companion object {
        private const val MAX_SPEED_KMH = 180.0f // 50 m/s maximum plausible highway speed
        private const val MAX_PLAUSIBLE_ACCELERATION_MS2 = 9.8f // 1G max plausible ground acceleration
    }

    /**
     * Filters raw GPS observation. Returns FilteredFix if accepted, null if rejected as invalid/corrupted/jump.
     */
    fun filter(
        rawLat: Double,
        rawLng: Double,
        accuracy: Float,
        rawSpeedMps: Float,
        bearing: Float?,
        timestampMs: Long
    ): FilteredFix? {
        // 1. Basic coordinate range validation & Null Island check
        if (rawLat.isNaN() || rawLat < -90.0 || rawLat > 90.0) return null
        if (rawLng.isNaN() || rawLng < -180.0 || rawLng > 180.0) return null
        if (abs(rawLat) < 0.0001 && abs(rawLng) < 0.0001) return null
        if (accuracy.isNaN() || accuracy <= 0f || accuracy > 150.0f) return null

        val prev = lastFix
        if (prev == null) {
            val initial = FilteredFix(
                latitude = rawLat,
                longitude = rawLng,
                accuracy = accuracy,
                speedKmh = (rawSpeedMps * 3.6f).coerceAtLeast(0f),
                bearing = bearing,
                timestampMs = timestampMs,
                isSmoothed = false
            )
            lastFix = initial
            consecutiveRejections = 0
            return initial
        }

        // 2. Monotonic timestamp check (reject out-of-order or duplicate updates)
        val elapsedSec = (timestampMs - prev.timestampMs) / 1000.0f
        if (elapsedSec <= 0.05f) {
            // Duplicate or out-of-order timestamp within 50ms
            return null
        }

        // 3. Compute distance in meters and implied velocity
        val distMeters = haversineMeters(prev.latitude, prev.longitude, rawLat, rawLng)
        val calculatedSpeedMps = distMeters / elapsedSec
        val calculatedSpeedKmh = (calculatedSpeedMps * 3.6).toFloat()

        // 4. Suspicious GPS Jump Detection (Teleportation check)
        // If speed exceeds max plausible AND displacement exceeds combined accuracy margin
        val allowedMargin = (prev.accuracy + accuracy) * 1.5f
        if (calculatedSpeedKmh > MAX_SPEED_KMH && (distMeters - allowedMargin) > 100.0) {
            consecutiveRejections++
            // If device consistently reports the new position 3 times, accept it to avoid permanent filter lock-in
            if (consecutiveRejections < 3) {
                return null
            }
        } else {
            consecutiveRejections = 0
        }

        // 5. Jitter Noise vs True Movement Evaluation
        // If displacement is within GPS horizontal accuracy uncertainty margin, phone is stationary
        val jitterMargin = (prev.accuracy + accuracy) * 0.75f
        val isWithinJitterCircle = distMeters <= jitterMargin || distMeters < 3.5

        val validatedSpeedKmh: Float = when {
            // Gold standard: Device hardware reported valid GNSS Doppler speed
            rawSpeedMps > 0.3f -> (rawSpeedMps * 3.6f).coerceIn(0f, MAX_SPEED_KMH)

            // Stationary: displacement is within GPS horizontal accuracy uncertainty margin
            isWithinJitterCircle -> 0.0f

            // Interval too short for differential calculation without hardware speed: avoid dividing by small fractions
            elapsedSec < 0.8f -> {
                if (prev.speedKmh > 0f && distMeters > 5.0) prev.speedKmh else 0.0f
            }

            // Valid differential movement
            else -> calculatedSpeedKmh.coerceIn(0f, MAX_SPEED_KMH)
        }

        // 6. Time gap or large movement: If >30 seconds elapsed or displacement > 150m, do NOT smooth
        if (elapsedSec > 30.0f || distMeters > 150.0) {
            val freshFix = FilteredFix(
                latitude = rawLat,
                longitude = rawLng,
                accuracy = accuracy,
                speedKmh = validatedSpeedKmh,
                bearing = bearing,
                timestampMs = timestampMs,
                isSmoothed = false
            )
            lastFix = freshFix
            return freshFix
        }

        // 7. Accuracy-Aware Alpha Smoothing for legitimate continuous movement
        val alpha = when {
            accuracy <= 10.0f -> 0.85f
            accuracy <= 25.0f -> 0.70f
            accuracy <= 50.0f -> 0.50f
            else -> 0.35f
        }

        val smoothedLat = prev.latitude + alpha * (rawLat - prev.latitude)
        val smoothedLng = prev.longitude + alpha * (rawLng - prev.longitude)

        val result = FilteredFix(
            latitude = smoothedLat,
            longitude = smoothedLng,
            accuracy = accuracy,
            speedKmh = validatedSpeedKmh,
            bearing = bearing,
            timestampMs = timestampMs,
            isSmoothed = true
        )
        lastFix = result
        return result
    }

    private fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371000.0 // Earth radius in meters
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
                cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
                sin(dLon / 2) * sin(dLon / 2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return r * c
    }

    fun reset() {
        lastFix = null
        consecutiveRejections = 0
    }
}
