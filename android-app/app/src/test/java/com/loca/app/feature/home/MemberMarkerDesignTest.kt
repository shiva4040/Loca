package com.loca.app.feature.home

import androidx.compose.ui.graphics.Color
import com.loca.app.data.model.ActivityState
import com.loca.app.data.model.LocationState
import com.loca.app.data.model.Member
import com.loca.app.data.model.Place
import org.junit.Assert.*
import org.junit.Test

class MemberMarkerDesignTest {

    @Test
    fun testReferenceImageDualMemberCluster() {
        val homePlace = Place(
            id = "place-home",
            name = "Home",
            icon = "⌂",
            address = "142 Palm Grove Ave, Indiranagar",
            latitude = 12.9716,
            longitude = 77.5946,
            radiusMeters = 150.0,
            membersInside = listOf("Rajesh", "Shiva")
        )

        val rajesh = Member(
            id = "usr-rajesh",
            name = "Rajesh",
            initials = "R",
            latitude = 12.9716,
            longitude = 77.5946,
            lastUpdatedText = "3 hours ago",
            locationState = LocationState.LIVE
        )

        val shiva = Member(
            id = "usr-shiva",
            name = "Shiva",
            initials = "S",
            latitude = 12.9716,
            longitude = 77.5946,
            lastUpdatedText = "Just now",
            locationState = LocationState.LIVE
        )

        val clusters = clusterMembers(listOf(rajesh, shiva), listOf(homePlace))
        assertEquals(1, clusters.size)

        val cluster = clusters.first()
        assertTrue("Cluster should be dual-member", cluster.isDual)
        assertEquals("Rajesh", cluster.primaryMember.name)
        assertEquals("Shiva", cluster.secondaryMember?.name)

        // 1. Floating Speech Bubble Label verification (Matching reference image)
        assertEquals("Rajesh arrived", cluster.labelTitle)
        assertEquals("3 hours ago", cluster.labelSubtitle)

        // 2. Avatar colors verification (Matching reference image)
        // Rajesh -> Deep Dark Purple (#230B48)
        assertEquals(Color(0xFF230B48), getMemberAvatarColor(rajesh))
        // Shiva -> Vibrant Bright Orange (#FB8C00)
        assertEquals(Color(0xFFFB8C00), getMemberAvatarColor(shiva))

        // 3. Initials
        val initial1 = cluster.primaryMember.name.trim().firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString()
        val initial2 = cluster.secondaryMember?.name?.trim()?.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString()
        assertEquals("R", initial1)
        assertEquals("S", initial2)
    }

    @Test
    fun testSingleMemberMarker() {
        val dad = Member(
            id = "usr-dad",
            name = "Dad",
            initials = "D",
            latitude = 12.9800,
            longitude = 77.5850,
            lastUpdatedText = "1 hour ago",
            locationState = LocationState.LIVE
        )

        val clusters = clusterMembers(listOf(dad), emptyList())
        assertEquals(1, clusters.size)

        val cluster = clusters.first()
        assertFalse("Cluster should be single member", cluster.isDual)
        assertNull(cluster.secondaryMember)
        assertEquals("Dad arrived", cluster.labelTitle)
        assertEquals("1 hour ago", cluster.labelSubtitle)
        assertEquals(Color(0xFF1D4ED8), getMemberAvatarColor(dad))
    }

    @Test
    fun testTransitActivitiesLabelFormatting() {
        val drivingMember = Member(
            id = "usr-vikram",
            name = "Vikram",
            initials = "V",
            latitude = 12.9500,
            longitude = 77.6200,
            activity = ActivityState.DRIVING,
            speedKmh = 48,
            locationState = LocationState.LIVE
        )

        val cluster = MemberCluster(
            id = drivingMember.id,
            primaryMember = drivingMember,
            secondaryMember = null,
            place = null
        )

        assertEquals("Vikram driving", cluster.labelTitle)
        assertEquals("48 km/h", cluster.labelSubtitle)
    }

    @Test
    fun testProximityClusteringWithoutPlace() {
        // Members within 30 meters of each other on road
        val m1 = Member(
            id = "m1",
            name = "Priya",
            initials = "P",
            latitude = 12.971600,
            longitude = 77.594600,
            locationState = LocationState.LIVE
        )
        val m2 = Member(
            id = "m2",
            name = "Ananya",
            initials = "A",
            latitude = 12.971680, // ~10-15 meters away
            longitude = 77.594680,
            locationState = LocationState.LIVE
        )

        val clusters = clusterMembers(listOf(m1, m2), emptyList())
        assertEquals(1, clusters.size)
        assertTrue(clusters[0].isDual)
        assertEquals("Priya", clusters[0].primaryMember.name)
        assertEquals("Ananya", clusters[0].secondaryMember?.name)
    }

    @Test
    fun testDistantMembersDoNotCluster() {
        // Members separated by 2 km
        val m1 = Member(
            id = "m1",
            name = "Priya",
            initials = "P",
            latitude = 12.9716,
            longitude = 77.5946,
            locationState = LocationState.LIVE
        )
        val m2 = Member(
            id = "m2",
            name = "Ananya",
            initials = "A",
            latitude = 12.9900,
            longitude = 77.6200,
            locationState = LocationState.LIVE
        )

        val clusters = clusterMembers(listOf(m1, m2), emptyList())
        assertEquals(2, clusters.size)
        assertFalse(clusters[0].isDual)
        assertFalse(clusters[1].isDual)
    }
}
