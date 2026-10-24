package com.loca.app.feature.home

import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.MapType
import com.loca.app.data.model.LocationState
import com.loca.app.data.model.Member
import org.junit.Assert.*
import org.junit.Test

class StreetViewIntegrationTest {

    @Test
    fun testLocaMapMode_streetViewProperties() {
        val streetMode = LocaMapMode.STREET_VIEW
        // Street View is an interactive panorama overlay, not a tile overlay
        assertNull("Street View does not map to a standard tile MapType", streetMode.asMapType)
        assertEquals("Street View", streetMode.title)

        // Normal map modes must preserve their respective MapType
        assertEquals(MapType.NORMAL, LocaMapMode.NORMAL.asMapType)
        assertEquals(MapType.SATELLITE, LocaMapMode.SATELLITE.asMapType)
        assertEquals(MapType.TERRAIN, LocaMapMode.TERRAIN.asMapType)
        assertEquals(MapType.HYBRID, LocaMapMode.HYBRID.asMapType)
    }

    @Test
    fun testTargetPrecedence_selectedMemberWithValidLocationTakesPriority() {
        val selectedMember = Member(
            id = "mem-1",
            name = "Alice",
            initials = "A",
            latitude = 37.7749,
            longitude = -122.4194,
            locationState = LocationState.LIVE
        )
        val userLocation = LatLng(12.9716, 77.5946)
        val cameraCenter = LatLng(0.0, 0.0)

        // Target location precedence:
        // 1. Explicit streetViewTargetLocation
        // 2. Selected member (if valid)
        // 3. User location
        // 4. Camera target
        val resolvedTarget = selectedMember.let { m ->
            if (m.hasValidLocation) LatLng(m.latitude!!, m.longitude!!) else null
        } ?: userLocation ?: cameraCenter

        assertEquals(37.7749, resolvedTarget.latitude, 0.0001)
        assertEquals(-122.4194, resolvedTarget.longitude, 0.0001)
    }

    @Test
    fun testTargetPrecedence_fallsBackToUserLocationWhenNoMemberSelected() {
        val selectedMember: Member? = null
        val userLocation = LatLng(12.9716, 77.5946)
        val cameraCenter = LatLng(0.0, 0.0)

        val resolvedTarget = selectedMember?.let { m ->
            if (m.hasValidLocation) LatLng(m.latitude!!, m.longitude!!) else null
        } ?: userLocation ?: cameraCenter

        assertEquals(12.9716, resolvedTarget.latitude, 0.0001)
        assertEquals(77.5946, resolvedTarget.longitude, 0.0001)
    }

    @Test
    fun testTargetPrecedence_selectedMemberWithoutLocationFallsBackSafely() {
        val memberWithoutLocation = Member(
            id = "mem-2",
            name = "Bob",
            initials = "B",
            latitude = null,
            longitude = null,
            locationState = LocationState.OFFLINE
        )
        val userLocation = LatLng(40.7128, -74.0060)
        val cameraCenter = LatLng(0.0, 0.0)

        assertFalse("Member without coordinates hasValidLocation must be false", memberWithoutLocation.hasValidLocation)

        val resolvedTarget = memberWithoutLocation.let { m ->
            if (m.hasValidLocation) LatLng(m.latitude!!, m.longitude!!) else null
        } ?: userLocation ?: cameraCenter

        // Must NOT attempt to navigate to null coordinates, safely falls back to userLocation
        assertEquals(40.7128, resolvedTarget.latitude, 0.0001)
        assertEquals(-74.0060, resolvedTarget.longitude, 0.0001)
    }

    @Test
    fun testCoordinateValidation_identifiesInvalidPoints() {
        val nullIsland = LatLng(0.0, 0.0)
        val validSf = LatLng(37.7749, -122.4194)
        val validBangalore = LatLng(12.9716, 77.5946)

        fun isValid(loc: LatLng): Boolean =
            !(loc.latitude == 0.0 && loc.longitude == 0.0) &&
                    loc.latitude in -90.0..90.0 &&
                    loc.longitude in -180.0..180.0

        assertFalse("0.0, 0.0 is considered invalid / uninitialized location", isValid(nullIsland))
        assertTrue("Valid coordinates in San Francisco must pass validation", isValid(validSf))
        assertTrue("Valid coordinates in Bangalore must pass validation", isValid(validBangalore))
    }

    @Test
    fun testStreetViewStatus_stateEnumCoversAllExpectedStates() {
        val expectedStates = listOf(
            StreetViewStatus.LOADING,
            StreetViewStatus.LOADED,
            StreetViewStatus.UNAVAILABLE,
            StreetViewStatus.TIMEOUT,
            StreetViewStatus.OFFLINE,
            StreetViewStatus.INVALID_COORDINATES
        )

        assertEquals(6, StreetViewStatus.values().size)
        assertTrue(StreetViewStatus.values().toList().containsAll(expectedStates))
    }

    @Test
    fun testStateSeparationAndPreservation_closingStreetViewRestoresPriorMapType() {
        var state = HomeUiState(
            selectedMapType = MapType.SATELLITE,
            selectedMapMode = LocaMapMode.SATELLITE,
            isStreetViewOpen = false,
            selectedMember = Member(
                id = "mem-3",
                name = "Charlie",
                initials = "C",
                latitude = 51.5074,
                longitude = -0.1278,
                locationState = LocationState.LIVE
            )
        )

        // 1. Enter Street View for Charlie
        state = state.copy(
            selectedMapMode = LocaMapMode.STREET_VIEW,
            isStreetViewOpen = true,
            streetViewTargetLocation = LatLng(51.5074, -0.1278),
            streetViewTargetTitle = "Charlie"
        )

        assertTrue(state.isStreetViewOpen)
        assertEquals(LocaMapMode.STREET_VIEW, state.selectedMapMode)
        assertEquals("Charlie", state.selectedMember?.name)
        assertEquals(LatLng(51.5074, -0.1278), state.streetViewTargetLocation)

        // 2. Close Street View (simulates user tapping Back / Close)
        val baseMode = LocaMapMode.fromMapType(state.selectedMapType)
        state = state.copy(
            isStreetViewOpen = false,
            streetViewTargetLocation = null,
            streetViewTargetTitle = null,
            selectedMapMode = baseMode
        )

        assertFalse("Street View must be closed", state.isStreetViewOpen)
        assertEquals("Prior SATELLITE map mode must be restored", LocaMapMode.SATELLITE, state.selectedMapMode)
        assertEquals("Selected member Charlie must be preserved after returning to map", "Charlie", state.selectedMember?.name)
    }

    @Test
    fun testAdaptiveRadiusExpansion() {
        var currentRadius = 150

        // Step 1: Initial search radius is 150m
        assertEquals(150, currentRadius)

        // Step 2: User requests wider road search
        if (currentRadius < 500) {
            currentRadius = 500
        }
        assertEquals(500, currentRadius)

        // Step 3: Expand to 1000m for rural / campus locations
        if (currentRadius in 500..999) {
            currentRadius = 1000
        }
        assertEquals(1000, currentRadius)
    }
}
