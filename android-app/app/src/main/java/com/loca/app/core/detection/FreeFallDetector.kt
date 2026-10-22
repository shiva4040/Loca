package com.loca.app.core.detection

/**
 * Phase 6 - Stage 2: Analyzes free-fall conditions preceding an impact.
 * Under free-fall, the accelerometer magnitude approaches zero (reduced support force).
 */
class FreeFallDetector(
    private val minFreeFallMs: Float = 100f,
    private val maxFreeFallToImpactMs: Float = 1000f
) {
    data class FreeFallResult(
        val hasFreeFallEvidence: Boolean,
        val durationMs: Float,
        val confidenceContribution: Float,
        val reason: String
    )

    fun evaluate(features: ExtractedImpactFeatures): FreeFallResult {
        val duration = features.freeFallDurationMs
        val interval = features.timeFromFreeFallToImpactMs

        return when {
            duration >= minFreeFallMs && interval <= maxFreeFallToImpactMs -> {
                val conf = (duration / 400f).coerceIn(0.6f, 0.95f)
                FreeFallResult(
                    hasFreeFallEvidence = true,
                    durationMs = duration,
                    confidenceContribution = conf,
                    reason = "Observed ${duration.toInt()}ms of reduced acceleration consistent with free-fall before impact."
                )
            }
            duration in 45f..minFreeFallMs && interval <= maxFreeFallToImpactMs -> {
                FreeFallResult(
                    hasFreeFallEvidence = true,
                    durationMs = duration,
                    confidenceContribution = 0.45f,
                    reason = "Partial microgravity motion (${duration.toInt()}ms) preceding candidate impulse."
                )
            }
            else -> {
                FreeFallResult(
                    hasFreeFallEvidence = false,
                    durationMs = duration,
                    confidenceContribution = 0.0f,
                    reason = "No preceding free-fall condition observed."
                )
            }
        }
    }
}
