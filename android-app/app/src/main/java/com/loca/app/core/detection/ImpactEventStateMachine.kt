package com.loca.app.core.detection

import android.util.Log

enum class ImpactMonitoringState {
    DISABLED,
    INITIALIZING,
    MONITORING,
    CANDIDATE_DETECTED,
    ANALYZING,
    EVENT_CLASSIFIED,
    AWAITING_USER_RESPONSE,
    COUNTDOWN_ACTIVE,
    ALERT_SENT,
    USER_CONFIRMED_SAFE,
    CANCELLED,
    RECOVERY,
    DEGRADED
}

/**
 * Phase 9: Deterministic State Machine for Impact Detection Lifecycle.
 * Enforces legal state transitions, idempotency, and persistence hooks.
 */
class ImpactEventStateMachine(
    private val onStateChanged: (oldState: ImpactMonitoringState, newState: ImpactMonitoringState) -> Unit = { _, _ -> }
) {
    companion object {
        private const val TAG = "ImpactStateMachine"
    }

    private var currentState: ImpactMonitoringState = ImpactMonitoringState.DISABLED
    private var currentEventId: String? = null

    val state: ImpactMonitoringState
        get() = currentState

    val activeEventId: String?
        get() = currentEventId

    private val legalTransitions: Map<ImpactMonitoringState, Set<ImpactMonitoringState>> = mapOf(
        ImpactMonitoringState.DISABLED to setOf(ImpactMonitoringState.INITIALIZING, ImpactMonitoringState.MONITORING, ImpactMonitoringState.DEGRADED),
        ImpactMonitoringState.INITIALIZING to setOf(ImpactMonitoringState.MONITORING, ImpactMonitoringState.DEGRADED, ImpactMonitoringState.DISABLED),
        ImpactMonitoringState.DEGRADED to setOf(ImpactMonitoringState.INITIALIZING, ImpactMonitoringState.MONITORING, ImpactMonitoringState.DISABLED, ImpactMonitoringState.CANDIDATE_DETECTED),
        ImpactMonitoringState.MONITORING to setOf(ImpactMonitoringState.CANDIDATE_DETECTED, ImpactMonitoringState.DISABLED, ImpactMonitoringState.DEGRADED),
        ImpactMonitoringState.CANDIDATE_DETECTED to setOf(ImpactMonitoringState.ANALYZING, ImpactMonitoringState.MONITORING, ImpactMonitoringState.DEGRADED),
        ImpactMonitoringState.ANALYZING to setOf(ImpactMonitoringState.EVENT_CLASSIFIED, ImpactMonitoringState.MONITORING, ImpactMonitoringState.DEGRADED),
        ImpactMonitoringState.EVENT_CLASSIFIED to setOf(
            ImpactMonitoringState.AWAITING_USER_RESPONSE,
            ImpactMonitoringState.COUNTDOWN_ACTIVE,
            ImpactMonitoringState.MONITORING,
            ImpactMonitoringState.DEGRADED,
            ImpactMonitoringState.RECOVERY
        ),
        ImpactMonitoringState.AWAITING_USER_RESPONSE to setOf(
            ImpactMonitoringState.USER_CONFIRMED_SAFE,
            ImpactMonitoringState.CANCELLED,
            ImpactMonitoringState.RECOVERY,
            ImpactMonitoringState.MONITORING,
            ImpactMonitoringState.DEGRADED
        ),
        ImpactMonitoringState.COUNTDOWN_ACTIVE to setOf(
            ImpactMonitoringState.USER_CONFIRMED_SAFE,
            ImpactMonitoringState.CANCELLED,
            ImpactMonitoringState.ALERT_SENT,
            ImpactMonitoringState.RECOVERY,
            ImpactMonitoringState.MONITORING,
            ImpactMonitoringState.DEGRADED
        ),
        ImpactMonitoringState.ALERT_SENT to setOf(
            ImpactMonitoringState.USER_CONFIRMED_SAFE,
            ImpactMonitoringState.CANCELLED,
            ImpactMonitoringState.RECOVERY,
            ImpactMonitoringState.MONITORING,
            ImpactMonitoringState.DEGRADED
        ),
        ImpactMonitoringState.USER_CONFIRMED_SAFE to setOf(ImpactMonitoringState.RECOVERY, ImpactMonitoringState.MONITORING, ImpactMonitoringState.DEGRADED),
        ImpactMonitoringState.CANCELLED to setOf(ImpactMonitoringState.RECOVERY, ImpactMonitoringState.MONITORING, ImpactMonitoringState.DEGRADED),
        ImpactMonitoringState.RECOVERY to setOf(ImpactMonitoringState.MONITORING, ImpactMonitoringState.DEGRADED, ImpactMonitoringState.DISABLED)
    )

    @Synchronized
    fun transitionTo(newState: ImpactMonitoringState, eventId: String? = null): Boolean {
        if (currentState == newState) {
            return true // Idempotent same-state
        }

        val allowedNext = legalTransitions[currentState] ?: emptySet()
        if (!allowedNext.contains(newState)) {
            safeLog { Log.w(TAG, "Illegal state transition attempted: $currentState -> $newState") }
            return false
        }

        val oldState = currentState
        currentState = newState
        if (eventId != null) {
            currentEventId = eventId
        } else if (newState == ImpactMonitoringState.MONITORING || newState == ImpactMonitoringState.DISABLED) {
            currentEventId = null
        }

        safeLog { Log.i(TAG, "State transition: $oldState -> $newState (Event: $currentEventId)") }
        onStateChanged(oldState, newState)
        return true
    }

    private fun safeLog(action: () -> Unit) {
        try {
            action()
        } catch (_: Throwable) {}
    }

    fun reset() {
        currentState = ImpactMonitoringState.DISABLED
        currentEventId = null
    }
}
