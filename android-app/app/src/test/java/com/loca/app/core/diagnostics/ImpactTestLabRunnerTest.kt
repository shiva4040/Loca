package com.loca.app.core.diagnostics

import com.loca.app.core.detection.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class ImpactTestLabRunnerTest {

    private lateinit var runner: ImpactTestLabRunner

    @Before
    fun setUp() {
        runner = ImpactTestLabRunner()
    }

    @Test
    fun test01_stationaryPhone_passes() {
        val result = runner.runStationaryPhoneTest()
        assertTrue("Stationary phone test must pass", result.passed)
        assertEquals(LabTestStatus.PASS, result.status)
        assertTrue(result.actualResult.contains("NORMAL_MOTION"))
    }

    @Test
    fun test02_normalWalking_passes() {
        val result = runner.runNormalWalkingTest()
        assertTrue("Normal walking test must pass", result.passed)
        assertEquals(LabTestStatus.PASS, result.status)
        assertEquals("NORMAL_MOTION", result.actualResult)
    }

    @Test
    fun test03_phonePickupPlacement_passes() {
        val result = runner.runPhonePickupPlacementTest()
        assertTrue("Phone pickup/placement must pass", result.passed)
        assertEquals(LabTestStatus.PASS, result.status)
    }

    @Test
    fun test04_gentleDeskTap_passes() {
        val result = runner.runGentleDeskTapTest()
        assertTrue("Gentle desk tap must not trigger candidate", result.passed)
        assertEquals(LabTestStatus.PASS, result.status)
    }

    @Test
    fun test05_strongDeskTap_passes() {
        val result = runner.runStrongDeskTapTest()
        assertTrue("Strong desk tap must be MINOR_IMPACT", result.passed)
        assertEquals(LabTestStatus.PASS, result.status)
        assertEquals("MINOR_IMPACT", result.actualResult)
    }

    @Test
    fun test06_simulatedFreeFall_passes() {
        val result = runner.runSimulatedFreeFallImpactTest()
        assertTrue("Simulated free-fall and drop must be POSSIBLE_PHONE_DROP", result.passed)
        assertEquals(LabTestStatus.PASS, result.status)
        assertEquals("POSSIBLE_PHONE_DROP", result.actualResult)
    }

    @Test
    fun test07_impactWithoutFreeFall_passes() {
        val result = runner.runImpactWithoutFreeFallTest()
        assertTrue("Impact without free fall must classify as impact", result.passed)
        assertEquals(LabTestStatus.PASS, result.status)
    }

    @Test
    fun test08_shortAccelerationSpike_passes() {
        val result = runner.runShortAccelerationSpikeTest()
        assertTrue("Short acceleration spike must be filtered/recovered", result.passed)
        assertEquals(LabTestStatus.PASS, result.status)
    }

    @Test
    fun test09_noisySensorInput_passes() {
        val result = runner.runNoisySensorInputTest()
        assertTrue("Noisy sensor input must be rejected as NORMAL_MOTION", result.passed)
        assertEquals(LabTestStatus.PASS, result.status)
    }

    @Test
    fun test10_missingOptionalGyroscope_passes() {
        val result = runner.runMissingGyroscopeTest()
        assertTrue("Missing gyro must still detect drop", result.passed)
        assertEquals(LabTestStatus.PASS, result.status)
        assertEquals("POSSIBLE_PHONE_DROP", result.actualResult)
    }

    @Test
    fun test11_optionalSensorFallback_passes() {
        val result = runner.runOptionalSensorFallbackTest()
        assertTrue("Optional sensor fallback must not disable engine", result.passed)
        assertEquals(LabTestStatus.PASS, result.status)
    }

    @Test
    fun test12_staleSensorSamples_passes() {
        val result = runner.runStaleSensorSamplesTest()
        assertTrue("Stale samples must clamp interval", result.passed)
        assertEquals(LabTestStatus.PASS, result.status)
    }

    @Test
    fun test13_duplicateSensorEvents_passes() {
        val result = runner.runDuplicateSensorEventsTest()
        assertTrue("Duplicate sensor events must not cause NaN", result.passed)
        assertEquals(LabTestStatus.PASS, result.status)
    }

    @Test
    fun test14_cooldownAndRepeatedImpacts_passes() {
        val result = runner.runCooldownAndRepeatedImpactsTest()
        assertTrue("Cooldown must suppress rapid duplicate triggers", result.passed)
        assertEquals(LabTestStatus.PASS, result.status)
    }

    @Test
    fun test15_monitoringStopRestart_passes() {
        val result = runner.runMonitoringStopRestartTest()
        assertTrue("Stop and restart lifecycle must be clean", result.passed)
        assertEquals(LabTestStatus.PASS, result.status)
    }

    @Test
    fun test16_confidenceAndUnknown_passes() {
        val result = runner.runConfidenceAndUnknownTest()
        assertTrue("Confidence on indeterminate motion must be <= 0.60", result.passed)
        assertEquals(LabTestStatus.PASS, result.status)
    }

    @Test
    fun test17_eventPersistence_passes() {
        val result = runner.runEventPersistenceTest()
        assertTrue("Event persistence contract must be verified", result.passed)
        assertEquals(LabTestStatus.PASS, result.status)
    }

    @Test
    fun test18_uiStatePropagation_passes() {
        val result = runner.runUiStatePropagationTest()
        assertTrue("UI state propagation contract must pass", result.passed)
        assertEquals(LabTestStatus.PASS, result.status)
    }

    @Test
    fun test19_safetyConfirmationFlow_passes() {
        val result = runner.runSafetyConfirmationFlowTest()
        assertTrue("Safety confirmation flow must set response to USER_SAFE", result.passed)
        assertEquals(LabTestStatus.PASS, result.status)
    }

    @Test
    fun test20_simulationIsolation_passes() {
        val result = runner.runSimulationIsolationTest()
        assertTrue("Simulation events must never trigger SOS", result.passed)
        assertEquals(LabTestStatus.PASS, result.status)
    }

    @Test
    fun testAll20ScenariosBatch_allPass() = runBlocking {
        val allResults = runner.runAllTests()
        assertEquals("Must execute exactly 20 test lab scenarios", 20, allResults.size)
        val passedCount = allResults.count { it.passed }
        assertEquals("All 20 test lab scenarios must pass", 20, passedCount)
    }
}
