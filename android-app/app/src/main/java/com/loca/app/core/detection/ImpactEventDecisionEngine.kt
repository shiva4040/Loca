package com.loca.app.core.detection

import com.loca.app.core.sensor.DeviceMotionContext
import com.loca.app.core.sensor.SensorSample
import com.loca.app.data.model.AccidentSensitivity
import java.util.UUID

/**
 * Phase 6: Multi-Stage Impact Decision Engine.
 * Combines candidate detection, feature extraction, free-fall analysis, context evaluation,
 * classification, confidence estimation, and false-positive controls.
 */
class ImpactEventDecisionEngine(
    sensitivity: AccidentSensitivity = AccidentSensitivity.BALANCED,
    val candidateDetector: ImpactCandidateDetector = ImpactCandidateDetector(sensitivity),
    val featureExtractor: ImpactFeatureExtractor = ImpactFeatureExtractor(),
    val freeFallDetector: FreeFallDetector = FreeFallDetector(),
    val contextAnalyzer: ImpactContextAnalyzer = ImpactContextAnalyzer(),
    val classifier: ImpactClassifier = RuleBasedImpactClassifier(),
    val confidenceEstimator: ImpactConfidenceEstimator = ImpactConfidenceEstimator()
) {
    var sensitivity: AccidentSensitivity
        get() = candidateDetector.sensitivity
        set(value) {
            candidateDetector.sensitivity = value
        }

    val stateMachine = ImpactEventStateMachine()

    private var lastEmittedEventTimestampMillis: Long = 0L
    private val eventCooldownMillis: Long = 2000L // 2.0s cooldown between distinct events

    /**
     * Inspects a candidate sample trigger.
     */
    fun isCandidateTrigger(sample: SensorSample): Boolean {
        return candidateDetector.evaluate(sample)
    }

    /**
     * Evaluates a full sample window around a candidate trigger.
     */
    fun evaluateWindow(
        windowSamples: List<SensorSample>,
        candidateIndex: Int,
        motionContext: DeviceMotionContext,
        signalQualityScore: Float = 0.95f
    ): ImpactEvent? {
        if (windowSamples.isEmpty()) return null

        stateMachine.transitionTo(ImpactMonitoringState.ANALYZING)

        // 1. Extract mathematical features
        val features = featureExtractor.extractFeatures(
            samples = windowSamples,
            candidateIndex = candidateIndex,
            motionContext = motionContext,
            signalQualityScore = signalQualityScore
        )

        // 2. Free-fall analysis
        val freeFallResult = freeFallDetector.evaluate(features)

        // 3. Movement and context analysis
        val contextResult = contextAnalyzer.analyzeContext(features, motionContext)

        // 4. Classify event
        val classification = classifier.classify(features, freeFallResult, contextResult)

        // If ordinary normal motion, ignore without generating an impact event
        if (classification.eventType == ImpactEventType.NORMAL_MOTION) {
            stateMachine.transitionTo(ImpactMonitoringState.MONITORING)
            return null
        }

        // 5. Confidence estimation and evidence summary
        val confidenceOutput = confidenceEstimator.estimateConfidence(
            classification = classification,
            features = features,
            freeFall = freeFallResult,
            context = contextResult
        )

        // 6. Cooldown and deduplication guard
        val nowMillis = System.currentTimeMillis()
        if (nowMillis - lastEmittedEventTimestampMillis < eventCooldownMillis &&
            classification.severity != ImpactSeverity.CRITICAL) {
            stateMachine.transitionTo(ImpactMonitoringState.MONITORING)
            return null
        }
        lastEmittedEventTimestampMillis = nowMillis

        val eventId = UUID.randomUUID().toString()

        val initialEscalation = when {
            classification.eventType == ImpactEventType.POSSIBLE_VEHICLE_COLLISION &&
                    confidenceOutput.finalConfidenceScore >= 0.70f -> ImpactEscalationStatus.COUNTDOWN
            else -> ImpactEscalationStatus.NONE
        }

        val event = ImpactEvent(
            id = eventId,
            eventType = classification.eventType,
            detectedAtMillis = nowMillis,
            confidenceScore = confidenceOutput.finalConfidenceScore,
            confidenceKind = confidenceOutput.confidenceKind,
            severity = classification.severity,
            evidenceSummary = confidenceOutput.evidenceSummary,
            userResponse = UserSafetyResponse.PENDING,
            escalationStatus = initialEscalation,
            latitude = motionContext.location?.latitude,
            longitude = motionContext.location?.longitude,
            locationAccuracyM = motionContext.locationAccuracyMeters,
            locationTimestampMillis = motionContext.location?.timestamp,
            isSynced = false
        )

        stateMachine.transitionTo(ImpactMonitoringState.EVENT_CLASSIFIED, eventId)

        if (initialEscalation == ImpactEscalationStatus.COUNTDOWN) {
            stateMachine.transitionTo(ImpactMonitoringState.COUNTDOWN_ACTIVE, eventId)
        } else {
            stateMachine.transitionTo(ImpactMonitoringState.AWAITING_USER_RESPONSE, eventId)
        }

        return event
    }

    fun reset() {
        candidateDetector.reset()
        stateMachine.reset()
        lastEmittedEventTimestampMillis = 0L
    }
}
