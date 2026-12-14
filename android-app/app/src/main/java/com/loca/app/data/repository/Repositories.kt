package com.loca.app.data.repository

import com.loca.app.data.model.*
import kotlinx.coroutines.flow.StateFlow

interface LocationRepository {
    val currentLocation: StateFlow<LocationData?>
    suspend fun checkIn(): Boolean
    fun updateLocation(
        latitude: Double,
        longitude: Double,
        accuracy: Float? = null,
        speed: Float? = null,
        bearing: Float? = null,
        altitude: Double? = null,
        battery: Int? = null,
        motionState: MotionState = MotionState.STATIONARY,
        address: String? = null
    ) {}
}

interface MemberRepository {
    fun getMembersFlow(circleId: String): StateFlow<List<Member>>
    suspend fun getMemberById(memberId: String): Member?
    fun updateMemberLocation(
        memberId: String,
        latitude: Double,
        longitude: Double,
        accuracy: Float? = null,
        speedKmh: Int? = null,
        bearing: Float? = null,
        battery: Int? = null,
        activity: ActivityState? = null,
        timestamp: Long = System.currentTimeMillis(),
        address: String? = null
    ) {}
    fun updateMemberLocationState(memberId: String, state: com.loca.app.data.model.LocationState) {}
    fun updateMemberPresence(memberId: String, online: Boolean, onlineState: String? = null, presenceTimestamp: Long = System.currentTimeMillis()) {}
    fun syncCircleMembers(circleId: String, members: List<Member>) {}
    suspend fun fetchCircleMembers(circleId: String) {}
    suspend fun removeMember(circleId: String, memberId: String): Boolean = true
    fun clear() {}
}

interface CircleRepository {
    val circles: StateFlow<List<Circle>>
    val currentCircle: StateFlow<Circle>
    suspend fun refreshCircles() {}
    suspend fun selectCircle(circleId: String)
    suspend fun createCircle(name: String): Circle
    suspend fun joinCircle(inviteCode: String): Circle?
    suspend fun submitJoinCode(code: String): JoinCircleResult = JoinCircleResult.Error("Not supported")
    suspend fun getActiveJoinCode(circleId: String): CircleJoinCode? = null
    suspend fun regenerateJoinCode(circleId: String, expiresInDays: Int? = null, maxUses: Int? = null): CircleJoinCode? = null
    suspend fun revokeJoinCode(circleId: String): Boolean = false
    suspend fun getJoinRequests(circleId: String): List<CircleJoinRequest> = emptyList()
    suspend fun approveJoinRequest(circleId: String, requestId: String): Boolean = false
    suspend fun rejectJoinRequest(circleId: String, requestId: String): Boolean = false
    suspend fun getMyPendingRequests(): List<CircleJoinRequest> = emptyList()
    suspend fun updateCircle(circleId: String, name: String): Circle
    suspend fun deleteCircle(circleId: String): Boolean
    suspend fun leaveCircle(circleId: String): Boolean
}

interface TripRepository {
    val activeTrip: StateFlow<Trip?>
    val tripHistory: StateFlow<List<Trip>>
    suspend fun getTripById(tripId: String): Trip?
    suspend fun refreshTrips(circleId: String = "", userId: String = "") {}
    suspend fun getWeeklyReport(circleId: String = "", weekOffset: Int = 0, userId: String = ""): WeeklyDriveReport? = null
    suspend fun getTripsForDate(circleId: String = "", dateIso: String = "", userId: String = ""): List<Trip> = emptyList()
    suspend fun getDrivingEvents(circleId: String = "", from: String? = null, to: String? = null, type: String? = null, userId: String = ""): List<DrivingSafetyEventDetail> = emptyList()
    fun clear() {}
}

interface SafetyRepository {
    val safetyScore: StateFlow<SafetyScore>
    val accidentProtectionActive: StateFlow<Boolean>
    val sensitivity: StateFlow<AccidentSensitivity>
    val sosCountdownDuration: StateFlow<Int>
    suspend fun setAccidentProtection(enabled: Boolean)
    suspend fun setSensitivity(sensitivity: AccidentSensitivity)
    suspend fun setSosCountdownDuration(seconds: Int)
    suspend fun refreshSafetyScore(circleId: String = "") {}
    fun clear() {}
}

interface EmergencyRepository {
    val emergencyStatus: StateFlow<EmergencyStatus>
    val activeEmergencyEvent: StateFlow<EmergencyEvent?>
    val countdownRemaining: StateFlow<Int>
    val sosDeliveryStatus: StateFlow<String> get() = kotlinx.coroutines.flow.MutableStateFlow("IDLE")
    suspend fun triggerSOS(initiator: String = "Shiva")
    suspend fun simulateAccident()
    suspend fun startAccidentCountdown(
        event: com.loca.app.core.detection.ImpactEvent? = null,
        durationSec: Int = 15
    ) {}
    suspend fun markSafe()
    suspend fun acknowledgeEmergency()
    suspend fun resolveEmergency()
    fun clear() {}
}

interface PlaceRepository {
    val places: StateFlow<List<Place>>
    suspend fun addPlace(name: String, address: String, lat: Double, lng: Double, radius: Double): Place
    suspend fun createBubble(name: String, lat: Double, lng: Double, radius: Double): Place = addPlace(name, "Map Bubble Zone", lat, lng, radius)
    suspend fun updatePlace(placeId: String, name: String, address: String, radius: Double, enabled: Boolean): Place
    suspend fun deletePlace(placeId: String): Boolean
    suspend fun toggleGeofence(placeId: String, enabled: Boolean)
    fun updatePlacesAroundLocation(latitude: Double, longitude: Double) {}
    suspend fun refreshPlaces(circleId: String = "") {}
    suspend fun getPlaceVisits(placeId: String, circleId: String = ""): List<PlaceVisitItem> = emptyList()
    fun clear() {}
}

interface TimelineRepository {
    val timelineEvents: StateFlow<List<TimelineEvent>>
    suspend fun refreshTimeline(circleId: String = "", userId: String? = null)
    suspend fun recordEvent(circleId: String, eventType: String, title: String, description: String? = null, metadata: Map<String, Any?> = emptyMap())
    fun clear() {}
}

interface NotificationRepository {
    val notifications: StateFlow<List<NotificationItem>>
    suspend fun markAllAsRead()
    suspend fun markAsRead(id: String)
    suspend fun dismissNotification(id: String) {}
    suspend fun refreshNotifications() {}
    fun clear() {}
}

interface AuthRepository {
    val currentUser: StateFlow<User?>
    val isAuthenticated: StateFlow<Boolean>
    suspend fun login(email: String, password: String): Result<User>
    suspend fun loginWithGoogle(idToken: String): Result<User> =
        Result.failure(UnsupportedOperationException("Google sign-in not configured"))
    suspend fun signup(name: String, email: String, password: String): Result<User>
    suspend fun requestPasswordReset(email: String): Result<String> =
        Result.failure(UnsupportedOperationException("Password reset not configured"))
    suspend fun resetPassword(email: String, otp: String, newPassword: String): Result<Unit> =
        Result.failure(UnsupportedOperationException("Password reset not configured"))
    suspend fun logout()
    suspend fun updateProfile(name: String): Result<User>
    suspend fun updateProfileFull(
        name: String,
        phone: String? = null,
        emergencyContactName: String? = null,
        emergencyContactPhone: String? = null,
        speedUnit: String? = null,
        speedThresholdKmh: Float? = null,
        locationSharingEnabled: Boolean? = null,
        drivingAlertsEnabled: Boolean? = null
    ): Result<User> = updateProfile(name)
    fun onSessionExpired(reason: String) {}
}

