package com.loca.app.core.location

import com.loca.app.data.model.LocationState
import com.loca.app.data.model.TrackingMode
import com.loca.app.data.model.Member
import org.junit.Assert.*
import org.junit.Test

class PresenceStateTest {

    private fun computePresenceState(timestampMs: Long, nowMs: Long, isConnected: Boolean = true): LocationState {
        if (!isConnected) return LocationState.OFFLINE
        val ageMs = nowMs - timestampMs
        return when {
            ageMs < 0 -> LocationState.UNKNOWN
            ageMs <= 2 * 60 * 1000L -> LocationState.LIVE
            ageMs <= 15 * 60 * 1000L -> LocationState.STALE
            else -> LocationState.OFFLINE
        }
    }

    @Test
    fun testLivePresenceUnderTwoMinutes() {
        val now = System.currentTimeMillis()
        val fixTime = now - (30 * 1000L) // 30 seconds ago
        val state = computePresenceState(fixTime, now)
        assertEquals(LocationState.LIVE, state)
    }

    @Test
    fun testStalePresenceBetweenTwoAndFifteenMinutes() {
        val now = System.currentTimeMillis()
        val fixTime = now - (5 * 60 * 1000L) // 5 minutes ago
        val state = computePresenceState(fixTime, now)
        assertEquals(LocationState.STALE, state)
    }

    @Test
    fun testOfflinePresenceAfterFifteenMinutes() {
        val now = System.currentTimeMillis()
        val fixTime = now - (20 * 60 * 1000L) // 20 minutes ago
        val state = computePresenceState(fixTime, now)
        assertEquals(LocationState.OFFLINE, state)
    }

    @Test
    fun testOfflineWhenDisconnectedRegardlessOfTimestamp() {
        val now = System.currentTimeMillis()
        val fixTime = now - 5000L // 5 seconds ago
        val state = computePresenceState(fixTime, now, isConnected = false)
        assertEquals(LocationState.OFFLINE, state)
    }

    @Test
    fun testFutureTimestampReturnsUnknown() {
        val now = System.currentTimeMillis()
        val futureTime = now + (60 * 1000L)
        val state = computePresenceState(futureTime, now)
        assertEquals(LocationState.UNKNOWN, state)
    }

    @Test
    fun testTrackingModeConfiguration() {
        assertEquals("HIGH_ACCURACY", TrackingMode.HIGH_ACCURACY.name)
        assertEquals("BALANCED", TrackingMode.BALANCED.name)
        assertEquals("BATTERY_SAVER", TrackingMode.BATTERY_SAVER.name)

        // Verify ordinal & values
        val modes = TrackingMode.values()
        assertEquals(3, modes.size)
        assertTrue(modes.contains(TrackingMode.HIGH_ACCURACY))
        assertTrue(modes.contains(TrackingMode.BALANCED))
        assertTrue(modes.contains(TrackingMode.BATTERY_SAVER))
    }
}
