package com.loca.app.core.detection

import com.loca.app.core.sensor.SensorSample
import com.loca.app.data.model.AccidentSensitivity

/**
 * Phase 6 - Stage 1: Ultra-fast, zero-allocation candidate impulse detector.
 * Identifies sudden dynamic acceleration spikes exceeding configurable sensitivity thresholds.
 */
class ImpactCandidateDetector(
    var sensitivity: AccidentSensitivity = AccidentSensitivity.BALANCED
) {
    private var lastCandidateNanos: Long = 0L
    private val candidateHoldoffNanos: Long = 1_000_000_000L // 1.0s minimum separation between candidates

    fun getThresholdMs2(): Float {
        return when (sensitivity) {
            AccidentSensitivity.SENSITIVE -> 16.0f // ~1.6g dynamic
            AccidentSensitivity.BALANCED -> 20.0f  // ~2.0g dynamic
            AccidentSensitivity.CONSERVATIVE -> 28.0f // ~2.8g dynamic
        }
    }

    /**
     * Returns true if the sample represents a new candidate impulse.
     */
    fun evaluate(sample: SensorSample): Boolean {
        if (sample.dynamicAccelMagnitude < getThresholdMs2()) {
            return false
        }

        val elapsed = sample.timestampNanos - lastCandidateNanos
        if (lastCandidateNanos > 0L && elapsed < candidateHoldoffNanos) {
            return false
        }

        lastCandidateNanos = sample.timestampNanos
        return true
    }

    fun reset() {
        lastCandidateNanos = 0L
    }
}
