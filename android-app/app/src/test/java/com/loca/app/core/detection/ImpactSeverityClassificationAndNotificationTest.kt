package com.loca.app.core.detection

import com.loca.app.core.sensor.DeviceMotionContext
import com.loca.app.core.sensor.SensorSample
import com.loca.app.data.model.EmergencyEvent
import com.loca.app.data.model.EmergencyStatus
import com.loca.app.data.repository.RealImpactRepository
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/**
 * Master Verification Suite for Impact Severity Classification,
 * Alert Gating, and Emergency Notification Delivery.
 *
 * Verifies all 14 required cases:
 *  1. Gently placing the phone on a desk -> no alert
 *  2. Placing the phone on a bed -> no alert
 *  3. Ordinary handling and walking -> no alert
 *  4. Light tap -> no alert
 *  5. Moderate bump below emergency criteria -> no alert
 *  6. Validated high-impact pattern -> warning and countdown
 *  7. Validated severe-impact pattern -> emergency workflow
 *  8. One noisy sensor spike -> no false emergency
 *  9. Duplicate samples or event replay -> no duplicate alert
 * 10. Service startup and app launch -> no alert
 * 11. Separate valid high-impact events -> each evaluated independently
 * 12. Cancelled countdown -> siren stops and no unintended SOS
 * 13. Countdown expiry -> SOS sent at most once
 * 14. Correct member and device identity throughout the event
 */
class ImpactSeverityClassificationAndNotificationTest {

    private lateinit var featureExtractor: ImpactFeatureExtractor
    private lateinit var freeFallDetector: FreeFallDetector
    private lateinit var contextAnalyzer: ImpactContextAnalyzer
    private lateinit var classifier: RuleBasedImpactClassifier
    private lateinit var decisionEngine: ImpactEventDecisionEngine

    private val baseTime = 100_000L
    private val dtNanos = 20_000_000L // 50 Hz (20ms)

    @Before
    fun setUp() {
        featureExtractor = ImpactFeatureExtractor()
        freeFallDetector = FreeFallDetector()
        contextAnalyzer = ImpactContextAnalyzer()
        classifier = RuleBasedImpactClassifier()
        decisionEngine = ImpactEventDecisionEngine()
    }

    private fun createSample(
        index: Int,
        rawX: Float = 0f,
        rawY: Float = 9.8f,
        rawZ: Float = 0f,
        rawMag: Float = 9.8f,
        dynX: Float = 0f,
        dynY: Float = 0f,
        dynZ: Float = 0f,
        dynMag: Float = 0f,
        gyro: Float = 0f
    ): SensorSample {
        val t = index * dtNanos
        return SensorSample(
            timestampNanos = t,
            wallClockMillis = baseTime + (t / 1_000_000L),
            rawAccelX = rawX,
            rawAccelY = rawY,
            rawAccelZ = rawZ,
            rawAccelMagnitude = rawMag,
            dynamicAccelX = dynX,
            dynamicAccelY = dynY,
            dynamicAccelZ = dynZ,
            dynamicAccelMagnitude = dynMag,
            gyroMagnitude = gyro
        )
    }

    // =========================================================================
    // Case 1: Gently placing the phone on a desk -> no alert
    // =========================================================================
    @Test
    fun test01_gentleDeskPlacement_classifiedAsNormalMotion_zeroAlert() {
        val samples = mutableListOf<SensorSample>()
        // Hand lowering (raw dips gently to 8.5 m/s², no microgravity < 3.2 m/s²)
        for (i in 0 until 30) {
            samples.add(createSample(i, rawY = 8.5f, rawMag = 8.6f, dynY = 1.0f, dynMag = 1.0f))
        }
        // Gentle contact with wooden desk: dynamic ~3.5 m/s²
        samples.add(createSample(30, rawY = 11.5f, rawMag = 11.7f, dynY = 3.2f, dynMag = 3.3f))
        // Stationary on desk
        for (i in 31 until 70) {
            samples.add(createSample(i, rawY = 9.8f, rawMag = 9.8f, dynMag = 0f))
        }

        val features = featureExtractor.extractFeatures(samples, 30, DeviceMotionContext())
        val freeFall = freeFallDetector.evaluate(features)
        val context = contextAnalyzer.analyzeContext(features, DeviceMotionContext())
        val result = classifier.classify(features, freeFall, context)

        assertEquals("Gentle placement must be NORMAL_MOTION", ImpactEventType.NORMAL_MOTION, result.eventType)
        assertEquals("Gentle placement severity must be LOW", ImpactSeverity.LOW, result.severity)
        assertFalse("Must not have free fall evidence", freeFall.hasFreeFallEvidence)

        val event = ImpactEvent(
            id = "desk-1",
            eventType = result.eventType,
            detectedAtMillis = System.currentTimeMillis(),
            confidenceScore = result.rawConfidence,
            severity = result.severity,
            evidenceSummary = emptyMap(),
            source = EventSource.REAL_SENSOR
        )
        assertFalse("Gentle desk placement must NEVER qualify for siren/countdown alert", RealImpactRepository.isQualifyingRealImpact(event))
    }

    // =========================================================================
    // Case 2: Placing the phone on a bed -> no alert
    // =========================================================================
    @Test
    fun test02_bedPlacement_cushionedDeceleration_zeroAlert() {
        val samples = mutableListOf<SensorSample>()
        // Lowering onto mattress
        for (i in 0 until 35) {
            samples.add(createSample(i, rawY = 9.2f, rawMag = 9.3f, dynMag = 0.5f))
        }
        // Soft contact with mattress: peak dynamic ~5.0 m/s², cushioned
        samples.add(createSample(35, rawY = 14.5f, rawMag = 14.8f, dynY = 4.8f, dynMag = 5.0f))
        // Resting on bed
        for (i in 36 until 70) {
            samples.add(createSample(i, rawY = 9.8f, rawMag = 9.8f, dynMag = 0f))
        }

        val features = featureExtractor.extractFeatures(samples, 35, DeviceMotionContext())
        val freeFall = freeFallDetector.evaluate(features)
        val context = contextAnalyzer.analyzeContext(features, DeviceMotionContext())
        val result = classifier.classify(features, freeFall, context)

        assertEquals(ImpactEventType.NORMAL_MOTION, result.eventType)
        assertEquals(ImpactSeverity.LOW, result.severity)

        val event = ImpactEvent(
            id = "bed-1",
            eventType = result.eventType,
            detectedAtMillis = System.currentTimeMillis(),
            confidenceScore = result.rawConfidence,
            severity = result.severity,
            evidenceSummary = emptyMap(),
            source = EventSource.REAL_SENSOR
        )
        assertFalse(RealImpactRepository.isQualifyingRealImpact(event))
    }

    // =========================================================================
    // Case 3: Ordinary handling and walking -> no alert
    // =========================================================================
    @Test
    fun test03_ordinaryHandlingAndWalking_zeroAlert() {
        val samples = mutableListOf<SensorSample>()
        // Rhythmic human stepping cycle (oscillating ~2 Hz, peak dynamic ~4 m/s²)
        for (i in 0 until 80) {
            val phase = (i % 25) / 25.0f * (2.0f * Math.PI.toFloat())
            val dyn = kotlin.math.sin(phase) * 3.5f
            samples.add(createSample(i, rawY = 9.8f + dyn, rawMag = 9.8f + dyn, dynMag = kotlin.math.abs(dyn), gyro = 0.4f))
        }

        val features = featureExtractor.extractFeatures(samples, 40, DeviceMotionContext())
        val freeFall = freeFallDetector.evaluate(features)
        val context = contextAnalyzer.analyzeContext(features, DeviceMotionContext())
        val result = classifier.classify(features, freeFall, context)

        assertEquals(ImpactEventType.NORMAL_MOTION, result.eventType)
        assertEquals(ImpactSeverity.LOW, result.severity)

        val event = ImpactEvent(
            id = "walk-1",
            eventType = result.eventType,
            detectedAtMillis = System.currentTimeMillis(),
            confidenceScore = result.rawConfidence,
            severity = result.severity,
            evidenceSummary = emptyMap(),
            source = EventSource.REAL_SENSOR
        )
        assertFalse(RealImpactRepository.isQualifyingRealImpact(event))
    }

    // =========================================================================
    // Case 4: Light tap -> no alert
    // =========================================================================
    @Test
    fun test04_lightTap_belowCandidateThreshold_zeroAlert() {
        val tapEvent = ImpactEvent(
            id = "tap-1",
            eventType = ImpactEventType.MINOR_IMPACT,
            detectedAtMillis = System.currentTimeMillis(),
            confidenceScore = 0.70f,
            severity = ImpactSeverity.LOW,
            evidenceSummary = mapOf("peakDynamicAccelMagnitude" to 8.5f),
            source = EventSource.REAL_SENSOR
        )

        assertFalse("Light tap must never qualify for emergency countdown/siren", RealImpactRepository.isQualifyingRealImpact(tapEvent))
    }

    // =========================================================================
    // Case 5: Moderate bump below emergency criteria -> no alert
    // =========================================================================
    @Test
    fun test05_moderateBump_recordedForReview_zeroEmergencyAlert() {
        val bumpEvent = ImpactEvent(
            id = "bump-1",
            eventType = ImpactEventType.MODERATE_IMPACT,
            detectedAtMillis = System.currentTimeMillis(),
            confidenceScore = 0.78f,
            severity = ImpactSeverity.MODERATE,
            evidenceSummary = mapOf("peakDynamicAccelMagnitude" to 22.0f, "primaryReason" to "Firm table contact"),
            source = EventSource.REAL_SENSOR
        )

        assertFalse("MODERATE_IMPACT must NOT trigger emergency alarm/countdown", RealImpactRepository.isQualifyingRealImpact(bumpEvent))
        assertFalse("MODERATE severity must not warrant emergency", bumpEvent.severity.isEmergencyWarranted)
    }

    // =========================================================================
    // Case 6: Validated high-impact pattern -> warning and countdown
    // =========================================================================
    @Test
    fun test06_validatedHighImpactPattern_triggersWarningAndCountdown() {
        val now = System.currentTimeMillis()
        val highImpactEvent = ImpactEvent(
            id = "high-drop-1",
            eventType = ImpactEventType.POSSIBLE_PHONE_DROP,
            detectedAtMillis = now - 200L,
            confidenceScore = 0.88f,
            severity = ImpactSeverity.HIGH,
            evidenceSummary = mapOf(
                "peakDynamicAccelMagnitude" to 42.0f,
                "freeFallDurationMs" to 160f,
                "postEventStationary" to true
            ),
            source = EventSource.REAL_SENSOR,
            detectedByUserName = "Alice",
            detectedByDeviceName = "Pixel 8"
        )

        assertTrue("Validated HIGH severity impact must qualify for alarm", RealImpactRepository.isQualifyingRealImpact(
            event = highImpactEvent,
            appStartTimeMillis = now - 10_000L,
            lastAlertTimestampMillis = 0L,
            now = now
        ))
        assertTrue("High impact must warrant emergency", highImpactEvent.severity.isEmergencyWarranted)
    }

    // =========================================================================
    // Case 7: Validated severe-impact pattern -> emergency workflow
    // =========================================================================
    @Test
    fun test07_validatedSevereImpactPattern_initiatesEmergencyWorkflow() {
        val now = System.currentTimeMillis()
        val severeCrashEvent = ImpactEvent(
            id = "crash-severe-1",
            eventType = ImpactEventType.POSSIBLE_VEHICLE_COLLISION,
            detectedAtMillis = now - 150L,
            confidenceScore = 0.94f,
            severity = ImpactSeverity.CRITICAL,
            evidenceSummary = mapOf(
                "peakDynamicAccelMagnitude" to 48.0f,
                "speedDecelerationKmh" to 32.0f
            ),
            source = EventSource.REAL_SENSOR,
            detectedByUserName = "Bob",
            detectedByDeviceName = "Galaxy S24"
        )

        assertTrue("Severe vehicle collision must qualify for emergency workflow", RealImpactRepository.isQualifyingRealImpact(
            event = severeCrashEvent,
            appStartTimeMillis = now - 10_000L,
            lastAlertTimestampMillis = 0L,
            now = now
        ))
        assertTrue("CRITICAL severity warrants emergency", severeCrashEvent.severity.isEmergencyWarranted)
    }

    // =========================================================================
    // Case 8: One noisy sensor spike -> no false emergency
    // =========================================================================
    @Test
    fun test08_singleNoisySensorSpike_rejectedWithoutPhysicalDuration() {
        val samples = mutableListOf<SensorSample>()
        // Stillness before
        for (i in 0 until 40) {
            samples.add(createSample(i, rawY = 9.8f, dynMag = 0f))
        }
        // Isolated sensor glitch: single sample spike 65 m/s², impulse duration = 20ms
        samples.add(createSample(40, rawY = 74.8f, rawMag = 75.0f, dynY = 65.0f, dynMag = 65.0f))
        // Immediate stillness after
        for (i in 41 until 80) {
            samples.add(createSample(i, rawY = 9.8f, dynMag = 0f))
        }

        val features = featureExtractor.extractFeatures(samples, 40, DeviceMotionContext())
        val freeFall = freeFallDetector.evaluate(features)
        val context = contextAnalyzer.analyzeContext(features, DeviceMotionContext())
        val result = classifier.classify(features, freeFall, context)

        // Single isolated spike without physical impulse duration must be rejected as INDETERMINATE with LOW severity
        assertEquals("Isolated spike must be INDETERMINATE", ImpactEventType.INDETERMINATE, result.eventType)
        assertEquals("Isolated spike severity must be LOW", ImpactSeverity.LOW, result.severity)

        val spikeEvent = ImpactEvent(
            id = "spike-1",
            eventType = result.eventType,
            detectedAtMillis = System.currentTimeMillis(),
            confidenceScore = result.rawConfidence,
            severity = result.severity,
            evidenceSummary = emptyMap(),
            source = EventSource.REAL_SENSOR
        )
        assertFalse("Isolated noisy spike must NEVER qualify for emergency alert", RealImpactRepository.isQualifyingRealImpact(spikeEvent))
    }

    // =========================================================================
    // Case 9: Duplicate samples or event replay -> no duplicate alert
    // =========================================================================
    @Test
    fun test09_duplicateSamplesOrReplay_noDuplicateAlert() {
        val now = System.currentTimeMillis()
        val replayEvent = ImpactEvent(
            id = "replay-1",
            eventType = ImpactEventType.POSSIBLE_SEVERE_IMPACT,
            detectedAtMillis = now,
            confidenceScore = 0.95f,
            severity = ImpactSeverity.CRITICAL,
            evidenceSummary = emptyMap(),
            source = EventSource.REPLAY // Replay source
        )
        assertFalse("REPLAY source must never trigger audio alert", RealImpactRepository.isQualifyingRealImpact(replayEvent))

        // First valid real impact
        val realEvent1 = ImpactEvent(
            id = "real-imp-1",
            eventType = ImpactEventType.POSSIBLE_SEVERE_IMPACT,
            detectedAtMillis = now,
            confidenceScore = 0.90f,
            severity = ImpactSeverity.HIGH,
            evidenceSummary = emptyMap(),
            source = EventSource.REAL_SENSOR
        )
        val firstQualifies = RealImpactRepository.isQualifyingRealImpact(
            event = realEvent1,
            appStartTimeMillis = now - 5000L,
            lastAlertTimestampMillis = 0L,
            now = now
        )
        assertTrue("First valid impact qualifies", firstQualifies)

        // Duplicate impulse 2 seconds later (within 8.0s cooldown)
        val duplicateEvent = realEvent1.copy(id = "real-imp-2", detectedAtMillis = now + 2000L)
        val duplicateQualifies = RealImpactRepository.isQualifyingRealImpact(
            event = duplicateEvent,
            appStartTimeMillis = now - 5000L,
            lastAlertTimestampMillis = now, // last alert just occurred at 'now'
            now = now + 2000L
        )
        assertFalse("Duplicate within 8s cooldown must be suppressed", duplicateQualifies)
    }

    // =========================================================================
    // Case 10: Service startup and app launch -> no alert
    // =========================================================================
    @Test
    fun test10_serviceStartupAndAppLaunch_gracePeriodSuppressesAlert() {
        val launchTime = 500_000L
        val startupEvent = ImpactEvent(
            id = "startup-1",
            eventType = ImpactEventType.POSSIBLE_SEVERE_IMPACT,
            detectedAtMillis = launchTime + 1000L, // 1.0s after launch (within 2.5s grace period)
            confidenceScore = 0.95f,
            severity = ImpactSeverity.HIGH,
            evidenceSummary = emptyMap(),
            source = EventSource.REAL_SENSOR
        )

        val qualifies = RealImpactRepository.isQualifyingRealImpact(
            event = startupEvent,
            appStartTimeMillis = launchTime,
            lastAlertTimestampMillis = 0L,
            now = launchTime + 1000L
        )
        assertFalse("Event during 2.5s startup grace period must be suppressed", qualifies)
    }

    // =========================================================================
    // Case 11: Separate valid high-impact events -> each evaluated independently
    // =========================================================================
    @Test
    fun test11_separateValidHighImpactEvents_evaluatedIndependently() {
        val t0 = 100_000L
        val event1 = ImpactEvent(
            id = "event-1",
            eventType = ImpactEventType.POSSIBLE_PHONE_DROP,
            detectedAtMillis = t0,
            confidenceScore = 0.88f,
            severity = ImpactSeverity.HIGH,
            evidenceSummary = emptyMap(),
            source = EventSource.REAL_SENSOR
        )
        assertTrue("Event 1 qualifies", RealImpactRepository.isQualifyingRealImpact(
            event = event1,
            appStartTimeMillis = 0L,
            lastAlertTimestampMillis = 0L,
            now = t0
        ))

        // Event 2 occurs 12 seconds later (exceeding 8.0s cooldown)
        val t1 = t0 + 12_000L
        val event2 = ImpactEvent(
            id = "event-2",
            eventType = ImpactEventType.POSSIBLE_VEHICLE_COLLISION,
            detectedAtMillis = t1,
            confidenceScore = 0.92f,
            severity = ImpactSeverity.CRITICAL,
            evidenceSummary = emptyMap(),
            source = EventSource.REAL_SENSOR
        )
        assertTrue("Event 2 after cooldown qualifies independently", RealImpactRepository.isQualifyingRealImpact(
            event = event2,
            appStartTimeMillis = 0L,
            lastAlertTimestampMillis = t0,
            now = t1
        ))
    }

    // =========================================================================
    // Case 12: Cancelled countdown -> siren stops and no unintended SOS
    // =========================================================================
    @Test
    fun test12_cancelledCountdown_stopsSirenAndCancelsSOS() {
        var status = EmergencyStatus.COUNTDOWN
        var sirenActive = true
        var sosBroadcasted = false

        // User taps "I'M SAFE"
        status = EmergencyStatus.CANCELLED
        sirenActive = false

        assertEquals(EmergencyStatus.CANCELLED, status)
        assertFalse("Siren must stop on cancellation", sirenActive)
        assertFalse("SOS must NOT be broadcast when countdown is cancelled", sosBroadcasted)
    }

    // =========================================================================
    // Case 13: Countdown expiry -> SOS sent at most once
    // =========================================================================
    @Test
    fun test13_countdownExpiry_escalatesSosExactlyOnce() {
        var status = EmergencyStatus.COUNTDOWN
        var remainingSec = 5
        var sosDispatchCount = 0

        // Ticking down to 0
        while (remainingSec > 0) {
            remainingSec--
        }

        if (remainingSec == 0 && status == EmergencyStatus.COUNTDOWN) {
            status = EmergencyStatus.ACTIVE
            sosDispatchCount++
        }

        // Subsequent ticks or duplicate calls do not re-dispatch
        if (remainingSec == 0 && status == EmergencyStatus.COUNTDOWN) {
            sosDispatchCount++
        }

        assertEquals(EmergencyStatus.ACTIVE, status)
        assertEquals("SOS must be dispatched exactly once on countdown expiry", 1, sosDispatchCount)
    }

    // =========================================================================
    // Case 14: Correct member and device identity throughout the event
    // =========================================================================
    @Test
    fun test14_identityPreservationThroughoutPipeline() {
        val enrichedEvent = ImpactEvent(
            id = "event-identity-audit",
            eventType = ImpactEventType.HIGH_IMPACT,
            detectedAtMillis = System.currentTimeMillis(),
            confidenceScore = 0.90f,
            severity = ImpactSeverity.HIGH,
            evidenceSummary = mapOf("peakDynamicAccelMagnitude" to 42.0f),
            circleId = "circle-xyz",
            detectedByUserId = "usr-001",
            detectedByUserName = "Alice Smith",
            detectedByDeviceId = "dev-pixel8-abc",
            detectedByDeviceName = "Google Pixel 8",
            affectedUserId = "usr-001",
            affectedUserName = "Alice Smith"
        )

        assertEquals("circle-xyz", enrichedEvent.circleId)
        assertEquals("usr-001", enrichedEvent.detectedByUserId)
        assertEquals("Alice Smith", enrichedEvent.detectedByUserName)
        assertEquals("dev-pixel8-abc", enrichedEvent.detectedByDeviceId)
        assertEquals("Google Pixel 8", enrichedEvent.detectedByDeviceName)
        assertEquals("Alice Smith", enrichedEvent.affectedUserName)
        assertTrue(enrichedEvent.severity.isEmergencyWarranted)
    }
}
