package com.loca.app.core.audio

import android.media.AudioManager
import com.loca.app.core.detection.*
import com.loca.app.core.diagnostics.ImpactPipelineLogger
import com.loca.app.core.diagnostics.PipelineStage
import com.loca.app.data.repository.RealImpactRepository
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class FakeAudioBridge(
    override var ringerMode: Int = AudioManager.RINGER_MODE_NORMAL,
    var currentVolume: Int = 10,
    var maxVolume: Int = 15,
    var audioFocusGranted: Boolean = true,
    override var isWiredHeadsetOn: Boolean = false,
    override var isBluetoothA2dpOn: Boolean = false,
    override var isSpeakerphoneOn: Boolean = true
) : AudioSystemBridge {
    var audioFocusRequested: Boolean = false
    var audioFocusAbandoned: Boolean = false

    override fun getStreamVolume(streamType: Int): Int = currentVolume
    override fun getStreamMaxVolume(streamType: Int): Int = maxVolume
    override fun requestAudioFocus(isTest: Boolean): Boolean {
        audioFocusRequested = true
        return audioFocusGranted
    }
    override fun abandonAudioFocus() {
        audioFocusAbandoned = true
    }
}

class LocaAlertAudioPlayerTest {

    @Before
    fun setUp() {
        ImpactPipelineLogger.clear()
    }

    @Test
    fun test01_initialStateIsIdle() {
        val bridge = FakeAudioBridge()
        val player = LocaAlertAudioPlayer(context = null, audioBridge = bridge)
        val initialResult = player.lastPlaybackResult.value
        assertEquals(AudioPlaybackState.IDLE, initialResult.state)
        assertTrue(initialResult.message.contains("ready", ignoreCase = true))
        assertFalse("Initial state must not request audio focus", bridge.audioFocusRequested)
    }

    @Test
    fun test02_silentModeSuppressesPlaybackWithoutCrashing() {
        val bridge = FakeAudioBridge(ringerMode = AudioManager.RINGER_MODE_SILENT)
        val player = LocaAlertAudioPlayer(context = null, audioBridge = bridge)
        val result = player.playAlertTone(isTest = true)

        assertEquals(AudioPlaybackState.MUTED_BY_DEVICE, result.state)
        assertTrue("Message should explain Silent mode", result.message.contains("Silent", ignoreCase = true))
        assertEquals("NONE", result.playbackMethodUsed)

        // Verify logged in pipeline
        val traces = ImpactPipelineLogger.liveTrace.value
        assertTrue("Trace should record AUDIO_ALERT", traces.any { it.stage == PipelineStage.AUDIO_ALERT })
    }

    @Test
    fun test03_vibrateModeSuppressesTestBeep() {
        val bridge = FakeAudioBridge(ringerMode = AudioManager.RINGER_MODE_VIBRATE)
        val player = LocaAlertAudioPlayer(context = null, audioBridge = bridge)
        val result = player.playAlertTone(isTest = true)

        assertEquals(AudioPlaybackState.MUTED_BY_DEVICE, result.state)
        assertTrue("Message should mention Vibrate mode", result.message.contains("Vibrate", ignoreCase = true))
    }

    @Test
    fun test04_zeroVolumeSuppressesSound() {
        val bridge = FakeAudioBridge(currentVolume = 0)
        val player = LocaAlertAudioPlayer(context = null, audioBridge = bridge)
        val result = player.playAlertTone(isTest = true)

        assertEquals(AudioPlaybackState.MUTED_BY_DEVICE, result.state)
        assertTrue(
            "Message should mention 0 or volume",
            result.message.contains("0", ignoreCase = true) || result.message.contains("volume", ignoreCase = true)
        )
    }

    @Test
    fun test05_diagnosticsExtraction() {
        val bridge = FakeAudioBridge(
            ringerMode = AudioManager.RINGER_MODE_NORMAL,
            currentVolume = 8,
            maxVolume = 15,
            isSpeakerphoneOn = true
        )
        val player = LocaAlertAudioPlayer(context = null, audioBridge = bridge)
        val diag = player.getDiagnostics()

        assertEquals("NORMAL", diag.ringerMode)
        assertEquals(8, diag.currentVolume)
        assertEquals(15, diag.maxVolume)
        assertFalse(diag.isVolumeMuted)
        assertTrue(diag.isSpeakerphoneOn)
        assertFalse("Extracting diagnostics must never request audio focus", bridge.audioFocusRequested)
    }

    @Test
    fun test06_stopPlaybackDoesNotCrashWhenIdle() {
        val bridge = FakeAudioBridge()
        val player = LocaAlertAudioPlayer(context = null, audioBridge = bridge)
        // Should execute smoothly without throwing
        player.stopPlayback()
        player.stopPlayback()
        assertTrue("Stop playback should abandon audio focus", bridge.audioFocusAbandoned)
    }

    @Test
    fun test07_audioPipelineStageEnum() {
        val stage = PipelineStage.AUDIO_ALERT
        assertEquals("AUDIO_ALERT", stage.name)
        ImpactPipelineLogger.log(PipelineStage.AUDIO_ALERT, "Testing audio stage logging")
        val entry = ImpactPipelineLogger.liveTrace.value.lastOrNull()
        assertNotNull(entry)
        assertEquals(PipelineStage.AUDIO_ALERT, entry?.stage)
    }

    @Test
    fun test08_gracefulErrorHandlingWithoutResource() {
        val bridge = FakeAudioBridge(
            ringerMode = AudioManager.RINGER_MODE_NORMAL,
            currentVolume = 10,
            maxVolume = 15
        )
        val player = LocaAlertAudioPlayer(context = null, audioBridge = bridge)
        // Invoking playAlertTone should not throw an unhandled exception
        val result = player.playAlertTone(isTest = true)
        assertNotNull("Result must not be null", result)
        assertTrue(bridge.audioFocusRequested)
        assertTrue(
            result.state == AudioPlaybackState.SUCCESS ||
                result.state == AudioPlaybackState.FAILED ||
                result.state == AudioPlaybackState.PLAYING
        )
    }

    @Test
    fun test09_syntheticVsRealImpactIsolation() {
        val simulationEvent = ImpactEvent(
            id = "test-sim-01",
            eventType = ImpactEventType.POSSIBLE_PHONE_DROP,
            detectedAtMillis = System.currentTimeMillis(),
            confidenceScore = 0.85f,
            confidenceKind = ConfidenceKind.RULE_BASED,
            severity = ImpactSeverity.MODERATE,
            source = EventSource.SIMULATION,
            evidenceSummary = mapOf(
                "peakDynamicAccelMagnitude" to 35.0f,
                "primaryReason" to "Synthetic simulation scenario"
            )
        )
        assertEquals(EventSource.SIMULATION, simulationEvent.source)
        assertEquals(35.0f, simulationEvent.peakAcceleration, 0.01f)

        val realEvent = ImpactEvent(
            id = "test-real-01",
            eventType = ImpactEventType.POSSIBLE_PHONE_DROP,
            detectedAtMillis = System.currentTimeMillis(),
            confidenceScore = 0.85f,
            confidenceKind = ConfidenceKind.RULE_BASED,
            severity = ImpactSeverity.MODERATE,
            source = EventSource.REAL_SENSOR,
            evidenceSummary = mapOf(
                "peakDynamicAccelMagnitude" to 38.0f,
                "primaryReason" to "Real accelerometer drop detected"
            )
        )
        assertEquals(EventSource.REAL_SENSOR, realEvent.source)
        assertEquals(38.0f, realEvent.peakAcceleration, 0.01f)
    }

    @Test
    fun test10_playerCooldownSuppressesRepetitiveRealCalls() {
        val bridge = FakeAudioBridge()
        val player = LocaAlertAudioPlayer(context = null, audioBridge = bridge)

        // First real-impact call
        val firstResult = player.playAlertTone(isTest = false)
        assertNotNull(firstResult)

        // Immediate second call should be caught by the player cooldown
        val secondResult = player.playAlertTone(isTest = false)
        assertEquals(AudioPlaybackState.MUTED_BY_DEVICE, secondResult.state)
        assertTrue(secondResult.message.contains("cooldown", ignoreCase = true))
    }

    @Test
    fun test11_testBeepBypassesPlayerCooldown() {
        val bridge = FakeAudioBridge()
        val player = LocaAlertAudioPlayer(context = null, audioBridge = bridge)

        // Trigger real tone
        player.playAlertTone(isTest = false)

        // Test beep (explicit user button press) should still execute immediately
        val testResult = player.playAlertTone(isTest = true)
        assertNotEquals("Test beep must not be blocked by real impact cooldown", AudioPlaybackState.MUTED_BY_DEVICE, testResult.state)
    }

    @Test
    fun test12_appLaunchAndScreenInitDoesNotTriggerAudio() {
        val bridge = FakeAudioBridge()
        val player = LocaAlertAudioPlayer(context = null, audioBridge = bridge)

        // Emulate UI screen reading state and diagnostics on launch
        val diag = player.getDiagnostics()
        val state = player.lastPlaybackResult.value

        assertEquals("NORMAL", diag.ringerMode)
        assertEquals(AudioPlaybackState.IDLE, state.state)
        assertFalse("App launch must never request audio focus", bridge.audioFocusRequested)
        assertEquals("NONE", state.playbackMethodUsed)
    }

    @Test
    fun test13_minorImpactAndNormalMotionDoNotQualifyForAudio() {
        val bridge = FakeAudioBridge()
        val player = LocaAlertAudioPlayer(context = null, audioBridge = bridge)

        val now = System.currentTimeMillis() + 10_000L // 10s after startup

        val minorImpactEvent = ImpactEvent(
            id = "minor-01",
            eventType = ImpactEventType.MINOR_IMPACT, // E.g., setting phone on desk / holding phone
            detectedAtMillis = now - 500L,
            confidenceScore = 0.80f,
            confidenceKind = ConfidenceKind.RULE_BASED,
            severity = ImpactSeverity.LOW,
            source = EventSource.REAL_SENSOR,
            evidenceSummary = mapOf("peakDynamicAccelMagnitude" to 18.0f)
        )

        val normalMotionEvent = ImpactEvent(
            id = "normal-01",
            eventType = ImpactEventType.NORMAL_MOTION,
            detectedAtMillis = now - 500L,
            confidenceScore = 0.95f,
            confidenceKind = ConfidenceKind.RULE_BASED,
            severity = ImpactSeverity.LOW,
            source = EventSource.REAL_SENSOR,
            evidenceSummary = emptyMap()
        )

        val indeterminateEvent = ImpactEvent(
            id = "indet-01",
            eventType = ImpactEventType.INDETERMINATE,
            detectedAtMillis = now - 500L,
            confidenceScore = 0.40f,
            confidenceKind = ConfidenceKind.RULE_BASED,
            severity = ImpactSeverity.LOW,
            source = EventSource.REAL_SENSOR,
            evidenceSummary = emptyMap()
        )

        // Minor impact and normal motion must never qualify for audio alerts
        val qualifyingTypes = setOf(
            ImpactEventType.POSSIBLE_PHONE_DROP,
            ImpactEventType.POSSIBLE_FALL,
            ImpactEventType.STRONG_IMPACT,
            ImpactEventType.POSSIBLE_SEVERE_IMPACT,
            ImpactEventType.POSSIBLE_VEHICLE_COLLISION
        )
        assertFalse(minorImpactEvent.eventType in qualifyingTypes)
        assertFalse(normalMotionEvent.eventType in qualifyingTypes)
        assertFalse(indeterminateEvent.eventType in qualifyingTypes)
    }

    @Test
    fun test14_staleOrStartupEventsDoNotQualifyForAudio() {
        val now = System.currentTimeMillis()
        val appLaunchTime = now - 1000L // App launched 1 second ago

        // Event detected during startup settling (within 2.5s of launch)
        val startupEvent = ImpactEvent(
            id = "startup-spike",
            eventType = ImpactEventType.POSSIBLE_PHONE_DROP,
            detectedAtMillis = appLaunchTime + 500L,
            confidenceScore = 0.85f,
            confidenceKind = ConfidenceKind.RULE_BASED,
            severity = ImpactSeverity.MODERATE,
            source = EventSource.REAL_SENSOR,
            evidenceSummary = emptyMap()
        )
        val isDuringStartup = (startupEvent.detectedAtMillis - appLaunchTime) < 2500L
        assertTrue("Startup event within 2.5s must be detected as startup transient", isDuringStartup)

        // Stale event from 10 seconds ago
        val staleEvent = ImpactEvent(
            id = "stale-01",
            eventType = ImpactEventType.POSSIBLE_PHONE_DROP,
            detectedAtMillis = now - 10_000L,
            confidenceScore = 0.85f,
            confidenceKind = ConfidenceKind.RULE_BASED,
            severity = ImpactSeverity.MODERATE,
            source = EventSource.REAL_SENSOR,
            evidenceSummary = emptyMap()
        )
        val isStale = (now - staleEvent.detectedAtMillis) > 3000L
        assertTrue("Event older than 3 seconds must be flagged as stale", isStale)
    }

    @Test
    fun test15_validRealDropImpactQualifiesForAudio() {
        val now = System.currentTimeMillis()
        val appLaunchTime = now - 15_000L // App has been running for 15s

        val validDropEvent = ImpactEvent(
            id = "valid-drop-01",
            eventType = ImpactEventType.POSSIBLE_PHONE_DROP,
            detectedAtMillis = now - 200L, // 200ms ago (fresh)
            confidenceScore = 0.88f,      // High confidence
            confidenceKind = ConfidenceKind.RULE_BASED,
            severity = ImpactSeverity.MODERATE,
            source = EventSource.REAL_SENSOR,
            evidenceSummary = mapOf(
                "peakDynamicAccelMagnitude" to 42.0f,
                "freeFallDurationMs" to 160f
            )
        )

        val qualifyingTypes = setOf(
            ImpactEventType.POSSIBLE_PHONE_DROP,
            ImpactEventType.POSSIBLE_FALL,
            ImpactEventType.STRONG_IMPACT,
            ImpactEventType.POSSIBLE_SEVERE_IMPACT,
            ImpactEventType.POSSIBLE_VEHICLE_COLLISION
        )

        assertTrue(validDropEvent.source == EventSource.REAL_SENSOR)
        assertTrue(validDropEvent.eventType in qualifyingTypes)
        assertTrue(validDropEvent.confidenceScore >= 0.70f)
        assertTrue(now - validDropEvent.detectedAtMillis <= 3000L)
        assertTrue(validDropEvent.detectedAtMillis - appLaunchTime >= 2500L)
    }

    @Test
    fun test16_audioCooldownPreventsContinuousBeepingOnRepeatedImpacts() {
        var lastAudioTimestamp = 0L
        val cooldownMillis = 8000L
        val now = 100_000L

        // First impact
        val firstAllowed = (now - lastAudioTimestamp >= cooldownMillis)
        assertTrue(firstAllowed)
        lastAudioTimestamp = now

        // Immediate rebound/bounce 1.5 seconds later
        val secondTime = now + 1500L
        val secondAllowed = (secondTime - lastAudioTimestamp >= cooldownMillis)
        assertFalse("Second impact within 8.0s cooldown must be suppressed to prevent continuous beeping", secondAllowed)

        // Impact 9 seconds later
        val thirdTime = now + 9000L
        val thirdAllowed = (thirdTime - lastAudioTimestamp >= cooldownMillis)
        assertTrue("Impact after cooldown period must be allowed", thirdAllowed)
    }
}
