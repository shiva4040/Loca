package com.loca.app.data.repository

import com.loca.app.data.model.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class MockLocationRepository : LocationRepository {
    private val _currentLocation = MutableStateFlow<LocationData?>(null)
    override val currentLocation: StateFlow<LocationData?> = _currentLocation.asStateFlow()

    override suspend fun checkIn(): Boolean {
        val cur = _currentLocation.value
        if (cur != null) {
            _currentLocation.value = cur.copy(timestamp = System.currentTimeMillis())
        }
        return true
    }

    override fun updateLocation(
        latitude: Double,
        longitude: Double,
        accuracy: Float?,
        speed: Float?,
        bearing: Float?,
        altitude: Double?,
        battery: Int?,
        motionState: MotionState,
        address: String?
    ) {
        _currentLocation.value = LocationData(
            latitude = latitude,
            longitude = longitude,
            accuracy = accuracy ?: 5.0f,
            timestamp = System.currentTimeMillis(),
            speed = speed,
            bearing = bearing,
            altitude = altitude,
            battery = battery ?: 100,
            motionState = motionState,
            address = address ?: _currentLocation.value?.address ?: ""
        )
    }
}

class MockMemberRepository : MemberRepository {
    private val membersMap = mutableMapOf<String, MutableStateFlow<List<Member>>>()

    init {
        // Home Circle: Real member records without fake coordinates
        membersMap["circle-home"] = MutableStateFlow(
            listOf(
                Member(
                    id = "usr-rajesh",
                    name = "Rajesh",
                    initials = "R",
                    latitude = 12.9716,
                    longitude = 77.5946,
                    battery = 92,
                    batteryCharging = false,
                    online = true,
                    activity = ActivityState.STATIONARY,
                    speedKmh = 0,
                    lastUpdatedText = "3 hours ago",
                    address = "142 Palm Grove Ave, Indiranagar",
                    isCurrentUser = false,
                    locationState = LocationState.LIVE
                ),
                Member(
                    id = "usr-shiva",
                    name = "Shiva (You)",
                    initials = "S",
                    latitude = 12.9716,
                    longitude = 77.5946,
                    battery = 100,
                    batteryCharging = false,
                    online = true,
                    activity = ActivityState.STATIONARY,
                    speedKmh = 0,
                    lastUpdatedText = "Just now",
                    address = "142 Palm Grove Ave, Indiranagar",
                    isCurrentUser = true,
                    locationState = LocationState.LIVE
                ),
                Member(
                    id = "usr-rahul",
                    name = "Rahul",
                    initials = "RK",
                    latitude = null,
                    longitude = null,
                    battery = 100,
                    batteryCharging = false,
                    online = false,
                    activity = ActivityState.STATIONARY,
                    speedKmh = 0,
                    lastUpdatedText = "No location reported",
                    address = "",
                    isCurrentUser = false,
                    locationState = LocationState.OFFLINE
                ),
                Member(
                    id = "usr-priya",
                    name = "Priya",
                    initials = "PS",
                    latitude = null,
                    longitude = null,
                    battery = 100,
                    batteryCharging = false,
                    online = false,
                    activity = ActivityState.STATIONARY,
                    speedKmh = 0,
                    lastUpdatedText = "No location reported",
                    address = "",
                    isCurrentUser = false,
                    locationState = LocationState.OFFLINE
                ),
                Member(
                    id = "usr-ananya",
                    name = "Ananya",
                    initials = "AK",
                    latitude = null,
                    longitude = null,
                    battery = 100,
                    batteryCharging = false,
                    online = false,
                    activity = ActivityState.STATIONARY,
                    speedKmh = 0,
                    lastUpdatedText = "No location reported",
                    address = "",
                    isCurrentUser = false,
                    locationState = LocationState.OFFLINE
                )
            )
        )

        // Family Circle
        membersMap["circle-family"] = MutableStateFlow(
            listOf(
                Member(
                    id = "usr-shiva",
                    name = "Shiva (You)",
                    initials = "SP",
                    latitude = null,
                    longitude = null,
                    battery = 100,
                    online = true,
                    activity = ActivityState.STATIONARY,
                    speedKmh = 0,
                    lastUpdatedText = "No GPS fix yet",
                    address = "",
                    isCurrentUser = true,
                    locationState = LocationState.OFFLINE
                ),
                Member(
                    id = "usr-dad",
                    name = "Dad",
                    initials = "DP",
                    latitude = null,
                    longitude = null,
                    battery = 100,
                    online = false,
                    activity = ActivityState.STATIONARY,
                    speedKmh = 0,
                    lastUpdatedText = "No location reported",
                    address = "",
                    isCurrentUser = false,
                    locationState = LocationState.OFFLINE
                )
            )
        )

        // College Circle
        membersMap["circle-college"] = MutableStateFlow(
            listOf(
                Member(
                    id = "usr-shiva",
                    name = "Shiva (You)",
                    initials = "SP",
                    latitude = null,
                    longitude = null,
                    battery = 100,
                    online = true,
                    activity = ActivityState.STATIONARY,
                    speedKmh = 0,
                    lastUpdatedText = "No GPS fix yet",
                    address = "",
                    isCurrentUser = true,
                    locationState = LocationState.OFFLINE
                ),
                Member(
                    id = "usr-vikram",
                    name = "Vikram",
                    initials = "VR",
                    latitude = null,
                    longitude = null,
                    battery = 100,
                    online = false,
                    activity = ActivityState.STATIONARY,
                    speedKmh = 0,
                    lastUpdatedText = "No location reported",
                    address = "",
                    isCurrentUser = false,
                    locationState = LocationState.OFFLINE
                )
            )
        )
    }

    override fun getMembersFlow(circleId: String): StateFlow<List<Member>> {
        return membersMap.getOrPut(circleId) {
            MutableStateFlow(emptyList())
        }.asStateFlow()
    }

    override suspend fun getMemberById(memberId: String): Member? {
        return membersMap.values.flatMap { it.value }.find { it.id == memberId }
    }

    override fun updateMemberLocationState(memberId: String, state: LocationState) {
        membersMap.forEach { (_, flow) ->
            val currentList = flow.value
            if (currentList.any { it.id == memberId }) {
                flow.value = currentList.map { member ->
                    if (member.id == memberId) {
                        member.copy(locationState = state)
                    } else member
                }
            }
        }
    }

    override fun updateMemberPresence(memberId: String, online: Boolean, onlineState: String?, presenceTimestamp: Long) {
        membersMap.forEach { (_, flow) ->
            val currentList = flow.value
            if (currentList.any { it.id == memberId }) {
                flow.value = currentList.map { member ->
                    if (member.id == memberId) {
                        member.copy(online = online, presenceTimestamp = presenceTimestamp)
                    } else member
                }
            }
        }
    }

    override fun updateMemberLocation(
        memberId: String,
        latitude: Double,
        longitude: Double,
        accuracy: Float?,
        speedKmh: Int?,
        bearing: Float?,
        battery: Int?,
        activity: ActivityState?,
        timestamp: Long,
        address: String?
    ) {
        val ageMs = System.currentTimeMillis() - timestamp
        val locState = if (ageMs > 5 * 60 * 1000) LocationState.LAST_KNOWN else LocationState.LIVE
        val timeAgoText = when {
            ageMs < 10_000 -> "Just now"
            ageMs < 60_000 -> "${ageMs / 1000} sec ago"
            ageMs < 3600_000 -> "${ageMs / 60000} min ago"
            else -> "${ageMs / 3600_000} hr ago"
        }

        membersMap.forEach { (_, flow) ->
            val currentList = flow.value
            if (currentList.any { it.id == memberId }) {
                flow.value = currentList.map { member ->
                    if (member.id == memberId) {
                        member.copy(
                            latitude = latitude,
                            longitude = longitude,
                            accuracy = accuracy ?: member.accuracy,
                            bearing = bearing ?: member.bearing,
                            speedKmh = speedKmh ?: member.speedKmh,
                            battery = battery ?: member.battery,
                            activity = activity ?: member.activity,
                            online = true,
                            locationState = locState,
                            lastUpdatedText = timeAgoText,
                            timestamp = timestamp,
                            address = address ?: member.address
                        )
                    } else {
                        member
                    }
                }
            }
        }
    }

    override fun syncCircleMembers(circleId: String, members: List<Member>) {
        val flow = membersMap.getOrPut(circleId) { MutableStateFlow(emptyList()) }
        flow.value = members
    }

    override suspend fun removeMember(circleId: String, memberId: String): Boolean {
        membersMap.forEach { (_, flow) ->
            flow.value = flow.value.filter { it.id != memberId }
        }
        return true
    }
}


class MockCircleRepository : CircleRepository {
    private val initialCircles = listOf(
        Circle(
            id = "circle-home",
            name = "Home Circle",
            type = "home",
            membersCount = 4,
            onlineCount = 3,
            inviteCode = "LOC-8K42P"
        ),
        Circle(
            id = "circle-family",
            name = "Family Circle",
            type = "family",
            membersCount = 5,
            onlineCount = 5,
            inviteCode = "LOC-9M17X"
        ),
        Circle(
            id = "circle-college",
            name = "College Circle",
            type = "college",
            membersCount = 6,
            onlineCount = 4,
            inviteCode = "LOC-3V91L"
        )
    )

    private val _circles = MutableStateFlow(initialCircles)
    override val circles: StateFlow<List<Circle>> = _circles.asStateFlow()

    private val _currentCircle = MutableStateFlow(initialCircles[0])
    override val currentCircle: StateFlow<Circle> = _currentCircle.asStateFlow()

    override suspend fun selectCircle(circleId: String) {
        val found = _circles.value.find { it.id == circleId }
        if (found != null) {
            _currentCircle.value = found
        }
    }

    override suspend fun createCircle(name: String): Circle {
        val newCircle = Circle(
            id = "circle-${System.currentTimeMillis()}",
            name = name,
            type = "custom",
            membersCount = 1,
            onlineCount = 1,
            inviteCode = "LOC-${(1000..9999).random()}X"
        )
        _circles.value = _circles.value + newCircle
        _currentCircle.value = newCircle
        return newCircle
    }

    override suspend fun joinCircle(inviteCode: String): Circle? {
        val code = inviteCode.trim().uppercase()
        val existing = _circles.value.find { it.inviteCode == code }
        if (existing != null) {
            _currentCircle.value = existing
            return existing
        }
        val joined = Circle(
            id = "circle-joined-${System.currentTimeMillis()}",
            name = "Linked Circle ($code)",
            type = "custom",
            membersCount = 3,
            onlineCount = 2,
            inviteCode = code,
            isOwner = false
        )
        _circles.value = _circles.value + joined
        _currentCircle.value = joined
        return joined
    }

    override suspend fun updateCircle(circleId: String, name: String): Circle {
        _circles.value = _circles.value.map {
            if (it.id == circleId) it.copy(name = name) else it
        }
        val updated = _circles.value.find { it.id == circleId } ?: _currentCircle.value
        if (_currentCircle.value.id == circleId) {
            _currentCircle.value = updated
        }
        return updated
    }

    override suspend fun deleteCircle(circleId: String): Boolean {
        _circles.value = _circles.value.filter { it.id != circleId }
        if (_currentCircle.value.id == circleId) {
            _currentCircle.value = _circles.value.firstOrNull() ?: Circle(
                id = "circle-default",
                name = "My Circle",
                type = "custom",
                membersCount = 1,
                onlineCount = 1,
                inviteCode = "LOC-1234X"
            )
        }
        return true
    }

    override suspend fun leaveCircle(circleId: String): Boolean {
        return deleteCircle(circleId)
    }
}

class MockTripRepository : TripRepository {
    private val activeTripData = Trip(
        id = "trip-current",
        title = "Active Trip: Indiranagar → Tech Park",
        isActive = true,
        startTime = "12:08 PM",
        duration = "42 min",
        distance = "18.6 km",
        currentSpeedKmh = 62,
        maxSpeedKmh = 78,
        avgSpeedKmh = 45,
        safetyScore = 92,
        date = "Today · Live",
        routePoints = listOf(
            RoutePoint(12.9716, 77.5946, 45, "12:08 PM", "Trip Started"),
            RoutePoint(12.9730, 77.5970, 58, "12:15 PM"),
            RoutePoint(12.9755, 77.6010, 78, "12:28 PM", "Speeding +18 km/h"),
            RoutePoint(12.9770, 77.6035, 62, "12:40 PM", "Harsh Braking"),
            RoutePoint(12.9784, 77.6045, 62, "12:50 PM")
        )
    )

    private val tripsList = listOf(
        activeTripData,
        Trip(
            id = "trip-1",
            title = "Home → College",
            isActive = false,
            startTime = "08:30 AM",
            duration = "32 min",
            distance = "12.4 km",
            currentSpeedKmh = 0,
            maxSpeedKmh = 65,
            avgSpeedKmh = 38,
            safetyScore = 94,
            date = "Today · Morning",
            routePoints = listOf(
                RoutePoint(12.9716, 77.5946, 40, "08:30 AM"),
                RoutePoint(12.9800, 77.5850, 55, "08:45 AM"),
                RoutePoint(12.9890, 77.5750, 30, "09:02 AM", "Arrival")
            )
        ),
        Trip(
            id = "trip-2",
            title = "College → Tech Office",
            isActive = false,
            startTime = "05:15 PM",
            duration = "41 min",
            distance = "15.2 km",
            currentSpeedKmh = 0,
            maxSpeedKmh = 71,
            avgSpeedKmh = 42,
            safetyScore = 88,
            date = "Yesterday · Evening",
            routePoints = listOf(
                RoutePoint(12.9890, 77.5750, 35, "05:15 PM"),
                RoutePoint(12.9700, 77.6100, 65, "05:35 PM"),
                RoutePoint(12.9550, 77.6480, 45, "05:56 PM")
            )
        )
    )

    private val _activeTrip = MutableStateFlow<Trip?>(activeTripData)
    override val activeTrip: StateFlow<Trip?> = _activeTrip.asStateFlow()

    private val _tripHistory = MutableStateFlow(tripsList)
    override val tripHistory: StateFlow<List<Trip>> = _tripHistory.asStateFlow()

    override suspend fun getTripById(tripId: String): Trip? {
        return _tripHistory.value.find { it.id == tripId }
    }
}

class MockSafetyRepository : SafetyRepository {
    private val _safetyScore = MutableStateFlow(
        SafetyScore(
            score = 92,
            status = "Excellent",
            deductions = listOf(
                ScoreDeduction("Harsh braking", -6, 2, "🛑"),
                ScoreDeduction("Rapid acceleration", -4, 1, "⚡"),
                ScoreDeduction("Speeding", -8, 1, "⚠️")
            ),
            recentIncidents = listOf(
                Incident(
                    id = "inc-1",
                    title = "Possible Impact / Sudden Deceleration",
                    date = "5 Oct · 12:42 PM",
                    confidence = "87%",
                    status = "Resolved",
                    description = "Heuristic algorithm recorded a 4.2G deceleration on Indiranagar Ring Rd. User confirmed safe."
                ),
                Incident(
                    id = "inc-2",
                    title = "Harsh Cornering Event",
                    date = "4 Oct · 04:15 PM",
                    confidence = "92%",
                    status = "Logged",
                    description = "High lateral G force detected turning onto Old Airport Rd."
                )
            ),
            emergencyHistory = listOf(
                EmergencyEvent(
                    id = "emg-1",
                    type = "Manual SOS",
                    date = "4 Oct · 8:31 PM",
                    initiatedBy = "Shiva",
                    status = "Resolved",
                    location = "100 Feet Rd"
                ),
                EmergencyEvent(
                    id = "emg-2",
                    type = "Automatic Accident SOS",
                    date = "2 Oct · 5:42 PM",
                    initiatedBy = "Loca Safety Engine",
                    status = "Resolved",
                    location = "Airport Approach Rd"
                )
            )
        )
    )
    override val safetyScore: StateFlow<SafetyScore> = _safetyScore.asStateFlow()

    private val _accidentProtectionActive = MutableStateFlow(true)
    override val accidentProtectionActive: StateFlow<Boolean> = _accidentProtectionActive.asStateFlow()

    private val _sensitivity = MutableStateFlow(AccidentSensitivity.BALANCED)
    override val sensitivity: StateFlow<AccidentSensitivity> = _sensitivity.asStateFlow()

    private val _sosCountdownDuration = MutableStateFlow(10)
    override val sosCountdownDuration: StateFlow<Int> = _sosCountdownDuration.asStateFlow()

    override suspend fun setAccidentProtection(enabled: Boolean) {
        _accidentProtectionActive.value = enabled
    }

    override suspend fun setSensitivity(sensitivity: AccidentSensitivity) {
        _sensitivity.value = sensitivity
    }

    override suspend fun setSosCountdownDuration(seconds: Int) {
        _sosCountdownDuration.value = seconds
    }
}

class MockEmergencyRepository(
    private val scope: CoroutineScope
) : EmergencyRepository {
    private val _emergencyStatus = MutableStateFlow(EmergencyStatus.RESOLVED)
    override val emergencyStatus: StateFlow<EmergencyStatus> = _emergencyStatus.asStateFlow()

    private val _activeEmergencyEvent = MutableStateFlow<EmergencyEvent?>(null)
    override val activeEmergencyEvent: StateFlow<EmergencyEvent?> = _activeEmergencyEvent.asStateFlow()

    private val _countdownRemaining = MutableStateFlow(10)
    override val countdownRemaining: StateFlow<Int> = _countdownRemaining.asStateFlow()

    private var countdownJob: Job? = null

    override suspend fun triggerSOS(initiator: String) {
        countdownJob?.cancel()
        _emergencyStatus.value = EmergencyStatus.ACTIVE
        _activeEmergencyEvent.value = EmergencyEvent(
            id = "sos-${System.currentTimeMillis()}",
            type = "Emergency SOS",
            date = "Just now",
            initiatedBy = initiator,
            status = "ACTIVE",
            location = "100 Feet Rd, Indiranagar"
        )
    }

    override suspend fun simulateAccident() {
        countdownJob?.cancel()
        _emergencyStatus.value = EmergencyStatus.COUNTDOWN
        _countdownRemaining.value = 10

        countdownJob = scope.launch {
            for (i in 10 downTo 1) {
                _countdownRemaining.value = i
                delay(1000)
            }
            // If countdown expires without user marking safe
            if (_emergencyStatus.value == EmergencyStatus.COUNTDOWN) {
                triggerSOS("Automatic Impact Engine")
            }
        }
    }

    override suspend fun markSafe() {
        countdownJob?.cancel()
        _emergencyStatus.value = EmergencyStatus.CANCELLED
        _activeEmergencyEvent.value = null
    }

    override suspend fun acknowledgeEmergency() {
        _emergencyStatus.value = EmergencyStatus.ACKNOWLEDGED
    }

    override suspend fun resolveEmergency() {
        countdownJob?.cancel()
        _emergencyStatus.value = EmergencyStatus.RESOLVED
        _activeEmergencyEvent.value = null
    }
}

class MockPlaceRepository : PlaceRepository {
    private val initialPlaces = listOf(
        Place(
            id = "place-home",
            name = "Home",
            icon = "⌂",
            address = "142 Palm Grove Ave, Indiranagar",
            latitude = 12.9716,
            longitude = 77.5946,
            radiusMeters = 150.0,
            membersInside = listOf("Rajesh", "Shiva")
        ),
        Place(
            id = "place-college",
            name = "College Campus",
            icon = "🎓",
            address = "National Institute of Tech, Block B",
            latitude = 12.9890,
            longitude = 77.5750,
            radiusMeters = 300.0,
            membersInside = listOf("Vikram")
        ),
        Place(
            id = "place-office",
            name = "Tech Office",
            icon = "💼",
            address = "Embassy Golf Links Business Park",
            latitude = 12.9550,
            longitude = 77.6480,
            radiusMeters = 200.0,
            membersInside = emptyList()
        ),
        Place(
            id = "place-gym",
            name = "FitPulse Gym",
            icon = "⚡",
            address = "12th Main, HAL 2nd Stage",
            latitude = 12.9680,
            longitude = 77.6350,
            radiusMeters = 100.0,
            membersInside = emptyList()
        )
    )

    private val _places = MutableStateFlow(initialPlaces)
    override val places: StateFlow<List<Place>> = _places.asStateFlow()

    override suspend fun addPlace(name: String, address: String, lat: Double, lng: Double, radius: Double): Place {
        val newPlace = Place(
            id = "place-${System.currentTimeMillis()}",
            name = name,
            icon = "📍",
            address = address,
            latitude = lat,
            longitude = lng,
            radiusMeters = radius
        )
        _places.value = _places.value + newPlace
        return newPlace
    }

    override suspend fun toggleGeofence(placeId: String, enabled: Boolean) {
        _places.value = _places.value.map {
            if (it.id == placeId) it.copy(geofenceEnabled = enabled) else it
        }
    }

    override suspend fun updatePlace(placeId: String, name: String, address: String, radius: Double, enabled: Boolean): Place {
        var updatedPlace: Place? = null
        _places.value = _places.value.map {
            if (it.id == placeId) {
                val p = it.copy(name = name, address = address, radiusMeters = radius, geofenceEnabled = enabled)
                updatedPlace = p
                p
            } else it
        }
        return updatedPlace ?: addPlace(name, address, 12.9716, 77.5946, radius)
    }

    override suspend fun deletePlace(placeId: String): Boolean {
        _places.value = _places.value.filter { it.id != placeId }
        return true
    }

    private var basePlaceLat = 12.9716
    private var basePlaceLng = 77.5946

    override fun updatePlacesAroundLocation(latitude: Double, longitude: Double) {
        val dLat = latitude - basePlaceLat
        val dLng = longitude - basePlaceLng
        basePlaceLat = latitude
        basePlaceLng = longitude

        _places.value = _places.value.map { place ->
            if (place.id == "place-home") {
                place.copy(
                    latitude = latitude,
                    longitude = longitude,
                    address = "Home · Current Location"
                )
            } else {
                place.copy(
                    latitude = place.latitude + dLat,
                    longitude = place.longitude + dLng
                )
            }
        }
    }
}

class MockNotificationRepository : NotificationRepository {
    private val initialNotifications = listOf(
        NotificationItem(
            id = "notif-1",
            title = "Possible Accident Detected",
            description = "Indiranagar 100ft Rd · Alert triggered",
            time = "12:42 PM",
            type = "accident",
            unread = true,
            targetDestination = "safety"
        ),
        NotificationItem(
            id = "notif-2",
            title = "Shiva arrived at Home",
            description = "Indiranagar Circle · Geofence entered",
            time = "6:42 PM",
            type = "place",
            unread = false,
            targetDestination = "places"
        ),
        NotificationItem(
            id = "notif-3",
            title = "Trip Completed",
            description = "College → Home · 12.4 km (Safety score 94)",
            time = "5:21 PM",
            type = "trip",
            unread = false,
            targetDestination = "driving"
        )
    )

    private val _notifications = MutableStateFlow(initialNotifications)
    override val notifications: StateFlow<List<NotificationItem>> = _notifications.asStateFlow()

    override suspend fun markAllAsRead() {
        _notifications.value = _notifications.value.map { it.copy(unread = false) }
    }

    override suspend fun markAsRead(id: String) {
        _notifications.value = _notifications.value.map {
            if (it.id == id) it.copy(unread = false) else it
        }
    }
}

class MockAuthRepository : AuthRepository {
    private val defaultUser = User(
        id = "usr-shiva",
        name = "Shiva Prasad",
        email = "shiva@loca.app",
        phone = "+91 98765 43210"
    )

    private val _currentUser = MutableStateFlow<User?>(null)
    override val currentUser: StateFlow<User?> = _currentUser.asStateFlow()

    private val _isAuthenticated = MutableStateFlow(false)
    override val isAuthenticated: StateFlow<Boolean> = _isAuthenticated.asStateFlow()

    override suspend fun login(email: String, password: String): Result<User> {
        delay(400)
        if (email.isBlank() || !email.contains("@")) {
            return Result.failure(IllegalArgumentException("Please enter a valid email address"))
        }
        if (password.length < 6) {
            return Result.failure(IllegalArgumentException("Password must be at least 6 characters"))
        }
        val user = defaultUser.copy(email = email.trim())
        _currentUser.value = user
        _isAuthenticated.value = true
        return Result.success(user)
    }

    override suspend fun signup(name: String, email: String, password: String): Result<User> {
        delay(500)
        if (name.isBlank()) {
            return Result.failure(IllegalArgumentException("Full name is required"))
        }
        if (email.isBlank() || !email.contains("@")) {
            return Result.failure(IllegalArgumentException("Please enter a valid email address"))
        }
        if (password.length < 6) {
            return Result.failure(IllegalArgumentException("Password must be at least 6 characters"))
        }
        val user = User(
            id = "usr-${System.currentTimeMillis()}",
            name = name.trim(),
            email = email.trim()
        )
        _currentUser.value = user
        _isAuthenticated.value = true
        return Result.success(user)
    }

    override suspend fun logout() {
        _currentUser.value = null
        _isAuthenticated.value = false
    }

    override suspend fun updateProfile(name: String): Result<User> {
        if (name.isBlank()) {
            return Result.failure(IllegalArgumentException("Name cannot be empty"))
        }
        val current = _currentUser.value ?: defaultUser
        val updated = current.copy(name = name.trim())
        _currentUser.value = updated
        return Result.success(updated)
    }
}

class MockTimelineRepository : TimelineRepository {
    private val _timelineEvents = MutableStateFlow<List<TimelineEvent>>(emptyList())
    override val timelineEvents: StateFlow<List<TimelineEvent>> = _timelineEvents.asStateFlow()
    override suspend fun refreshTimeline(circleId: String, userId: String?) {}
    override suspend fun recordEvent(circleId: String, eventType: String, title: String, description: String?, metadata: Map<String, Any?>) {}
    override fun clear() { _timelineEvents.value = emptyList() }
}

class MockImpactRepository : ImpactRepository {
    private val _isMonitoring = MutableStateFlow(true)
    override val isMonitoring: StateFlow<Boolean> = _isMonitoring.asStateFlow()

    private val _monitoringState = MutableStateFlow(com.loca.app.core.detection.ImpactMonitoringState.MONITORING)
    override val monitoringState: StateFlow<com.loca.app.core.detection.ImpactMonitoringState> = _monitoringState.asStateFlow()

    private val _capabilityReport = MutableStateFlow(
        com.loca.app.core.sensor.SensorCapabilityReport(
            deviceModel = "Pixel 8 Pro",
            androidVersion = 34,
            availableSensors = emptyList(),
            hasAccelerometer = true,
            hasLinearAcceleration = true,
            hasGyroscope = true,
            hasGravitySensor = true,
            hasRotationVector = true,
            hasSignificantMotion = true,
            hasBarometer = true,
            configuredSamplingRateHz = 50,
            actualSamplingRateHz = 50.1f,
            isDegraded = false
        )
    )
    override val capabilityReport: StateFlow<com.loca.app.core.sensor.SensorCapabilityReport> = _capabilityReport.asStateFlow()

    private val _recentImpactEvents = MutableStateFlow<List<com.loca.app.core.detection.ImpactEvent>>(emptyList())
    override val recentImpactEvents: StateFlow<List<com.loca.app.core.detection.ImpactEvent>> = _recentImpactEvents.asStateFlow()

    private val _activeSafetyCheckEvent = MutableStateFlow<com.loca.app.core.detection.ImpactEvent?>(null)
    override val activeSafetyCheckEvent: StateFlow<com.loca.app.core.detection.ImpactEvent?> = _activeSafetyCheckEvent.asStateFlow()

    private val _sensitivity = MutableStateFlow(AccidentSensitivity.BALANCED)
    override val sensitivity: StateFlow<AccidentSensitivity> = _sensitivity.asStateFlow()

    private val _liveSample = MutableStateFlow<com.loca.app.core.sensor.SensorSample?>(null)
    override val liveSample: StateFlow<com.loca.app.core.sensor.SensorSample?> = _liveSample.asStateFlow()

    private val _liveStats = MutableStateFlow(com.loca.app.core.sensor.PhoneImpactSensorEngine.LiveEngineStats())
    override val liveStats: StateFlow<com.loca.app.core.sensor.PhoneImpactSensorEngine.LiveEngineStats> = _liveStats.asStateFlow()

    override fun startMonitoring(): Boolean {
        _isMonitoring.value = true
        _monitoringState.value = com.loca.app.core.detection.ImpactMonitoringState.MONITORING
        return true
    }

    override fun stopMonitoring() {
        _isMonitoring.value = false
        _monitoringState.value = com.loca.app.core.detection.ImpactMonitoringState.DISABLED
    }

    override suspend fun setSensitivity(sensitivity: AccidentSensitivity) {
        _sensitivity.value = sensitivity
    }

    override suspend fun respondToEvent(eventId: String, response: com.loca.app.core.detection.UserSafetyResponse) {
        _activeSafetyCheckEvent.value = null
    }

    override suspend fun syncPendingEvents() {}

    override fun runDiagnosticReplay(
        scenarioName: String,
        samples: List<com.loca.app.core.sensor.SensorSample>
    ): com.loca.app.core.diagnostics.ImpactDiagnosticsManager.DiagnosticReplayReport {
        return com.loca.app.core.diagnostics.ImpactDiagnosticsManager().replaySampleSequence(scenarioName, samples)
    }

    override fun startRealSensorRecording() {}

    override fun stopAndEvaluateRealSensorRecording(): com.loca.app.core.sensor.PhoneImpactSensorEngine.RealSensorTestResult {
        return com.loca.app.core.sensor.PhoneImpactSensorEngine.RealSensorTestResult(
            samplesRecorded = 0,
            durationMs = 0L,
            peakAcceleration = 9.8f,
            detectedEvent = null,
            verdict = "INCONCLUSIVE: Mock repository does not capture hardware sensors"
        )
    }

    override suspend fun deleteEvent(eventId: String) {
        _recentImpactEvents.value = _recentImpactEvents.value.filterNot { it.id == eventId }
    }

    override suspend fun clearEventHistory() {
        _recentImpactEvents.value = emptyList()
    }

    override fun dismissActiveSafetyCheck() {
        _activeSafetyCheckEvent.value = null
    }

    override val alertAudioPlayer: com.loca.app.core.audio.AlertAudioPlayer = object : com.loca.app.core.audio.AlertAudioPlayer {
        private val _result = MutableStateFlow(
            com.loca.app.core.audio.AudioPlaybackResult(
                state = com.loca.app.core.audio.AudioPlaybackState.SUCCESS,
                message = "Mock test beep played successfully."
            )
        )
        override val lastPlaybackResult: StateFlow<com.loca.app.core.audio.AudioPlaybackResult> = _result.asStateFlow()
        override fun playAlertTone(isTest: Boolean): com.loca.app.core.audio.AudioPlaybackResult {
            val res = com.loca.app.core.audio.AudioPlaybackResult(
                state = com.loca.app.core.audio.AudioPlaybackState.SUCCESS,
                message = if (isTest) "Mock test beep played." else "Mock impact tone played.",
                playbackMethodUsed = "MOCK_PLAYER"
            )
            _result.value = res
            return res
        }

        private val _isAlarmActive = MutableStateFlow(false)
        override val isEmergencyAlarmActive: StateFlow<Boolean> = _isAlarmActive.asStateFlow()

        override fun startEmergencyAlarm(durationSec: Int, isTest: Boolean): com.loca.app.core.audio.AudioPlaybackResult {
            _isAlarmActive.value = true
            val res = com.loca.app.core.audio.AudioPlaybackResult(
                state = com.loca.app.core.audio.AudioPlaybackState.PLAYING,
                message = "Mock emergency alarm playing ($durationSec s).",
                playbackMethodUsed = "MOCK_PLAYER"
            )
            _result.value = res
            return res
        }

        override fun stopEmergencyAlarm() {
            _isAlarmActive.value = false
            _result.value = com.loca.app.core.audio.AudioPlaybackResult(
                state = com.loca.app.core.audio.AudioPlaybackState.IDLE,
                message = "Mock emergency alarm stopped."
            )
        }

        override fun stopPlayback() {
            stopEmergencyAlarm()
        }
        override fun getDiagnostics(): com.loca.app.core.audio.AudioDiagnosticsInfo {
            return com.loca.app.core.audio.AudioDiagnosticsInfo(
                ringerMode = "NORMAL",
                streamType = "STREAM_NOTIFICATION",
                currentVolume = 10,
                maxVolume = 15,
                isVolumeMuted = false,
                audioFocusGranted = true,
                isWiredHeadsetOn = false,
                isBluetoothA2dpOn = false,
                isSpeakerphoneOn = true,
                bundledResourceValid = true
            )
        }
    }

    override val alertVibrator: com.loca.app.core.audio.AlertVibrator = object : com.loca.app.core.audio.AlertVibrator {
        private var _vibrating = false
        override val isVibrating: Boolean get() = _vibrating
        override fun vibrateEmergencyAlarm() { _vibrating = true }
        override fun vibrateManualTest() { _vibrating = false }
        override fun cancelVibration() { _vibrating = false }
    }

    override fun playTestAlertBeep(): com.loca.app.core.audio.AudioPlaybackResult {
        return alertAudioPlayer.playAlertTone(isTest = true)
    }

    override fun clear() {
        _recentImpactEvents.value = emptyList()
        _activeSafetyCheckEvent.value = null
    }
}
