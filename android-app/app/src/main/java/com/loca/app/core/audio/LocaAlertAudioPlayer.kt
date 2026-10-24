package com.loca.app.core.audio

import android.content.Context
import android.content.res.AssetFileDescriptor
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.Ringtone
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.os.Build
import android.util.Log
import com.loca.app.R
import com.loca.app.core.diagnostics.ImpactPipelineLogger
import com.loca.app.core.diagnostics.PipelineStage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.IOException

enum class AudioPlaybackState {
    IDLE,
    PLAYING,
    SUCCESS,
    MUTED_BY_DEVICE,
    FAILED
}

data class AudioDiagnosticsInfo(
    val ringerMode: String,
    val streamType: String,
    val currentVolume: Int,
    val maxVolume: Int,
    val isVolumeMuted: Boolean,
    val audioFocusGranted: Boolean,
    val isWiredHeadsetOn: Boolean,
    val isBluetoothA2dpOn: Boolean,
    val isSpeakerphoneOn: Boolean,
    val bundledResourceValid: Boolean,
    val actionableWarning: String? = null
)

data class AudioPlaybackResult(
    val state: AudioPlaybackState,
    val message: String,
    val timestampMillis: Long = System.currentTimeMillis(),
    val diagnostics: AudioDiagnosticsInfo? = null,
    val playbackMethodUsed: String = "NONE",
    val errorDetails: String? = null
)

interface AlertAudioPlayer {
    fun playAlertTone(isTest: Boolean = false): AudioPlaybackResult
    fun startEmergencyAlarm(durationSec: Int = 15, isTest: Boolean = false): AudioPlaybackResult
    fun stopEmergencyAlarm()
    fun stopPlayback()
    fun getDiagnostics(): AudioDiagnosticsInfo
    val isEmergencyAlarmActive: StateFlow<Boolean>
    val lastPlaybackResult: StateFlow<AudioPlaybackResult>
}

/**
 * Abstraction over Android Audio subsystem to allow clean unit testing and mock injection.
 */
interface AudioSystemBridge {
    val ringerMode: Int
    fun getStreamVolume(streamType: Int): Int
    fun getStreamMaxVolume(streamType: Int): Int
    fun requestAudioFocus(isTest: Boolean): Boolean
    fun abandonAudioFocus()
    val isWiredHeadsetOn: Boolean
    val isBluetoothA2dpOn: Boolean
    val isSpeakerphoneOn: Boolean
}

class AndroidAudioSystemBridge(private val context: Context?) : AudioSystemBridge {
    private val audioManager: AudioManager? by lazy {
        context?.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }
    private var activeFocusRequest: Any? = null

    override val ringerMode: Int
        get() = audioManager?.ringerMode ?: AudioManager.RINGER_MODE_NORMAL

    override fun getStreamVolume(streamType: Int): Int =
        audioManager?.getStreamVolume(streamType) ?: 10

    override fun getStreamMaxVolume(streamType: Int): Int =
        audioManager?.getStreamMaxVolume(streamType) ?: 15

    override fun requestAudioFocus(isTest: Boolean): Boolean {
        val am = audioManager ?: return true
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val playbackAttributes = AudioAttributes.Builder()
                    .setUsage(if (isTest) AudioAttributes.USAGE_NOTIFICATION_EVENT else AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                val focusReq = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(playbackAttributes)
                    .build()
                activeFocusRequest = focusReq
                am.requestAudioFocus(focusReq) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            } else {
                @Suppress("DEPRECATION")
                am.requestAudioFocus(
                    null,
                    if (isTest) AudioManager.STREAM_NOTIFICATION else AudioManager.STREAM_ALARM,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
                ) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            }
        } catch (e: Exception) {
            true
        }
    }

    override fun abandonAudioFocus() {
        val am = audioManager ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activeFocusRequest is AudioFocusRequest) {
                am.abandonAudioFocusRequest(activeFocusRequest as AudioFocusRequest)
            } else {
                @Suppress("DEPRECATION")
                am.abandonAudioFocus(null)
            }
        } catch (_: Exception) {}
        activeFocusRequest = null
    }

    override val isWiredHeadsetOn: Boolean
        get() {
            @Suppress("DEPRECATION")
            return audioManager?.isWiredHeadsetOn ?: false
        }

    override val isBluetoothA2dpOn: Boolean
        get() {
            @Suppress("DEPRECATION")
            return audioManager?.isBluetoothA2dpOn ?: false
        }

    override val isSpeakerphoneOn: Boolean
        get() {
            @Suppress("DEPRECATION")
            return audioManager?.isSpeakerphoneOn ?: true
        }
}

/**
 * Production-ready Audio Playback component for LOCA Impact & Safety Alerts.
 *
 * Plays bundled short alert tone (loca_alert_beep.wav) without requiring network access.
 * Implements strict lifecycle safety, transient audio focus ducking, ringer mode inspection,
 * volume checks, and automatic fallback to ToneGenerator/RingtoneManager.
 *
 * Respects user silent/vibrate mode preferences without forcing volume changes.
 */
class LocaAlertAudioPlayer(
    private val context: Context? = null,
    private val audioBridge: AudioSystemBridge = AndroidAudioSystemBridge(context)
) : AlertAudioPlayer {

    companion object {
        private const val TAG = "LocaAlertAudioPlayer"
        const val TEST_TONE_DURATION_MS = 400
    }

    private val playerScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val playerLock = Any()
    private var activeMediaPlayer: MediaPlayer? = null
    private var activeToneGenerator: ToneGenerator? = null
    private var activeRingtone: Ringtone? = null

    private var lastPlayRequestMillis: Long = 0L
    private val minPlayIntervalMillis: Long = 2500L // 2.5s cooldown between consecutive play requests

    private val _isEmergencyAlarmActive = MutableStateFlow(false)
    override val isEmergencyAlarmActive: StateFlow<Boolean> = _isEmergencyAlarmActive.asStateFlow()
    private var emergencyAlarmJob: kotlinx.coroutines.Job? = null

    private val _lastPlaybackResult = MutableStateFlow(
        AudioPlaybackResult(
            state = AudioPlaybackState.IDLE,
            message = "Audio alert player ready."
        )
    )
    override val lastPlaybackResult: StateFlow<AudioPlaybackResult> = _lastPlaybackResult.asStateFlow()

    override fun startEmergencyAlarm(durationSec: Int, isTest: Boolean): AudioPlaybackResult {
        val diagnostics = getDiagnostics()

        // 1. Request priority audio focus
        audioBridge.requestAudioFocus(isTest = isTest)

        synchronized(playerLock) {
            stopPlaybackInternal()
            _isEmergencyAlarmActive.value = true
        }

        // 2. Start continuous repeating alarm playback
        val playbackResult = startContinuousAlarmPlayback(diagnostics, durationSec, isTest)
        _lastPlaybackResult.value = playbackResult
        return playbackResult
    }

    private fun startContinuousAlarmPlayback(
        diagnostics: AudioDiagnosticsInfo,
        durationSec: Int,
        isTest: Boolean
    ): AudioPlaybackResult {
        val ctx = context
        if (ctx == null) {
            // Null context (e.g. headless unit tests or fake bridge)
            emergencyAlarmJob?.cancel()
            emergencyAlarmJob = playerScope.launch {
                val endTime = System.currentTimeMillis() + (durationSec.coerceAtLeast(1) * 1000L)
                while (isActive && _isEmergencyAlarmActive.value && System.currentTimeMillis() < endTime) {
                    delay(100L)
                }
                if (_isEmergencyAlarmActive.value && System.currentTimeMillis() >= endTime) {
                    stopEmergencyAlarm()
                }
            }
            return AudioPlaybackResult(
                state = AudioPlaybackState.PLAYING,
                message = if (isTest) "Testing emergency alarm ($durationSec s)..." else "Loud emergency alarm sounding ($durationSec s)...",
                diagnostics = diagnostics,
                playbackMethodUsed = "SIMULATED_TEST"
            )
        }

        var started = false
        var methodUsed = "MEDIA_PLAYER_LOOPING"

        synchronized(playerLock) {
            try {
                var afd: AssetFileDescriptor? = null
                val mp = MediaPlayer.create(ctx, R.raw.loca_alert_beep) ?: run {
                    afd = ctx.resources.openRawResourceFd(R.raw.loca_alert_beep)
                        ?: throw IOException("Resource R.raw.loca_alert_beep not accessible")
                    MediaPlayer().apply {
                        val attributes = AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                        setAudioAttributes(attributes)
                        setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                        prepare()
                    }
                }

                val attributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                try {
                    mp.setAudioAttributes(attributes)
                } catch (_: Exception) {}

                mp.isLooping = true
                mp.setVolume(1.0f, 1.0f)
                activeMediaPlayer = mp
                mp.start()
                started = true

                mp.setOnErrorListener { player, what, extra ->
                    Log.e(TAG, "Emergency MediaPlayer playback error: what=$what, extra=$extra")
                    synchronized(playerLock) {
                        try { afd?.close() } catch (_: Exception) {}
                        try { player.release() } catch (_: Exception) {}
                        if (activeMediaPlayer === player) {
                            activeMediaPlayer = null
                        }
                    }
                    tryPlayToneGenerator(diagnostics, isTest)
                    true
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed to start continuous MediaPlayer: ${e.message}. Falling back to ToneGenerator.")
                val fallbackRes = tryPlayToneGenerator(diagnostics, isTest)
                started = fallbackRes.state == AudioPlaybackState.SUCCESS
                methodUsed = fallbackRes.playbackMethodUsed
            }
        }

        // Coroutine to automatically enforce timeout after durationSec
        emergencyAlarmJob?.cancel()
        emergencyAlarmJob = playerScope.launch {
            val endTime = System.currentTimeMillis() + (durationSec.coerceAtLeast(3) * 1000L)
            try {
                while (isActive && _isEmergencyAlarmActive.value && System.currentTimeMillis() < endTime) {
                    delay(250L)
                }
            } finally {
                if (System.currentTimeMillis() >= endTime && _isEmergencyAlarmActive.value) {
                    stopEmergencyAlarm()
                }
            }
        }

        val state = if (started) {
            if (diagnostics.isVolumeMuted) AudioPlaybackState.MUTED_BY_DEVICE else AudioPlaybackState.PLAYING
        } else {
            AudioPlaybackState.FAILED
        }

        return AudioPlaybackResult(
            state = state,
            message = if (isTest) "Testing emergency alarm ($durationSec s)..." else "Loud emergency alarm sounding ($durationSec s)...",
            diagnostics = diagnostics,
            playbackMethodUsed = methodUsed
        )
    }

    override fun stopEmergencyAlarm() {
        synchronized(playerLock) {
            _isEmergencyAlarmActive.value = false
            emergencyAlarmJob?.cancel()
            emergencyAlarmJob = null
            stopPlaybackInternal()
            audioBridge.abandonAudioFocus()
            _lastPlaybackResult.value = AudioPlaybackResult(
                state = AudioPlaybackState.IDLE,
                message = "Emergency alarm stopped."
            )
        }
        try {
            com.loca.app.LocaApplication.instance.alertVibrator.cancelVibration()
        } catch (_: Throwable) {}
    }

    override fun playAlertTone(isTest: Boolean): AudioPlaybackResult {
        val now = System.currentTimeMillis()
        if (!isTest && (now - lastPlayRequestMillis < minPlayIntervalMillis)) {
            val diagnostics = getDiagnostics()
            Log.i(TAG, "playAlertTone suppressed: player cooldown active (${now - lastPlayRequestMillis}ms < ${minPlayIntervalMillis}ms)")
            return AudioPlaybackResult(
                state = AudioPlaybackState.MUTED_BY_DEVICE,
                message = "Alert tone suppressed: Audio player cooldown active to prevent repetitive sounds.",
                diagnostics = diagnostics,
                playbackMethodUsed = "NONE"
            )
        }
        lastPlayRequestMillis = now

        val diagnostics = getDiagnostics()

        Log.i(TAG, "playAlertTone requested (isTest=$isTest, ringerMode=${diagnostics.ringerMode}, volume=${diagnostics.currentVolume}/${diagnostics.maxVolume})")

        // 1. Respect Silent Mode
        when (audioBridge.ringerMode) {
            AudioManager.RINGER_MODE_SILENT -> {
                val result = AudioPlaybackResult(
                    state = AudioPlaybackState.MUTED_BY_DEVICE,
                    message = "Silent mode active (Device ringer mode is SILENT). Alert tone was muted to respect user preference.",
                    diagnostics = diagnostics,
                    playbackMethodUsed = "NONE"
                )
                _lastPlaybackResult.value = result
                ImpactPipelineLogger.log(
                    stage = PipelineStage.AUDIO_ALERT,
                    message = "Alert tone suppressed: Device in SILENT mode (isTest=$isTest)",
                    isWarning = true
                )
                return result
            }
            AudioManager.RINGER_MODE_VIBRATE -> {
                if (isTest || diagnostics.currentVolume == 0) {
                    val result = AudioPlaybackResult(
                        state = AudioPlaybackState.MUTED_BY_DEVICE,
                        message = "Vibrate mode active (Device ringer mode is VIBRATE). Alert tone muted by device preference.",
                        diagnostics = diagnostics,
                        playbackMethodUsed = "NONE"
                    )
                    _lastPlaybackResult.value = result
                    ImpactPipelineLogger.log(
                        stage = PipelineStage.AUDIO_ALERT,
                        message = "Alert tone suppressed: Device in VIBRATE mode (isTest=$isTest)",
                        isWarning = true
                    )
                    return result
                }
            }
        }

        // 2. Volume Zero Check
        if (diagnostics.isVolumeMuted || diagnostics.currentVolume == 0) {
            val result = AudioPlaybackResult(
                state = AudioPlaybackState.MUTED_BY_DEVICE,
                message = "Notification/Alarm stream volume is 0. Increase volume to hear sound.",
                diagnostics = diagnostics,
                playbackMethodUsed = "NONE"
            )
            _lastPlaybackResult.value = result
            ImpactPipelineLogger.log(
                stage = PipelineStage.AUDIO_ALERT,
                message = "Alert tone suppressed: Stream volume is 0",
                isWarning = true
            )
            return result
        }

        // 3. Audio Focus Request
        audioBridge.requestAudioFocus(isTest)

        // 4. Primary Playback: Bundled Raw Resource loca_alert_beep.wav
        val primaryResult = tryPlayBundledWav(diagnostics, isTest)
        if (primaryResult.state == AudioPlaybackState.PLAYING || primaryResult.state == AudioPlaybackState.SUCCESS) {
            _lastPlaybackResult.value = primaryResult
            return primaryResult
        }

        // 5. Secondary Fallback: ToneGenerator
        Log.w(TAG, "Primary bundled WAV playback failed (${primaryResult.errorDetails}). Attempting ToneGenerator fallback.")
        val toneResult = tryPlayToneGenerator(diagnostics, isTest)
        if (toneResult.state == AudioPlaybackState.SUCCESS) {
            _lastPlaybackResult.value = toneResult
            return toneResult
        }

        // 6. Tertiary Fallback: System Notification Ringtone
        Log.w(TAG, "ToneGenerator fallback failed. Attempting RingtoneManager fallback.")
        val ringtoneResult = tryPlaySystemRingtone(diagnostics, isTest)
        _lastPlaybackResult.value = ringtoneResult
        return ringtoneResult
    }

    private fun tryPlayBundledWav(
        diagnostics: AudioDiagnosticsInfo,
        isTest: Boolean
    ): AudioPlaybackResult {
        synchronized(playerLock) {
            stopPlaybackInternal()

            val ctx = context ?: return AudioPlaybackResult(
                state = AudioPlaybackState.FAILED,
                message = "Context is null",
                diagnostics = diagnostics,
                playbackMethodUsed = "MEDIA_PLAYER_RAW",
                errorDetails = "Context is null"
            )

            var afd: AssetFileDescriptor? = null
            return try {
                val mediaPlayer = MediaPlayer.create(ctx, R.raw.loca_alert_beep)
                    ?: run {
                        // Fallback to explicit AssetFileDescriptor if create() returned null
                        afd = ctx.resources.openRawResourceFd(R.raw.loca_alert_beep)
                            ?: throw IOException("Resource R.raw.loca_alert_beep not accessible")
                        MediaPlayer().apply {
                            val attributes = AudioAttributes.Builder()
                                .setUsage(if (isTest) AudioAttributes.USAGE_NOTIFICATION_EVENT else AudioAttributes.USAGE_ALARM)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                .build()
                            setAudioAttributes(attributes)
                            setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                            prepare()
                        }
                    }

                val attributes = AudioAttributes.Builder()
                    .setUsage(if (isTest) AudioAttributes.USAGE_NOTIFICATION_EVENT else AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                try {
                    mediaPlayer.setAudioAttributes(attributes)
                } catch (_: Exception) {}
                mediaPlayer.setVolume(1.0f, 1.0f)

                mediaPlayer.setOnCompletionListener { mp ->
                    Log.d(TAG, "MediaPlayer playback completed normally.")
                    synchronized(playerLock) {
                        try { afd?.close() } catch (_: Exception) {}
                        try { mp.release() } catch (_: Exception) {}
                        if (activeMediaPlayer === mp) {
                            activeMediaPlayer = null
                        }
                        audioBridge.abandonAudioFocus()
                    }
                    _lastPlaybackResult.value = AudioPlaybackResult(
                        state = AudioPlaybackState.SUCCESS,
                        message = if (isTest) "Test beep played successfully." else "Impact alert tone played.",
                        diagnostics = diagnostics,
                        playbackMethodUsed = "MEDIA_PLAYER_RAW"
                    )
                }

                mediaPlayer.setOnErrorListener { mp, what, extra ->
                    Log.e(TAG, "MediaPlayer playback error: what=$what, extra=$extra")
                    synchronized(playerLock) {
                        try { afd?.close() } catch (_: Exception) {}
                        try { mp.release() } catch (_: Exception) {}
                        if (activeMediaPlayer === mp) {
                            activeMediaPlayer = null
                        }
                        audioBridge.abandonAudioFocus()
                    }
                    _lastPlaybackResult.value = AudioPlaybackResult(
                        state = AudioPlaybackState.FAILED,
                        message = "MediaPlayer encountered error ($what, $extra)",
                        diagnostics = diagnostics,
                        playbackMethodUsed = "MEDIA_PLAYER_RAW",
                        errorDetails = "MediaPlayer error what=$what extra=$extra"
                    )
                    true
                }

                mediaPlayer.start()
                activeMediaPlayer = mediaPlayer

                ImpactPipelineLogger.log(
                    stage = PipelineStage.AUDIO_ALERT,
                    message = "Alert beep started via MediaPlayer (R.raw.loca_alert_beep, isTest=$isTest)"
                )

                AudioPlaybackResult(
                    state = AudioPlaybackState.PLAYING,
                    message = if (isTest) "Playing test beep..." else "Playing impact alert tone...",
                    diagnostics = diagnostics,
                    playbackMethodUsed = "MEDIA_PLAYER_RAW"
                )
            } catch (e: Throwable) {
                try { afd?.close() } catch (_: Exception) {}
                Log.e(TAG, "Failed to start MediaPlayer for R.raw.loca_alert_beep: ${e.message}", e)
                AudioPlaybackResult(
                    state = AudioPlaybackState.FAILED,
                    message = "MediaPlayer error: ${e.message}",
                    diagnostics = diagnostics,
                    playbackMethodUsed = "MEDIA_PLAYER_RAW",
                    errorDetails = e.message
                )
            }
        }
    }

    private fun tryPlayToneGenerator(
        diagnostics: AudioDiagnosticsInfo,
        isTest: Boolean
    ): AudioPlaybackResult {
        return try {
            val streamType = if (isTest) AudioManager.STREAM_NOTIFICATION else AudioManager.STREAM_ALARM
            val toneGen = ToneGenerator(streamType, 80)
            synchronized(playerLock) {
                activeToneGenerator = toneGen
            }
            toneGen.startTone(ToneGenerator.TONE_PROP_BEEP, TEST_TONE_DURATION_MS)

            // Auto-stop and release ToneGenerator to guarantee it never keeps sounding in background
            playerScope.launch {
                delay(TEST_TONE_DURATION_MS.toLong() + 60L)
                synchronized(playerLock) {
                    try {
                        toneGen.stopTone()
                        toneGen.release()
                    } catch (_: Throwable) { }
                    if (activeToneGenerator === toneGen) {
                        activeToneGenerator = null
                    }
                    audioBridge.abandonAudioFocus()
                }
            }

            ImpactPipelineLogger.log(
                stage = PipelineStage.AUDIO_ALERT,
                message = "Alert beep played via ToneGenerator fallback (isTest=$isTest)"
            )

            AudioPlaybackResult(
                state = AudioPlaybackState.SUCCESS,
                message = if (isTest) "Test beep played via ToneGenerator." else "Impact alert tone played via ToneGenerator.",
                diagnostics = diagnostics,
                playbackMethodUsed = "TONE_GENERATOR"
            )
        } catch (e: Throwable) {
            Log.e(TAG, "ToneGenerator fallback failed: ${e.message}", e)
            AudioPlaybackResult(
                state = AudioPlaybackState.FAILED,
                message = "ToneGenerator error: ${e.message}",
                diagnostics = diagnostics,
                playbackMethodUsed = "TONE_GENERATOR",
                errorDetails = e.message
            )
        }
    }

    private fun tryPlaySystemRingtone(
        diagnostics: AudioDiagnosticsInfo,
        isTest: Boolean
    ): AudioPlaybackResult {
        val ctx = context ?: return AudioPlaybackResult(
            state = AudioPlaybackState.FAILED,
            message = "RingtoneManager context is null",
            diagnostics = diagnostics,
            playbackMethodUsed = "NONE",
            errorDetails = "Context is null"
        )

        return try {
            // ALWAYS use TYPE_NOTIFICATION to ensure non-looping playback
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)

            val ringtone = RingtoneManager.getRingtone(ctx, uri)
            if (ringtone != null) {
                synchronized(playerLock) {
                    activeRingtone = ringtone
                }
                ringtone.play()

                // Safeguard: auto-stop after 1.2s to prevent runaway looping ringtones
                playerScope.launch {
                    delay(1200L)
                    synchronized(playerLock) {
                        try {
                            if (ringtone.isPlaying) {
                                ringtone.stop()
                            }
                        } catch (_: Throwable) { }
                        if (activeRingtone === ringtone) {
                            activeRingtone = null
                        }
                        audioBridge.abandonAudioFocus()
                    }
                }

                ImpactPipelineLogger.log(
                    stage = PipelineStage.AUDIO_ALERT,
                    message = "Alert beep played via RingtoneManager fallback (isTest=$isTest)"
                )
                AudioPlaybackResult(
                    state = AudioPlaybackState.SUCCESS,
                    message = if (isTest) "Test beep played via system ringtone." else "Impact alert tone played via system ringtone.",
                    diagnostics = diagnostics,
                    playbackMethodUsed = "RINGTONE_MANAGER"
                )
            } else {
                throw IllegalStateException("System default ringtone returned null")
            }
        } catch (e: Throwable) {
            Log.e(TAG, "RingtoneManager fallback failed: ${e.message}", e)
            ImpactPipelineLogger.log(
                stage = PipelineStage.AUDIO_ALERT,
                message = "All audio alert playbacks failed: ${e.message}",
                isWarning = true
            )
            AudioPlaybackResult(
                state = AudioPlaybackState.FAILED,
                message = "Audio playback failed on this device: ${e.message}",
                diagnostics = diagnostics,
                playbackMethodUsed = "NONE",
                errorDetails = e.message
            )
        }
    }

    override fun stopPlayback() {
        synchronized(playerLock) {
            _isEmergencyAlarmActive.value = false
            emergencyAlarmJob?.cancel()
            emergencyAlarmJob = null
            stopPlaybackInternal()
            audioBridge.abandonAudioFocus()
            _lastPlaybackResult.value = AudioPlaybackResult(
                state = AudioPlaybackState.IDLE,
                message = "Playback stopped."
            )
        }
    }

    private fun stopPlaybackInternal() {
        try {
            activeMediaPlayer?.let { mp ->
                if (mp.isPlaying) {
                    mp.stop()
                }
                mp.release()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping active media player: ${e.message}")
        } finally {
            activeMediaPlayer = null
        }

        try {
            activeToneGenerator?.let { tg ->
                tg.stopTone()
                tg.release()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping active tone generator: ${e.message}")
        } finally {
            activeToneGenerator = null
        }

        try {
            activeRingtone?.let { rt ->
                if (rt.isPlaying) {
                    rt.stop()
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping active ringtone: ${e.message}")
        } finally {
            activeRingtone = null
        }
    }

    override fun getDiagnostics(): AudioDiagnosticsInfo {
        val ringerModeStr = when (audioBridge.ringerMode) {
            AudioManager.RINGER_MODE_NORMAL -> "NORMAL"
            AudioManager.RINGER_MODE_VIBRATE -> "VIBRATE"
            AudioManager.RINGER_MODE_SILENT -> "SILENT"
            else -> "UNKNOWN"
        }

        val curVol = audioBridge.getStreamVolume(AudioManager.STREAM_NOTIFICATION)
        val maxVol = audioBridge.getStreamMaxVolume(AudioManager.STREAM_NOTIFICATION)
        val isMuted = curVol <= 0 || audioBridge.ringerMode == AudioManager.RINGER_MODE_SILENT

        var resourceValid = false
        if (context != null) {
            try {
                context.resources.openRawResourceFd(R.raw.loca_alert_beep)?.use { afd ->
                    resourceValid = afd.length > 0
                }
            } catch (_: Throwable) {
                resourceValid = false
            }
        }

        val actionableWarning = when {
            curVol <= 0 -> "⚠️ Device volume is set to 0. Increase volume to hear emergency siren."
            audioBridge.ringerMode == AudioManager.RINGER_MODE_SILENT -> "🔇 Device is in Silent mode. System alarms use the Alarm stream."
            audioBridge.ringerMode == AudioManager.RINGER_MODE_VIBRATE -> "📳 Device is in Vibrate mode. System alarms use the Alarm stream."
            audioBridge.isBluetoothA2dpOn -> "📡 Audio is routed to a connected Bluetooth device."
            audioBridge.isWiredHeadsetOn -> "🎧 Audio is routed to a connected wired headset."
            else -> null
        }

        return AudioDiagnosticsInfo(
            ringerMode = ringerModeStr,
            streamType = "STREAM_NOTIFICATION / STREAM_ALARM",
            currentVolume = curVol,
            maxVolume = maxVol,
            isVolumeMuted = isMuted,
            audioFocusGranted = true,
            isWiredHeadsetOn = audioBridge.isWiredHeadsetOn,
            isBluetoothA2dpOn = audioBridge.isBluetoothA2dpOn,
            isSpeakerphoneOn = audioBridge.isSpeakerphoneOn,
            bundledResourceValid = resourceValid,
            actionableWarning = actionableWarning
        )
    }
}
