package com.loca.app.core.location

import com.loca.app.data.model.ActivityState
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class MemberActivityClassifierTest {

    private lateinit var classifier: MemberActivityClassifier

    @Before
    fun setUp() {
        classifier = MemberActivityClassifier()
    }

    @Test
    fun testEmergencyOverride() {
        val now = System.currentTimeMillis()
        val (state, conf) = classifier.classify(
            speedKmh = 10f,
            accuracyMeters = 8f,
            timestampMs = now,
            latitude = 12.9716,
            longitude = 77.5946,
            isEmergency = true
        )
        assertEquals(ActivityState.EMERGENCY, state)
        assertEquals(1.0f, conf, 0.01f)
    }

    @Test
    fun testStaleDataReturnsUnknown() {
        val now = System.currentTimeMillis()
        val staleTimestamp = now - (6 * 60 * 1000L) // 6 minutes ago (> 5 min)

        val (state, conf) = classifier.classify(
            speedKmh = 45f,
            accuracyMeters = 10f,
            timestampMs = staleTimestamp,
            latitude = 12.9716,
            longitude = 77.5946
        )
        assertEquals(ActivityState.UNKNOWN, state)
        assertTrue(conf <= 0.4f)
    }

    @Test
    fun testPoorAccuracyReturnsUnknown() {
        val now = System.currentTimeMillis()
        // Accuracy 80 meters (> 65m threshold)
        val (state, conf) = classifier.classify(
            speedKmh = 45f,
            accuracyMeters = 80f,
            timestampMs = now,
            latitude = 12.9716,
            longitude = 77.5946
        )
        assertEquals(ActivityState.UNKNOWN, state)
        assertTrue(conf <= 0.4f)
    }

    @Test
    fun testStationaryClassification() {
        val now = System.currentTimeMillis()
        val (state, conf) = classifier.classify(
            speedKmh = 0.5f,
            accuracyMeters = 8f,
            timestampMs = now,
            latitude = 12.9716,
            longitude = 77.5946
        )
        assertEquals(ActivityState.STATIONARY, state)
        assertTrue(conf >= 0.8f)
    }

    @Test
    fun testStandstillGpsJitterClassifiedAsStationary() {
        val now = System.currentTimeMillis()
        // GPS noise: speed 2.5 km/h with accuracy 35 meters
        val (state, _) = classifier.classify(
            speedKmh = 2.5f,
            accuracyMeters = 35f,
            timestampMs = now,
            latitude = 12.9716,
            longitude = 77.5946
        )
        assertEquals(ActivityState.STATIONARY, state)
    }

    @Test
    fun testWalkingWithHysteresis() {
        val now = System.currentTimeMillis()
        // Initial state is stationary. Needs consecutive observations to switch.
        classifier.classify(4.5f, 8f, now, 12.9716, 77.5946)
        val (state, _) = classifier.classify(4.8f, 8f, now + 1000, 12.9717, 77.5947)

        assertEquals(ActivityState.WALKING, state)
    }

    @Test
    fun testDrivingClassification() {
        val now = System.currentTimeMillis()
        classifier.classify(55f, 10f, now, 12.9716, 77.5946)
        val (state, conf) = classifier.classify(60f, 10f, now + 1000, 12.9730, 77.5960)

        assertEquals(ActivityState.DRIVING, state)
        assertTrue(conf >= 0.8f)
    }

    @Test
    fun testRunningClassification() {
        val now = System.currentTimeMillis()
        classifier.classify(10.5f, 8f, now, 12.9716, 77.5946)
        val (state, _) = classifier.classify(11.0f, 8f, now + 1000, 12.9720, 77.5950)

        assertEquals(ActivityState.RUNNING, state)
    }

    @Test
    fun testCyclingClassification() {
        val now = System.currentTimeMillis()
        classifier.classify(20f, 8f, now, 12.9716, 77.5946)
        val (state, _) = classifier.classify(22f, 8f, now + 1000, 12.9725, 77.5955)

        assertEquals(ActivityState.CYCLING, state)
    }
}
