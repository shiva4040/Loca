package com.loca.app.core.location

import com.loca.app.data.model.ActivityState
import kotlin.math.abs

/**
 * Robust activity classifier with confidence tracking and hysteresis to prevent
 * rapid switching between activity states.
 */
class MemberActivityClassifier {

    data class Observation(
        val speedKmh: Float,
        val accuracyMeters: Float,
        val timestampMs: Long,
        val latitude: Double,
        val longitude: Double
    )

    private val history = mutableListOf<Observation>()
    private var currentState: ActivityState = ActivityState.STATIONARY
    private var pendingState: ActivityState? = null
    private var pendingCount: Int = 0

    companion object {
        private const val MAX_HISTORY = 10
        private const val REQUIRED_CONSECUTIVE_SWITCH = 2
        private const val MAX_STALE_MS = 5 * 60 * 1000L // 5 minutes
        private const val POOR_ACCURACY_THRESHOLD = 65.0f // meters
    }

    /**
     * Classifies a new GPS sample and updates internal state machine with hysteresis.
     */
    fun classify(
        speedKmh: Float,
        accuracyMeters: Float,
        timestampMs: Long,
        latitude: Double,
        longitude: Double,
        isEmergency: Boolean = false
    ): Pair<ActivityState, Float> {
        if (isEmergency) {
            currentState = ActivityState.EMERGENCY
            return Pair(ActivityState.EMERGENCY, 1.0f)
        }

        val nowMs = System.currentTimeMillis()
        val ageMs = (nowMs - timestampMs).coerceAtLeast(0L)

        // 1. Evidence validation: Stale or poor accuracy -> UNKNOWN
        if (ageMs > MAX_STALE_MS) {
            currentState = ActivityState.UNKNOWN
            pendingState = null
            pendingCount = 0
            return Pair(ActivityState.UNKNOWN, 0.2f)
        }

        if (accuracyMeters.isNaN() || accuracyMeters > POOR_ACCURACY_THRESHOLD) {
            currentState = ActivityState.UNKNOWN
            pendingState = null
            pendingCount = 0
            return Pair(ActivityState.UNKNOWN, 0.3f)
        }

        val safeSpeed = if (speedKmh.isNaN() || speedKmh < 0f) 0f else speedKmh

        val obs = Observation(
            speedKmh = safeSpeed,
            accuracyMeters = accuracyMeters,
            timestampMs = timestampMs,
            latitude = latitude,
            longitude = longitude
        )
        history.add(obs)
        if (history.size > MAX_HISTORY) {
            history.removeAt(0)
        }

        // 2. Candidate inference based on speed & movement pattern
        val candidate = inferCandidate(obs)

        // 3. Hysteresis State Machine
        val (finalState, confidence) = if (candidate == currentState) {
            pendingState = null
            pendingCount = 0
            val conf = computeConfidence(candidate, obs)
            Pair(currentState, conf)
        } else {
            if (candidate == pendingState) {
                pendingCount++
                if (pendingCount >= REQUIRED_CONSECUTIVE_SWITCH) {
                    currentState = candidate
                    pendingState = null
                    pendingCount = 0
                }
            } else {
                pendingState = candidate
                pendingCount = 1
            }
            val conf = computeConfidence(currentState, obs) * 0.85f
            Pair(currentState, conf)
        }

        return Pair(finalState, confidence)
    }

    private fun inferCandidate(obs: Observation): ActivityState {
        val speed = obs.speedKmh
        val acc = obs.accuracyMeters

        // Speed thresholds in km/h
        return when {
            // High noise / GPS drift at near standstill
            acc > 30.0f && speed < 3.5f -> ActivityState.STATIONARY
            speed < 1.8f -> ActivityState.STATIONARY
            speed in 1.8f..7.2f -> ActivityState.WALKING
            speed in 7.2f..16.0f -> ActivityState.RUNNING
            speed in 16.0f..25.0f -> ActivityState.CYCLING
            speed > 25.0f -> ActivityState.DRIVING
            else -> ActivityState.UNKNOWN
        }
    }

    private fun computeConfidence(state: ActivityState, obs: Observation): Float {
        var base = when (state) {
            ActivityState.STATIONARY -> 0.95f
            ActivityState.WALKING -> 0.90f
            ActivityState.RUNNING -> 0.85f
            ActivityState.CYCLING -> 0.80f
            ActivityState.DRIVING -> 0.95f
            ActivityState.UNKNOWN -> 0.40f
            ActivityState.EMERGENCY -> 1.0f
        }

        // Penalize for poor GPS accuracy
        if (obs.accuracyMeters > 30.0f) {
            base *= (1.0f - (obs.accuracyMeters - 30.0f) / 100.0f).coerceIn(0.4f, 1.0f)
        }

        return base.coerceIn(0.1f, 1.0f)
    }

    fun reset() {
        history.clear()
        currentState = ActivityState.STATIONARY
        pendingState = null
        pendingCount = 0
    }
}
