package com.loca.app.data.model

enum class ActivityState {
    STATIONARY,
    WALKING,
    RUNNING,
    CYCLING,
    DRIVING,
    UNKNOWN,
    EMERGENCY
}

enum class MotionState {
    STATIONARY,
    WALKING,
    RUNNING,
    CYCLING,
    DRIVING,
    VEHICLE,
    UNKNOWN
}

enum class EmergencyStatus {
    DETECTED,
    COUNTDOWN,
    CANCELLED,
    ACTIVE,
    ACKNOWLEDGED,
    RESOLVED
}

enum class AccidentSensitivity {
    CONSERVATIVE,
    BALANCED,
    SENSITIVE
}

enum class MapTypeOption {
    ROADMAP,
    SATELLITE,
    HYBRID,
    TERRAIN
}

enum class ServerConnectionState {
    CONNECTED,
    RECONNECTING,
    DISCONNECTED
}

enum class SharingState {
    SHARING,
    PAUSED,
    STOPPED,
    PERMISSION_REQUIRED
}

enum class LocationState {
    LIVE,
    STALE,
    OFFLINE,
    LOCATION_UNAVAILABLE,
    SHARING_PAUSED,
    UNKNOWN,
    @Deprecated("Use STALE")
    LAST_KNOWN
}

enum class TrackingMode(val intervalMs: Long, val displacementMeters: Float, val label: String) {
    HIGH_ACCURACY(5000L, 2.0f, "High Accuracy"),
    BALANCED(15000L, 10.0f, "Balanced"),
    BATTERY_SAVER(45000L, 30.0f, "Battery Saver")
}

data class LocationData(
    val latitude: Double,
    val longitude: Double,
    val accuracy: Float = 5.0f,
    val timestamp: Long = System.currentTimeMillis(),
    val speed: Float? = null,
    val bearing: Float? = null,
    val altitude: Double? = null,
    val battery: Int? = 100,
    val motionState: MotionState = MotionState.STATIONARY,
    val address: String = ""
)

data class Member(
    val id: String,
    val name: String,
    val initials: String,
    val phone: String = "",
    val email: String = "",
    val role: String = "MEMBER",
    val avatarUrl: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val battery: Int = 100,
    val batteryCharging: Boolean = false,
    val online: Boolean = false,
    val activity: ActivityState = ActivityState.STATIONARY,
    val speedKmh: Int = 0,
    val maxSpeedKmh: Int = 0,
    val avgSpeedKmh: Int = 0,
    val lastUpdatedText: String = "No location reported",
    val address: String = "",
    val isCurrentUser: Boolean = false,
    val isEmergency: Boolean = false,
    val locationState: LocationState = LocationState.OFFLINE,
    val accuracy: Float? = null,
    val bearing: Float? = null,
    val timestamp: Long? = null,
    val presenceTimestamp: Long? = null
) {
    val hasValidLocation: Boolean
        get() = latitude != null && longitude != null
}


data class Circle(
    val id: String,
    val name: String,
    val type: String,
    val membersCount: Int,
    val onlineCount: Int,
    val inviteCode: String,
    val memberIds: List<String> = emptyList(),
    val isOwner: Boolean = true
)

data class RoutePoint(
    val latitude: Double,
    val longitude: Double,
    val speedKmh: Int,
    val timeText: String,
    val eventLabel: String? = null
)

data class Trip(
    val id: String,
    val title: String,
    val isActive: Boolean = false,
    val startTime: String,
    val duration: String,
    val distance: String,
    val currentSpeedKmh: Int,
    val maxSpeedKmh: Int,
    val avgSpeedKmh: Int,
    val safetyScore: Int,
    val date: String,
    val routePoints: List<RoutePoint> = emptyList()
)

data class DrivingEvent(
    val id: String,
    val title: String,
    val location: String,
    val time: String,
    val deductionPoints: Int,
    val icon: String
)

data class Place(
    val id: String,
    val name: String,
    val icon: String,
    val address: String,
    val latitude: Double,
    val longitude: Double,
    val radiusMeters: Double,
    val membersInside: List<String> = emptyList(),
    val geofenceEnabled: Boolean = true,
    val arrivalAlert: Boolean = true,
    val departureAlert: Boolean = true
)

data class ScoreDeduction(
    val name: String,
    val points: Int,
    val occurrences: Int,
    val icon: String
)

data class Incident(
    val id: String,
    val title: String,
    val date: String,
    val confidence: String,
    val status: String,
    val description: String
)

data class EmergencyEvent(
    val id: String,
    val type: String,
    val date: String,
    val initiatedBy: String,
    val status: String,
    val location: String
)

data class SafetyScore(
    val score: Int = 92,
    val status: String = "Excellent",
    val deductions: List<ScoreDeduction> = emptyList(),
    val recentIncidents: List<Incident> = emptyList(),
    val emergencyHistory: List<EmergencyEvent> = emptyList()
)

enum class NotificationCategory(val label: String) {
    ALL("All"),
    EMERGENCY("SOS & Emergencies"),
    IMPACT("Impact Alerts"),
    MEMBER_ACTIVITY("Member Activity"),
    LOCATION_TRIP("Location & Trips"),
    SYSTEM("System & App")
}

enum class NotificationPriority {
    CRITICAL,
    HIGH,
    NORMAL,
    LOW
}

data class NotificationItem(
    val id: String,
    val title: String,
    val description: String,
    val time: String,
    val type: String, // emergency, accident, place, trip, etc.
    val unread: Boolean = false,
    val targetDestination: String = "home",
    val category: NotificationCategory = NotificationCategory.ALL,
    val priority: NotificationPriority = NotificationPriority.NORMAL,
    val circleId: String? = null,
    val actorUserId: String? = null,
    val actorUserName: String? = null,
    val affectedUserId: String? = null,
    val affectedUserName: String? = null,
    val deviceId: String? = null,
    val deviceName: String? = null,
    val eventId: String? = null,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val readAtMillis: Long? = null,
    val deliveryStatus: String = "DELIVERED",
    val metadata: Map<String, Any?> = emptyMap()
)

data class TimelineItem(
    val id: String,
    val time: String,
    val text: String,
    val type: String
)

data class User(
    val id: String,
    val name: String,
    val email: String,
    val phone: String? = null,
    val avatarUrl: String? = null,
    val memberId: String = "",
    val emergencyContactName: String? = null,
    val emergencyContactPhone: String? = null,
    val speedUnit: String = "kmh",
    val locationSharingEnabled: Boolean = true,
    val drivingAlertsEnabled: Boolean = true,
    val speedThresholdKmh: Float = 90.0f
)

data class CircleJoinCode(
    val id: String = "",
    val circleId: String = "",
    val code: String = "",
    val maxUses: Int? = null,
    val usesCount: Int = 0,
    val expiresAt: String? = null,
    val isActive: Boolean = true
)

data class CircleJoinRequest(
    val id: String,
    val circleId: String,
    val userId: String,
    val userName: String = "",
    val userEmail: String = "",
    val userMemberId: String = "",
    val requesterMemberId: String = "",
    val userAvatarUrl: String? = null,
    val status: String = "PENDING",
    val createdAt: String = ""
) {
    val displayMemberId: String
        get() = if (requesterMemberId.isNotBlank()) requesterMemberId else if (userMemberId.isNotBlank()) userMemberId else "LOC-••••-••••"
}

sealed class JoinCircleResult {
    data class Joined(val circle: Circle) : JoinCircleResult()
    data class Pending(val requestId: String, val circleName: String, val message: String) : JoinCircleResult()
    data class Error(val message: String) : JoinCircleResult()
}

data class DailyTrend(
    val day: String,
    val date: String,
    val trips: Int,
    val distanceKm: Float
)

data class WeeklyDriveReport(
    val status: String = "VALID",
    val weekOffset: Int = 0,
    val startDate: String = "",
    val endDate: String = "",
    val totalDistanceKm: Float = 0f,
    val totalDurationMinutes: Int = 0,
    val tripCount: Int = 0,
    val avgSpeedKmh: Float = 0f,
    val speedingCount: Int = 0,
    val harshAccelerationCount: Int = 0,
    val harshBrakingCount: Int = 0,
    val sharpTurnsCount: Int = 0,
    val safetyScore: Int? = null,
    val scoreTier: String? = null,
    val distractedDrivingAvailable: Boolean = false,
    val distractedDrivingStatus: String = "UNAVAILABLE",
    val distractedDrivingNote: String = "Distracted driving detection requires vehicle camera/telematics hardware. Standalone phone sensors cannot reliably detect distraction.",
    val distanceDeltaKm: Float = 0f,
    val tripsDelta: Int = 0,
    val scoreDelta: Int = 0,
    val trends: List<DailyTrend> = emptyList()
)

data class DrivingSafetyEventDetail(
    val id: String,
    val type: String, // SPEEDING, DISTRACTED, RAPID_ACCEL, HARD_BRAKING
    val title: String,
    val timestamp: String,
    val measuredValue: String,
    val thresholdText: String,
    val severity: String = "LOW",
    val location: String = "Recorded GPS Point"
)

data class TimelineEvent(
    val id: String,
    val circleId: String,
    val userId: String,
    val userName: String = "",
    val eventType: String,
    val title: String,
    val description: String? = null,
    val timestamp: String,
    val source: String = "OBSERVED",
    val metadata: Map<String, Any?> = emptyMap()
)

data class TrackingSession(
    val id: String,
    val userId: String,
    val startTime: String,
    val stopTime: String? = null,
    val finalState: String = "ACTIVE",
    val durationSeconds: Long = 0,
    val pausedDurationSeconds: Long = 0,
    val activeDurationSeconds: Long = 0,
    val endReason: String? = null
)

data class PlaceVisitItem(
    val id: String,
    val placeId: String,
    val placeName: String = "",
    val userId: String,
    val userName: String = "",
    val arrivalAt: String,
    val departureAt: String? = null,
    val durationSeconds: Long? = null,
    val visitStatus: String = "ACTIVE"
)


