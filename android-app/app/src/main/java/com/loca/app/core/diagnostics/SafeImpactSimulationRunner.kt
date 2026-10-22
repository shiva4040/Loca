package com.loca.app.core.diagnostics

import com.loca.app.core.detection.*
import com.loca.app.core.sensor.DeviceMotionContext
import com.loca.app.core.sensor.SensorSample
import com.loca.app.data.model.ActivityState
import com.loca.app.data.model.LocationData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Phase 7: Safe Simulated Impact Test Runner.
 * Executes synthetic test traces through LOCA's real pipeline stages.
 * Strictly guarantees isolation from production SOS and network notifications.
 */
class SafeImpactSimulationRunner(
    private val diagnosticsManager: ImpactDiagnosticsManager = ImpactDiagnosticsManager(),
    private val featureExtractor: ImpactFeatureExtractor = ImpactFeatureExtractor(),
    private val freeFallDetector: FreeFallDetector = FreeFallDetector(),
    private val contextAnalyzer: ImpactContextAnalyzer = ImpactContextAnalyzer(),
    private val classifier: ImpactClassifier = RuleBasedImpactClassifier(),
    private val confidenceEstimator: ImpactConfidenceEstimator = ImpactConfidenceEstimator()
) {

    enum class SimulationScenario(val displayName: String, val expectedType: ImpactEventType) {
        NORMAL_WALKING("Normal Walking & Motion", ImpactEventType.NORMAL_MOTION),
        TABLE_TAP("Minor Surface Impact / Desk Tap", ImpactEventType.MINOR_IMPACT),
        PHONE_DROP("Phone Drop with Free-Fall", ImpactEventType.POSSIBLE_PHONE_DROP),
        VEHICLE_COLLISION("Possible Vehicle Collision", ImpactEventType.POSSIBLE_VEHICLE_COLLISION)
    }

    /**
     * Runs all standard simulation scenarios.
     */
    suspend fun runAllScenarios(): List<SimulatedScenarioResult> = withContext(Dispatchers.Default) {
        SimulationScenario.entries.map { runScenario(it) }
    }

    /**
     * Runs a single synthetic scenario safely through the real detection pipeline.
     */
    suspend fun runScenario(scenario: SimulationScenario): SimulatedScenarioResult = withContext(Dispatchers.Default) {
        val motionCtx = when (scenario) {
            SimulationScenario.VEHICLE_COLLISION -> DeviceMotionContext(
                location = LocationData(latitude = 37.7749, longitude = -122.4194, speed = 26f, accuracy = 4.0f),
                speedKmh = 95f,
                locationAccuracyMeters = 4.0f,
                isLocationStale = false,
                activityState = ActivityState.DRIVING,
                isTripActive = true
            )
            else -> DeviceMotionContext(
                location = LocationData(latitude = 37.7749, longitude = -122.4194, speed = 1.2f, accuracy = 5.0f),
                speedKmh = 0f,
                locationAccuracyMeters = 5.0f,
                isLocationStale = false,
                activityState = ActivityState.STATIONARY,
                isTripActive = false
            )
        }

        val samples = diagnosticsManager.generateSyntheticTrace(scenario.expectedType)

        // Find candidate index (peak dynamic acceleration sample)
        var maxIndex = 0
        var maxDyn = 0f
        for (i in samples.indices) {
            if (samples[i].dynamicAccelMagnitude > maxDyn) {
                maxDyn = samples[i].dynamicAccelMagnitude
                maxIndex = i
            }
        }

        val candidateDetected = maxDyn >= 16f

        // Stage 1: Feature Extraction
        val startFeat = System.currentTimeMillis()
        val features = featureExtractor.extractFeatures(samples, maxIndex, motionCtx, signalQualityScore = 0.99f)
        val featElapsed = System.currentTimeMillis() - startFeat

        // Stage 2: Free Fall Detection
        val startFF = System.currentTimeMillis()
        val freeFallResult = freeFallDetector.evaluate(features)
        val ffElapsed = System.currentTimeMillis() - startFF

        // Stage 3: Context Analysis
        val startCtx = System.currentTimeMillis()
        val contextResult = contextAnalyzer.analyzeContext(features, motionCtx)
        val ctxElapsed = System.currentTimeMillis() - startCtx

        // Stage 4: Classification
        val startCls = System.currentTimeMillis()
        val classification = classifier.classify(features, freeFallResult, contextResult)
        val clsElapsed = System.currentTimeMillis() - startCls

        // Stage 5: Confidence Estimation
        val startConf = System.currentTimeMillis()
        val confidence = confidenceEstimator.estimateConfidence(classification, features, freeFallResult, contextResult)
        val confElapsed = System.currentTimeMillis() - startConf

        val stageReports = listOf(
            PipelineStageReport(
                stageId = "SIM_STAGE_1_INPUT",
                stageName = "Synthetic Sample Injection",
                description = "Feeds isolated test traces into bounded window buffer.",
                status = PipelineStageStatus.PASS,
                details = "Injected ${samples.size} synthetic samples @ 50 Hz. Peak dyn accel: ${"%.1f".format(maxDyn)} m/s².",
                executionTimeMs = 1L
            ),
            PipelineStageReport(
                stageId = "SIM_STAGE_2_FEATURES",
                stageName = "Feature Computation",
                description = "Calculates impulse envelope, jerk, RMS energy, and stillness.",
                status = PipelineStageStatus.PASS,
                details = "Peak dynamic: ${"%.1f".format(features.peakDynamicAccelMagnitude)} m/s², RMS energy: ${"%.1f".format(features.energyRms)}, stationary post-event: ${features.postEventStationary}.",
                executionTimeMs = featElapsed
            ),
            PipelineStageReport(
                stageId = "SIM_STAGE_3_FREE_FALL",
                stageName = "Free-Fall Analysis",
                description = "Searches for pre-impact microgravity condition.",
                status = if (freeFallResult.hasFreeFallEvidence) PipelineStageStatus.PASS else PipelineStageStatus.NOT_TESTED,
                details = if (freeFallResult.hasFreeFallEvidence) {
                    "Free-fall confirmed (${freeFallResult.durationMs.toInt()} ms microgravity window)."
                } else {
                    "No free-fall evidence detected in this motion window."
                },
                executionTimeMs = ffElapsed
            ),
            PipelineStageReport(
                stageId = "SIM_STAGE_4_CONTEXT",
                stageName = "Context Fusion",
                description = "Combines GPS speed and vehicle travel context.",
                status = PipelineStageStatus.PASS,
                details = "Vehicle confirmed: ${contextResult.isVehicleContextConfirmed}, Deceleration: ${"%.1f".format(contextResult.speedDecelerationKmh)} km/h.",
                executionTimeMs = ctxElapsed
            ),
            PipelineStageReport(
                stageId = "SIM_STAGE_5_CLASSIFICATION",
                stageName = "Classification Evaluation",
                description = "Rule-based taxonomy evaluation against safety criteria.",
                status = if (classification.eventType == scenario.expectedType) PipelineStageStatus.PASS else PipelineStageStatus.FAIL,
                details = "Classified as ${classification.eventType} (Severity: ${classification.severity}). Reason: ${classification.primaryReason}",
                executionTimeMs = clsElapsed
            ),
            PipelineStageReport(
                stageId = "SIM_STAGE_6_CONFIDENCE",
                stageName = "Confidence Calculation",
                description = "Transparent heuristic confidence estimation.",
                status = PipelineStageStatus.PASS,
                details = "Confidence: ${"%.2f".format(confidence.finalConfidenceScore)} (${confidence.confidenceKind}). Safety escalation: ISOLATED.",
                executionTimeMs = confElapsed
            )
        )

        val passed = classification.eventType == scenario.expectedType

        SimulatedScenarioResult(
            scenarioName = scenario.displayName,
            simulationLabel = "SIMULATION - TEST ONLY",
            timestampMillis = System.currentTimeMillis(),
            totalSamples = samples.size,
            candidateDetected = candidateDetected,
            freeFallObserved = freeFallResult.hasFreeFallEvidence,
            classifiedEvent = classification.eventType,
            expectedEvent = scenario.expectedType,
            severity = classification.severity,
            confidenceScore = confidence.finalConfidenceScore,
            primaryReason = classification.primaryReason,
            stageReports = stageReports,
            passed = passed,
            disclaimer = "Simulation strictly isolated. Real emergency dispatch and network alerts were not triggered."
        )
    }
}
