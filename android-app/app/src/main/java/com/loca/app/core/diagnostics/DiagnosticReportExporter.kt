package com.loca.app.core.diagnostics

import android.content.Context
import android.os.Build
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Formats a comprehensive, privacy-preserving diagnostic report.
 */
class DiagnosticReportExporter {

    fun generateReport(
        context: Context,
        overallStatus: DiagnosticOverallStatus,
        sensorItems: List<SensorDiagnosticItem>,
        pipelineReports: List<PipelineStageReport>,
        simulationResults: List<SimulatedScenarioResult>,
        permissionsStatus: Map<String, Boolean>
    ): String {
        val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", Locale.getDefault())
        val timestamp = dateFormat.format(Date())

        val sb = StringBuilder()
        sb.appendLine("================================================================================")
        sb.appendLine("LOCA SENSOR & IMPACT DETECTION SYSTEM — DIAGNOSTIC AUDIT REPORT")
        sb.appendLine("================================================================================")
        sb.appendLine("Generated At    : $timestamp")
        sb.appendLine("Device Model    : ${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE})")
        sb.appendLine("Android OS      : Android ${Build.VERSION.RELEASE} (API Level ${Build.VERSION.SDK_INT})")
        sb.appendLine("LOCA Edition    : Native Android Kotlin Edition (v2.4.0-prod)")
        sb.appendLine("OVERALL STATUS  : ${overallStatus.name}")
        sb.appendLine()

        // 1. Hardware Sensor Matrix
        sb.appendLine("--------------------------------------------------------------------------------")
        sb.appendLine("1. HARDWARE SENSOR PROBE & LIVE READINGS MATRIX")
        sb.appendLine("--------------------------------------------------------------------------------")
        if (sensorItems.isEmpty()) {
            sb.appendLine("No sensors probed.")
        } else {
            sensorItems.forEachIndexed { index, item ->
                val num = index + 1
                val availStr = if (item.isAvailable) "PRESENT" else "NOT PRESENT"
                sb.appendLine("[$num] ${item.typeName} (${item.name})")
                sb.appendLine("    - Requirement      : ${item.requirement}")
                sb.appendLine("    - Hardware Status  : $availStr (${item.registrationResult})")
                sb.appendLine("    - Vendor / Version : ${item.vendor} (v${item.version})")
                sb.appendLine("    - Range / Res      : Max ${item.maxRange}, Res ${item.resolution}")
                sb.appendLine("    - Power / Delay    : ${item.powerMa} mA, Min Delay ${item.minDelayMicros} µs")
                sb.appendLine("    - Test Outcome     : ${item.testStatus}")
                sb.appendLine("    - Explanation      : ${item.statusExplanation}")

                item.liveReading?.let { live ->
                    val valStr = live.values.joinToString(", ") { "%.2f".format(it) }
                    sb.appendLine("    - Live Samples     : ${live.eventCount} events received")
                    sb.appendLine("    - Current Rate     : ${"%.1f".format(live.currentSamplingRateHz)} Hz (Avg interval: ${"%.1f".format(live.averageIntervalMs)} ms)")
                    sb.appendLine("    - Latest Values    : [$valStr]")
                    sb.appendLine("    - Numerical Check  : Finite: ${live.isFinite}, Stagnant: ${live.isStagnant}")
                }
                sb.appendLine()
            }
        }

        // 2. Pipeline Verification Stages
        sb.appendLine("--------------------------------------------------------------------------------")
        sb.appendLine("2. END-TO-END IMPACT DETECTION PIPELINE AUDIT")
        sb.appendLine("--------------------------------------------------------------------------------")
        if (pipelineReports.isEmpty()) {
            sb.appendLine("Pipeline has not been audited yet.")
        } else {
            pipelineReports.forEach { stage ->
                val timeStr = stage.executionTimeMs?.let { " (${it}ms)" } ?: ""
                sb.appendLine("[${stage.status}] ${stage.stageName}$timeStr")
                sb.appendLine("    ${stage.details}")
            }
        }
        sb.appendLine()

        // 3. Simulated Impact Tests
        sb.appendLine("--------------------------------------------------------------------------------")
        sb.appendLine("3. SAFE SIMULATED IMPACT TESTS (TEST-ONLY / ZERO SOS DISPATCH)")
        sb.appendLine("--------------------------------------------------------------------------------")
        if (simulationResults.isEmpty()) {
            sb.appendLine("No simulations run yet.")
        } else {
            simulationResults.forEach { sim ->
                val passFail = if (sim.passed) "PASS" else "FAIL"
                sb.appendLine("[$passFail] Scenario: ${sim.scenarioName}")
                sb.appendLine("    - Input Samples   : ${sim.totalSamples} synthetic frames")
                sb.appendLine("    - Free-Fall Found : ${sim.freeFallObserved}")
                sb.appendLine("    - Candidate Trig  : ${sim.candidateDetected}")
                sb.appendLine("    - Expected Class  : ${sim.expectedEvent}")
                sb.appendLine("    - Classified As   : ${sim.classifiedEvent} (Severity: ${sim.severity})")
                sb.appendLine("    - Confidence Score: ${"%.2f".format(sim.confidenceScore)}")
                sb.appendLine("    - Primary Reason  : ${sim.primaryReason}")
                sb.appendLine("    - Isolation Guard : ${sim.disclaimer}")
                sb.appendLine()
            }
        }

        // 4. Permissions & OS Constraints
        sb.appendLine("--------------------------------------------------------------------------------")
        sb.appendLine("4. PERMISSIONS & OPERATING SYSTEM INTEGRITY")
        sb.appendLine("--------------------------------------------------------------------------------")
        permissionsStatus.forEach { (perm, granted) ->
            val status = if (granted) "GRANTED" else "DENIED / MISSING"
            sb.appendLine("    - $perm: $status")
        }
        sb.appendLine("    - Background Execution: Bounded by Android OEM power management policies.")
        sb.appendLine("    - Continuous Monitoring: Requires Foreground Service with ongoing notification.")
        sb.appendLine()

        // 5. Limitations & Disclaimers
        sb.appendLine("--------------------------------------------------------------------------------")
        sb.appendLine("5. SYSTEM LIMITATIONS & PRIVACY NOTES")
        sb.appendLine("--------------------------------------------------------------------------------")
        sb.appendLine("1. Hardware motion sensors detect kinetic impulses and orientation changes.")
        sb.appendLine("   They do not measure or diagnose physical glass fractures or human injury.")
        sb.appendLine("2. GPS position and speed can experience multipath drift in urban canyons.")
        sb.appendLine("3. Synthetic simulations run isolated in memory without external network calls.")
        sb.appendLine("4. All diagnostic logs are opt-in and kept strictly local to the device.")
        sb.appendLine("================================================================================")
        sb.appendLine("END OF LOCA DIAGNOSTIC REPORT")
        sb.appendLine("================================================================================")

        return sb.toString()
    }
}
