package com.loca.app.core.sensor

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.HandlerThread
import android.os.PowerManager
import android.util.Log
import com.loca.app.core.diagnostics.ImpactPipelineLogger
import com.loca.app.core.diagnostics.PipelineStage
import com.loca.app.core.detection.*
import com.loca.app.data.model.AccidentSensitivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Phase 3: High-Performance Lifecycle-Safe Sensor Acquisition Engine.
 * Operates on a dedicated background HandlerThread, maintains a bounded ring buffer,
 * performs anti-spike gravity separation, holds a partial WakeLock to survive screen-off,
 * and publishes detected impact events.
 */
class PhoneImpactSensorEngine(
    private val context: Context,
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.Default),
    val decisionEngine: ImpactEventDecisionEngine = ImpactEventDecisionEngine()
) : SensorEventListener {

    companion object {
        private const val TAG = "PhoneImpactSensorEngine"
        private const val RING_BUFFER_SIZE = 300 // ~5.0s buffer at 60Hz
        private const val POST_CANDIDATE_WINDOW_MS = 1000L // 1.0s post-trigger observation window
        private const val SENSOR_WARMUP_DURATION_MS = 2000L // 2.0s settling period for sensor hardware & gravity filter
        private const val SENSOR_WARMUP_MIN_SAMPLES = 40L   // At least 40 samples to stabilize filters
    }

    data class LiveEngineStats(
        val totalSamples: Long = 0L,
        val currentSamplingRateHz: Float = 0f,
        val lastSampleWallClockMillis: Long = 0L,
        val isStreamStale: Boolean = false,
        val monitoringStartTimeMillis: Long = 0L,
        val lastCandidatePeakMs2: Float = 0f,
        val bufferCapacity: Int = RING_BUFFER_SIZE
    ) {
        val samplesReceived: Long get() = totalSamples
        val samplingRateHz: Float get() = currentSamplingRateHz
        val isStale: Boolean get() = isStreamStale || (monitoringStartTimeMillis > 0L && lastSampleWallClockMillis > 0L && (System.currentTimeMillis() - lastSampleWallClockMillis > 2500L))
        val uptimeMs: Long get() = if (monitoringStartTimeMillis > 0L) System.currentTimeMillis() - monitoringStartTimeMillis else 0L
    }

    data class RealSensorTestResult(
        val samplesRecorded: Int = 0,
        val peakDynamicAccel: Float = 0f,
        val peakRawAccel: Float = 9.8f,
        val freeFallDurationMs: Float = 0f,
        val classifiedEvent: ImpactEventType = ImpactEventType.NORMAL_MOTION,
        val severity: ImpactSeverity = ImpactSeverity.LOW,
        val confidence: Float = 0f,
        val detected: Boolean = false,
        val summary: String = "No impact detected",
        val durationMs: Long = (samplesRecorded * 16.6f).toLong(),
        val peakAcceleration: Float = peakDynamicAccel,
        val verdict: String = summary,
        val detectedEvent: ImpactEvent? = null,
        val thresholdMs2: Float = 18.0f,
        val stateName: String = if (detected) "EVENT_CLASSIFIED" else "NO_IMPACT_DETECTED",
        val reason: String = summary
    )

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
    private var wakeLock: PowerManager.WakeLock? = null
    private val capabilityManager = DeviceSensorCapabilityManager(context)
    private val preprocessor = SensorSignalPreprocessor()

    private var sensorThread: HandlerThread? = null
    private var sensorHandler: Handler? = null

    // Bounded ring buffer of pre-allocated capacity
    private val sampleBuffer = ArrayList<SensorSample>(RING_BUFFER_SIZE)
    private val bufferLock = Any()

    // Temporary storage for multi-sensor fusion per timestep
    @Volatile private var latestLinearX: Float? = null
    @Volatile private var latestLinearY: Float? = null
    @Volatile private var latestLinearZ: Float? = null
    @Volatile private var latestGravityX: Float? = null
    @Volatile private var latestGravityY: Float? = null
    @Volatile private var latestGravityZ: Float? = null
    @Volatile private var latestGyroX: Float? = null
    @Volatile private var latestGyroY: Float? = null
    @Volatile private var latestGyroZ: Float? = null
    @Volatile private var latestRotationVector: FloatArray? = null
    @Volatile private var latestPressure: Float? = null
    @Volatile private var latestProximity: Float? = null

    @Volatile var motionContext: DeviceMotionContext = DeviceMotionContext()

    private val _isMonitoring = MutableStateFlow(false)
    val isMonitoring: StateFlow<Boolean> = _isMonitoring.asStateFlow()

    private val _monitoringState = MutableStateFlow(ImpactMonitoringState.DISABLED)
    val monitoringState: StateFlow<ImpactMonitoringState> = _monitoringState.asStateFlow()

    private val _capabilityReport = MutableStateFlow(capabilityManager.inspectCapabilities())
    val capabilityReport: StateFlow<SensorCapabilityReport> = _capabilityReport.asStateFlow()

    private val _impactEvents = MutableSharedFlow<ImpactEvent>(extraBufferCapacity = 16)
    val impactEvents: SharedFlow<ImpactEvent> = _impactEvents.asSharedFlow()

    private val _liveSample = MutableStateFlow<SensorSample?>(null)
    val liveSample: StateFlow<SensorSample?> = _liveSample.asStateFlow()

    private val _liveStats = MutableStateFlow(LiveEngineStats())
    val liveStats: StateFlow<LiveEngineStats> = _liveStats.asStateFlow()

    private var monitoringStartTime = 0L
    private var lastRateCalcTime = 0L
    private var samplesSinceLastRateCalc = 0L
    private var currentRateHz = 0f

    @Volatile private var isRecordingRealTest = false
    private val realTestSamples = mutableListOf<SensorSample>()

    private var activeAnalysisJob: Job? = null

    var sensitivity: AccidentSensitivity
        get() = decisionEngine.sensitivity
        set(value) {
            decisionEngine.sensitivity = value
        }

    /**
     * Starts sensor monitoring on dedicated background thread and acquires partial WakeLock.
     */
    @Synchronized
    fun startMonitoring(samplingPeriodMicros: Int = SensorManager.SENSOR_DELAY_GAME): Boolean {
        if (_isMonitoring.value) return true

        if (sensorManager == null) {
            Log.e(TAG, "SensorManager unavailable")
            ImpactPipelineLogger.log(
                stage = PipelineStage.SENSOR_MANAGER,
                message = "SensorManager unavailable on device",
                isWarning = true
            )
            _isMonitoring.value = false
            _monitoringState.value = ImpactMonitoringState.DISABLED
            return false
        }

        val capabilities = capabilityManager.inspectCapabilities()
        _capabilityReport.value = capabilities

        if (!capabilities.hasAccelerometer) {
            Log.e(TAG, "Device lacks accelerometer. Monitoring cannot start.")
            ImpactPipelineLogger.log(
                stage = PipelineStage.SENSOR_MANAGER,
                message = "Device lacks accelerometer. Cannot start.",
                isWarning = true
            )
            _isMonitoring.value = false
            _monitoringState.value = ImpactMonitoringState.DISABLED
            return false
        }

        // Acquire partial WakeLock to prevent CPU sleep during sensor monitoring
        try {
            if (wakeLock == null) {
                wakeLock = powerManager?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Loca:ImpactSensorEngineWakeLock")?.apply {
                    setReferenceCounted(false)
                }
            }
            wakeLock?.acquire(24 * 60 * 60 * 1000L) // up to 24 hours while monitoring is active
        } catch (e: Exception) {
            Log.w(TAG, "Could not acquire partial WakeLock: ${e.message}")
        }

        // Start dedicated HandlerThread to keep onSensorChanged off main thread
        val thread = HandlerThread("LocaImpactSensorThread", android.os.Process.THREAD_PRIORITY_MORE_FAVORABLE)
        thread.start()
        val handler = Handler(thread.looper)
        sensorThread = thread
        sensorHandler = handler

        val accel = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val linearAccel = sensorManager.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
        val gyro = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
        val gravity = sensorManager.getDefaultSensor(Sensor.TYPE_GRAVITY)
        val rotVec = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            ?: sensorManager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
        val pressure = sensorManager.getDefaultSensor(Sensor.TYPE_PRESSURE)

        // Register available sensors
        val accelOk = accel?.let { sensorManager.registerListener(this, it, samplingPeriodMicros, handler) } ?: false
        val linearOk = linearAccel?.let { sensorManager.registerListener(this, it, samplingPeriodMicros, handler) } ?: false
        val gyroOk = gyro?.let { sensorManager.registerListener(this, it, samplingPeriodMicros, handler) } ?: false
        gravity?.let { sensorManager.registerListener(this, it, samplingPeriodMicros, handler) }
        rotVec?.let { sensorManager.registerListener(this, it, samplingPeriodMicros, handler) }
        pressure?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL, handler) }

        _isMonitoring.value = true
        monitoringStartTime = System.currentTimeMillis()
        lastRateCalcTime = monitoringStartTime
        samplesSinceLastRateCalc = 0L
        _liveStats.value = LiveEngineStats(monitoringStartTimeMillis = monitoringStartTime)

        val targetState = if (capabilities.isDegraded) ImpactMonitoringState.DEGRADED else ImpactMonitoringState.MONITORING
        _monitoringState.value = targetState
        decisionEngine.stateMachine.transitionTo(targetState)

        ImpactPipelineLogger.log(
            stage = PipelineStage.SENSOR_MANAGER,
            message = "Monitoring STARTED (Accel: $accelOk, LinAccel: $linearOk, Gyro: $gyroOk, State: $targetState)"
        )
        Log.i(TAG, "PhoneImpactSensorEngine started successfully (State: $targetState, Degraded: ${capabilities.isDegraded})")
        return true
    }

    /**
     * Stops monitoring and releases hardware listeners, thread, and WakeLock.
     */
    @Synchronized
    fun stopMonitoring() {
        if (!_isMonitoring.value) return

        sensorManager?.unregisterListener(this)
        sensorThread?.quitSafely()
        sensorThread = null
        sensorHandler = null

        try {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error releasing WakeLock: ${e.message}")
        }

        synchronized(bufferLock) {
            sampleBuffer.clear()
        }
        preprocessor.reset()
        decisionEngine.reset()
        activeAnalysisJob?.cancel()
        activeAnalysisJob = null

        _isMonitoring.value = false
        _monitoringState.value = ImpactMonitoringState.DISABLED
        decisionEngine.stateMachine.transitionTo(ImpactMonitoringState.DISABLED)

        ImpactPipelineLogger.log(
            stage = PipelineStage.SENSOR_MANAGER,
            message = "Monitoring STOPPED. Hardware listeners unregistered cleanly."
        )
        Log.i(TAG, "PhoneImpactSensorEngine stopped")
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null || !_isMonitoring.value) return

        val nowWall = System.currentTimeMillis()
        val nowNanos = event.timestamp

        when (event.sensor.type) {
            Sensor.TYPE_LINEAR_ACCELERATION -> {
                latestLinearX = event.values[0]
                latestLinearY = event.values[1]
                latestLinearZ = event.values[2]
            }
            Sensor.TYPE_GYROSCOPE -> {
                latestGyroX = event.values[0]
                latestGyroY = event.values[1]
                latestGyroZ = event.values[2]
            }
            Sensor.TYPE_GRAVITY -> {
                latestGravityX = event.values[0]
                latestGravityY = event.values[1]
                latestGravityZ = event.values[2]
            }
            Sensor.TYPE_ROTATION_VECTOR, Sensor.TYPE_GAME_ROTATION_VECTOR -> {
                latestRotationVector = event.values.clone()
            }
            Sensor.TYPE_PRESSURE -> {
                latestPressure = event.values[0]
            }
            Sensor.TYPE_ACCELEROMETER -> {
                // Main pipeline trigger sample
                val sample = preprocessor.processSample(
                    timestampNanos = nowNanos,
                    wallClockMillis = nowWall,
                    rawX = event.values[0],
                    rawY = event.values[1],
                    rawZ = event.values[2],
                    hardwareLinearX = latestLinearX,
                    hardwareLinearY = latestLinearY,
                    hardwareLinearZ = latestLinearZ,
                    hardwareGravityX = latestGravityX,
                    hardwareGravityY = latestGravityY,
                    hardwareGravityZ = latestGravityZ,
                    gyroX = latestGyroX,
                    gyroY = latestGyroY,
                    gyroZ = latestGyroZ,
                    rotationVector = latestRotationVector,
                    pressureHpa = latestPressure,
                    proximityCm = latestProximity
                )

                // Real test recording if active
                if (isRecordingRealTest) {
                    synchronized(realTestSamples) {
                        realTestSamples.add(sample)
                    }
                }

                // Live rate and UI sample tracking
                samplesSinceLastRateCalc++
                val timeSinceLastRate = nowWall - lastRateCalcTime
                if (timeSinceLastRate >= 500L) {
                    currentRateHz = (samplesSinceLastRateCalc * 1000f) / timeSinceLastRate
                    lastRateCalcTime = nowWall
                    samplesSinceLastRateCalc = 0L
                }

                // Throttle live sample emissions to avoid UI flooding
                if (sample.timestampNanos % 3L == 0L || _liveSample.value == null) {
                    _liveSample.value = sample
                    _liveStats.value = LiveEngineStats(
                        totalSamples = preprocessor.totalSamples,
                        currentSamplingRateHz = currentRateHz,
                        lastSampleWallClockMillis = nowWall,
                        isStreamStale = false,
                        monitoringStartTimeMillis = monitoringStartTime,
                        lastCandidatePeakMs2 = _liveStats.value.lastCandidatePeakMs2
                    )
                }

                // Add to bounded ring buffer
                var candidateTriggered = false
                var triggerTimeNanos = 0L
                synchronized(bufferLock) {
                    if (sampleBuffer.size >= RING_BUFFER_SIZE) {
                        sampleBuffer.removeAt(0)
                    }
                    sampleBuffer.add(sample)

                    val timeSinceStart = nowWall - monitoringStartTime
                    val isWarmedUp = timeSinceStart >= SENSOR_WARMUP_DURATION_MS && preprocessor.totalSamples >= SENSOR_WARMUP_MIN_SAMPLES

                    if (isWarmedUp && activeAnalysisJob == null && decisionEngine.isCandidateTrigger(sample)) {
                        candidateTriggered = true
                        triggerTimeNanos = sample.timestampNanos
                        _liveStats.value = _liveStats.value.copy(lastCandidatePeakMs2 = sample.dynamicAccelMagnitude)

                        ImpactPipelineLogger.log(
                            stage = PipelineStage.CANDIDATE_DETECTOR,
                            message = "Candidate impulse detected! DynAccel: ${"%.2f".format(sample.dynamicAccelMagnitude)} m/s² (threshold: ${decisionEngine.candidateDetector.getThresholdMs2()} m/s²)",
                            sampleCount = preprocessor.totalSamples,
                            rawAccelMag = sample.rawAccelMagnitude,
                            dynamicAccelMag = sample.dynamicAccelMagnitude,
                            peakAccelMag = sample.dynamicAccelMagnitude
                        )
                    }
                }

                if (candidateTriggered) {
                    onCandidateTriggered(triggerTimeNanos)
                }
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        // Track accuracy degradation if necessary
    }

    private fun onCandidateTriggered(triggerTimestampNanos: Long) {
        Log.d(TAG, "Candidate impact impulse detected at $triggerTimestampNanos! Collecting post-candidate window...")
        decisionEngine.stateMachine.transitionTo(ImpactMonitoringState.CANDIDATE_DETECTED)

        activeAnalysisJob = scope.launch {
            // Wait for post-event observation window to settle
            delay(POST_CANDIDATE_WINDOW_MS)

            val windowSnapshot: List<SensorSample>
            synchronized(bufferLock) {
                windowSnapshot = ArrayList(sampleBuffer)
            }

            if (windowSnapshot.isNotEmpty()) {
                // Dynamically locate the candidate peak within +/- 400ms of trigger timestamp
                var bestCandidateIndex = 0
                var bestPeakDyn = 0f
                for (i in windowSnapshot.indices) {
                    val s = windowSnapshot[i]
                    val timeDiffNanos = kotlin.math.abs(s.timestampNanos - triggerTimestampNanos)
                    if (timeDiffNanos < 400_000_000L && s.dynamicAccelMagnitude > bestPeakDyn) {
                        bestPeakDyn = s.dynamicAccelMagnitude
                        bestCandidateIndex = i
                    }
                }
                // Fallback: search highest dynamic peak across entire window snapshot
                if (bestPeakDyn < 12f) {
                    for (i in windowSnapshot.indices) {
                        if (windowSnapshot[i].dynamicAccelMagnitude > bestPeakDyn) {
                            bestPeakDyn = windowSnapshot[i].dynamicAccelMagnitude
                            bestCandidateIndex = i
                        }
                    }
                }

                val qualityMetrics = preprocessor.getQualityMetrics()
                val features = decisionEngine.featureExtractor.extractFeatures(
                    samples = windowSnapshot,
                    candidateIndex = bestCandidateIndex,
                    motionContext = motionContext,
                    signalQualityScore = qualityMetrics.qualityScore
                )

                ImpactPipelineLogger.log(
                    stage = PipelineStage.FEATURE_EXTRACTOR,
                    message = "Features extracted: PeakDyn=${"%.1f".format(features.peakDynamicAccelMagnitude)} m/s², FreeFall=${features.freeFallDurationMs.toInt()}ms, Jerk=${features.maxJerk.toInt()} m/s³, Stillness=${features.postEventStationary}",
                    peakAccelMag = features.peakDynamicAccelMagnitude
                )

                val event = decisionEngine.evaluateWindow(
                    windowSamples = windowSnapshot,
                    candidateIndex = bestCandidateIndex,
                    motionContext = motionContext,
                    signalQualityScore = qualityMetrics.qualityScore
                )

                if (event != null) {
                    Log.w(TAG, "Impact Event classified: ${event.eventType} (Severity: ${event.severity}, Conf: ${event.confidenceScore})")
                    ImpactPipelineLogger.log(
                        stage = PipelineStage.CLASSIFIER,
                        message = "Event ACCEPTED: ${event.eventType.name} (${event.severity.name}, Conf: ${(event.confidenceScore * 100).toInt()}%) - ${event.primaryReason}",
                        peakAccelMag = event.peakAcceleration,
                        eventType = event.eventType.name,
                        confidence = event.confidenceScore,
                        severity = event.severity.name
                    )

                    _impactEvents.emit(event)
                    _monitoringState.value = decisionEngine.stateMachine.state
                } else {
                    val returnState = if (_capabilityReport.value.isDegraded) ImpactMonitoringState.DEGRADED else ImpactMonitoringState.MONITORING
                    decisionEngine.stateMachine.transitionTo(returnState)
                    _monitoringState.value = returnState

                    ImpactPipelineLogger.log(
                        stage = PipelineStage.DECISION_ENGINE,
                        message = "Impulse evaluated: Suppressed or within normal motion baseline (Returned to $returnState)",
                        peakAccelMag = bestPeakDyn
                    )
                }
            }
            activeAnalysisJob = null
        }
    }

    fun startRealSensorRecording() {
        synchronized(realTestSamples) {
            realTestSamples.clear()
            isRecordingRealTest = true
        }
        ImpactPipelineLogger.log(
            stage = PipelineStage.SENSOR_MANAGER,
            message = "Real Sensor Test recording STARTED. Buffering live hardware samples..."
        )
    }

    fun stopAndEvaluateRealSensorRecording(): RealSensorTestResult {
        val snapshot: List<SensorSample>
        synchronized(realTestSamples) {
            isRecordingRealTest = false
            snapshot = ArrayList(realTestSamples)
            realTestSamples.clear()
        }

        val threshold = decisionEngine.candidateDetector.getThresholdMs2()

        if (snapshot.isEmpty()) {
            val state = if (sensorManager == null) "SENSOR_NOT_REGISTERED" else "WAITING_FOR_SAMPLES"
            val errorReason = if (sensorManager == null) "SensorManager unavailable on this hardware" else "No live accelerometer samples received during recording window."
            ImpactPipelineLogger.log(
                stage = PipelineStage.SENSOR_MANAGER,
                message = "Real Sensor Test completed with 0 samples: $errorReason",
                isWarning = true
            )
            return RealSensorTestResult(
                samplesRecorded = 0,
                peakDynamicAccel = 0f,
                peakRawAccel = 0f,
                freeFallDurationMs = 0f,
                classifiedEvent = ImpactEventType.NORMAL_MOTION,
                severity = ImpactSeverity.LOW,
                confidence = 0f,
                detected = false,
                thresholdMs2 = threshold,
                stateName = state,
                reason = errorReason,
                summary = "NO SAMPLES RECEIVED ($state): Verify accelerometer permissions and hardware stream."
            )
        }

        var maxDyn = 0f
        var maxIndex = 0
        var maxRaw = 0f
        for (i in snapshot.indices) {
            if (snapshot[i].dynamicAccelMagnitude > maxDyn) {
                maxDyn = snapshot[i].dynamicAccelMagnitude
                maxIndex = i
            }
            if (snapshot[i].rawAccelMagnitude > maxRaw) {
                maxRaw = snapshot[i].rawAccelMagnitude
            }
        }

        val features = decisionEngine.featureExtractor.extractFeatures(
            samples = snapshot,
            candidateIndex = maxIndex,
            motionContext = motionContext,
            signalQualityScore = preprocessor.getQualityMetrics().qualityScore
        )
        val freeFall = decisionEngine.freeFallDetector.evaluate(features)
        val contextAssess = decisionEngine.contextAnalyzer.analyzeContext(features, motionContext)
        val classification = decisionEngine.classifier.classify(features, freeFall, contextAssess)
        val confidence = decisionEngine.confidenceEstimator.estimateConfidence(classification, features, freeFall, contextAssess)

        val hasImpact = classification.eventType != ImpactEventType.NORMAL_MOTION && maxDyn >= threshold

        val stateName = if (hasImpact) "EVENT_CLASSIFIED" else "NO_IMPACT_DETECTED"
        val reasonText = if (hasImpact) {
            "Detected ${classification.eventType.label} (${"%.1f".format(maxDyn)} m/s² dynamic peak, ${(confidence.finalConfidenceScore * 100).toInt()}% confidence)."
        } else {
            "Peak dynamic acceleration (${"%.1f".format(maxDyn)} m/s²) remained below threshold (${"%.1f".format(threshold)} m/s²). Motion is within safe baseline."
        }

        ImpactPipelineLogger.log(
            stage = PipelineStage.CLASSIFIER,
            message = "Real Sensor Test evaluated ($stateName): $reasonText",
            sampleCount = snapshot.size.toLong(),
            peakAccelMag = maxDyn,
            eventType = classification.eventType.name,
            confidence = confidence.finalConfidenceScore,
            severity = classification.severity.name
        )

        return RealSensorTestResult(
            samplesRecorded = snapshot.size,
            peakDynamicAccel = maxDyn,
            peakRawAccel = maxRaw,
            freeFallDurationMs = features.freeFallDurationMs,
            classifiedEvent = classification.eventType,
            severity = classification.severity,
            confidence = confidence.finalConfidenceScore,
            detected = hasImpact,
            thresholdMs2 = threshold,
            stateName = stateName,
            reason = reasonText,
            summary = reasonText
        )
    }

    fun getQualityMetrics() = preprocessor.getQualityMetrics()
}
