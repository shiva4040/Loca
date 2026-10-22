package com.loca.app.core.detection

import com.loca.app.core.sensor.DeviceMotionContext

/**
 * Phase 6 - Stage 5: Context Analyzer.
 * Integrates GPS velocity, location accuracy, trip telemetry, and activity state.
 * Never treats a noisy or inaccurate GPS jump as ground truth collision evidence.
 */
class ImpactContextAnalyzer {

    data class ContextAssessment(
        val isVehicleContextConfirmed: Boolean,
        val isPersonalMotionContext: Boolean,
        val isStationaryContext: Boolean,
        val speedDecelerationKmh: Float,
        val isGpsReliable: Boolean,
        val contextWeight: Float,
        val explanation: String
    )

    fun analyzeContext(
        features: ExtractedImpactFeatures,
        motionContext: DeviceMotionContext
    ): ContextAssessment {
        val accuracy = motionContext.locationAccuracyMeters
        val speed = motionContext.speedKmh
        val isTrip = motionContext.isTripActive
        val isGpsReliable = !motionContext.isLocationStale && accuracy <= 35f

        // High deceleration check: vehicle travel with abrupt stop
        val deceleration = if (features.peakDynamicAccelMagnitude >= 16f && features.postEventStationary && speed > 20f && isGpsReliable) {
            speed
        } else {
            0f
        }

        val isVehicle = isTrip || (speed > 25f && isGpsReliable)
        val isPersonal = speed in 2.0f..18.0f && !isTrip
        val isStationary = speed < 1.8f && !isTrip

        val explanation = when {
            isVehicle && deceleration > 25f -> {
                "Active vehicle context verified with abrupt deceleration from ${speed.toInt()} km/h to standstill."
            }
            isVehicle -> {
                "Vehicle travel context active at ${speed.toInt()} km/h (Trip: $isTrip, GPS Accuracy: ±${accuracy.toInt()}m)."
            }
            !isGpsReliable && speed > 20f -> {
                "Speed indicated ${speed.toInt()} km/h but GPS accuracy is poor (±${accuracy.toInt()}m); GPS context discounted."
            }
            isPersonal -> {
                "Personal movement context (walking/running at ${speed.toInt()} km/h)."
            }
            isStationary -> {
                "Device was stationary prior to impulse."
            }
            else -> {
                "Movement context indeterminate (Accuracy: ±${accuracy.toInt()}m)."
            }
        }

        val contextWeight = when {
            isVehicle && isGpsReliable -> 0.9f
            isVehicle && !isGpsReliable -> 0.35f
            isPersonal -> 0.75f
            isStationary -> 0.85f
            else -> 0.4f
        }

        return ContextAssessment(
            isVehicleContextConfirmed = isVehicle && isGpsReliable,
            isPersonalMotionContext = isPersonal,
            isStationaryContext = isStationary,
            speedDecelerationKmh = deceleration,
            isGpsReliable = isGpsReliable,
            contextWeight = contextWeight,
            explanation = explanation
        )
    }
}
