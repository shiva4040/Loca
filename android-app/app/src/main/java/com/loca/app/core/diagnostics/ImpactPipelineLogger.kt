package com.loca.app.core.diagnostics

import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Diagnostic trace entry tracking a discrete event in the sensor-to-UI impact pipeline.
 */
data class PipelineTraceEntry(
    val id: Long,
    val stage: PipelineStage,
    val timestampMillis: Long = System.currentTimeMillis(),
    val sampleCount: Long = 0L,
    val rawAccelMag: Float = 0f,
    val dynamicAccelMag: Float = 0f,
    val peakAccelMag: Float = 0f,
    val eventType: String? = null,
    val confidence: Float = 0f,
    val severity: String? = null,
    val message: String,
    val isErrorOrWarning: Boolean = false
) {
    val formattedTime: String
        get() = SimpleDateFormat("HH:mm:ss.SSS", Locale.getDefault()).format(Date(timestampMillis))
}

enum class PipelineStage {
    SENSOR_MANAGER,
    PREPROCESSOR,
    RING_BUFFER,
    CANDIDATE_DETECTOR,
    FEATURE_EXTRACTOR,
    CLASSIFIER,
    DECISION_ENGINE,
    REPOSITORY,
    VIEWMODEL_UI,
    AUDIO_ALERT
}

/**
 * High-performance, privacy-safe, in-memory bounded ring-buffer diagnostic logger.
 * Enables live step-by-step tracing from SensorManager through UI without leaking personal location data.
 */
object ImpactPipelineLogger {
    private const val TAG = "LocaImpactPipeline"
    private const val MAX_TRACE_ENTRIES = 60

    private var sequenceId = 0L
    private val traceLock = Any()
    private val traceEntries = mutableListOf<PipelineTraceEntry>()

    private val _liveTrace = MutableStateFlow<List<PipelineTraceEntry>>(emptyList())
    val liveTrace: StateFlow<List<PipelineTraceEntry>> = _liveTrace.asStateFlow()

    fun log(
        stage: PipelineStage,
        message: String,
        sampleCount: Long = 0L,
        rawAccelMag: Float = 0f,
        dynamicAccelMag: Float = 0f,
        peakAccelMag: Float = 0f,
        eventType: String? = null,
        confidence: Float = 0f,
        severity: String? = null,
        isWarning: Boolean = false
    ) {
        val entry: PipelineTraceEntry
        synchronized(traceLock) {
            sequenceId++
            entry = PipelineTraceEntry(
                id = sequenceId,
                stage = stage,
                timestampMillis = System.currentTimeMillis(),
                sampleCount = sampleCount,
                rawAccelMag = rawAccelMag,
                dynamicAccelMag = dynamicAccelMag,
                peakAccelMag = peakAccelMag,
                eventType = eventType,
                confidence = confidence,
                severity = severity,
                message = message,
                isErrorOrWarning = isWarning
            )

            if (traceEntries.size >= MAX_TRACE_ENTRIES) {
                traceEntries.removeAt(0)
            }
            traceEntries.add(entry)
            _liveTrace.value = ArrayList(traceEntries)
        }

        // Emit to Android Logcat
        if (isWarning) {
            Log.w(TAG, "[${stage.name}] $message (sample#$sampleCount, dyn=${"%.2f".format(dynamicAccelMag)}, peak=${"%.2f".format(peakAccelMag)})")
        } else {
            Log.d(TAG, "[${stage.name}] $message (sample#$sampleCount, dyn=${"%.2f".format(dynamicAccelMag)}, peak=${"%.2f".format(peakAccelMag)})")
        }
    }

    fun clear() {
        synchronized(traceLock) {
            traceEntries.clear()
            _liveTrace.value = emptyList()
        }
    }
}
