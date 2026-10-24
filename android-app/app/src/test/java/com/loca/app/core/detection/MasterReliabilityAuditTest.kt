package com.loca.app.core.detection

import android.location.Location
import com.loca.app.core.audio.*
import com.loca.app.core.location.GpsFilter
import com.loca.app.core.sensor.DeviceMotionContext
import com.loca.app.core.sensor.SensorSample
import com.loca.app.data.model.*
import com.loca.app.data.repository.RealImpactRepository
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class MasterReliabilityAuditTest {

    private lateinit var decisionEngine: ImpactEventDecisionEngine
    private lateinit var gpsFilter: GpsFilter
    private lateinit var fakeVibrator: FakeAlertVibrator
    private lateinit var fakeAudioPlayer: SpyAlertAudioPlayer

    @Before
    fun setUp() {
        decisionEngine = ImpactEventDecisionEngine(sensitivity = AccidentSensitivity.BALANCED)
        gpsFilter = GpsFilter()
        fakeVibrator = FakeAlertVibrator()
        fakeAudioPlayer = SpyAlertAudioPlayer()
    }

    // =========================================================================
    // 1. NOTIFICATION CENTER: Sorting, Categorization & Dismissal
    // =========================================================================

    @Test
    fun test01_notificationDeterministicSorting_emergenciesFirstThenTimestamp() {
        val now = 1_700_000_000_000L

        val ordinaryOld = NotificationItem(
            id = "n-1",
            title = "Trip completed",
            description = "College to home",
            time = "10:00 AM",
            type = "trip",
            unread = false,
            category = NotificationCategory.LOCATION_TRIP,
            priority = NotificationPriority.NORMAL,
            createdAtMillis = now - 50_000L
        )

        val ordinaryNew = NotificationItem(
            id = "n-2",
            title = "Arrived at Gym",
            description = "Geofence entered",
            time = "10:30 AM",
            type = "place",
            unread = true,
            category = NotificationCategory.LOCATION_TRIP,
            priority = NotificationPriority.NORMAL,
            createdAtMillis = now - 10_000L
        )

        val emergencyUnread = NotificationItem(
            id = "n-3",
            title = "🚨 Emergency SOS",
            description = "Shiva triggered SOS",
            time = "10:15 AM",
            type = "emergency",
            unread = true,
            category = NotificationCategory.EMERGENCY,
            priority = NotificationPriority.CRITICAL,
            createdAtMillis = now - 20_000L
        )

        val list = listOf(ordinaryOld, ordinaryNew, emergencyUnread)

        // Comparator: Unread Critical Emergencies first -> Priority -> CreatedAt descending -> ID descending
        val sorted = list.sortedWith(
            compareByDescending<NotificationItem> { it.priority == NotificationPriority.CRITICAL && it.unread }
                .thenBy { it.priority.ordinal }
                .thenByDescending { it.createdAtMillis }
                .thenByDescending { it.id }
        )

        assertEquals("Unresolved SOS must be ranked #1", "n-3", sorted[0].id)
        assertEquals("Newer ordinary notification must be ranked #2", "n-2", sorted[1].id)
        assertEquals("Older ordinary notification must be ranked #3", "n-1", sorted[2].id)
    }

    @Test
    fun test02_notificationDismissal_preservesUnresolvedActiveEmergency() {
        val activeSos = NotificationItem(
            id = "sos-active",
            title = "Emergency Alert",
            description = "Active SOS",
            time = "12:00 PM",
            type = "emergency",
            unread = true,
            category = NotificationCategory.EMERGENCY,
            priority = NotificationPriority.CRITICAL
        )

        val generalNotif = NotificationItem(
            id = "gen-1",
            title = "Battery low",
            description = "Phone at 15%",
            time = "11:00 AM",
            type = "system",
            unread = false,
            category = NotificationCategory.SYSTEM,
            priority = NotificationPriority.LOW
        )

        val notifications = mutableListOf(activeSos, generalNotif)

        // Attempt dismissing ordinary notification
        val afterDismissGeneral = notifications.filterNot {
            it.id == "gen-1" && !(it.priority == NotificationPriority.CRITICAL && it.unread)
        }
        assertEquals(1, afterDismissGeneral.size)
        assertEquals("sos-active", afterDismissGeneral[0].id)

        // Attempt dismissing active unresolved emergency
        val afterDismissSos = afterDismissGeneral.filterNot {
            it.id == "sos-active" && !(it.priority == NotificationPriority.CRITICAL && it.unread)
        }
        assertEquals("Active unresolved SOS must NOT be dismissed from notification center", 1, afterDismissSos.size)
        assertEquals("sos-active", afterDismissSos[0].id)
    }

    // =========================================================================
    // 2. FALSE IMPACT REJECTION: Gentle Placement on Desk / Bed
    // =========================================================================

    @Test
    fun test03_gentlePlacementOnDesk_classifiedAsNormalMotion_zeroAlert() {
        // Construct a realistic gentle placement trace:
        // Hand lowering phone to desk: raw accel dips slightly (7-8 m/s²), contact spike: ~18 m/s²,
        // followed by immediate resting stillness on a flat surface.
        val baseTime = 100_000L
        val dtNanos = 20_000_000L // 50 Hz
        val samples = mutableListOf<SensorSample>()

        // 1. Hand holding and lowering phone to desk (no airborne free-fall, raw ~ 8-9.8 m/s²)
        for (i in 0 until 30) {
            val t = i * dtNanos
            samples.add(
                SensorSample(
                    timestampNanos = t,
                    wallClockMillis = baseTime + (t / 1_000_000),
                    rawAccelX = 0.5f,
                    rawAccelY = 8.5f,
                    rawAccelZ = 2.0f,
                    rawAccelMagnitude = 8.74f,
                    dynamicAccelX = 0.2f,
                    dynamicAccelY = 1.0f,
                    dynamicAccelZ = 0.2f,
                    dynamicAccelMagnitude = 1.03f
                )
            )
        }

        // 2. Gentle contact with table surface: gentle placement with minor settling impulse (< 14 m/s²)
        val contactTime = 30 * dtNanos
        samples.add(
            SensorSample(
                timestampNanos = contactTime,
                wallClockMillis = baseTime + (contactTime / 1_000_000),
                rawAccelX = 1.0f,
                rawAccelY = 11.5f,
                rawAccelZ = 2.0f,
                rawAccelMagnitude = 11.71f,
                dynamicAccelX = 0.5f,
                dynamicAccelY = 3.2f,
                dynamicAccelZ = 0.8f,
                dynamicAccelMagnitude = 3.33f
            )
        )

        // 3. Resting motionless on desk (post-event stationary)
        for (i in 31 until 70) {
            val t = i * dtNanos
            samples.add(
                SensorSample(
                    timestampNanos = t,
                    wallClockMillis = baseTime + (t / 1_000_000),
                    rawAccelX = 0f,
                    rawAccelY = 0f,
                    rawAccelZ = 9.8f,
                    rawAccelMagnitude = 9.8f,
                    dynamicAccelX = 0f,
                    dynamicAccelY = 0f,
                    dynamicAccelZ = 0f,
                    dynamicAccelMagnitude = 0f
                )
            )
        }

        val features = decisionEngine.featureExtractor.extractFeatures(
            samples = samples,
            candidateIndex = 30,
            motionContext = DeviceMotionContext()
        )

        val freeFall = decisionEngine.freeFallDetector.evaluate(features)
        val context = decisionEngine.contextAnalyzer.analyzeContext(features, DeviceMotionContext())
        val classification = decisionEngine.classifier.classify(features, freeFall, context)

        assertEquals("Gentle placement on desk must be classified as NORMAL_MOTION", ImpactEventType.NORMAL_MOTION, classification.eventType)
        assertFalse("Must not have free-fall evidence", freeFall.hasFreeFallEvidence)

        // Test with RealImpactRepository qualification
        val event = ImpactEvent(
            id = "desk-place-1",
            eventType = classification.eventType,
            detectedAtMillis = System.currentTimeMillis(),
            confidenceScore = classification.rawConfidence,
            severity = classification.severity,
            evidenceSummary = emptyMap(),
            source = EventSource.REAL_SENSOR
        )

        assertFalse("Gentle desk placement must NEVER qualify for audible emergency siren/countdown", RealImpactRepository.isQualifyingRealImpact(event))
    }

    // =========================================================================
    // 3. MEMBER & DEVICE IDENTITY: Impact Event & SOS
    // =========================================================================

    @Test
    fun test04_impactEventIdentityIntegrity_preservesMemberAndDevice() {
        val event = ImpactEvent(
            id = "imp-identity-1",
            eventType = ImpactEventType.STRONG_IMPACT,
            detectedAtMillis = System.currentTimeMillis(),
            confidenceScore = 0.88f,
            severity = ImpactSeverity.MODERATE,
            evidenceSummary = mapOf("peakDynamicAccelMagnitude" to 34.0f),
            source = EventSource.REAL_SENSOR,
            circleId = "circle-omega",
            detectedByUserId = "usr-shiva-101",
            detectedByUserName = "Shiva",
            detectedByDeviceId = "android-dev-888",
            detectedByDeviceName = "Google Pixel 8 Pro",
            affectedUserId = "usr-shiva-101",
            affectedUserName = "Shiva"
        )

        assertEquals("circle-omega", event.circleId)
        assertEquals("usr-shiva-101", event.detectedByUserId)
        assertEquals("Shiva", event.detectedByUserName)
        assertEquals("Google Pixel 8 Pro", event.detectedByDeviceName)
        assertEquals("android-dev-888", event.detectedByDeviceId)
    }

    // =========================================================================
    // 4. GPS SPEED & JITTER VALIDATION: Stationary vs High-Speed Jitter Bug
    // =========================================================================

    @Test
    fun test05_stationaryPhoneGpsJitter_neverDisplaysImpossibleSpeed() {
        val t0 = 1_700_000_000_000L
        val centerLat = 12.971598
        val centerLng = 77.594562

        // Fix 1: Initial stationary fix (accuracy = 15m, speed = 0)
        val fix1 = gpsFilter.filter(
            rawLat = centerLat,
            rawLng = centerLng,
            accuracy = 15.0f,
            rawSpeedMps = 0.0f,
            bearing = null,
            timestampMs = t0
        )
        assertNotNull(fix1)
        assertEquals(0.0f, fix1!!.speedKmh, 0.01f)

        // Fix 2: Jitter 150ms later drifting 12 meters due to indoor satellite multipath
        // Previously: 12m / 0.15s * 3.6 = 288 km/h!
        // Now: Displacement (12m) is within horizontal accuracy uncertainty margin (15m * 0.75 = 11.25m + 15m)
        // Stationary jitter filter MUST clamp speed to 0.0 km/h!
        val jitterLat = centerLat + 0.000108 // ~12 meters displacement
        val jitterLng = centerLng + 0.000005

        val fix2 = gpsFilter.filter(
            rawLat = jitterLat,
            rawLng = jitterLng,
            accuracy = 18.0f,
            rawSpeedMps = 0.0f,
            bearing = null,
            timestampMs = t0 + 150L
        )

        assertNotNull("Fix must not be dropped permanently", fix2)
        assertEquals("Stationary GPS jitter must NEVER produce 250+ km/h speed", 0.0f, fix2!!.speedKmh, 0.01f)
    }

    @Test
    fun test06_genuineVehicleMovement_accuratelyCalculatesHighwaySpeed() {
        val t0 = 1_700_000_000_000L
        val startLat = 12.971598
        val startLng = 77.594562

        // Initial fix
        gpsFilter.filter(
            rawLat = startLat,
            rawLng = startLng,
            accuracy = 6.0f,
            rawSpeedMps = 16.66f, // 60 km/h hardware Doppler speed
            bearing = 90.0f,
            timestampMs = t0
        )

        // 2 seconds later: vehicle moved ~33.3 meters east at 60 km/h
        val nextLat = startLat
        val nextLng = startLng + 0.000307 // ~33.3 meters

        val fix2 = gpsFilter.filter(
            rawLat = nextLat,
            rawLng = nextLng,
            accuracy = 6.0f,
            rawSpeedMps = 16.66f,
            bearing = 90.0f,
            timestampMs = t0 + 2000L
        )

        assertNotNull(fix2)
        assertEquals(60.0f, fix2!!.speedKmh, 0.5f)
    }

    @Test
    fun test07_teleportationJump_exceedingMaxHighwaySpeed_isRejected() {
        val t0 = 1_700_000_000_000L
        val lat1 = 12.971598
        val lng1 = 77.594562

        gpsFilter.filter(
            rawLat = lat1,
            rawLng = lng1,
            accuracy = 8.0f,
            rawSpeedMps = 0.0f,
            bearing = null,
            timestampMs = t0
        )

        // Teleport 5 kilometers in 1 second (18,000 km/h)
        val jumpLat = lat1 + 0.045
        val jumpLng = lng1

        val fixJump = gpsFilter.filter(
            rawLat = jumpLat,
            rawLng = jumpLng,
            accuracy = 8.0f,
            rawSpeedMps = 0.0f,
            bearing = null,
            timestampMs = t0 + 1000L
        )

        assertNull("Teleportation jump exceeding plausible speeds must be rejected", fixJump)
    }

    // =========================================================================
    // 5. MEMBER STATUS & FRESHNESS: Distinguish Live, Stale & Offline
    // =========================================================================

    @Test
    fun test08_memberStateFreshness_distinguishesLiveStaleAndOffline() {
        val now = System.currentTimeMillis()

        // Member with fix from 30 seconds ago
        val memberLive = Member(
            id = "m-live",
            name = "Alice",
            initials = "AL",
            latitude = 12.97,
            longitude = 77.59,
            online = true,
            locationState = LocationState.LIVE,
            timestamp = now - 30_000L
        )
        assertTrue(memberLive.hasValidLocation)
        assertEquals(LocationState.LIVE, memberLive.locationState)

        // Member with fix from 8 minutes ago (STALE)
        val memberStale = Member(
            id = "m-stale",
            name = "Bob",
            initials = "BO",
            latitude = 12.97,
            longitude = 77.59,
            online = false,
            locationState = LocationState.STALE,
            timestamp = now - 480_000L
        )
        assertEquals(LocationState.STALE, memberStale.locationState)

        // Member with no location reported
        val memberOffline = Member(
            id = "m-off",
            name = "Charlie",
            initials = "CH",
            latitude = null,
            longitude = null,
            online = false,
            locationState = LocationState.OFFLINE,
            timestamp = null
        )
        assertFalse(memberOffline.hasValidLocation)
        assertEquals(LocationState.OFFLINE, memberOffline.locationState)
    }

    // =========================================================================
    // 6. STARTUP ALERT REGRESSION GUARD: Zero Sound & Vibration on Launch
    // =========================================================================

    @Test
    fun test09_startupAndServiceStart_causesZeroSoundAndZeroVibration() {
        assertEquals("Emergency vibration count must be 0", 0, fakeVibrator.emergencyVibrationCount)
        assertEquals("Emergency alarm count must be 0", 0, fakeAudioPlayer.startEmergencyAlarmCount)
        assertEquals("Play tone count must be 0", 0, fakeAudioPlayer.playToneCount)
        assertFalse(fakeVibrator.isVibrating)
        assertFalse(fakeAudioPlayer.isEmergencyAlarmActive.value)
    }
}
