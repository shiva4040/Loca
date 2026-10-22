package com.loca.app.data.repository

import com.loca.app.data.model.LocationState
import com.loca.app.data.model.Member
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncCircleMembersReconciliationTest {

    @Test
    fun testOlderInFlightRestResponseCannotOverwriteNewerWsPresence() {
        val currentMemberFromWs = Member(
            id = "user-123",
            name = "Test Member",
            initials = "TM",
            latitude = 12.9750,
            longitude = 77.5980,
            timestamp = 10_000L,
            presenceTimestamp = 10_500L,
            online = true,
            locationState = LocationState.LIVE
        )

        // Delayed REST response dispatched at t = 9500 with older presence
        val delayedRestMember = Member(
            id = "user-123",
            name = "Test Member",
            initials = "TM",
            latitude = 12.9716,
            longitude = 77.5946,
            timestamp = 9_000L,
            presenceTimestamp = 9_500L,
            online = false,
            locationState = LocationState.STALE
        )

        val reconciled = RealMemberRepository.reconcileMember(
            existing = currentMemberFromWs,
            incoming = delayedRestMember
        )

        assertTrue("Newer WebSocket presence (online=true) must NOT be clobbered by older REST response", reconciled.online)
        assertEquals(10_500L, reconciled.presenceTimestamp)
        assertEquals(12.9750, reconciled.latitude ?: 0.0, 0.0001)
        assertEquals(77.5980, reconciled.longitude ?: 0.0, 0.0001)
        assertEquals(10_000L, reconciled.timestamp)
    }

    @Test
    fun testNewerServerConfirmedOfflineStateReplacesOlderOnlineState() {
        val existingOnlineMember = Member(
            id = "user-123",
            name = "Test Member",
            initials = "TM",
            latitude = 12.9750,
            longitude = 77.5980,
            timestamp = 10_000L,
            presenceTimestamp = 10_500L,
            online = true,
            locationState = LocationState.LIVE
        )

        // Backend confirms disconnect/offline at t = 12000
        val incomingOfflineMember = Member(
            id = "user-123",
            name = "Test Member",
            initials = "TM",
            latitude = 12.9750,
            longitude = 77.5980,
            timestamp = 10_000L,
            presenceTimestamp = 12_000L,
            online = false,
            locationState = LocationState.OFFLINE
        )

        val reconciled = RealMemberRepository.reconcileMember(
            existing = existingOnlineMember,
            incoming = incomingOfflineMember
        )

        assertFalse("Newer server-confirmed OFFLINE state must replace older ONLINE state (no stale online || true)", reconciled.online)
        assertEquals(12_000L, reconciled.presenceTimestamp)
        // Coordinates and fix time are preserved
        assertEquals(12.9750, reconciled.latitude ?: 0.0, 0.0001)
        assertEquals(10_000L, reconciled.timestamp)
    }

    @Test
    fun testGpsFixTimestampAndPresenceTimestampOperateIndependently() {
        // Stationary member: older GPS fix (e.g. 20 min ago), but recent WebSocket heartbeat
        val stationaryMember = Member(
            id = "user-123",
            name = "Stationary Member",
            initials = "SM",
            latitude = 12.9750,
            longitude = 77.5980,
            timestamp = 1_000L, // 20 min ago
            presenceTimestamp = 50_000L, // fresh presence
            online = true,
            locationState = LocationState.STALE
        )

        // Delayed incoming sync with newer GPS timestamp but older presence timestamp
        val incomingMemberWithNewerGps = Member(
            id = "user-123",
            name = "Stationary Member",
            initials = "SM",
            latitude = 12.9755,
            longitude = 77.5985,
            timestamp = 2_000L, // newer GPS fix
            presenceTimestamp = 40_000L, // older presence
            online = false,
            locationState = LocationState.STALE
        )

        val reconciled = RealMemberRepository.reconcileMember(
            existing = stationaryMember,
            incoming = incomingMemberWithNewerGps
        )

        // Coordinates taken from newer GPS timestamp (2000L)
        assertEquals(2_000L, reconciled.timestamp)
        assertEquals(12.9755, reconciled.latitude ?: 0.0, 0.0001)
        // Presence taken from newer presence timestamp (50000L)
        assertTrue("Presence must be governed by presence timestamp, not GPS timestamp", reconciled.online)
        assertEquals(50_000L, reconciled.presenceTimestamp)
    }
}
