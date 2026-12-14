package com.loca.app.core.detection

/**
 * Phase 8: Pluggable Impact Classifier Interface.
 * Allows transparent rule-based classification and future on-device trained ML models.
 */
interface ImpactClassifier {
    fun classify(
        features: ExtractedImpactFeatures,
        freeFall: FreeFallDetector.FreeFallResult,
        context: ImpactContextAnalyzer.ContextAssessment
    ): ClassificationResult
}

data class ClassificationResult(
    val eventType: ImpactEventType,
    val severity: ImpactSeverity,
    val rawConfidence: Float,
    val primaryReason: String,
    val alternativeHypotheses: List<String>
)

/**
 * Deterministic, transparent rule-based baseline classifier.
 * All thresholds are explicit, documented, and orientation-independent.
 */
class RuleBasedImpactClassifier : ImpactClassifier {

    override fun classify(
        features: ExtractedImpactFeatures,
        freeFall: FreeFallDetector.FreeFallResult,
        context: ImpactContextAnalyzer.ContextAssessment
    ): ClassificationResult {
        val peakMag = features.peakDynamicAccelMagnitude
        val gyroMag = features.peakAngularVelocityRadS
        val quality = features.signalQualityScore

        // Poor signal quality guard -> INDETERMINATE
        if (quality < 0.45f) {
            return ClassificationResult(
                eventType = ImpactEventType.INDETERMINATE,
                severity = ImpactSeverity.LOW,
                rawConfidence = 0.35f,
                primaryReason = "Sensor data quality is degraded or contains significant missing samples.",
                alternativeHypotheses = listOf("Sensor driver interruption", "Device motion artifact")
            )
        }

        // 1. Vehicle Collision check (High deceleration + Severe impact + Vehicle context)
        if (context.isVehicleContextConfirmed && peakMag >= 35.0f && (context.speedDecelerationKmh >= 20.0f || gyroMag >= 3.0f)) {
            val conf = when {
                context.speedDecelerationKmh >= 30.0f && gyroMag >= 3.5f -> 0.92f
                context.speedDecelerationKmh >= 20.0f -> 0.85f
                else -> 0.76f
            }
            return ClassificationResult(
                eventType = ImpactEventType.POSSIBLE_VEHICLE_COLLISION,
                severity = ImpactSeverity.CRITICAL,
                rawConfidence = conf,
                primaryReason = "High-energy mechanical impulse (${peakMag.toInt()} m/s²) during confirmed vehicle movement with ${context.speedDecelerationKmh.toInt()} km/h deceleration.",
                alternativeHypotheses = listOf("Device dropped onto vehicle cabin floor", "Severe pothole / structural bump")
            )
        }

        // 2. Hard Braking check (Vehicle deceleration without severe physical impact)
        if (context.isVehicleContextConfirmed && context.speedDecelerationKmh >= 22.0f && peakMag in 16.0f..28.0f) {
            return ClassificationResult(
                eventType = ImpactEventType.HARD_BRAKING,
                severity = ImpactSeverity.LOW,
                rawConfidence = 0.88f,
                primaryReason = "Vehicle experienced rapid speed deceleration without catastrophic impact impulse.",
                alternativeHypotheses = listOf("Emergency traffic stop", "Aggressive braking")
            )
        }

        // 3. Phone Drop check (Free-fall preceding impact or tumbling drop with post-event rest)
        if (freeFall.hasFreeFallEvidence && peakMag >= 20.0f) {
            val conf = when {
                freeFall.durationMs >= 140f && features.postEventStationary -> 0.92f
                freeFall.durationMs >= 90f -> 0.85f
                else -> 0.75f
            }
            val severity = if (peakMag >= 40.0f) ImpactSeverity.MODERATE else ImpactSeverity.LOW

            return ClassificationResult(
                eventType = ImpactEventType.POSSIBLE_PHONE_DROP,
                severity = severity,
                rawConfidence = conf,
                primaryReason = "${freeFall.reason} Subsequent impact of ${peakMag.toInt()} m/s² detected.",
                alternativeHypotheses = listOf("Device tossed onto bed or soft surface", "Phone slipped and caught")
            )
        }

        // 3b. Real-world short drop without full free-fall window (requires >=115ms microgravity, >=28 m/s² impact, and post-event rest)
        if (features.freeFallDurationMs >= 115f && peakMag >= 28.0f && features.postEventStationary) {
            return ClassificationResult(
                eventType = ImpactEventType.POSSIBLE_PHONE_DROP,
                severity = if (peakMag >= 38.0f) ImpactSeverity.MODERATE else ImpactSeverity.LOW,
                rawConfidence = 0.78f,
                primaryReason = "Short microgravity interval (${features.freeFallDurationMs.toInt()} ms) followed by ${peakMag.toInt()} m/s² impact impulse.",
                alternativeHypotheses = listOf("Phone slipped from low elevation (table / sofa)", "Handheld drop onto carpet")
            )
        }

        // 4. Repeated impacts (e.g. tumbling, bouncing)
        if (features.repeatedImpulseCount >= 3 && peakMag >= 20.0f) {
            return ClassificationResult(
                eventType = ImpactEventType.MINOR_IMPACT,
                severity = ImpactSeverity.MODERATE,
                rawConfidence = 0.78f,
                primaryReason = "Detected ${features.repeatedImpulseCount} repeated mechanical impulses in short succession (peak: ${peakMag.toInt()} m/s²).",
                alternativeHypotheses = listOf("Phone bouncing in bag or pocket", "Vibration on uneven surface")
            )
        }

        // 5. Possible personal fall (Personal movement context + sudden orientation change + impact)
        if (context.isPersonalMotionContext && peakMag >= 26.0f && features.integratedRotationRad >= 1.5f && features.postEventStationary) {
            return ClassificationResult(
                eventType = ImpactEventType.POSSIBLE_FALL,
                severity = ImpactSeverity.MODERATE,
                rawConfidence = 0.65f,
                primaryReason = "Physical impulse and orientation rotation while in personal movement context, followed by stationary device state.",
                alternativeHypotheses = listOf("Phone dropped by walking user", "Sudden user sit-down")
            )
        }

        // 5b. Single Noisy Sensor Sample Spike Guard (Single isolated glitch without sustained mechanical impulse)
        // Physical collisions transfer momentum over a finite window (>25ms or RMS energy >= 14 m/s²).
        // A single spike sample surrounded by stillness is rejected as sensor noise / quantization artifact.
        val isSingleSampleSpike = features.impulseDurationMs <= 25.0f && features.energyRms < 14.0f &&
            !freeFall.hasFreeFallEvidence && !context.isVehicleContextConfirmed
        if (isSingleSampleSpike && peakMag >= 40.0f) {
            return ClassificationResult(
                eventType = ImpactEventType.INDETERMINATE,
                severity = ImpactSeverity.LOW,
                rawConfidence = 0.20f,
                primaryReason = "Isolated noisy sensor spike (${peakMag.toInt()} m/s², duration <= 25ms) rejected without physical impulse duration.",
                alternativeHypotheses = listOf("Sensor driver glitch", "Electrical / quantization noise artifact")
            )
        }

        // 6. Possible severe impact (Extreme kinetic shock without vehicle confirmation)
        if (peakMag >= 50.0f) {
            return ClassificationResult(
                eventType = ImpactEventType.POSSIBLE_SEVERE_IMPACT,
                severity = ImpactSeverity.HIGH,
                rawConfidence = 0.88f,
                primaryReason = "Extreme physical impact impulse (${peakMag.toInt()} m/s² / ~${"%.1f".format(peakMag / 9.8f)}g) recorded on device.",
                alternativeHypotheses = listOf("High-velocity collision", "Device dropped from height onto concrete")
            )
        }

        // 7. Strong impact (Firm mechanical shock without free-fall or vehicle context)
        if (peakMag >= 32.0f) {
            return ClassificationResult(
                eventType = ImpactEventType.STRONG_IMPACT,
                severity = ImpactSeverity.MODERATE,
                rawConfidence = 0.82f,
                primaryReason = "Heavy mechanical impulse (${peakMag.toInt()} m/s²) without detected prior free-fall interval.",
                alternativeHypotheses = listOf("Hard desk slap or strike", "Object slammed on table near phone")
            )
        }

        // 8. Minor impact (Gentle desk tap, setting down firmly)
        if (peakMag in 14.0f..32.0f) {
            return ClassificationResult(
                eventType = ImpactEventType.MINOR_IMPACT,
                severity = ImpactSeverity.LOW,
                rawConfidence = 0.75f,
                primaryReason = "Brief mechanical impulse (${peakMag.toInt()} m/s²) without prior free-fall or collision context.",
                alternativeHypotheses = listOf("Phone set firmly on table or desk", "Object tapped against phone")
            )
        }

        // 9. Normal motion default
        return ClassificationResult(
            eventType = ImpactEventType.NORMAL_MOTION,
            severity = ImpactSeverity.LOW,
            rawConfidence = 0.95f,
            primaryReason = "Movement features are within normal everyday motion envelopes.",
            alternativeHypotheses = emptyList()
        )
    }
}
