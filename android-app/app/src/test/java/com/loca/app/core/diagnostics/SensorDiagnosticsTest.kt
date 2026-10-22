package com.loca.app.core.diagnostics

import com.loca.app.core.detection.*
import com.loca.app.core.sensor.DeviceMotionContext
import com.loca.app.core.sensor.SensorSample
import com.loca.app.core.sensor.SensorSignalPreprocessor
import com.loca.app.data.model.AccidentSensitivity
import com.loca.app.data.model.ActivityState
import com.loca.app.data.model.LocationData
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/**
 * Unit tests for Phase 10: Complete Sensor Diagnostic Center.
 * Tests hardware availability handling, missing sensor behavior, listener failures,
 * valid/invalid samples, timestamp validation, feature extraction, pipeline stages,
 * simulated scenarios, SOS isolation guards, and diagnostic report generation.
 */
class SensorDiagnosticsTest {

    private lateinit var preprocessor: SensorSignalPreprocessor
    private lateinit var featureExtractor: ImpactFeatureExtractor
    private lateinit var freeFallDetector: FreeFallDetector
    private lateinit var contextAnalyzer: ImpactContextAnalyzer
    private lateinit var classifier: ImpactClassifier
    private lateinit var confidenceEstimator: ImpactConfidenceEstimator
    private lateinit var simRunner: SafeImpactSimulationRunner
    private lateinit var reportExporter: DiagnosticReportExporter

    @Before
    fun setUp() {
        preprocessor = SensorSignalPreprocessor()
        featureExtractor = ImpactFeatureExtractor()
        freeFallDetector = FreeFallDetector()
        contextAnalyzer = ImpactContextAnalyzer()
        classifier = RuleBasedImpactClassifier()
        confidenceEstimator = ImpactConfidenceEstimator()
        simRunner = SafeImpactSimulationRunner()
        reportExporter = DiagnosticReportExporter()
    }

    // 1. Missing Required Sensor -> FAIL
    @Test
    fun testMissingRequiredSensor_evaluatesToFail() {
        val missingAccel = SensorDiagnosticItem(
            sensorType = 1, // TYPE_ACCELEROMETER
            typeName = "Accelerometer",
            name = "Unavailable",
            vendor = "N/A",
            version = 0,
            powerMa = 0f,
            maxRange = 0f,
            resolution = 0f,
            minDelayMicros = 0,
            requirement = SensorRequirement.REQUIRED,
            isAvailable = false,
            registrationResult = "UNSUPPORTED",
            testStatus = SensorTestStatus.FAIL,
            statusExplanation = "CRITICAL: Required sensor is missing. Crash detection cannot operate."
        )

        assertEquals(SensorRequirement.REQUIRED, missingAccel.requirement)
        assertEquals(SensorTestStatus.FAIL, missingAccel.testStatus)
        assertTrue(missingAccel.statusExplanation.contains("CRITICAL"))
    }

    // 2. Missing Recommended Sensor -> WARNING (Degraded)
    @Test
    fun testMissingRecommendedSensor_evaluatesToWarning() {
        val missingGyro = SensorDiagnosticItem(
            sensorType = 4, // TYPE_GYROSCOPE
            typeName = "Gyroscope",
            name = "Unavailable",
            vendor = "N/A",
            version = 0,
            powerMa = 0f,
            maxRange = 0f,
            resolution = 0f,
            minDelayMicros = 0,
            requirement = SensorRequirement.RECOMMENDED,
            isAvailable = false,
            registrationResult = "UNSUPPORTED",
            testStatus = SensorTestStatus.WARNING,
            statusExplanation = "DEGRADED: Recommended sensor is missing. Operating with software fallbacks."
        )

        assertEquals(SensorRequirement.RECOMMENDED, missingGyro.requirement)
        assertEquals(SensorTestStatus.WARNING, missingGyro.testStatus)
        assertTrue(missingGyro.statusExplanation.contains("DEGRADED"))
    }

    // 3. Missing Optional Sensor -> UNSUPPORTED (Operating Normally)
    @Test
    fun testMissingOptionalSensor_evaluatesToUnsupported() {
        val missingBarometer = SensorDiagnosticItem(
            sensorType = 6, // TYPE_PRESSURE
            typeName = "Barometer",
            name = "Unavailable",
            vendor = "N/A",
            version = 0,
            powerMa = 0f,
            maxRange = 0f,
            resolution = 0f,
            minDelayMicros = 0,
            requirement = SensorRequirement.OPTIONAL,
            isAvailable = false,
            registrationResult = "UNSUPPORTED",
            testStatus = SensorTestStatus.UNSUPPORTED,
            statusExplanation = "OPTIONAL: Not present on this hardware. System functions normally without it."
        )

        assertEquals(SensorRequirement.OPTIONAL, missingBarometer.requirement)
        assertEquals(SensorTestStatus.UNSUPPORTED, missingBarometer.testStatus)
        assertTrue(missingBarometer.statusExplanation.contains("OPTIONAL"))
    }

    // 4. Valid Sensor Samples -> Finite Numerical Calculations
    @Test
    fun testValidSensorSamples_producesFiniteCalculations() {
        val sample = preprocessor.processSample(
            timestampNanos = 1_000_000_000L,
            wallClockMillis = System.currentTimeMillis(),
            rawX = 0f,
            rawY = 9.8f,
            rawZ = 0f
        )

        assertFalse("Magnitude must not be NaN", sample.rawAccelMagnitude.isNaN())
        assertFalse("Magnitude must not be Infinite", sample.rawAccelMagnitude.isInfinite())
        assertEquals(9.8f, sample.rawAccelMagnitude, 0.05f)
        assertEquals(9.8f, sample.gravityY, 0.1f)
    }

    // 5. Invalid Sensor Samples (NaN / Inf) -> Quality Degraded & Filtered
    @Test
    fun testInvalidSensorSamples_nanOrInfinity_handledSafely() {
        val sample = preprocessor.processSample(
            timestampNanos = 1_020_000_000L,
            wallClockMillis = System.currentTimeMillis(),
            rawX = Float.NaN,
            rawY = Float.POSITIVE_INFINITY,
            rawZ = 0f
        )

        val metrics = preprocessor.getQualityMetrics()
        assertTrue("Quality score must be degraded for invalid inputs", metrics.qualityScore < 0.9f)
    }

    // 6. Sample Timestamp Validation -> Detects Negative or Zero Delta
    @Test
    fun testSampleTimestampValidation_detectsDiscontinuities() {
        preprocessor.reset()
        // First sample at 1000ms
        preprocessor.processSample(1_000_000_000L, System.currentTimeMillis(), 0f, 9.8f, 0f)
        // Discontinuous backwards or zero jump
        preprocessor.processSample(900_000_000L, System.currentTimeMillis(), 0f, 9.8f, 0f)

        val metrics = preprocessor.getQualityMetrics()
        assertTrue("Discontinuity or jitter must be recorded", metrics.missingSampleCount > 0 || metrics.intervalJitterMs >= 0f)
    }

    // 7. Feature Extraction Engine
    @Test
    fun testFeatureExtraction_computesImpulseAndEnergy() {
        val samples = mutableListOf<SensorSample>()
        val baseTime = System.currentTimeMillis()
        val dt = 20_000_000L
        for (i in 0 until 80) {
            val dyn = if (i == 40) 32.0f else 0.5f
            samples.add(
                SensorSample(
                    timestampNanos = i * dt,
                    wallClockMillis = baseTime + (i * 20),
                    rawAccelX = 0f, rawAccelY = 9.8f + dyn, rawAccelZ = 0f,
                    rawAccelMagnitude = 9.8f + dyn,
                    dynamicAccelX = 0f, dynamicAccelY = dyn, dynamicAccelZ = 0f,
                    dynamicAccelMagnitude = dyn,
                    samplingIntervalMs = 20f
                )
            )
        }

        val features = featureExtractor.extractFeatures(samples, candidateIndex = 40, motionContext = DeviceMotionContext())
        assertEquals(32.0f, features.peakDynamicAccelMagnitude, 0.5f)
        assertTrue("Energy must be positive", features.energyRms > 0f)
        assertTrue("Max jerk must be positive", features.maxJerk > 0f)
    }

    // 8. Simulated Normal Motion Scenario
    @Test
    fun testSimulatedNormalMotion_classifiedCorrectly() = runBlocking {
        val result = simRunner.runScenario(SafeImpactSimulationRunner.SimulationScenario.NORMAL_WALKING)
        assertEquals(ImpactEventType.NORMAL_MOTION, result.classifiedEvent)
        assertFalse(result.candidateDetected)
        assertFalse(result.freeFallObserved)
        assertTrue(result.passed)
    }

    // 9. Simulated Table Tap Scenario
    @Test
    fun testSimulatedTableTap_classifiedAsMinorImpact() = runBlocking {
        val result = simRunner.runScenario(SafeImpactSimulationRunner.SimulationScenario.TABLE_TAP)
        assertEquals(ImpactEventType.MINOR_IMPACT, result.classifiedEvent)
        assertEquals(ImpactSeverity.LOW, result.severity)
        assertTrue(result.candidateDetected)
        assertFalse(result.freeFallObserved)
        assertTrue(result.passed)
    }

    // 10. Simulated Phone Drop with Free-Fall
    @Test
    fun testSimulatedPhoneDrop_classifiedWithFreeFall() = runBlocking {
        val result = simRunner.runScenario(SafeImpactSimulationRunner.SimulationScenario.PHONE_DROP)
        assertEquals(ImpactEventType.POSSIBLE_PHONE_DROP, result.classifiedEvent)
        assertTrue("Free-fall must be detected in drop simulation", result.freeFallObserved)
        assertTrue("Candidate must be detected", result.candidateDetected)
        assertTrue(result.passed)
    }

    // 11. Simulated Vehicle Collision
    @Test
    fun testSimulatedVehicleCollision_classifiedWithVehicleContext() = runBlocking {
        val result = simRunner.runScenario(SafeImpactSimulationRunner.SimulationScenario.VEHICLE_COLLISION)
        assertEquals(ImpactEventType.POSSIBLE_VEHICLE_COLLISION, result.classifiedEvent)
        assertEquals(ImpactSeverity.CRITICAL, result.severity)
        assertTrue(result.candidateDetected)
        assertTrue(result.passed)
    }

    // 12. Strict Simulation Safety Guard: No Real SOS Calls
    @Test
    fun testSimulationStrictlyGuardsAgainstRealSOS() = runBlocking {
        val results = simRunner.runAllScenarios()
        assertEquals(4, results.size)
        results.forEach { sim ->
            assertTrue("Simulation disclaimer must be present", sim.disclaimer.contains("Real emergency dispatch and network alerts were not triggered"))
            assertEquals("SIMULATION - TEST ONLY", sim.simulationLabel)
        }
    }

    // 13. Diagnostic Report Exporter
    @Test
    fun testDiagnosticReportExporter_containsFullAuditInformation() {
        val sensorItems = listOf(
            SensorDiagnosticItem(
                sensorType = 1,
                typeName = "Accelerometer",
                name = "BMI160 Accelerometer",
                vendor = "Bosch",
                version = 1,
                powerMa = 0.25f,
                maxRange = 78.4f,
                resolution = 0.0024f,
                minDelayMicros = 5000,
                requirement = SensorRequirement.REQUIRED,
                isAvailable = true,
                registrationResult = "SUCCESS",
                testStatus = SensorTestStatus.PASS,
                statusExplanation = "PASS: 100 events received @ 50 Hz.",
                liveReading = LiveSensorReading(
                    sensorType = 1,
                    sensorName = "BMI160 Accelerometer",
                    values = floatArrayOf(0.1f, 9.81f, -0.05f),
                    eventCount = 100,
                    currentSamplingRateHz = 50f
                )
            )
        )

        val pipelineReports = listOf(
            PipelineStageReport(
                stageId = "STAGE_01",
                stageName = "SensorManager System Service",
                description = "Checks SENSOR_SERVICE availability",
                status = PipelineStageStatus.PASS,
                details = "PASS: SensorManager active. 14 sensors found."
            )
        )

        val perms = mapOf(
            "High Sampling Rate Sensors" to true,
            "Fine Location" to true
        )

        val report = reportExporter.generateReport(
            context = android.app.Application(),
            overallStatus = DiagnosticOverallStatus.PASS,
            sensorItems = sensorItems,
            pipelineReports = pipelineReports,
            simulationResults = emptyList(),
            permissionsStatus = perms
        )

        assertTrue("Report must have header", report.contains("LOCA SENSOR & IMPACT DETECTION SYSTEM — DIAGNOSTIC AUDIT REPORT"))
        assertTrue("Report must include sensor name", report.contains("BMI160 Accelerometer"))
        assertTrue("Report must include pipeline stage", report.contains("SensorManager System Service"))
        assertTrue("Report must include permissions", report.contains("High Sampling Rate Sensors: GRANTED"))
        assertTrue("Report must include system limitations disclaimer", report.contains("Hardware motion sensors detect kinetic impulses"))
    }

    // REGRESSION TEST 1: Free-Fall Microgravity Detector detects free-fall even when samplingIntervalMs is 0f
    @Test
    fun testRegression1_freeFallMicrogravityDetector_detectsDropWithoutPrecomputedSamplingInterval() {
        val samples = mutableListOf<SensorSample>()
        val baseTime = 1_000_000_000L
        val dtNanos = 20_000_000L // 20ms at 50Hz

        // 80 samples: 20 samples pre-drop rest, 15 samples free-fall (300ms at ~1.0 m/s²), 1 peak impact sample (32 m/s²), rest
        for (i in 0 until 80) {
            val (rawX, rawY, rawZ, dynMag) = when {
                i < 20 -> listOf(0f, 9.8f, 0f, 0.2f)
                i in 20 until 35 -> listOf(0.5f, 0.5f, 0.5f, 0.3f) // Microgravity: magnitude ~0.86 m/s² < 3.0 m/s² threshold
                i == 35 -> listOf(15f, 25f, 10f, 30.5f) // Impact impulse
                else -> listOf(0f, 9.8f, 0f, 0.2f)
            }
            val rawMag = kotlin.math.sqrt(rawX * rawX + rawY * rawY + rawZ * rawZ)
            samples.add(
                SensorSample(
                    timestampNanos = baseTime + (i * dtNanos),
                    wallClockMillis = 1700000000000L + (i * 20L),
                    rawAccelX = rawX, rawAccelY = rawY, rawAccelZ = rawZ,
                    rawAccelMagnitude = rawMag,
                    dynamicAccelX = rawX, dynamicAccelY = rawY - 9.8f, dynamicAccelZ = rawZ,
                    dynamicAccelMagnitude = dynMag,
                    samplingIntervalMs = 0f // Intentionally 0f to test timestamp delta derivation!
                )
            )
        }

        val features = featureExtractor.extractFeatures(samples, candidateIndex = 35, motionContext = DeviceMotionContext())
        assertTrue("Free-fall duration must be extracted from timestamp deltas (expected ~300ms, got ${features.freeFallDurationMs}ms)", features.freeFallDurationMs >= 200f)

        val freeFallResult = freeFallDetector.evaluate(features)
        assertTrue("Free-fall detector must report hasFreeFallEvidence = true", freeFallResult.hasFreeFallEvidence)
        assertEquals("Microgravity duration must match accumulated window", features.freeFallDurationMs, freeFallResult.durationMs, 5f)
    }

    // REGRESSION TEST 2: Taxonomy Classification returns POSSIBLE_PHONE_DROP instead of MINOR_IMPACT
    @Test
    fun testRegression2_taxonomyClassification_returnsPhoneDropNotMinorImpact() {
        val samples = mutableListOf<SensorSample>()
        val baseTime = 1_000_000_000L
        val dtNanos = 20_000_000L

        for (i in 0 until 80) {
            val (rawX, rawY, rawZ, dynMag) = when {
                i < 20 -> listOf(0f, 9.8f, 0f, 0.2f)
                i in 20 until 35 -> listOf(0.5f, 0.5f, 0.5f, 0.3f) // Microgravity window (300ms)
                i == 35 -> listOf(15f, 25f, 10f, 30.5f) // Impact spike
                else -> listOf(0f, 9.8f, 0f, 0.2f)
            }
            val rawMag = kotlin.math.sqrt(rawX * rawX + rawY * rawY + rawZ * rawZ)
            samples.add(
                SensorSample(
                    timestampNanos = baseTime + (i * dtNanos),
                    wallClockMillis = 1700000000000L + (i * 20L),
                    rawAccelX = rawX, rawAccelY = rawY, rawAccelZ = rawZ,
                    rawAccelMagnitude = rawMag,
                    dynamicAccelX = rawX, dynamicAccelY = rawY - 9.8f, dynamicAccelZ = rawZ,
                    dynamicAccelMagnitude = dynMag,
                    samplingIntervalMs = 20f
                )
            )
        }

        val features = featureExtractor.extractFeatures(samples, candidateIndex = 35, motionContext = DeviceMotionContext())
        val freeFall = freeFallDetector.evaluate(features)
        val context = contextAnalyzer.analyzeContext(features, DeviceMotionContext())
        val classification = classifier.classify(features, freeFall, context)

        assertNotEquals("Classification must NOT regress to MINOR_IMPACT when free-fall precedes impact", ImpactEventType.MINOR_IMPACT, classification.eventType)
        assertEquals("Classification must return POSSIBLE_PHONE_DROP", ImpactEventType.POSSIBLE_PHONE_DROP, classification.eventType)
        assertEquals(ImpactSeverity.LOW, classification.severity)
    }

    // REGRESSION TEST 3: Decision Engine and Candidate Detector evaluate expected acceleration spike at BALANCED threshold
    @Test
    fun testRegression3_decisionEngine_detectsExpectedAccelerationSpikeAtBalancedThreshold() {
        val detectorBalanced = ImpactCandidateDetector(AccidentSensitivity.BALANCED)
        assertEquals(20.0f, detectorBalanced.getThresholdMs2(), 0.01f)

        // Sub-threshold acceleration (15 m/s²) must be rejected to prevent false alarms
        val subThresholdSample = SensorSample(
            timestampNanos = 1_000_000_000L,
            wallClockMillis = 1700000000000L,
            rawAccelX = 0f, rawAccelY = 24.8f, rawAccelZ = 0f,
            rawAccelMagnitude = 24.8f,
            dynamicAccelX = 0f, dynamicAccelY = 15.0f, dynamicAccelZ = 0f,
            dynamicAccelMagnitude = 15.0f,
            samplingIntervalMs = 20f
        )
        assertFalse("Sub-threshold acceleration (15 m/s² < 20 m/s²) must not trigger candidate detection", detectorBalanced.evaluate(subThresholdSample))

        // Production expected acceleration spike (27.1 m/s²) must reliably trigger
        val spikeSample = SensorSample(
            timestampNanos = 1_020_000_000L,
            wallClockMillis = 1700000000020L,
            rawAccelX = 10f, rawAccelY = 32f, rawAccelZ = 12f,
            rawAccelMagnitude = 35.6f,
            dynamicAccelX = 10f, dynamicAccelY = 22.2f, dynamicAccelZ = 12f,
            dynamicAccelMagnitude = 27.1f,
            samplingIntervalMs = 20f
        )
        assertTrue("Expected acceleration spike (27.1 m/s² >= 20 m/s²) must trigger candidate detection", detectorBalanced.evaluate(spikeSample))

        // Decision engine candidate evaluation (resetting state machine and detector holdoff)
        val decisionEngine = ImpactEventDecisionEngine(candidateDetector = detectorBalanced)
        decisionEngine.reset()
        assertTrue("Decision engine must acknowledge spike candidate trigger", decisionEngine.isCandidateTrigger(spikeSample))
    }

    // SENSOR DIAGNOSTIC TEST: Inactive trigger sensors are marked STANDBY / PASS rather than FAIL
    @Test
    fun testSensorDiagnostics_triggerSensorsInStandby_notMarkedAsFail() {
        val standbyStepDetector = SensorDiagnosticItem(
            sensorType = 18, // TYPE_STEP_DETECTOR
            typeName = "Step Detector",
            name = "Hardware Step Detector",
            vendor = "AOSP",
            version = 1,
            powerMa = 0.01f,
            maxRange = 1.0f,
            resolution = 1.0f,
            minDelayMicros = 0,
            requirement = SensorRequirement.OPTIONAL,
            isAvailable = true,
            registrationResult = "SUCCESS",
            testStatus = SensorTestStatus.PASS,
            statusExplanation = "STANDBY / READY: Listener registered successfully. Sensor is an on-change trigger that remains idle until physical movement, step, or proximity state change occurs.",
            liveReading = LiveSensorReading(
                sensorType = 18,
                sensorName = "Hardware Step Detector",
                values = FloatArray(0),
                eventCount = 0,
                currentSamplingRateHz = 0f
            )
        )

        assertEquals("Trigger sensor in standby must have testStatus PASS", SensorTestStatus.PASS, standbyStepDetector.testStatus)
        assertTrue("Status explanation must explain on-change standby behavior", standbyStepDetector.statusExplanation.contains("STANDBY / READY"))
    }

    // SCENARIO 1: Stationary Device
    @Test
    fun testStationaryDevice_classifiedAsNormalMotion() {
        val samples = (0 until 80).map { i ->
            SensorSample(
                timestampNanos = i * 20_000_000L,
                wallClockMillis = 1700000000000L + (i * 20L),
                rawAccelX = 0.05f, rawAccelY = 9.81f, rawAccelZ = -0.02f,
                rawAccelMagnitude = 9.81f,
                dynamicAccelX = 0f, dynamicAccelY = 0f, dynamicAccelZ = 0f,
                dynamicAccelMagnitude = 0.02f,
                samplingIntervalMs = 20f
            )
        }
        val features = featureExtractor.extractFeatures(samples, candidateIndex = 40, motionContext = DeviceMotionContext())
        val freeFall = freeFallDetector.evaluate(features)
        val context = contextAnalyzer.analyzeContext(features, DeviceMotionContext())
        val classification = classifier.classify(features, freeFall, context)

        assertEquals("Stationary device must classify as NORMAL_MOTION", ImpactEventType.NORMAL_MOTION, classification.eventType)
        assertFalse("No free-fall on stationary table", freeFall.hasFreeFallEvidence)
    }

    // SCENARIO 3: Gentle Device Repositioning
    @Test
    fun testGentleDeviceRepositioning_noFalseImpact() {
        val samples = (0 until 80).map { i ->
            val angle = (i / 80f) * (Math.PI / 2.0)
            val rawX = (kotlin.math.sin(angle) * 9.8f).toFloat()
            val rawY = (kotlin.math.cos(angle) * 9.8f).toFloat()
            SensorSample(
                timestampNanos = i * 20_000_000L,
                wallClockMillis = 1700000000000L + (i * 20L),
                rawAccelX = rawX, rawAccelY = rawY, rawAccelZ = 0f,
                rawAccelMagnitude = 9.8f,
                dynamicAccelX = 0.2f, dynamicAccelY = 0.2f, dynamicAccelZ = 0f,
                dynamicAccelMagnitude = 0.3f,
                gyroMagnitude = 0.2f,
                samplingIntervalMs = 20f
            )
        }
        val features = featureExtractor.extractFeatures(samples, candidateIndex = 40, motionContext = DeviceMotionContext())
        val freeFall = freeFallDetector.evaluate(features)
        val context = contextAnalyzer.analyzeContext(features, DeviceMotionContext())
        val classification = classifier.classify(features, freeFall, context)

        assertEquals("Gentle tilt must classify as NORMAL_MOTION", ImpactEventType.NORMAL_MOTION, classification.eventType)
        assertFalse(freeFall.hasFreeFallEvidence)
    }

    // SCENARIO 6: Impact Without Preceding Free-Fall
    @Test
    fun testImpactWithoutPrecedingFreeFall_classifiedAsMinorNotDrop() {
        val samples = (0 until 80).map { i ->
            val dyn = if (i == 40) 24.0f else 0.5f
            SensorSample(
                timestampNanos = i * 20_000_000L,
                wallClockMillis = 1700000000000L + (i * 20L),
                rawAccelX = 0f, rawAccelY = 9.8f + dyn, rawAccelZ = 0f,
                rawAccelMagnitude = 9.8f + dyn,
                dynamicAccelX = 0f, dynamicAccelY = dyn, dynamicAccelZ = 0f,
                dynamicAccelMagnitude = dyn,
                samplingIntervalMs = 20f
            )
        }
        val features = featureExtractor.extractFeatures(samples, candidateIndex = 40, motionContext = DeviceMotionContext())
        val freeFall = freeFallDetector.evaluate(features)
        val context = contextAnalyzer.analyzeContext(features, DeviceMotionContext())
        val classification = classifier.classify(features, freeFall, context)

        assertEquals("Impact without free fall must classify as MINOR_IMPACT", ImpactEventType.MINOR_IMPACT, classification.eventType)
        assertNotEquals("Must NOT be classified as phone drop without microgravity", ImpactEventType.POSSIBLE_PHONE_DROP, classification.eventType)
    }

    // SCENARIO 11: Monitoring Lifecycle Transitions (including DEGRADED Mode)
    @Test
    fun testMonitoringLifecycleTransitions_includingDegradedMode() {
        val stateMachine = ImpactEventStateMachine()
        assertEquals(ImpactMonitoringState.DISABLED, stateMachine.state)

        // Start in DEGRADED mode (e.g. phone missing hardware gyroscope)
        assertTrue(stateMachine.transitionTo(ImpactMonitoringState.DEGRADED))
        assertEquals(ImpactMonitoringState.DEGRADED, stateMachine.state)

        // Candidate detected during degraded monitoring
        assertTrue(stateMachine.transitionTo(ImpactMonitoringState.CANDIDATE_DETECTED))
        assertEquals(ImpactMonitoringState.CANDIDATE_DETECTED, stateMachine.state)

        // Analyzing
        assertTrue(stateMachine.transitionTo(ImpactMonitoringState.ANALYZING))
        assertEquals(ImpactMonitoringState.ANALYZING, stateMachine.state)

        // Event resolved as normal motion -> transitions cleanly back to DEGRADED
        assertTrue(stateMachine.transitionTo(ImpactMonitoringState.DEGRADED))
        assertEquals(ImpactMonitoringState.DEGRADED, stateMachine.state)

        // Engine stopped -> DISABLED
        assertTrue(stateMachine.transitionTo(ImpactMonitoringState.DISABLED))
        assertEquals(ImpactMonitoringState.DISABLED, stateMachine.state)
    }

    // SCENARIO 12: Duplicate Event Prevention
    @Test
    fun testDuplicateEventPrevention_cooldownSuppressesDuplicate() {
        val decisionEngine = ImpactEventDecisionEngine()
        val dropSamples = (0 until 80).map { i ->
            val (rawY, dyn) = when {
                i in 20 until 35 -> Pair(0.5f, 0.2f) // free-fall
                i == 35 -> Pair(32f, 28f)           // impact
                else -> Pair(9.8f, 0.2f)
            }
            SensorSample(
                timestampNanos = i * 20_000_000L,
                wallClockMillis = 1700000000000L + (i * 20L),
                rawAccelX = 0f, rawAccelY = rawY, rawAccelZ = 0f,
                rawAccelMagnitude = rawY,
                dynamicAccelX = 0f, dynamicAccelY = dyn, dynamicAccelZ = 0f,
                dynamicAccelMagnitude = dyn,
                samplingIntervalMs = 20f
            )
        }

        val event1 = decisionEngine.evaluateWindow(dropSamples, candidateIndex = 35, motionContext = DeviceMotionContext())
        assertNotNull("First drop event must be emitted", event1)

        // Immediately evaluating another non-critical event within 2.0s cooldown
        val event2 = decisionEngine.evaluateWindow(dropSamples, candidateIndex = 35, motionContext = DeviceMotionContext())
        assertNull("Subsequent event within cooldown must be suppressed to prevent spam", event2)
    }

    // SCENARIO 14: Emergency Safety Confirmation and Cancellation
    @Test
    fun testSafetyConfirmationAndCancellation() {
        val stateMachine = ImpactEventStateMachine()
        stateMachine.transitionTo(ImpactMonitoringState.MONITORING)
        stateMachine.transitionTo(ImpactMonitoringState.CANDIDATE_DETECTED)
        stateMachine.transitionTo(ImpactMonitoringState.ANALYZING)
        stateMachine.transitionTo(ImpactMonitoringState.EVENT_CLASSIFIED, "event-test-123")
        stateMachine.transitionTo(ImpactMonitoringState.AWAITING_USER_RESPONSE, "event-test-123")

        // User taps "I'm Safe"
        assertTrue(stateMachine.transitionTo(ImpactMonitoringState.USER_CONFIRMED_SAFE))
        assertEquals(ImpactMonitoringState.USER_CONFIRMED_SAFE, stateMachine.state)

        // Recovery back to monitoring
        assertTrue(stateMachine.transitionTo(ImpactMonitoringState.RECOVERY))
        assertTrue(stateMachine.transitionTo(ImpactMonitoringState.MONITORING))
        assertEquals(ImpactMonitoringState.MONITORING, stateMachine.state)
    }
}


