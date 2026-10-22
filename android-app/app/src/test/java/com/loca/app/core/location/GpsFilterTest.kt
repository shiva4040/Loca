package com.loca.app.core.location

import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class GpsFilterTest {

    private lateinit var filter: GpsFilter

    @Before
    fun setUp() {
        filter = GpsFilter()
    }

    @Test
    fun testRejectsInvalidCoordinates() {
        // NaN coordinates
        assertNull(filter.filter(Double.NaN, 77.5946, 5f, 0f, 0f, 1000L))
        assertNull(filter.filter(12.9716, Double.NaN, 5f, 0f, 0f, 1000L))

        // Out of range coordinates
        assertNull(filter.filter(95.0, 77.5946, 5f, 0f, 0f, 1000L))
        assertNull(filter.filter(-95.0, 77.5946, 5f, 0f, 0f, 1000L))
        assertNull(filter.filter(12.9716, 185.0, 5f, 0f, 0f, 1000L))
        assertNull(filter.filter(12.9716, -185.0, 5f, 0f, 0f, 1000L))

        // Null Island (0.0, 0.0 uninitialized GPS fix)
        assertNull(filter.filter(0.0, 0.0, 5f, 0f, 0f, 1000L))
        assertNull(filter.filter(0.00001, 0.00001, 5f, 0f, 0f, 1000L))
    }

    @Test
    fun testRejectsInaccurateFixes() {
        // Accuracy negative, NaN, or > 150 meters
        assertNull(filter.filter(12.9716, 77.5946, -1f, 0f, 0f, 1000L))
        assertNull(filter.filter(12.9716, 77.5946, Float.NaN, 0f, 0f, 1000L))
        assertNull(filter.filter(12.9716, 77.5946, 180f, 0f, 0f, 1000L))
        assertNull(filter.filter(12.9716, 77.5946, 500f, 0f, 0f, 1000L))
    }

    @Test
    fun testRejectsDuplicateAndOutOfOrderTimestamps() {
        val initial = filter.filter(12.9716, 77.5946, 10f, 0f, 0f, 10000L)
        assertNotNull(initial)

        // Duplicate timestamp
        assertNull(filter.filter(12.9717, 77.5947, 10f, 1f, 0f, 10000L))

        // Too close (<= 50ms)
        assertNull(filter.filter(12.9717, 77.5947, 10f, 1f, 0f, 10020L))

        // Out of order (older timestamp)
        assertNull(filter.filter(12.9717, 77.5947, 10f, 1f, 0f, 9000L))
    }

    @Test
    fun testAcceptsValidInitialAndContinuousUpdates() {
        val fix1 = filter.filter(12.9716, 77.5946, 8f, 2f, 90f, 10000L)
        assertNotNull(fix1)
        assertEquals(12.9716, fix1!!.latitude, 0.0001)
        assertEquals(77.5946, fix1.longitude, 0.0001)
        assertFalse(fix1.isSmoothed)

        // Small continuous movement 1 second later
        val fix2 = filter.filter(12.97162, 77.59462, 8f, 2f, 90f, 11000L)
        assertNotNull(fix2)
        assertTrue(fix2!!.isSmoothed)
    }

    @Test
    fun testRejectsImpossibleTeleportJump() {
        val fix1 = filter.filter(12.9716, 77.5946, 10f, 0f, 0f, 10000L)
        assertNotNull(fix1)

        // Jump 5 km in 1 second (> 180 km/h)
        val jump = filter.filter(13.0100, 77.6200, 10f, 0f, 0f, 11000L)
        assertNull("Impossible teleport jump must be rejected", jump)
    }

    @Test
    fun testConsecutiveJumpsResetBaseline() {
        filter.filter(12.9716, 77.5946, 10f, 0f, 0f, 10000L)

        // Reject 1st and 2nd jump
        assertNull(filter.filter(13.0500, 77.6500, 10f, 0f, 0f, 11000L))
        assertNull(filter.filter(13.0501, 77.6501, 10f, 0f, 0f, 12000L))

        // 3rd consecutive fix at new location resets baseline and is accepted
        val recovered = filter.filter(13.0502, 77.6502, 10f, 0f, 0f, 13000L)
        assertNotNull("Consecutive fixes at new location must recover filter", recovered)
        assertEquals(13.0502, recovered!!.latitude, 0.001)
    }

    @Test
    fun testTimeGapDoesNotInterpolateFalseLocation() {
        filter.filter(12.9716, 77.5946, 10f, 0f, 0f, 10000L)

        // 60 seconds later, user is 2 km away (e.g. driving during gap)
        val gapFix = filter.filter(12.9850, 77.6100, 10f, 15f, 45f, 70000L)
        assertNotNull(gapFix)
        // Must NOT interpolate linearly across large gap (which creates false locations)
        assertFalse(gapFix!!.isSmoothed)
        assertEquals(12.9850, gapFix.latitude, 0.0001)
        assertEquals(77.6100, gapFix.longitude, 0.0001)
    }
}
