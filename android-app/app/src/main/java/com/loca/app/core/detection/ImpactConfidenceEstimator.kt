package com.loca.app.core.detection

/**
 * Phase 6 - Stage 7: Confidence Estimation and Evidence Compilation.
 * Produces honest, defensible heuristic scores instead of uncalibrated "probabilities".
 */
class ImpactConfidenceEstimator {

    data class ConfidenceOutput(
        val finalConfidenceScore: Float,
        val confidenceKind: ConfidenceKind,
        val evidenceSummary: Map<String, Any?>
    )

    fun estimateConfidence(
        classification: ClassificationResult,
        features: ExtractedImpactFeatures,
        freeFall: FreeFallDetector.FreeFallResult,
        context: ImpactContextAnalyzer.ContextAssessment
    ): ConfidenceOutput {
        var baseScore = classification.rawConfidence

        // Quality penalties
        if (features.signalQualityScore < 0.8f) {
            baseScore *= features.signalQualityScore
        }

        // Context weight integration
        baseScore = (baseScore * 0.7f) + (context.contextWeight * 0.3f)
        val finalScore = baseScore.coerceIn(0.10f, 0.99f)

        val evidenceSummary = mutableMapOf<String, Any?>()
        evidenceSummary["eventType"] = classification.eventType.name
        evidenceSummary["severity"] = classification.severity.name
        evidenceSummary["peakDynamicAccelMs2"] = "%.2f".format(features.peakDynamicAccelMagnitude)
        evidenceSummary["peakRawAccelMs2"] = "%.2f".format(features.peakRawAccelMagnitude)
        evidenceSummary["impulseDurationMs"] = "%.1f".format(features.impulseDurationMs)
        evidenceSummary["freeFallDurationMs"] = "%.1f".format(freeFall.durationMs)
        evidenceSummary["hasFreeFall"] = freeFall.hasFreeFallEvidence
        evidenceSummary["speedKmh"] = "%.1f".format(features.preEventSpeedKmh)
        evidenceSummary["speedDeltaKmh"] = "%.1f".format(context.speedDecelerationKmh)
        evidenceSummary["isGpsReliable"] = context.isGpsReliable
        evidenceSummary["locationAccuracyM"] = "%.1f".format(features.locationAccuracyM)
        evidenceSummary["signalQualityScore"] = "%.2f".format(features.signalQualityScore)
        evidenceSummary["postEventStationary"] = features.postEventStationary
        evidenceSummary["peakAngularVelocityRadS"] = "%.2f".format(features.peakAngularVelocityRadS)
        evidenceSummary["primaryReason"] = classification.primaryReason
        evidenceSummary["alternativeHypotheses"] = classification.alternativeHypotheses
        evidenceSummary["notice"] = "Heuristic assistive safety score. Not verified ground truth proof of injury or damage."

        return ConfidenceOutput(
            finalConfidenceScore = finalScore,
            confidenceKind = ConfidenceKind.HEURISTIC,
            evidenceSummary = evidenceSummary
        )
    }
}
