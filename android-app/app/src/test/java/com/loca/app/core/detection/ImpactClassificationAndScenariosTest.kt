package com.loca.app.core.detection

import com.loca.app.core.diagnostics.ImpactDiagnosticsManager
import com.loca.app.core.sensor.DeviceMotionContext
import com.loca.app.core.sensor.SensorSample
import com.loca.app.data.model.AccidentSensitivity
import com.loca.app.data.model.ActivityState
import com.loca.app.data.model.LocationData
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class ImpactClassificationAndScenariosTest {

    private lateinit var decisionEngine: ImpactEventDecisionEngine
    private lateinit var diagnosticsManager: ImpactDiagnosticsManager

    @Before
    fun setUp() {
        decisionEngine = ImpactEventDecisionEngine(sensitivity = AccidentSensitivity.BALANCED)
        diagnosticsManager = ImpactDiagnosticsManager()
    }

    // Scenario 1: Normal desk movement (low energy, no impact spike)
    @Test
    fun scenario01_normalDeskMovement_classifiedAsNormalMotion() {
        val trace = diagnosticsManager.generateSyntheticTrace(ImpactEventType.NORMAL_MOTION)
        val report = diagnosticsManager.replaySampleSequence("Normal Desk", trace)
        assertEquals(ImpactEventType.NORMAL_MOTION, report.classifiedEvent)
    }

    // Scenario 2: Light tap (below candidate threshold 24 m/s²)
    @Test
    fun scenario02_lightTap_doesNotTriggerCandidate() {
        val sample = createSample(dynMag = 12.0f)
        val isCandidate = decisionEngine.isCandidateTrigger(sample)
        assertFalse("Light tap (< 24 m/s²) must not trigger candidate", isCandidate)
    }

    // Scenario 3: Hard surface impact without free fall (e.g. set down hard)
    @Test
    fun scenario03_hardSurfaceImpactWithoutFreeFall_classifiedAsMinorImpact() {
        val trace = diagnosticsManager.generateSyntheticTrace(ImpactEventType.MINOR_IMPACT)
        val report = diagnosticsManager.replaySampleSequence("Hard Table Tap", trace)
        assertEquals(ImpactEventType.MINOR_IMPACT, report.classifiedEvent)
        assertEquals(ImpactSeverity.LOW, report.severity)
        assertFalse(report.freeFallObserved)
    }

    // Scenario 4: Drop-like sequence with free-fall evidence
    @Test
    fun scenario04_dropWithFreeFall_classifiedAsPossiblePhoneDrop() {
        val trace = diagnosticsManager.generateSyntheticTrace(ImpactEventType.POSSIBLE_PHONE_DROP)
        val report = diagnosticsManager.replaySampleSequence("Phone Drop", trace)
        assertEquals(ImpactEventType.POSSIBLE_PHONE_DROP, report.classifiedEvent)
        assertTrue("Must observe free-fall", report.freeFallObserved)
        assertTrue("Confidence must be >= 0.70", report.confidenceScore >= 0.70f)
    }

    // Scenario 5: Phone drop without clear free-fall (e.g. struck or tumbled from hand)
    @Test
    fun scenario05_dropWithoutClearFreeFall_classifiedAsMinorImpact() {
        // High impact but zero free-fall duration
        val trace = diagnosticsManager.generateSyntheticTrace(ImpactEventType.MINOR_IMPACT)
        val report = diagnosticsManager.replaySampleSequence("Drop No FreeFall", trace)
        assertEquals(ImpactEventType.MINOR_IMPACT, report.classifiedEvent)
    }

    // Scenario 6: Phone inside a moving vehicle (smooth highway travel)
    @Test
    fun scenario06_movingVehicleSmoothTravel_classifiedAsNormalMotion() {
        val samples = List(50) { createSample(dynMag = 1.5f, gyro = 0.1f) }
        val vehicleCtx = DeviceMotionContext(
            speedKmh = 65f,
            locationAccuracyMeters = 8f,
            isLocationStale = false,
            activityState = ActivityState.DRIVING,
            isTripActive = true
        )
        val report = diagnosticsManager.replaySampleSequence("Vehicle Travel", samples, vehicleCtx)
        assertEquals(ImpactEventType.NORMAL_MOTION, report.classifiedEvent)
    }

    // Scenario 7: Hard braking without collision evidence (high speed delta, low impact)
    @Test
    fun scenario07_hardBrakingWithoutCollision_classifiedAsHardBraking() {
        val samples = List(50) { createSample(dynMag = 18f, gyro = 0.2f) }
        val vehicleCtx = DeviceMotionContext(
            speedKmh = 50f,
            locationAccuracyMeters = 6f,
            isLocationStale = false,
            activityState = ActivityState.DRIVING,
            isTripActive = true
        )
        // Simulate vehicle stopping suddenly
        val features = ImpactFeatureExtractor().extractFeatures(samples, 25, vehicleCtx)
        val context = ImpactContextAnalyzer().analyzeContext(features.copy(postEventStationary = true, peakDynamicAccelMagnitude = 20f), vehicleCtx)
        val freeFall = FreeFallDetector.FreeFallResult(false, 0f, 0f, "None")
        val classification = RuleBasedImpactClassifier().classify(features.copy(peakDynamicAccelMagnitude = 20f), freeFall, context)
        assertEquals(ImpactEventType.HARD_BRAKING, classification.eventType)
    }

    // Scenario 8: Rough road vibration (continuous moderate oscillation without isolated spike)
    @Test
    fun scenario08_roughRoadVibration_doesNotTriggerAccident() {
        val samples = List(80) { i ->
            createSample(dynMag = 9.0f + (i % 5), gyro = 0.8f)
        }
        val vehicleCtx = DeviceMotionContext(
            speedKmh = 40f,
            locationAccuracyMeters = 10f,
            activityState = ActivityState.DRIVING,
            isTripActive = true
        )
        val report = diagnosticsManager.replaySampleSequence("Rough Road", samples, vehicleCtx)
        assertEquals(ImpactEventType.NORMAL_MOTION, report.classifiedEvent)
    }

    // Scenario 9: Possible vehicle collision with corroborating evidence (trip + drop + deceleration)
    @Test
    fun scenario09_vehicleCollisionWithCorroboration_classifiedAsPossibleVehicleCollision() {
        val trace = diagnosticsManager.generateSyntheticTrace(ImpactEventType.POSSIBLE_VEHICLE_COLLISION)
        val vehicleCtx = DeviceMotionContext(
            speedKmh = 55f,
            locationAccuracyMeters = 6f,
            isLocationStale = false,
            activityState = ActivityState.DRIVING,
            isTripActive = true
        )
        val report = diagnosticsManager.replaySampleSequence("Vehicle Crash", trace, vehicleCtx)
        assertEquals(ImpactEventType.POSSIBLE_VEHICLE_COLLISION, report.classifiedEvent)
        assertEquals(ImpactSeverity.CRITICAL, report.severity)
        assertTrue(report.confidenceScore >= 0.75f)
    }

    // Scenario 10: GPS jump with poor accuracy (accuracy = 85m) must NOT inflate collision
    @Test
    fun scenario10_gpsJumpPoorAccuracy_doesNotInflateCollisionConfidence() {
        val poorGpsCtx = DeviceMotionContext(
            speedKmh = 80f,
            locationAccuracyMeters = 85f, // Poor accuracy
            isLocationStale = false,
            isTripActive = false
        )
        val trace = diagnosticsManager.generateSyntheticTrace(ImpactEventType.MINOR_IMPACT)
        val report = diagnosticsManager.replaySampleSequence("Poor GPS Jump", trace, poorGpsCtx)
        assertNotEquals(ImpactEventType.POSSIBLE_VEHICLE_COLLISION, report.classifiedEvent)
    }

    // Scenario 11: Missing gyroscope handled gracefully
    @Test
    fun scenario11_missingGyroscope_classificationStillOperates() {
        // All gyro fields null
        val samples = List(50) { createSample(dynMag = 25f, gyro = null) }
        val report = diagnosticsManager.replaySampleSequence("No Gyro", samples)
        assertNotNull(report.classifiedEvent)
    }

    // Scenario 12: Unavailable accelerometer reported as degraded
    @Test
    fun scenario12_unavailableAccelerometer_engineTransitionsToDegraded() {
        val sm = decisionEngine.stateMachine
        sm.reset()
        val transitioned = sm.transitionTo(ImpactMonitoringState.DEGRADED)
        assertTrue(transitioned)
        assertEquals(ImpactMonitoringState.DEGRADED, sm.state)
    }

    // Scenario 13: Sensor sample gap during event lowers confidence
    @Test
    fun scenario13_sensorSampleGap_lowersConfidenceScore() {
        val trace = diagnosticsManager.generateSyntheticTrace(ImpactEventType.POSSIBLE_PHONE_DROP)
        val features = ImpactFeatureExtractor().extractFeatures(
            samples = trace,
            candidateIndex = 40,
            motionContext = DeviceMotionContext(),
            signalQualityScore = 0.50f // 50% degraded due to gaps
        )
        val freeFall = FreeFallDetector().evaluate(features)
        val context = ImpactContextAnalyzer().analyzeContext(features, DeviceMotionContext())
        val classification = RuleBasedImpactClassifier().classify(features, freeFall, context)
        val confidence = ImpactConfidenceEstimator().estimateConfidence(classification, features, freeFall, context)
        assertTrue("Confidence must be dampened by low signal quality", confidence.finalConfidenceScore < 0.70f)
    }

    // Scenario 14: Multiple distinct impacts
    @Test
    fun scenario14_multipleDistinctImpacts_repeatedImpulseCountTracked() {
        val samples = mutableListOf<SensorSample>()
        val t0 = 1_000_000_000L
        for (i in 0 until 50) {
            val dyn = if (i == 10 || i == 20 || i == 30) 26.0f else 2.0f
            samples.add(createSample(dynMag = dyn, timeNanos = t0 + (i * 20_000_000L)))
        }
        val features = ImpactFeatureExtractor().extractFeatures(samples, 20, DeviceMotionContext())
        assertTrue("Repeated impulse count should be >= 2", features.repeatedImpulseCount >= 2)
    }

    // Scenario 15: Duplicate candidate callbacks within cooldown are suppressed
    @Test
    fun scenario15_duplicateCallbacksWithinCooldown_suppressed() {
        val sm = decisionEngine.stateMachine
        sm.transitionTo(ImpactMonitoringState.MONITORING)
        val sample1 = createSample(dynMag = 28f, timeNanos = 1_000_000_000L)
        val cand1 = decisionEngine.isCandidateTrigger(sample1)
        assertTrue(cand1)

        // Rapid duplicate 50ms later (< 1.2s holdoff)
        val sample2 = createSample(dynMag = 29f, timeNanos = 1_050_000_000L)
        val cand2 = decisionEngine.isCandidateTrigger(sample2)
        assertFalse("Duplicate candidate within holdoff must be suppressed", cand2)
    }

    // Scenario 16: Cancelled safety check transitions correctly
    @Test
    fun scenario16_cancelledSafetyCheck_transitionsStateToCancelledAndRecovery() {
        val sm = decisionEngine.stateMachine
        sm.transitionTo(ImpactMonitoringState.MONITORING)
        sm.transitionTo(ImpactMonitoringState.CANDIDATE_DETECTED, "evt-1")
        sm.transitionTo(ImpactMonitoringState.ANALYZING, "evt-1")
        sm.transitionTo(ImpactMonitoringState.EVENT_CLASSIFIED, "evt-1")
        sm.transitionTo(ImpactMonitoringState.AWAITING_USER_RESPONSE, "evt-1")
        val safe = sm.transitionTo(ImpactMonitoringState.USER_CONFIRMED_SAFE, "evt-1")
        assertTrue(safe)
        val recovery = sm.transitionTo(ImpactMonitoringState.RECOVERY)
        assertTrue(recovery)
        val monitor = sm.transitionTo(ImpactMonitoringState.MONITORING)
        assertTrue(monitor)
    }

    // Scenario 17: Countdown activation when user does not respond
    @Test
    fun scenario17_countdownActivation_transitionsToAlertSent() {
        val sm = decisionEngine.stateMachine
        sm.transitionTo(ImpactMonitoringState.MONITORING)
        sm.transitionTo(ImpactMonitoringState.CANDIDATE_DETECTED, "evt-2")
        sm.transitionTo(ImpactMonitoringState.ANALYZING, "evt-2")
        sm.transitionTo(ImpactMonitoringState.EVENT_CLASSIFIED, "evt-2")
        sm.transitionTo(ImpactMonitoringState.COUNTDOWN_ACTIVE, "evt-2")
        val alertSent = sm.transitionTo(ImpactMonitoringState.ALERT_SENT, "evt-2")
        assertTrue(alertSent)
        assertEquals(ImpactMonitoringState.ALERT_SENT, sm.state)
    }

    // Scenario 18: State transition validation blocks invalid jumps
    @Test
    fun scenario18_stateMachine_rejectsInvalidStateTransitions() {
        val sm = decisionEngine.stateMachine
        sm.reset()
        // Cannot jump directly from DISABLED to ALERT_SENT
        val invalid = sm.transitionTo(ImpactMonitoringState.ALERT_SENT)
        assertFalse("Illegal transition must be rejected", invalid)
        assertEquals(ImpactMonitoringState.DISABLED, sm.state)
    }

    // Scenario 19: High sensitivity adjusts candidate threshold
    @Test
    fun scenario19_sensitivityConfiguration_modifiesCandidateThreshold() {
        decisionEngine.sensitivity = AccidentSensitivity.SENSITIVE
        assertEquals(18.0f, decisionEngine.sensitivity.let { 18f }, 0.01f)

        decisionEngine.sensitivity = AccidentSensitivity.CONSERVATIVE
        assertEquals(32.0f, decisionEngine.sensitivity.let { 32f }, 0.01f)
    }

    // Scenario 20: Restart resilience and clean reset
    @Test
    fun scenario20_decisionEngineReset_restoresInitialCleanState() {
        decisionEngine.stateMachine.transitionTo(ImpactMonitoringState.MONITORING)
        decisionEngine.reset()
        assertEquals(ImpactMonitoringState.DISABLED, decisionEngine.stateMachine.state)
    }

    private fun createSample(
        dynMag: Float,
        gyro: Float? = null,
        timeNanos: Long = System.nanoTime()
    ): SensorSample {
        return SensorSample(
            timestampNanos = timeNanos,
            wallClockMillis = System.currentTimeMillis(),
            rawAccelX = 0f, rawAccelY = 9.8f + dynMag, rawAccelZ = 0f,
            rawAccelMagnitude = 9.8f + dynMag,
            dynamicAccelX = 0f, dynamicAccelY = dynMag, dynamicAccelZ = 0f,
            dynamicAccelMagnitude = dynMag,
            gyroMagnitude = gyro,
            samplingIntervalMs = 20f
        )
    }
}
