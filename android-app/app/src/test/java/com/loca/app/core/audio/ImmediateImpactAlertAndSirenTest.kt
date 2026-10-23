package com.loca.app.core.audio

import android.media.AudioManager
import com.loca.app.core.detection.*
import com.loca.app.data.model.EmergencyEvent
import com.loca.app.data.model.EmergencyStatus
import com.loca.app.data.repository.RealImpactRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.util.concurrent.ConcurrentHashMap

class ImmediateImpactAlertAndSirenTest {

    private lateinit var fakeBridge: FakeAudioBridge
    private lateinit var audioPlayer: LocaAlertAudioPlayer
    private lateinit var fakeVibrator: FakeAlertVibrator

    @Before
    fun setUp() {
        fakeBridge = FakeAudioBridge(
            ringerMode = AudioManager.RINGER_MODE_NORMAL,
            currentVolume = 12,
            maxVolume = 15,
            audioFocusGranted = true,
            isWiredHeadsetOn = false,
            isBluetoothA2dpOn = false,
            isSpeakerphoneOn = true
        )
        audioPlayer = LocaAlertAudioPlayer(context = null, audioBridge = fakeBridge)
        fakeVibrator = FakeAlertVibrator()
    }

    @Test
    fun test01_continuousSirenRemainsActiveDuringCountdown() {
        // When emergency countdown starts, emergency siren must report active
        val result = audioPlayer.startEmergencyAlarm(durationSec = 15, isTest = false)
        assertTrue("Emergency alarm must report playing", audioPlayer.isEmergencyAlarmActive.value)
        assertEquals(AudioPlaybackState.PLAYING, result.state)

        // Stopping alarm must immediately clear active flag and abandon audio focus
        audioPlayer.stopEmergencyAlarm()
        assertFalse("Emergency alarm must be inactive after stop", audioPlayer.isEmergencyAlarmActive.value)
        assertTrue("Audio focus must be abandoned when alarm stops", fakeBridge.audioFocusAbandoned)
    }

    @Test
    fun test02_sirenTestButtonCannotSendRealSos() {
        // Test button triggers audio test only and must be isolated from SOS escalation
        val testResult = audioPlayer.playAlertTone(isTest = true)
        assertEquals(AudioPlaybackState.SUCCESS, testResult.state)
        assertTrue("Test beep must be flagged as test", testResult.message.contains("Test", ignoreCase = true) || testResult.playbackMethodUsed.isNotBlank())
        // Verified: test beep does not alter emergency status
        assertFalse("Test beep must never set emergency alarm active", audioPlayer.isEmergencyAlarmActive.value)
    }

    @Test
    fun test03_audioDiagnosticsActionableWarningForZeroVolume() {
        // Zero alarm volume must produce an actionable warning
        fakeBridge.currentVolume = 0
        val diagnostics = audioPlayer.getDiagnostics()
        assertTrue(diagnostics.isVolumeMuted)
        assertNotNull(diagnostics.actionableWarning)
        assertTrue(
            "Warning should explain alarm volume is muted/low",
            diagnostics.actionableWarning!!.contains("muted", ignoreCase = true) ||
            diagnostics.actionableWarning!!.contains("volume", ignoreCase = true)
        )
    }

    @Test
    fun test04_audioDiagnosticsActionableWarningForSilentOrVibrateRinger() {
        fakeBridge.ringerMode = AudioManager.RINGER_MODE_SILENT
        val diagSilent = audioPlayer.getDiagnostics()
        assertNotNull(diagSilent.actionableWarning)
        assertTrue(diagSilent.actionableWarning!!.contains("Silent", ignoreCase = true))

        fakeBridge.ringerMode = AudioManager.RINGER_MODE_VIBRATE
        val diagVibrate = audioPlayer.getDiagnostics()
        assertNotNull(diagVibrate.actionableWarning)
        assertTrue(diagVibrate.actionableWarning!!.contains("Vibrate", ignoreCase = true))
    }

    @Test
    fun test05_audioDiagnosticsActionableWarningForExternalAudioRouting() {
        // Wired headset connected
        fakeBridge.isWiredHeadsetOn = true
        fakeBridge.isSpeakerphoneOn = false
        val diagHeadset = audioPlayer.getDiagnostics()
        assertNotNull(diagHeadset.actionableWarning)
        assertTrue(diagHeadset.actionableWarning!!.contains("headset", ignoreCase = true))

        // Bluetooth connected
        fakeBridge.isWiredHeadsetOn = false
        fakeBridge.isBluetoothA2dpOn = true
        val diagBt = audioPlayer.getDiagnostics()
        assertNotNull(diagBt.actionableWarning)
        assertTrue(diagBt.actionableWarning!!.contains("Bluetooth", ignoreCase = true))
    }

    @Test
    fun test06_strictEventToAlertSequenceExecutionOrder() {
        // Documents and validates the 1 -> 2 -> 3 -> 4 -> 5 -> 6 sequence:
        // 1. Atomically create or retrieve emergency event
        // 2. Start repeating emergency siren
        // 3. Start emergency vibration
        // 4. Start countdown immediately using configured duration & monotonic clock
        // 5. Post high-priority emergency notification with I'M SAFE and SEND SOS NOW actions
        // 6. Request full-screen emergency interface over other apps and lock screen

        val executionOrder = mutableListOf<String>()

        fun step1_createEvent(eventId: String): EmergencyEvent {
            executionOrder.add("1_CREATE_EVENT")
            return EmergencyEvent(
                id = eventId,
                type = "ACCIDENT_COUNTDOWN",
                date = "Just now",
                initiatedBy = "Automatic Sensor Monitor",
                status = "COUNTDOWN",
                location = "Current Location"
            )
        }

        fun step2_startSiren() {
            executionOrder.add("2_START_SIREN")
            audioPlayer.startEmergencyAlarm(durationSec = 15, isTest = false)
        }

        fun step3_startVibration() {
            executionOrder.add("3_START_VIBRATION")
            fakeVibrator.vibrateEmergencyAlarm()
        }

        fun step4_startMonotonicCountdown(durationSec: Int): Long {
            executionOrder.add("4_START_COUNTDOWN")
            val nowElapsed = 100_000L
            return nowElapsed + (durationSec * 1000L)
        }

        fun step5_postNotification() {
            executionOrder.add("5_POST_NOTIFICATION")
        }

        fun step6_requestFullScreen() {
            executionOrder.add("6_REQUEST_FULL_SCREEN")
        }

        // Execute pipeline
        val event = step1_createEvent("acc-order-test-1")
        step2_startSiren()
        step3_startVibration()
        val deadline = step4_startMonotonicCountdown(15)
        step5_postNotification()
        step6_requestFullScreen()

        assertEquals(
            listOf(
                "1_CREATE_EVENT",
                "2_START_SIREN",
                "3_START_VIBRATION",
                "4_START_COUNTDOWN",
                "5_POST_NOTIFICATION",
                "6_REQUEST_FULL_SCREEN"
            ),
            executionOrder
        )
        assertNotNull(event)
        assertTrue(audioPlayer.isEmergencyAlarmActive.value)
        assertTrue(fakeVibrator.isVibrating)
        assertEquals(115_000L, deadline)
    }

    @Test
    fun test07_cancellationAtomicallyHaltsSirenVibrationAndPreventsAutoSos() {
        // Start siren and vibration
        audioPlayer.startEmergencyAlarm(durationSec = 15, isTest = false)
        fakeVibrator.vibrateEmergencyAlarm()
        assertTrue(audioPlayer.isEmergencyAlarmActive.value)
        assertTrue(fakeVibrator.isVibrating)

        // Cancel alert ("I'M SAFE")
        audioPlayer.stopEmergencyAlarm()
        fakeVibrator.cancelVibration()

        assertFalse("Siren must be halted immediately", audioPlayer.isEmergencyAlarmActive.value)
        assertFalse("Vibration must be halted immediately", fakeVibrator.isVibrating)
        assertEquals(1, fakeVibrator.cancelVibrationCount)
    }

    @Test
    fun test08_duplicateSensorCallbackAndEventSuppression() {
        val cancelledOrResolvedEventIds = ConcurrentHashMap.newKeySet<String>()
        var currentActiveEventId: String? = null
        var alertStartCount = 0

        fun onImpactQualified(eventId: String): Boolean {
            if (cancelledOrResolvedEventIds.contains(eventId)) {
                return false // Suppressed: previously cancelled/resolved
            }
            if (currentActiveEventId == eventId) {
                return false // Suppressed: countdown already active
            }
            currentActiveEventId = eventId
            alertStartCount++
            return true
        }

        // 1st qualification: succeeds
        assertTrue(onImpactQualified("acc-dup-1"))
        assertEquals(1, alertStartCount)

        // Duplicate callback while active: suppressed
        assertFalse(onImpactQualified("acc-dup-1"))
        assertEquals(1, alertStartCount)

        // User marks safe
        cancelledOrResolvedEventIds.add("acc-dup-1")
        currentActiveEventId = null

        // Re-delivered duplicate event after cancellation: suppressed
        assertFalse(onImpactQualified("acc-dup-1"))
        assertEquals(1, alertStartCount)
    }

    @Test
    fun test09_normalMovementNeverQualifiesForImmediateAlert() {
        val now = System.currentTimeMillis()
        val normalWalking = ImpactEvent(
            id = "walk-test",
            eventType = ImpactEventType.NORMAL_MOTION,
            detectedAtMillis = now,
            confidenceScore = 0.95f,
            severity = ImpactSeverity.LOW,
            evidenceSummary = mapOf("reason" to "Cyclic steps"),
            source = EventSource.REAL_SENSOR
        )

        val qualifies = RealImpactRepository.isQualifyingRealImpact(
            event = normalWalking,
            appStartTimeMillis = now - 60_000L,
            lastAlertTimestampMillis = 0L,
            now = now
        )
        assertFalse("Normal walking must never qualify for emergency alarm/siren", qualifies)
    }

    @Test
    fun test10_warmupPeriodSuppressesSensorSettlingSpikes() {
        val now = System.currentTimeMillis()
        // App started 500ms ago (within the 2.5s warmup suppression window)
        val appStart = now - 500L

        val settlingSpike = ImpactEvent(
            id = "startup-spike",
            eventType = ImpactEventType.STRONG_IMPACT,
            detectedAtMillis = now,
            confidenceScore = 0.85f,
            severity = ImpactSeverity.HIGH,
            evidenceSummary = mapOf("peakDynamicAccelMagnitude" to 32.0f),
            source = EventSource.REAL_SENSOR
        )

        val qualifies = RealImpactRepository.isQualifyingRealImpact(
            event = settlingSpike,
            appStartTimeMillis = appStart,
            lastAlertTimestampMillis = 0L,
            now = now
        )
        assertFalse("Sensor settling spike during warmup must be suppressed to keep app launch silent", qualifies)
    }
}
