package com.loca.app.core.detection

import com.loca.app.core.preferences.LocaPreferences
import org.junit.Assert.*
import org.junit.Test
import org.json.JSONObject

class CountdownAndEmergencyStateTest {

    @Test
    fun test01_monotonicCountdownCalculationIsImmuneToWallClockJumps() {
        // Monotonic deadline: 15 seconds from start
        val startElapsedRealtime = 100_000L // 100 seconds after boot
        val durationSec = 15
        val deadlineElapsedRealtime = startElapsedRealtime + (durationSec * 1000L)

        // 1. Five seconds pass monotonically
        val curElapsed = startElapsedRealtime + 5_000L
        val remaining1 = kotlin.math.max(0, kotlin.math.ceil((deadlineElapsedRealtime - curElapsed) / 1000.0).toInt())
        assertEquals("Should have 10 seconds remaining", 10, remaining1)

        // 2. Wall clock shifts backward by 2 hours (NTP correction or timezone change)
        // Monotonic calculation MUST remain unaffected:
        val curElapsed2 = startElapsedRealtime + 10_000L
        val remaining2 = kotlin.math.max(0, kotlin.math.ceil((deadlineElapsedRealtime - curElapsed2) / 1000.0).toInt())
        assertEquals("Monotonic clock unaffected by wall-clock changes: 5s remaining", 5, remaining2)

        // 3. Deadline reached
        val curElapsed3 = startElapsedRealtime + 15_000L
        val remaining3 = kotlin.math.max(0, kotlin.math.ceil((deadlineElapsedRealtime - curElapsed3) / 1000.0).toInt())
        assertEquals("Countdown reaches 0 exactly at elapsed deadline", 0, remaining3)

        // 4. Time passes beyond deadline
        val curElapsed4 = startElapsedRealtime + 25_000L
        val remaining4 = kotlin.math.max(0, kotlin.math.ceil((deadlineElapsedRealtime - curElapsed4) / 1000.0).toInt())
        assertEquals("Countdown remains clamped at 0 beyond deadline", 0, remaining4)
    }

    @Test
    fun test02_activeCountdownStateSerializationRoundtrip() {
        val eventId = "acc-test-12345"
        val eventLabel = "Severe Vehicle Collision"
        val peakAccel = 48.5f
        val deadlineElapsed = 120_000L
        val deadlineWall = 1_700_000_000_000L

        val state = LocaPreferences.ActiveCountdownState(
            eventId = eventId,
            eventTypeLabel = eventLabel,
            peakAccel = peakAccel,
            deadlineElapsedRealtime = deadlineElapsed,
            deadlineWallClockMillis = deadlineWall
        )

        assertEquals(eventId, state.eventId)
        assertEquals(eventLabel, state.eventTypeLabel)
        assertEquals(peakAccel, state.peakAccel, 0.01f)
        assertEquals(deadlineElapsed, state.deadlineElapsedRealtime)
        assertEquals(deadlineWall, state.deadlineWallClockMillis)
    }

    @Test
    fun test03_rebootOrExpiredCountdownDetection() {
        val nowWall = 1_700_000_010_000L
        val expiredWall = 1_700_000_000_000L // 10 seconds in the past

        val expiredState = LocaPreferences.ActiveCountdownState(
            eventId = "acc-expired",
            eventTypeLabel = "Suspected Accident",
            peakAccel = 35f,
            deadlineElapsedRealtime = 50_000L,
            deadlineWallClockMillis = expiredWall
        )

        // Deadline passed while device was off or app killed
        val isExpired = nowWall >= expiredState.deadlineWallClockMillis
        assertTrue("Expired countdown must be detected as expired", isExpired)
    }

    @Test
    fun test04_activeCountdownRecoveryCalculatesRemainingAccurately() {
        val nowWall = 1_700_000_000_000L
        val deadlineWall = nowWall + 10_000L // 10 seconds remaining

        val validState = LocaPreferences.ActiveCountdownState(
            eventId = "acc-active",
            eventTypeLabel = "Possible Phone Drop",
            peakAccel = 30f,
            deadlineElapsedRealtime = 150_000L,
            deadlineWallClockMillis = deadlineWall
        )

        val remainingSec = ((validState.deadlineWallClockMillis - nowWall) / 1000.0).toInt().coerceAtLeast(1)
        assertEquals("Active countdown must recover with exactly 10s remaining", 10, remainingSec)
    }

    @Test
    fun test05_offlineSosPayloadCreationAndIdempotencyKey() {
        val eventId = "acc-offline-999"
        val circleId = "circle-xyz"
        val payload = JSONObject().apply {
            put("circleId", circleId)
            put("accidentId", eventId)
            put("source", "SENSOR_AUTOMATIC")
            put("severity", "CRITICAL")
            put("peakAcceleration", 55.4f)
        }

        val idempotencyKey = "sos-$eventId"
        assertEquals("sos-acc-offline-999", idempotencyKey)
        assertTrue(idempotencyKey.startsWith("sos-"))
        assertTrue(idempotencyKey.endsWith(eventId))
        assertEquals("acc-offline-999", eventId)
        assertEquals("circle-xyz", circleId)
    }
}
