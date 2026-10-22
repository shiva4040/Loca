package com.loca.app.core.detection

import com.loca.app.core.sensor.DeviceMotionContext
import com.loca.app.core.sensor.SensorSample
import com.loca.app.core.sensor.SensorSignalPreprocessor
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import kotlin.math.abs

class SensorMathAndFeatureExtractionTest {

    private lateinit var preprocessor: SensorSignalPreprocessor
    private lateinit var featureExtractor: ImpactFeatureExtractor

    @Before
    fun setUp() {
        preprocessor = SensorSignalPreprocessor(
            expectedSamplingIntervalMs = 20f,
            gravityFilterAlpha = 0.85f,
            highGSpikeThreshold = 18f
        )
        featureExtractor = ImpactFeatureExtractor(candidateThresholdMs2 = 20f)
    }

    @Test
    fun testVectorMagnitude_isRotationInvariantAndAccurate() {
        // 3-4-5 right triangle: sqrt(3^2 + 4^2 + 0) = 5
        val mag1 = preprocessor.vectorMagnitude(3f, 4f, 0f)
        assertEquals(5.0f, mag1, 0.001f)

        // 3D vector: sqrt(2^2 + 3^2 + 6^2) = sqrt(4 + 9 + 36) = 7
        val mag2 = preprocessor.vectorMagnitude(2f, 3f, 6f)
        assertEquals(7.0f, mag2, 0.001f)

        // Orientation rotation: swapping axes preserves magnitude
        val magRotated = preprocessor.vectorMagnitude(6f, 2f, 3f)
        assertEquals(7.0f, magRotated, 0.001f)
    }

    @Test
    fun testGravitySeparation_softwareFilterEstimatesGravityAndExtractsDynamic() {
        val t0 = 1_000_000_000L
        // Rest on flat table: (0, 0, 9.8)
        var sample: SensorSample? = null
        for (i in 0 until 10) {
            sample = preprocessor.processSample(
                timestampNanos = t0 + (i * 20_000_000L),
                wallClockMillis = 1000L + (i * 20),
                rawX = 0f,
                rawY = 0f,
                rawZ = 9.80665f
            )
        }
        assertNotNull(sample)
        assertEquals(9.80665f, sample!!.gravityZ, 0.1f)
        assertEquals(0f, sample.dynamicAccelMagnitude, 0.1f)
    }

    @Test
    fun testHighGSpike_doesNotCorruptGravityEstimate() {
        val t0 = 1_000_000_000L
        // Establish baseline gravity
        for (i in 0 until 20) {
            preprocessor.processSample(
                timestampNanos = t0 + (i * 20_000_000L),
                wallClockMillis = 1000L + (i * 20),
                rawX = 0f,
                rawY = 0f,
                rawZ = 9.8f
            )
        }
        // Sudden severe impact spike (50 m/s² on Z)
        val spikeSample = preprocessor.processSample(
            timestampNanos = t0 + (21 * 20_000_000L),
            wallClockMillis = 1000L + (21 * 20),
            rawX = 0f,
            rawY = 0f,
            rawZ = 50.0f
        )
        // Anti-corruption clamp prevents gravity from leaping to 50
        assertTrue("Gravity must remain near 9.8 m/s²", abs(spikeSample.gravityZ - 9.8f) < 2.0f)
        assertEquals(40.2f, spikeSample.dynamicAccelZ, 2.0f)
    }

    @Test
    fun testInvalidValues_nanAndInfinityAreRejected() {
        val sample = preprocessor.processSample(
            timestampNanos = 1_000_000_000L,
            wallClockMillis = 1000L,
            rawX = Float.NaN,
            rawY = Float.POSITIVE_INFINITY,
            rawZ = 9.8f
        )
        assertTrue(sample.isMissingSample)
        assertEquals(0f, sample.rawAccelMagnitude, 0.001f)
        val quality = preprocessor.getQualityMetrics()
        assertEquals(1, quality.invalidValueCount)
    }

    @Test
    fun testSampleGapDetection_detectsInterruptedSampling() {
        val t0 = 1_000_000_000L
        preprocessor.processSample(t0, 1000L, 0f, 9.8f, 0f)
        // 100ms gap (expected 20ms) -> 5x gap
        val gapped = preprocessor.processSample(t0 + 100_000_000L, 1100L, 0f, 9.8f, 0f)
        assertTrue("Gap sample must flag isMissingSample", gapped.isMissingSample)
        val quality = preprocessor.getQualityMetrics()
        assertTrue("Quality score must reflect missing samples", quality.missingSampleCount >= 1)
    }

    @Test
    fun testFeatureExtraction_peakJerkAndEnergyRms() {
        val samples = mutableListOf<SensorSample>()
        val t0 = 1_000_000_000L
        // 20 baseline samples
        for (i in 0 until 20) {
            val t = t0 + (i * 20_000_000L)
            samples.add(
                SensorSample(
                    timestampNanos = t,
                    wallClockMillis = 1000L + (i * 20),
                    rawAccelX = 0f, rawAccelY = 9.8f, rawAccelZ = 0f,
                    rawAccelMagnitude = 9.8f,
                    dynamicAccelX = 0f, dynamicAccelY = 0f, dynamicAccelZ = 0f,
                    dynamicAccelMagnitude = 0f,
                    samplingIntervalMs = 20f
                )
            )
        }
        // Impact impulse at index 20 (dynamic = 35 m/s²)
        val tImpact = t0 + (20 * 20_000_000L)
        samples.add(
            SensorSample(
                timestampNanos = tImpact,
                wallClockMillis = 1400L,
                rawAccelX = 10f, rawAccelY = 40f, rawAccelZ = 10f,
                rawAccelMagnitude = 42.4f,
                dynamicAccelX = 10f, dynamicAccelY = 30.2f, dynamicAccelZ = 10f,
                dynamicAccelMagnitude = 35.0f,
                gyroMagnitude = 3.2f,
                samplingIntervalMs = 20f
            )
        )

        val features = featureExtractor.extractFeatures(
            samples = samples,
            candidateIndex = 20,
            motionContext = DeviceMotionContext()
        )

        assertEquals(35.0f, features.peakDynamicAccelMagnitude, 0.01f)
        assertTrue("Jerk must be large (> 500 m/s³)", features.maxJerk > 500f)
        assertTrue("Energy RMS must be positive", features.energyRms > 0f)
        assertEquals(3.2f, features.peakAngularVelocityRadS, 0.01f)
    }

    @Test
    fun testFreeFallWindow_durationCorrectlyComputed() {
        val samples = mutableListOf<SensorSample>()
        val t0 = 1_000_000_000L

        // Free fall for 8 samples * 20ms = 160ms (magnitude ~1.5 m/s²)
        for (i in 0 until 8) {
            val t = t0 + (i * 20_000_000L)
            samples.add(
                SensorSample(
                    timestampNanos = t,
                    wallClockMillis = 1000L + (i * 20),
                    rawAccelX = 0.5f, rawAccelY = 1.0f, rawAccelZ = 0.5f,
                    rawAccelMagnitude = 1.22f, // < 4.0 m/s²
                    dynamicAccelMagnitude = 0.5f,
                    samplingIntervalMs = 20f
                )
            )
        }

        // Impact sample at index 8
        val tImp = t0 + (8 * 20_000_000L)
        samples.add(
            SensorSample(
                timestampNanos = tImp,
                wallClockMillis = 1160L,
                rawAccelX = 5f, rawAccelY = 32f, rawAccelZ = 5f,
                rawAccelMagnitude = 32.7f,
                dynamicAccelMagnitude = 28.0f,
                samplingIntervalMs = 20f
            )
        )

        val features = featureExtractor.extractFeatures(
            samples = samples,
            candidateIndex = 8,
            motionContext = DeviceMotionContext()
        )

        assertEquals(160.0f, features.freeFallDurationMs, 1.0f)
    }
}
