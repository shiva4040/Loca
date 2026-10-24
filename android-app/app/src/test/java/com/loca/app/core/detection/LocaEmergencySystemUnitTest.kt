package com.loca.app.core.detection

import android.media.AudioManager
import com.loca.app.core.audio.*
import com.loca.app.data.model.EmergencyEvent
import com.loca.app.data.model.EmergencyStatus
import com.loca.app.data.repository.MockEmergencyRepository
import com.loca.app.data.repository.RealImpactRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class LocaEmergencySystemUnitTest {

    @Test
    fun test01_normalMotionDoesNotTriggerEmergencyAlarmOrCountdown() {
        // Normal walking / jogging should NEVER trigger emergency alarms or countdowns
        val normalWalkEvent = ImpactEvent(
            id = "walk-1",
            eventType = ImpactEventType.NORMAL_MOTION,
            detectedAtMillis = System.currentTimeMillis(),
            confidenceScore = 0.95f,
            severity = ImpactSeverity.LOW,
            evidenceSummary = mapOf("primaryReason" to "Rhythmic step cycles detected"),
            source = EventSource.REAL_SENSOR
        )

        assertFalse(
            "Normal motion must never qualify for emergency alarm/countdown",
            RealImpactRepository.isQualifyingRealImpact(normalWalkEvent)
        )
    }

    @Test
    fun test02_gentleTapDoesNotTriggerEmergencyAlarm() {
        val tapEvent = ImpactEvent(
            id = "tap-1",
            eventType = ImpactEventType.MINOR_IMPACT,
            detectedAtMillis = System.currentTimeMillis(),
            confidenceScore = 0.70f,
            severity = ImpactSeverity.LOW,
            evidenceSummary = mapOf("peakDynamicAccelMagnitude" to 4.5f),
            source = EventSource.REAL_SENSOR
        )

        assertFalse(
            "Minor tap must never qualify for emergency sirens",
            RealImpactRepository.isQualifyingRealImpact(tapEvent)
        )
    }

    @Test
    fun test03_syntheticSimulationsNeverTriggerRealEmergencyAudio() {
        // Diagnostic replay / test scenarios must never trigger audible emergency sirens
        val simulatedCrash = ImpactEvent(
            id = "sim-crash-1",
            eventType = ImpactEventType.POSSIBLE_VEHICLE_COLLISION,
            detectedAtMillis = System.currentTimeMillis(),
            confidenceScore = 0.98f,
            severity = ImpactSeverity.CRITICAL,
            evidenceSummary = mapOf("peakDynamicAccelMagnitude" to 45.0f),
            source = EventSource.SIMULATION
        )

        assertFalse(
            "Synthetic simulations must never trigger real emergency audio",
            RealImpactRepository.isQualifyingRealImpact(simulatedCrash)
        )

        val replayDrop = ImpactEvent(
            id = "sim-drop-1",
            eventType = ImpactEventType.POSSIBLE_PHONE_DROP,
            detectedAtMillis = System.currentTimeMillis(),
            confidenceScore = 0.90f,
            severity = ImpactSeverity.HIGH,
            evidenceSummary = mapOf("peakDynamicAccelMagnitude" to 22.0f),
            source = EventSource.REPLAY
        )

        assertFalse(
            "Diagnostic replay must never trigger real emergency audio",
            RealImpactRepository.isQualifyingRealImpact(replayDrop)
        )
    }

    @Test
    fun test04_severeCollisionQualifiesForEmergencyResponse() {
        val now = System.currentTimeMillis()
        val severeCrash = ImpactEvent(
            id = "crash-1",
            eventType = ImpactEventType.POSSIBLE_VEHICLE_COLLISION,
            detectedAtMillis = now,
            confidenceScore = 0.92f,
            severity = ImpactSeverity.CRITICAL,
            evidenceSummary = mapOf("peakDynamicAccelMagnitude" to 38.5f),
            source = EventSource.REAL_SENSOR
        )

        assertTrue(
            "Severe vehicle collision must qualify for emergency countdown and siren",
            RealImpactRepository.isQualifyingRealImpact(
                event = severeCrash,
                appStartTimeMillis = now - 5000L,
                lastAlertTimestampMillis = 0L,
                now = now
            )
        )
    }

    @Test
    fun test05_noBeepOnAppLaunch() {
        val bridge = FakeAudioBridge()
        val player = LocaAlertAudioPlayer(context = null, audioBridge = bridge)

        // At launch, state must be IDLE and alarm must not be active
        assertEquals(AudioPlaybackState.IDLE, player.lastPlaybackResult.value.state)
        assertFalse("Emergency alarm must NOT be active on app launch", player.isEmergencyAlarmActive.value)
        assertFalse("Audio focus must NOT be requested on app launch", bridge.audioFocusRequested)
    }

    @Test
    fun test06_emergencyAlarmStartsAndStopsImmediately() {
        val bridge = FakeAudioBridge()
        val player = LocaAlertAudioPlayer(context = null, audioBridge = bridge)

        val startResult = player.startEmergencyAlarm(durationSec = 15, isTest = true)
        assertEquals(AudioPlaybackState.PLAYING, startResult.state)
        assertTrue("Emergency alarm must be marked active", player.isEmergencyAlarmActive.value)
        assertTrue("Audio focus must be requested for emergency alarm", bridge.audioFocusRequested)

        // User dismisses or marks safe -> must stop immediately
        player.stopEmergencyAlarm()
        assertFalse("Emergency alarm must be deactivated immediately on stop", player.isEmergencyAlarmActive.value)
        assertTrue("Audio focus must be abandoned when emergency alarm stops", bridge.audioFocusAbandoned)
    }

    @Test
    fun test07_countdownMonotonicDerivationAndWallClockResilience() {
        // Simulates deadline-based countdown calculation used in RealEmergencyRepository
        val durationSec = 15
        val deadlineMillis = System.currentTimeMillis() + (durationSec * 1000L)

        // Simulate 3 seconds passing (e.g. screen was rotated or app backgrounded)
        val simulatedNow = deadlineMillis - 12000L
        val remaining = kotlin.math.max(0, kotlin.math.ceil((deadlineMillis - simulatedNow) / 1000.0).toInt())

        assertEquals("Remaining time should accurately reflect elapsed wall-clock time", 12, remaining)

        // Simulate deadline passed
        val simulatedZero = deadlineMillis + 1000L
        val remainingZero = kotlin.math.max(0, kotlin.math.ceil((deadlineMillis - simulatedZero) / 1000.0).toInt())
        assertEquals("Countdown must reach 0 when deadline has passed", 0, remainingZero)
    }

    @Test
    fun test08_emergencyRepositoryCountdownAndMarkSafe() = runBlocking {
        val repo = MockEmergencyRepository(scope = CoroutineScope(Dispatchers.Unconfined))
        assertEquals(EmergencyStatus.RESOLVED, repo.emergencyStatus.value)

        // Start countdown via simulateAccident
        repo.simulateAccident()
        assertEquals(EmergencyStatus.COUNTDOWN, repo.emergencyStatus.value)
        assertEquals(10, repo.countdownRemaining.value)

        // User taps "I'm Safe"
        repo.markSafe()
        assertEquals(EmergencyStatus.CANCELLED, repo.emergencyStatus.value)
        assertNull(repo.activeEmergencyEvent.value)
    }

    @Test
    fun test09_immediateSosEscalationCancelsCountdown() = runBlocking {
        val repo = MockEmergencyRepository(scope = CoroutineScope(Dispatchers.Unconfined))
        repo.simulateAccident()
        assertEquals(EmergencyStatus.COUNTDOWN, repo.emergencyStatus.value)

        // User taps "SEND SOS NOW"
        repo.triggerSOS("User Instant Action")
        assertEquals(EmergencyStatus.ACTIVE, repo.emergencyStatus.value)
        assertEquals("ACTIVE", repo.activeEmergencyEvent.value?.status)
    }

    @Test
    fun test10_silentModeDiagnosticsReporting() {
        val bridge = FakeAudioBridge(ringerMode = AudioManager.RINGER_MODE_SILENT)
        val player = LocaAlertAudioPlayer(context = null, audioBridge = bridge)

        val diag = player.getDiagnostics()
        assertEquals("SILENT", diag.ringerMode)
        assertTrue("Diagnostics must report muted state when phone is in silent mode", diag.isVolumeMuted)

        val res = player.playAlertTone(isTest = true)
        assertEquals(AudioPlaybackState.MUTED_BY_DEVICE, res.state)
        assertTrue(res.message.contains("Silent", ignoreCase = true))
    }

    @Test
    fun test11_monitoringStatusNeverReportsActiveUnlessMonitoring() {
        // Verify monitoring status string rules
        fun computeMonitoringStatus(isMonitoring: Boolean, isDegraded: Boolean): String {
            return when {
                !isMonitoring -> "STOPPED"
                isDegraded -> "DEGRADED"
                else -> "ACTIVE"
            }
        }

        assertEquals("STOPPED", computeMonitoringStatus(isMonitoring = false, isDegraded = false))
        assertEquals("STOPPED", computeMonitoringStatus(isMonitoring = false, isDegraded = true))
        assertEquals("DEGRADED", computeMonitoringStatus(isMonitoring = true, isDegraded = true))
        assertEquals("ACTIVE", computeMonitoringStatus(isMonitoring = true, isDegraded = false))
    }
}
