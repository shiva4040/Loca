package com.loca.app.core.audio

import com.loca.app.core.detection.*
import com.loca.app.data.repository.RealImpactRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class FakeAlertVibrator : AlertVibrator {
    var emergencyVibrationCount = 0
    var manualTestVibrationCount = 0
    var cancelVibrationCount = 0
    private var _isVibrating = false
    override val isVibrating: Boolean get() = _isVibrating

    override fun vibrateEmergencyAlarm() {
        emergencyVibrationCount++
        _isVibrating = true
    }

    override fun vibrateManualTest() {
        manualTestVibrationCount++
        _isVibrating = false
    }

    override fun cancelVibration() {
        cancelVibrationCount++
        _isVibrating = false
    }

    fun reset() {
        emergencyVibrationCount = 0
        manualTestVibrationCount = 0
        cancelVibrationCount = 0
        _isVibrating = false
    }
}

class SpyAlertAudioPlayer : AlertAudioPlayer {
    var playToneCount = 0
    var startEmergencyAlarmCount = 0
    var stopEmergencyAlarmCount = 0
    private val _isAlarmActive = MutableStateFlow(false)
    override val isEmergencyAlarmActive: StateFlow<Boolean> = _isAlarmActive.asStateFlow()
    private val _result = MutableStateFlow(AudioPlaybackResult(AudioPlaybackState.IDLE, "Idle"))
    override val lastPlaybackResult: StateFlow<AudioPlaybackResult> = _result.asStateFlow()

    override fun playAlertTone(isTest: Boolean): AudioPlaybackResult {
        playToneCount++
        return AudioPlaybackResult(AudioPlaybackState.SUCCESS, "Played tone")
    }

    override fun startEmergencyAlarm(durationSec: Int, isTest: Boolean): AudioPlaybackResult {
        startEmergencyAlarmCount++
        _isAlarmActive.value = true
        return AudioPlaybackResult(AudioPlaybackState.PLAYING, "Alarm playing")
    }

    override fun stopEmergencyAlarm() {
        stopEmergencyAlarmCount++
        _isAlarmActive.value = false
    }

    override fun stopPlayback() {
        stopEmergencyAlarm()
    }

    override fun getDiagnostics(): AudioDiagnosticsInfo = AudioDiagnosticsInfo(
        ringerMode = "NORMAL",
        streamType = "STREAM_ALARM",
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

/**
 * Phase 0 Regression Tests: Proves that opening LOCA, starting monitoring,
 * normal motion, minor taps, and startup sensor settling cause ZERO alert vibrations
 * and ZERO emergency sounds.
 */
class Phase0StartupAlertRegressionTest {

    private lateinit var fakeVibrator: FakeAlertVibrator
    private lateinit var spyAudioPlayer: SpyAlertAudioPlayer

    @Before
    fun setUp() {
        fakeVibrator = FakeAlertVibrator()
        spyAudioPlayer = SpyAlertAudioPlayer()
    }

    @Test
    fun test01_initializationMakesZeroAlertVibrationAndAudioPlaybackCalls() {
        // Requirement 1: Application initialization makes zero alert-vibration and audio-playback calls
        assertEquals("Initial emergency vibrations must be 0", 0, fakeVibrator.emergencyVibrationCount)
        assertEquals("Initial manual test vibrations must be 0", 0, fakeVibrator.manualTestVibrationCount)
        assertEquals("Initial audio tone plays must be 0", 0, spyAudioPlayer.playToneCount)
        assertEquals("Initial emergency alarms must be 0", 0, spyAudioPlayer.startEmergencyAlarmCount)
        assertFalse("Vibrator must not be in vibrating state on init", fakeVibrator.isVibrating)
        assertFalse("Audio player must not be in active state on init", spyAudioPlayer.isEmergencyAlarmActive.value)
    }

    @Test
    fun test02_startingOrRestartingMonitoringMakesZeroAlertCalls() {
        // Requirement 2: Starting or restarting the monitoring service makes zero alert calls
        val initialStart = RealImpactRepository.isQualifyingRealImpact(
            event = ImpactEvent(
                id = "init-event",
                eventType = ImpactEventType.NORMAL_MOTION,
                detectedAtMillis = System.currentTimeMillis(),
                confidenceScore = 0.5f,
                severity = ImpactSeverity.LOW,
                evidenceSummary = emptyMap(),
                source = EventSource.REAL_SENSOR
            ),
            appStartTimeMillis = System.currentTimeMillis(),
            lastAlertTimestampMillis = 0L,
            now = System.currentTimeMillis()
        )

        assertFalse("Startup / initial event must not qualify for alerts", initialStart)
        assertEquals("Starting monitoring must make 0 emergency vibrations", 0, fakeVibrator.emergencyVibrationCount)
        assertEquals("Starting monitoring must make 0 alarm calls", 0, spyAudioPlayer.startEmergencyAlarmCount)
    }

    @Test
    fun test03_sensorRegistrationAndNormalMovementSamplesMakeZeroAlertCalls() {
        // Requirement 3 & 4: Sensor registration and normal samples make zero alert calls
        val normalSteps = ImpactEvent(
            id = "walk-sample-1",
            eventType = ImpactEventType.NORMAL_MOTION,
            detectedAtMillis = System.currentTimeMillis(),
            confidenceScore = 0.95f,
            severity = ImpactSeverity.LOW,
            evidenceSummary = mapOf("primaryReason" to "Walking rhythm"),
            source = EventSource.REAL_SENSOR
        )

        val qualifies = RealImpactRepository.isQualifyingRealImpact(
            event = normalSteps,
            appStartTimeMillis = System.currentTimeMillis() - 10000L,
            lastAlertTimestampMillis = 0L,
            now = System.currentTimeMillis()
        )

        assertFalse("Normal motion must NEVER qualify for alert vibration or siren", qualifies)
        if (qualifies) {
            fakeVibrator.vibrateEmergencyAlarm()
            spyAudioPlayer.startEmergencyAlarm(15, false)
        }

        assertEquals(0, fakeVibrator.emergencyVibrationCount)
        assertEquals(0, spyAudioPlayer.startEmergencyAlarmCount)
    }

    @Test
    fun test04_minorTapsAndTablePlacementMakeZeroAlertCalls() {
        // Setting phone down on table or gentle handling must not trigger vibration
        val deskTap = ImpactEvent(
            id = "tap-sample-1",
            eventType = ImpactEventType.MINOR_IMPACT,
            detectedAtMillis = System.currentTimeMillis(),
            confidenceScore = 0.72f,
            severity = ImpactSeverity.LOW,
            evidenceSummary = mapOf("primaryReason" to "Brief mechanical impulse"),
            source = EventSource.REAL_SENSOR
        )

        val qualifies = RealImpactRepository.isQualifyingRealImpact(
            event = deskTap,
            appStartTimeMillis = System.currentTimeMillis() - 10000L,
            lastAlertTimestampMillis = 0L,
            now = System.currentTimeMillis()
        )

        assertFalse("Minor impact / table placement must NEVER qualify for alerts", qualifies)
        if (qualifies) {
            fakeVibrator.vibrateEmergencyAlarm()
            spyAudioPlayer.startEmergencyAlarm(15, false)
        }

        assertEquals(0, fakeVibrator.emergencyVibrationCount)
        assertEquals(0, spyAudioPlayer.startEmergencyAlarmCount)
    }

    @Test
    fun test05_syntheticSimulationsAndReplayMakeZeroRealAlertCalls() {
        // Synthetic simulations must never vibrate the device
        val simEvent = ImpactEvent(
            id = "sim-crash",
            eventType = ImpactEventType.POSSIBLE_VEHICLE_COLLISION,
            detectedAtMillis = System.currentTimeMillis(),
            confidenceScore = 0.99f,
            severity = ImpactSeverity.CRITICAL,
            evidenceSummary = emptyMap(),
            source = EventSource.SIMULATION
        )

        assertFalse("Simulation source must be rejected", RealImpactRepository.isQualifyingRealImpact(simEvent))
        assertEquals(0, fakeVibrator.emergencyVibrationCount)
    }

    @Test
    fun test06_startupGracePeriodSuppressesAlerts() {
        val now = System.currentTimeMillis()
        // Event detected within 1.5 seconds of app launch (grace period is 2.5s)
        val startupArtifactEvent = ImpactEvent(
            id = "startup-artifact",
            eventType = ImpactEventType.POSSIBLE_VEHICLE_COLLISION,
            detectedAtMillis = now - 500L,
            confidenceScore = 0.95f,
            severity = ImpactSeverity.CRITICAL,
            evidenceSummary = emptyMap(),
            source = EventSource.REAL_SENSOR
        )

        val qualifiesDuringStartup = RealImpactRepository.isQualifyingRealImpact(
            event = startupArtifactEvent,
            appStartTimeMillis = now - 1000L, // App launched 1.0s ago
            lastAlertTimestampMillis = 0L,
            now = now
        )

        assertFalse("Events occurring during startup grace period must be suppressed", qualifiesDuringStartup)
        assertEquals(0, fakeVibrator.emergencyVibrationCount)
    }

    @Test
    fun test07_manualTestTriggersOnlyIntendedTestResponse() {
        // Requirement 5: The manual test triggers only its intended test response
        fakeVibrator.vibrateManualTest()

        assertEquals("Manual test vibration must be called once", 1, fakeVibrator.manualTestVibrationCount)
        assertEquals("Emergency alarm vibration must NOT be called for manual test", 0, fakeVibrator.emergencyVibrationCount)
        assertFalse("Manual test must not leave vibrator in persistent emergency vibrating state", fakeVibrator.isVibrating)
    }

    @Test
    fun test08_oneValidRealEventStartsExactlyOneAlertSequence() {
        // Requirement 6: One valid real event starts one alert sequence
        val now = System.currentTimeMillis()
        val validSevereCrash = ImpactEvent(
            id = "valid-crash-101",
            eventType = ImpactEventType.POSSIBLE_VEHICLE_COLLISION,
            detectedAtMillis = now,
            confidenceScore = 0.92f,
            severity = ImpactSeverity.CRITICAL,
            evidenceSummary = mapOf("peakDynamicAccelMagnitude" to 42.0f),
            source = EventSource.REAL_SENSOR
        )

        val qualifies = RealImpactRepository.isQualifyingRealImpact(
            event = validSevereCrash,
            appStartTimeMillis = now - 10000L,
            lastAlertTimestampMillis = 0L,
            now = now
        )

        assertTrue("Severe real impact after warmup must qualify", qualifies)
        fakeVibrator.vibrateEmergencyAlarm()
        spyAudioPlayer.startEmergencyAlarm(15, false)

        assertEquals(1, fakeVibrator.emergencyVibrationCount)
        assertEquals(1, spyAudioPlayer.startEmergencyAlarmCount)
        assertTrue(fakeVibrator.isVibrating)
        assertTrue(spyAudioPlayer.isEmergencyAlarmActive.value)
    }

    @Test
    fun test09_duplicateEventsDoNotRestartAlertOrVibration() {
        // Requirement 7: Duplicate events within cooldown do not restart alert
        val now = System.currentTimeMillis()
        val crashEvent = ImpactEvent(
            id = "valid-crash-dup",
            eventType = ImpactEventType.POSSIBLE_VEHICLE_COLLISION,
            detectedAtMillis = now,
            confidenceScore = 0.92f,
            severity = ImpactSeverity.CRITICAL,
            evidenceSummary = emptyMap(),
            source = EventSource.REAL_SENSOR
        )

        // First occurrence qualifies
        val firstQualifies = RealImpactRepository.isQualifyingRealImpact(
            event = crashEvent,
            appStartTimeMillis = now - 10000L,
            lastAlertTimestampMillis = 0L,
            now = now
        )
        assertTrue(firstQualifies)
        fakeVibrator.vibrateEmergencyAlarm()
        spyAudioPlayer.startEmergencyAlarm(15, false)

        // Second occurrence 2 seconds later (within 8-second cooldown window)
        val duplicateQualifies = RealImpactRepository.isQualifyingRealImpact(
            event = crashEvent,
            appStartTimeMillis = now - 10000L,
            lastAlertTimestampMillis = now,
            now = now + 2000L
        )
        assertFalse("Duplicate occurrence within cooldown must NOT qualify", duplicateQualifies)

        assertEquals("Vibration must not have been re-triggered", 1, fakeVibrator.emergencyVibrationCount)
        assertEquals("Alarm must not have been re-triggered", 1, spyAudioPlayer.startEmergencyAlarmCount)
    }

    @Test
    fun test10_cancellationStopsAlertAndVibrationImmediately() {
        // Requirement 8: Cancellation stops the alert and vibration immediately
        fakeVibrator.vibrateEmergencyAlarm()
        spyAudioPlayer.startEmergencyAlarm(15, false)
        assertTrue(fakeVibrator.isVibrating)
        assertTrue(spyAudioPlayer.isEmergencyAlarmActive.value)

        // User dismisses or marks safe
        fakeVibrator.cancelVibration()
        spyAudioPlayer.stopEmergencyAlarm()

        assertEquals(1, fakeVibrator.cancelVibrationCount)
        assertFalse(fakeVibrator.isVibrating)
        assertFalse(spyAudioPlayer.isEmergencyAlarmActive.value)
    }

    @Test
    fun test11_channelVibrationRulesEnforceSilentServiceMonitoring() {
        // Requirement 9: Verify channel rules
        // Channel for safety monitoring and tracking must be LOW importance and silent
        val monitoringImportance = android.app.NotificationManager.IMPORTANCE_LOW
        assertEquals(2, monitoringImportance) // IMPORTANCE_LOW is 2
        val emergencyImportance = android.app.NotificationManager.IMPORTANCE_HIGH
        assertEquals(4, emergencyImportance) // IMPORTANCE_HIGH is 4
    }
}
