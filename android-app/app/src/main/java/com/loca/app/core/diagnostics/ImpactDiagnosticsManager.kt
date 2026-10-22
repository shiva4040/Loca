package com.loca.app.core.diagnostics

import com.loca.app.core.detection.*
import com.loca.app.core.sensor.DeviceMotionContext
import com.loca.app.core.sensor.SensorCapabilityReport
import com.loca.app.core.sensor.SensorSample
import com.loca.app.core.sensor.SignalQualityMetrics

/**
 * Phase 16: Developer Diagnostics & Replay Engine.
 * Allows safe inspection of sensor health, feature windows, and simulation replay
 * without ever triggering real production emergency SOS alerts.
 */
class ImpactDiagnosticsManager(
    private val candidateDetector: ImpactCandidateDetector = ImpactCandidateDetector(),
    private val featureExtractor: ImpactFeatureExtractor = ImpactFeatureExtractor(),
    private val freeFallDetector: FreeFallDetector = FreeFallDetector(),
    private val contextAnalyzer: ImpactContextAnalyzer = ImpactContextAnalyzer(),
    private val classifier: ImpactClassifier = RuleBasedImpactClassifier(),
    private val confidenceEstimator: ImpactConfidenceEstimator = ImpactConfidenceEstimator()
) {

    data class DiagnosticReplayReport(
        val scenarioName: String,
        val totalSamplesReplayed: Int,
        val candidateDetected: Boolean,
        val classifiedEvent: ImpactEventType,
        val severity: ImpactSeverity,
        val confidenceScore: Float,
        val primaryReason: String,
        val extractedFeatures: ExtractedImpactFeatures,
        val freeFallObserved: Boolean,
        val executionDurationMs: Long
    )

    /**
     * Replays a captured or synthetic sequence of SensorSamples through the detection pipeline.
     * Strictly diagnostic; never publishes to emergency backend.
     */
    fun replaySampleSequence(
        scenarioName: String,
        samples: List<SensorSample>,
        motionContext: DeviceMotionContext = DeviceMotionContext()
    ): DiagnosticReplayReport {
        val startNs = System.nanoTime()

        if (samples.isEmpty()) {
            val emptyFeatures = featureExtractor.extractFeatures(emptyList(), 0, motionContext)
            return DiagnosticReplayReport(
                scenarioName = scenarioName,
                totalSamplesReplayed = 0,
                candidateDetected = false,
                classifiedEvent = ImpactEventType.NORMAL_MOTION,
                severity = ImpactSeverity.LOW,
                confidenceScore = 0f,
                primaryReason = "No samples provided to replay engine.",
                extractedFeatures = emptyFeatures,
                freeFallObserved = false,
                executionDurationMs = 0L
            )
        }

        // Find sample with peak dynamic acceleration as candidate point
        var maxIndex = 0
        var maxDyn = 0f
        for (i in samples.indices) {
            if (samples[i].dynamicAccelMagnitude > maxDyn) {
                maxDyn = samples[i].dynamicAccelMagnitude
                maxIndex = i
            }
        }

        val features = featureExtractor.extractFeatures(
            samples = samples,
            candidateIndex = maxIndex,
            motionContext = motionContext,
            signalQualityScore = 0.98f
        )

        val freeFall = freeFallDetector.evaluate(features)
        val context = contextAnalyzer.analyzeContext(features, motionContext)
        val classification = classifier.classify(features, freeFall, context)
        val confidence = confidenceEstimator.estimateConfidence(classification, features, freeFall, context)

        val durationMs = (System.nanoTime() - startNs) / 1_000_000L

        candidateDetector.reset()
        val isCandidate = candidateDetector.evaluate(samples[maxIndex])

        return DiagnosticReplayReport(
            scenarioName = scenarioName,
            totalSamplesReplayed = samples.size,
            candidateDetected = isCandidate,
            classifiedEvent = classification.eventType,
            severity = classification.severity,
            confidenceScore = confidence.finalConfidenceScore,
            primaryReason = classification.primaryReason,
            extractedFeatures = features,
            freeFallObserved = freeFall.hasFreeFallEvidence,
            executionDurationMs = durationMs
        )
    }

    /**
     * Generates synthetic sample traces for validation without physical impact.
     */
    fun generateSyntheticTrace(type: ImpactEventType): List<SensorSample> {
        val list = mutableListOf<SensorSample>()
        val baseTime = System.currentTimeMillis()
        val dtNanos = 20_000_000L // 50Hz (20ms)

        when (type) {
            ImpactEventType.POSSIBLE_PHONE_DROP -> {
                // 1. Normal hold (500ms): raw = ~9.8 m/s²
                for (i in 0 until 25) {
                    val t = i * dtNanos
                    list.add(createSample(t, baseTime + (t / 1_000_000), 0f, 9.8f, 0f, 0f, 0f, 0f, 0f))
                }
                // 2. Free-fall (300ms): raw = ~1.2 m/s²
                for (i in 25 until 40) {
                    val t = i * dtNanos
                    list.add(createSample(t, baseTime + (t / 1_000_000), 0.5f, 1.0f, 0.4f, 0f, 0f, 0f, 2.5f))
                }
                // 3. Impact peak: sharp spike (38 m/s²)
                val impactNanos = 40 * dtNanos
                list.add(createSample(impactNanos, baseTime + (impactNanos / 1_000_000), 12f, 38f, 15f, 12f, 28.2f, 15f, 4.2f))
                // 4. Post-event rest (1000ms): stationary
                for (i in 41 until 90) {
                    val t = i * dtNanos
                    list.add(createSample(t, baseTime + (t / 1_000_000), 0f, 9.8f, 0f, 0f, 0f, 0f, 0f))
                }
            }
            ImpactEventType.MINOR_IMPACT -> {
                // Table tap: no free-fall, brief 24 m/s² tap
                for (i in 0 until 40) {
                    val t = i * dtNanos
                    list.add(createSample(t, baseTime + (t / 1_000_000), 0f, 9.8f, 0f, 0f, 0f, 0f, 0f))
                }
                val impactNanos = 40 * dtNanos
                list.add(createSample(impactNanos, baseTime + (impactNanos / 1_000_000), 5f, 24f, 6f, 5f, 14.2f, 6f, 0.5f))
                for (i in 41 until 80) {
                    val t = i * dtNanos
                    list.add(createSample(t, baseTime + (t / 1_000_000), 0f, 9.8f, 0f, 0f, 0f, 0f, 0f))
                }
            }
            ImpactEventType.POSSIBLE_VEHICLE_COLLISION -> {
                // Vehicle travel followed by catastrophic 48 m/s² deceleration spike
                for (i in 0 until 40) {
                    val t = i * dtNanos
                    list.add(createSample(t, baseTime + (t / 1_000_000), 1.2f, 9.8f, 0.8f, 1.2f, 0f, 0.8f, 0.4f))
                }
                val impactNanos = 40 * dtNanos
                list.add(createSample(impactNanos, baseTime + (impactNanos / 1_000_000), 22f, 48f, 18f, 22f, 38.2f, 18f, 5.8f))
                for (i in 41 until 90) {
                    val t = i * dtNanos
                    list.add(createSample(t, baseTime + (t / 1_000_000), 0f, 9.8f, 0f, 0f, 0f, 0f, 0f))
                }
            }
            else -> {
                // Normal walking
                for (i in 0 until 80) {
                    val t = i * dtNanos
                    val osc = kotlin.math.sin(i * 0.3).toFloat() * 3.5f
                    list.add(createSample(t, baseTime + (t / 1_000_000), 0.5f, 9.8f + osc, 0.5f, 0.5f, osc, 0.5f, 0.3f))
                }
            }
        }

        return list
    }

    private fun createSample(
        timestampNanos: Long,
        wallClockMillis: Long,
        rawX: Float,
        rawY: Float,
        rawZ: Float,
        dynX: Float,
        dynY: Float,
        dynZ: Float,
        gyroRadS: Float
    ): SensorSample {
        val rawMag = kotlin.math.sqrt(rawX * rawX + rawY * rawY + rawZ * rawZ)
        val dynMag = kotlin.math.sqrt(dynX * dynX + dynY * dynY + dynZ * dynZ)
        return SensorSample(
            timestampNanos = timestampNanos,
            wallClockMillis = wallClockMillis,
            rawAccelX = rawX,
            rawAccelY = rawY,
            rawAccelZ = rawZ,
            rawAccelMagnitude = rawMag,
            dynamicAccelX = dynX,
            dynamicAccelY = dynY,
            dynamicAccelZ = dynZ,
            dynamicAccelMagnitude = dynMag,
            gyroMagnitude = gyroRadS,
            samplingIntervalMs = 20f
        )
    }
}
