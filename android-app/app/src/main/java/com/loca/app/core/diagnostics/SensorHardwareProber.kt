package com.loca.app.core.diagnostics

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.TriggerEvent
import android.hardware.TriggerEventListener
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

/**
 * Phase 3 & 4: Hardware Sensor Prober and Live Test Harness.
 * Uses Android SensorManager to dynamically probe and test actual device sensors.
 * Never invents sensor specifications. Explicitly tracks real event counts,
 * sampling frequency, numeric validity, and stagnation.
 */
class SensorHardwareProber(
    private val context: Context
) : SensorEventListener {

    companion object {
        private const val TAG = "SensorHardwareProber"
        private const val STAGNATION_WINDOW_SAMPLES = 50
    }

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager

    private var workerThread: HandlerThread? = null
    private var workerHandler: Handler? = null

    // Track real-time diagnostics per sensor type
    private val readingsMap = ConcurrentHashMap<Int, LiveReadingTracker>()
    private val _sensorItems = MutableStateFlow<List<SensorDiagnosticItem>>(emptyList())
    val sensorItems: StateFlow<List<SensorDiagnosticItem>> = _sensorItems.asStateFlow()

    private val _isTestingActive = MutableStateFlow(false)
    val isTestingActive: StateFlow<Boolean> = _isTestingActive.asStateFlow()

    private val triggerListener = object : TriggerEventListener() {
        override fun onTrigger(event: TriggerEvent?) {
            if (event == null || !_isTestingActive.value) return
            val type = event.sensor.type
            val tracker = readingsMap[type] ?: return
            val nowWall = System.currentTimeMillis()
            val nowNanos = event.timestamp

            if (tracker.eventCount == 0L) {
                tracker.firstEventWallClockMillis = nowWall
            }
            tracker.eventCount++
            tracker.lastEventTimestampNanos = nowNanos
            tracker.lastEventWallClockMillis = nowWall
            tracker.isFinite = true
            tracker.latestValues = event.values.clone()
            updateSingleSensorState(type, tracker)
        }
    }

    private data class LiveReadingTracker(
        val sensorType: Int,
        val sensorName: String,
        var eventCount: Long = 0L,
        var firstEventWallClockMillis: Long = 0L,
        var lastEventTimestampNanos: Long = 0L,
        var lastEventWallClockMillis: Long = 0L,
        var latestValues: FloatArray = FloatArray(0),
        var isFinite: Boolean = true,
        var registrationSucceeded: Boolean = false,
        var failureReason: String? = null,
        val recentValuesHistory: ArrayDeque<FloatArray> = ArrayDeque(STAGNATION_WINDOW_SAMPLES)
    )

    init {
        refreshSensorAvailability()
    }

    /**
     * Enumerates actual hardware sensors present on the device.
     */
    @Synchronized
    fun refreshSensorAvailability(): List<SensorDiagnosticItem> {
        val targets = listOf(
            TargetSensorDef(
                Sensor.TYPE_ACCELEROMETER,
                "Accelerometer",
                SensorRequirement.REQUIRED,
                "Gently tilt the device in different orientations and observe dynamic changes along X, Y, and Z axes."
            ),
            TargetSensorDef(
                Sensor.TYPE_LINEAR_ACCELERATION,
                "Linear Acceleration",
                SensorRequirement.RECOMMENDED,
                "Gently slide or move the phone horizontally. Observe movement acceleration excluding gravity."
            ),
            TargetSensorDef(
                Sensor.TYPE_GYROSCOPE,
                "Gyroscope",
                SensorRequirement.RECOMMENDED,
                "Slowly rotate the phone around each axis and observe angular velocity in rad/s."
            ),
            TargetSensorDef(
                Sensor.TYPE_GRAVITY,
                "Gravity Sensor",
                SensorRequirement.OPTIONAL,
                "Gently reorient the device and observe how the static 9.8 m/s² gravity vector shifts."
            ),
            TargetSensorDef(
                Sensor.TYPE_ROTATION_VECTOR,
                "Rotation Vector",
                SensorRequirement.OPTIONAL,
                "Slowly turn the device in 3D space to observe unit quaternion orientation changes."
            ),
            TargetSensorDef(
                Sensor.TYPE_GAME_ROTATION_VECTOR,
                "Game Rotation Vector",
                SensorRequirement.OPTIONAL,
                "Rotate the phone in 3D space to test relative orientation tracking without magnetic bias."
            ),
            TargetSensorDef(
                Sensor.TYPE_MAGNETIC_FIELD,
                "Magnetic Field (Compass)",
                SensorRequirement.OPTIONAL,
                "Rotate the device away from metal to observe geomagnetic field strength in microteslas (µT)."
            ),
            TargetSensorDef(
                Sensor.TYPE_PRESSURE,
                "Barometer (Pressure)",
                SensorRequirement.OPTIONAL,
                "Observe ambient atmospheric pressure in hPa. Note stability without artificial pressure spikes."
            ),
            TargetSensorDef(
                Sensor.TYPE_PROXIMITY,
                "Proximity Sensor",
                SensorRequirement.OPTIONAL,
                "Wave your hand over the top edge of the screen to observe distance detection."
            ),
            TargetSensorDef(
                Sensor.TYPE_SIGNIFICANT_MOTION,
                "Significant Motion Trigger",
                SensorRequirement.OPTIONAL,
                "Hardware trigger indicating substantial device movement when device is in pocket/standby."
            ),
            TargetSensorDef(
                Sensor.TYPE_STEP_DETECTOR,
                "Step Detector",
                SensorRequirement.OPTIONAL,
                "Take a few gentle steps with the phone to observe hardware step trigger pulses."
            )
        )

        val items = mutableListOf<SensorDiagnosticItem>()

        if (sensorManager == null) {
            targets.forEach { target ->
                items.add(
                    SensorDiagnosticItem(
                        sensorType = target.type,
                        typeName = target.typeName,
                        name = "Unavailable",
                        vendor = "Unknown",
                        version = 0,
                        powerMa = 0f,
                        maxRange = 0f,
                        resolution = 0f,
                        minDelayMicros = 0,
                        requirement = target.requirement,
                        isAvailable = false,
                        registrationResult = "UNSUPPORTED",
                        testStatus = if (target.requirement == SensorRequirement.REQUIRED) SensorTestStatus.FAIL else SensorTestStatus.UNSUPPORTED,
                        statusExplanation = "Android SensorManager system service is missing or disabled on this device.",
                        safeTestInstruction = target.instruction
                    )
                )
            }
            _sensorItems.value = items
            return items
        }

        targets.forEach { target ->
            val sensor = sensorManager.getDefaultSensor(target.type)
            val isAvailable = sensor != null
            val existingTracker = readingsMap[target.type]
            val isTriggerOrOnChange = isTriggerOrOnChangeSensor(target.type)

            val registrationResult = when {
                !isAvailable -> if (target.requirement == SensorRequirement.OPTIONAL) "UNSUPPORTED" else "NOT_PRESENT"
                existingTracker != null -> if (existingTracker.registrationSucceeded) "SUCCESS" else "FAILED"
                else -> "NOT_ATTEMPTED"
            }

            val testStatus = when {
                !isAvailable -> {
                    when (target.requirement) {
                        SensorRequirement.REQUIRED -> SensorTestStatus.FAIL
                        SensorRequirement.RECOMMENDED -> SensorTestStatus.WARNING
                        SensorRequirement.OPTIONAL -> SensorTestStatus.UNSUPPORTED
                    }
                }
                existingTracker != null && !existingTracker.registrationSucceeded -> SensorTestStatus.FAIL
                existingTracker != null && existingTracker.eventCount > 0 -> {
                    if (existingTracker.isFinite) SensorTestStatus.PASS else SensorTestStatus.FAIL
                }
                existingTracker != null && isTriggerOrOnChange && existingTracker.registrationSucceeded -> {
                    if (_isTestingActive.value) SensorTestStatus.PASS else SensorTestStatus.NOT_TESTED
                }
                _isTestingActive.value -> SensorTestStatus.TESTING
                else -> SensorTestStatus.NOT_TESTED
            }

            val explanation = when {
                !isAvailable -> when (target.requirement) {
                    SensorRequirement.REQUIRED -> "CRITICAL: Required sensor hardware is absent from this device. Crash detection cannot operate."
                    SensorRequirement.RECOMMENDED -> "DEGRADED: Sensor not present on this hardware. Operating in single-accelerometer mode with software gravity separation."
                    SensorRequirement.OPTIONAL -> "UNSUPPORTED: Sensor hardware is not present on this device model. LOCA functions normally without it."
                }
                existingTracker != null && !existingTracker.registrationSucceeded -> {
                    "FAIL: Listener registration returned false or threw error: ${existingTracker.failureReason ?: "Unknown driver error"}"
                }
                existingTracker != null && existingTracker.eventCount > 0 -> {
                    if (existingTracker.isFinite) {
                        if (target.type == Sensor.TYPE_PROXIMITY) {
                            val dist = existingTracker.latestValues.firstOrNull() ?: 0f
                            val maxR = sensor?.maximumRange ?: 5f
                            "PASS: Proximity responding. Current reading: ${dist} cm (Range: 0 - ${maxR} cm). Wave hand over top edge to toggle."
                        } else {
                            "PASS: Received ${existingTracker.eventCount} valid hardware events. Readings are finite and responsive."
                        }
                    } else {
                        "FAIL: Received non-finite numerical values (NaN or Infinite)."
                    }
                }
                existingTracker != null && isTriggerOrOnChange && existingTracker.registrationSucceeded -> {
                    "STANDBY / READY: Listener registered successfully. Sensor is an on-change trigger that remains idle until physical movement, step, or proximity state change occurs."
                }
                _isTestingActive.value -> "Listener active. Awaiting hardware sensor events..."
                else -> "Hardware detected and available. Ready for live testing."
            }

            val liveReading = existingTracker?.let { tracker ->
                if (tracker.eventCount > 0) {
                    val durationSec = (tracker.lastEventWallClockMillis - tracker.firstEventWallClockMillis).coerceAtLeast(1L) / 1000f
                    val rate = if (durationSec > 0.05f) (tracker.eventCount / durationSec) else 0f
                    val avgIntervalMs = if (tracker.eventCount > 1) (durationSec * 1000f / tracker.eventCount) else 0f
                    LiveSensorReading(
                        sensorType = tracker.sensorType,
                        sensorName = tracker.sensorName,
                        values = tracker.latestValues.clone(),
                        lastEventTimestampNanos = tracker.lastEventTimestampNanos,
                        lastEventWallClockMillis = tracker.lastEventWallClockMillis,
                        eventCount = tracker.eventCount,
                        currentSamplingRateHz = rate,
                        averageIntervalMs = avgIntervalMs,
                        isFinite = tracker.isFinite,
                        isStagnant = checkStagnation(tracker.recentValuesHistory),
                        lastResultTimeMillis = tracker.lastEventWallClockMillis
                    )
                } else null
            }

            items.add(
                SensorDiagnosticItem(
                    sensorType = target.type,
                    typeName = target.typeName,
                    name = sensor?.name ?: "Hardware Not Present",
                    vendor = sensor?.vendor ?: "N/A",
                    version = sensor?.version ?: 0,
                    powerMa = sensor?.power ?: 0f,
                    maxRange = sensor?.maximumRange ?: 0f,
                    resolution = sensor?.resolution ?: 0f,
                    minDelayMicros = sensor?.minDelay ?: 0,
                    requirement = target.requirement,
                    isAvailable = isAvailable,
                    registrationResult = registrationResult,
                    testStatus = testStatus,
                    statusExplanation = explanation,
                    lastTestedMillis = existingTracker?.lastEventWallClockMillis,
                    liveReading = liveReading,
                    safeTestInstruction = target.instruction
                )
            )
        }

        _sensorItems.value = items
        return items
    }

    private fun isTriggerOrOnChangeSensor(type: Int): Boolean {
        return type == Sensor.TYPE_SIGNIFICANT_MOTION ||
               type == Sensor.TYPE_STEP_DETECTOR ||
               type == Sensor.TYPE_PROXIMITY
    }

    private fun registerSensorInternal(
        sensor: Sensor,
        samplingPeriodMicros: Int,
        handler: Handler?
    ): Pair<Boolean, String?> {
        if (sensor.type == Sensor.TYPE_SIGNIFICANT_MOTION) {
            return try {
                val ok = sensorManager?.requestTriggerSensor(triggerListener, sensor) ?: false
                if (ok) Pair(true, null) else Pair(false, "requestTriggerSensor returned false (driver rejected trigger request)")
            } catch (e: Exception) {
                Pair(false, e.message ?: "Exception calling requestTriggerSensor")
            }
        }

        if (sensor.type == Sensor.TYPE_STEP_DETECTOR) {
            val hasPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.ACTIVITY_RECOGNITION
                ) == PackageManager.PERMISSION_GRANTED
            } else true

            if (!hasPerm) {
                return Pair(false, "ACTIVITY_RECOGNITION runtime permission required on Android 10+")
            }
        }

        return try {
            val ok = sensorManager?.registerListener(this, sensor, samplingPeriodMicros, handler) ?: false
            if (ok) Pair(true, null) else Pair(false, "registerListener returned false (hardware driver refused)")
        } catch (e: Exception) {
            Pair(false, e.message ?: "Exception calling registerListener")
        }
    }

    /**
     * Starts live testing for all available sensors.
     */
    @Synchronized
    fun startAllSensorTests(samplingPeriodMicros: Int = SensorManager.SENSOR_DELAY_UI): Boolean {
        if (sensorManager == null) return false
        stopAllSensorTests()

        val thread = HandlerThread("SensorDiagnosticWorker", android.os.Process.THREAD_PRIORITY_MORE_FAVORABLE)
        thread.start()
        val handler = Handler(thread.looper)
        workerThread = thread
        workerHandler = handler

        _isTestingActive.value = true

        val currentItems = _sensorItems.value
        currentItems.forEach { item ->
            if (item.isAvailable) {
                val sensor = sensorManager.getDefaultSensor(item.sensorType)
                if (sensor != null) {
                    val tracker = LiveReadingTracker(
                        sensorType = item.sensorType,
                        sensorName = sensor.name ?: item.typeName
                    )
                    val (registered, reason) = registerSensorInternal(sensor, samplingPeriodMicros, handler)
                    tracker.registrationSucceeded = registered
                    tracker.failureReason = reason
                    readingsMap[item.sensorType] = tracker
                }
            }
        }

        refreshSensorAvailability()
        return true
    }

    /**
     * Starts live test for a single selected sensor type.
     */
    @Synchronized
    fun testSelectedSensor(sensorType: Int, samplingPeriodMicros: Int = SensorManager.SENSOR_DELAY_UI): Boolean {
        if (sensorManager == null) return false
        val sensor = sensorManager.getDefaultSensor(sensorType) ?: return false

        if (workerThread == null) {
            val thread = HandlerThread("SensorDiagnosticWorker", android.os.Process.THREAD_PRIORITY_MORE_FAVORABLE)
            thread.start()
            workerThread = thread
            workerHandler = Handler(thread.looper)
        }

        _isTestingActive.value = true

        val tracker = LiveReadingTracker(
            sensorType = sensorType,
            sensorName = sensor.name ?: "Sensor-$sensorType"
        )
        val (registered, reason) = registerSensorInternal(sensor, samplingPeriodMicros, workerHandler)
        tracker.registrationSucceeded = registered
        tracker.failureReason = reason
        readingsMap[sensorType] = tracker

        refreshSensorAvailability()
        return tracker.registrationSucceeded
    }

    /**
     * Stops all active sensor listeners and terminates worker thread.
     */
    @Synchronized
    fun stopAllSensorTests() {
        if (!_isTestingActive.value && workerThread == null) return

        sensorManager?.unregisterListener(this)
        val sigMotion = sensorManager?.getDefaultSensor(Sensor.TYPE_SIGNIFICANT_MOTION)
        if (sigMotion != null) {
            try {
                sensorManager.cancelTriggerSensor(triggerListener, sigMotion)
            } catch (e: Exception) {
                Log.w(TAG, "Error cancelling trigger sensor: ${e.message}")
            }
        }

        workerThread?.quitSafely()
        workerThread = null
        workerHandler = null

        _isTestingActive.value = false
        refreshSensorAvailability()
        Log.i(TAG, "All sensor diagnostic listeners stopped.")
    }

    /**
     * Clears all recorded events and resets test status.
     */
    @Synchronized
    fun clearTestResults() {
        stopAllSensorTests()
        readingsMap.clear()
        refreshSensorAvailability()
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null || !_isTestingActive.value) return

        val type = event.sensor.type
        val tracker = readingsMap[type] ?: return
        val nowWall = System.currentTimeMillis()
        val nowNanos = event.timestamp

        if (tracker.eventCount == 0L) {
            tracker.firstEventWallClockMillis = nowWall
        }

        tracker.eventCount++
        tracker.lastEventTimestampNanos = nowNanos
        tracker.lastEventWallClockMillis = nowWall

        var allFinite = true
        for (v in event.values) {
            if (v.isNaN() || v.isInfinite()) {
                allFinite = false
                break
            }
        }
        tracker.isFinite = allFinite
        tracker.latestValues = event.values.clone()

        synchronized(tracker.recentValuesHistory) {
            if (tracker.recentValuesHistory.size >= STAGNATION_WINDOW_SAMPLES) {
                tracker.recentValuesHistory.removeFirst()
            }
            tracker.recentValuesHistory.addLast(event.values.clone())
        }

        // Throttle full UI updates so Compose doesn't choke on 50Hz updates
        if (tracker.eventCount % 5L == 0L || tracker.eventCount <= 3L) {
            updateSingleSensorState(type, tracker)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        // No-op for diagnostic logging
    }

    private fun updateSingleSensorState(sensorType: Int, tracker: LiveReadingTracker) {
        val durationSec = (tracker.lastEventWallClockMillis - tracker.firstEventWallClockMillis).coerceAtLeast(1L) / 1000f
        val rate = if (durationSec > 0.05f) (tracker.eventCount / durationSec) else 0f
        val avgIntervalMs = if (tracker.eventCount > 1) (durationSec * 1000f / tracker.eventCount) else 0f

        val liveReading = LiveSensorReading(
            sensorType = tracker.sensorType,
            sensorName = tracker.sensorName,
            values = tracker.latestValues.clone(),
            lastEventTimestampNanos = tracker.lastEventTimestampNanos,
            lastEventWallClockMillis = tracker.lastEventWallClockMillis,
            eventCount = tracker.eventCount,
            currentSamplingRateHz = rate,
            averageIntervalMs = avgIntervalMs,
            isFinite = tracker.isFinite,
            isStagnant = checkStagnation(tracker.recentValuesHistory),
            lastResultTimeMillis = tracker.lastEventWallClockMillis
        )

        val updatedList = _sensorItems.value.map { item ->
            if (item.sensorType == sensorType) {
                val newStatus = if (tracker.isFinite) SensorTestStatus.PASS else SensorTestStatus.FAIL
                val newExplanation = if (tracker.isFinite) {
                    "PASS: Received ${tracker.eventCount} hardware events @ ${"%.1f".format(rate)} Hz. Readings valid."
                } else {
                    "FAIL: Received non-finite numerical values."
                }
                item.copy(
                    registrationResult = if (tracker.registrationSucceeded) "SUCCESS" else "FAILED",
                    testStatus = newStatus,
                    statusExplanation = newExplanation,
                    lastTestedMillis = tracker.lastEventWallClockMillis,
                    liveReading = liveReading
                )
            } else item
        }
        _sensorItems.value = updatedList
    }

    private fun checkStagnation(history: ArrayDeque<FloatArray>): Boolean {
        if (history.size < STAGNATION_WINDOW_SAMPLES) return false
        val first = history.first()
        for (arr in history) {
            for (i in arr.indices) {
                if (kotlin.math.abs(arr[i] - first[i]) > 0.0001f) {
                    return false
                }
            }
        }
        return true
    }

    /**
     * Helper data definition for target sensors.
     */
    private data class TargetSensorDef(
        val type: Int,
        val typeName: String,
        val requirement: SensorRequirement,
        val instruction: String
    )
}
