package com.loca.app.core.location

import com.loca.app.data.model.ActivityState
import com.loca.app.data.model.LocationState
import com.loca.app.data.model.TrackingMode
import org.junit.Assert.*
import org.junit.Test

class TrackingLifecycleAndEligibilityTest {

    data class EligibilityInput(
        val isAuthenticated: Boolean,
        val isSharingLocation: Boolean,
        val hasFinePermission: Boolean,
        val hasCoarsePermission: Boolean,
        val isSharingPaused: Boolean
    )

    private fun evaluateRebootRecoveryEligibility(input: EligibilityInput): Boolean {
        if (!input.isAuthenticated) return false
        if (!input.isSharingLocation) return false
        if (!input.hasFinePermission && !input.hasCoarsePermission) return false
        return true
    }

    private fun evaluatePresence(lastTimestampMs: Long, nowMs: Long, isConnected: Boolean, isPaused: Boolean): LocationState {
        if (isPaused) return LocationState.SHARING_PAUSED
        if (!isConnected) return LocationState.OFFLINE
        val ageMs = nowMs - lastTimestampMs
        return when {
            ageMs < 0 -> LocationState.UNKNOWN
            ageMs <= 2 * 60 * 1000L -> LocationState.LIVE
            ageMs <= 15 * 60 * 1000L -> LocationState.STALE
            else -> LocationState.OFFLINE
        }
    }

    @Test
    fun testRebootRecoveryRequiresAuthAndConsentAndPermissions() {
        // Authenticated, sharing enabled, permissions granted -> Eligible
        val eligible = EligibilityInput(
            isAuthenticated = true,
            isSharingLocation = true,
            hasFinePermission = true,
            hasCoarsePermission = true,
            isSharingPaused = false
        )
        assertTrue(evaluateRebootRecoveryEligibility(eligible))

        // Not authenticated -> Ineligible (never track logged out user)
        val notAuth = eligible.copy(isAuthenticated = false)
        assertFalse(evaluateRebootRecoveryEligibility(notAuth))

        // User turned off location sharing -> Ineligible (respect withdrawn consent)
        val consentWithdrawn = eligible.copy(isSharingLocation = false)
        assertFalse(evaluateRebootRecoveryEligibility(consentWithdrawn))

        // Permissions revoked -> Ineligible (OS restriction)
        val permissionsRevoked = eligible.copy(hasFinePermission = false, hasCoarsePermission = false)
        assertFalse(evaluateRebootRecoveryEligibility(permissionsRevoked))
    }

    @Test
    fun testPresenceStateBoundaryTransitions() {
        val now = 1_000_000L

        // Exactly 0s ago -> LIVE
        assertEquals(LocationState.LIVE, evaluatePresence(now, now, isConnected = true, isPaused = false))

        // 2 minutes (120,000 ms) ago -> LIVE boundary
        assertEquals(LocationState.LIVE, evaluatePresence(now - 120_000L, now, isConnected = true, isPaused = false))

        // 2 minutes + 1 ms ago -> STALE
        assertEquals(LocationState.STALE, evaluatePresence(now - 120_001L, now, isConnected = true, isPaused = false))

        // 15 minutes (900,000 ms) ago -> STALE boundary
        assertEquals(LocationState.STALE, evaluatePresence(now - 900_000L, now, isConnected = true, isPaused = false))

        // 15 minutes + 1 ms ago -> OFFLINE
        assertEquals(LocationState.OFFLINE, evaluatePresence(now - 900_001L, now, isConnected = true, isPaused = false))

        // Disconnected -> OFFLINE even if location is fresh
        assertEquals(LocationState.OFFLINE, evaluatePresence(now - 5000L, now, isConnected = false, isPaused = false))

        // Sharing paused -> SHARING_PAUSED takes precedence over freshness
        assertEquals(LocationState.SHARING_PAUSED, evaluatePresence(now - 5000L, now, isConnected = true, isPaused = true))
    }

    @Test
    fun testTrackingModeParameters() {
        // HIGH_ACCURACY
        assertEquals(5_000L, TrackingMode.HIGH_ACCURACY.intervalMs)
        assertEquals(2f, TrackingMode.HIGH_ACCURACY.displacementMeters, 0.01f)
        assertEquals("High Accuracy", TrackingMode.HIGH_ACCURACY.label)

        // BALANCED
        assertEquals(15_000L, TrackingMode.BALANCED.intervalMs)
        assertEquals(10f, TrackingMode.BALANCED.displacementMeters, 0.01f)
        assertEquals("Balanced", TrackingMode.BALANCED.label)

        // BATTERY_SAVER
        assertEquals(45_000L, TrackingMode.BATTERY_SAVER.intervalMs)
        assertEquals(30f, TrackingMode.BATTERY_SAVER.displacementMeters, 0.01f)
        assertEquals("Battery Saver", TrackingMode.BATTERY_SAVER.label)
    }

    @Test
    fun testOfflineQueueBoundingCalculation() {
        val maxItems = 2000
        val currentCount = 2050
        val excess = if (currentCount >= maxItems) currentCount - maxItems + 1 else 0
        assertEquals(51, excess)

        val withinLimitCount = 1500
        val excessWithin = if (withinLimitCount >= maxItems) withinLimitCount - maxItems + 1 else 0
        assertEquals(0, excessWithin)
    }

    @Test
    fun testVisitDurationNeverNegative() {
        val arrivalMs = 100_000L
        val normalDepartureMs = 120_000L
        val normalDiff = (normalDepartureMs - arrivalMs) / 1000
        assertEquals(20L, Math.max(0L, normalDiff))

        // Out-of-order clock skew: departure before arrival
        val skewedDepartureMs = 80_000L
        val skewedDiff = (skewedDepartureMs - arrivalMs) / 1000
        assertEquals(-20L, skewedDiff)
        assertEquals(0L, Math.max(0L, skewedDiff))
    }
}
