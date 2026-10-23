package com.loca.app.core.detection

/**
 * Phase 1: Explicit Event Taxonomy for Phone Impacts, Drops, Crashes and Damage.
 * Differentiates drops, table impacts, repeated impulses, vehicle collisions, and personal falls.
 */
enum class ImpactEventType(val label: String, val description: String) {
    NORMAL_MOTION("Normal Motion", "Ordinary carrying, walking, running, or gentle placement."),
    MINOR_IMPACT("Minor Impact", "Sudden mechanical impulse without free-fall or collision context (e.g., gentle placement, light taps, small bumps)."),
    MODERATE_IMPACT("Moderate Impact", "Stronger bump or mechanical shock that does not meet validated emergency criteria."),
    HIGH_IMPACT("High Impact", "Validated high-energy mechanical impact meeting emergency criteria."),
    SEVERE_IMPACT("Severe Impact", "Validated catastrophic or severe kinetic impact requiring immediate emergency flow."),
    STRONG_IMPACT("Strong Impact", "Heavy physical shock or hard desk knock without free-fall or vehicle context."),
    POSSIBLE_PHONE_DROP("Possible Phone Drop", "Free-fall condition or tumble followed by mechanical impact impulse."),
    POSSIBLE_DEVICE_DAMAGE("Possible Device Damage", "Significant physical impact combined with user damage report or corroborated hardware state."),
    POSSIBLE_SEVERE_IMPACT("Possible Severe Impact", "Extreme kinetic impulse indicating potential severe shock or structural damage."),
    POSSIBLE_VEHICLE_COLLISION("Possible Vehicle Collision", "Severe mechanical impact corroborated by trip state, speed deceleration, and post-event rest."),
    POSSIBLE_FALL("Possible Fall", "Sudden orientation change and impact consistent with personal fall evidence, labeled cautiously."),
    HARD_BRAKING("Hard Braking", "Sudden vehicle deceleration without physical impact spike."),
    INDETERMINATE("Indeterminate", "Uncertain event due to noisy or incomplete sensor evidence; user check recommended.");

    val isHighOrSevere: Boolean
        get() = this in setOf(
            HIGH_IMPACT,
            SEVERE_IMPACT,
            POSSIBLE_SEVERE_IMPACT,
            POSSIBLE_VEHICLE_COLLISION
        )
}

enum class EventSource {
    REAL_SENSOR,
    SIMULATION,
    REPLAY
}

enum class ImpactSeverity(val label: String) {
    LOW("Low"),
    MODERATE("Moderate"),
    HIGH("High"),
    CRITICAL("Critical");

    val isEmergencyWarranted: Boolean get() = this == HIGH || this == CRITICAL
}

enum class ConfidenceKind {
    HEURISTIC,
    RULE_BASED,
    CALIBRATED_ML
}

enum class UserSafetyResponse {
    PENDING,
    USER_SAFE,
    NO_DAMAGE,
    PHONE_DAMAGED,
    NEED_HELP,
    DISMISSED,
    TIMEOUT
}

enum class ImpactEscalationStatus {
    NONE,
    COUNTDOWN,
    ALERT_SENT,
    CANCELLED,
    RESOLVED
}

data class ImpactEvent(
    val id: String,
    val eventType: ImpactEventType,
    val detectedAtMillis: Long,
    val confidenceScore: Float, // 0.0 to 1.0 (heuristic unless calibrated)
    val confidenceKind: ConfidenceKind = ConfidenceKind.HEURISTIC,
    val severity: ImpactSeverity,
    val evidenceSummary: Map<String, Any?>,
    val userResponse: UserSafetyResponse = UserSafetyResponse.PENDING,
    val escalationStatus: ImpactEscalationStatus = ImpactEscalationStatus.NONE,
    val source: EventSource = EventSource.REAL_SENSOR,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val locationAccuracyM: Float? = null,
    val locationTimestampMillis: Long? = null,
    val isSynced: Boolean = false,
    val syncError: String? = null,
    val circleId: String? = null,
    val detectedByUserId: String? = null,
    val detectedByUserName: String? = null,
    val detectedByDeviceId: String? = null,
    val detectedByDeviceName: String? = null,
    val affectedUserId: String? = null,
    val affectedUserName: String? = null
)

val ImpactEvent.timestamp: Long get() = detectedAtMillis
val ImpactEvent.peakAcceleration: Float get() = (evidenceSummary["peakDynamicAccelMagnitude"] as? Number)?.toFloat() ?: (evidenceSummary["peakRawMagnitude"] as? Number)?.toFloat() ?: 0f
val ImpactEvent.primaryReason: String get() = (evidenceSummary["primaryReason"] as? String) ?: eventType.description
