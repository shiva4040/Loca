package com.loca.app.feature.safety

import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.loca.app.core.design.*
import com.loca.app.core.detection.*
import com.loca.app.core.diagnostics.LabTestResult
import com.loca.app.core.diagnostics.LabTestStatus
import com.loca.app.data.model.AccidentSensitivity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class ImpactCenterTab(val label: String) {
    LIVE_MONITOR("Monitor"),
    TEST_LAB("Test Lab"),
    REAL_TEST("Real Test"),
    HISTORY("History"),
    SETTINGS("Settings")
}

@Composable
fun ImpactCenterScreen(
    onNavigateBack: () -> Unit,
    viewModel: SafetyViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var selectedTab by remember { mutableStateOf(ImpactCenterTab.LIVE_MONITOR) }
    var showReportDialog by remember { mutableStateOf(false) }
    var selectedFilter by remember { mutableStateOf("ALL") }
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(LocaColors.BackgroundDark)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp)
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(LocaColors.GlassSurfaceCard)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = LocaColors.TextPrimary
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Impact Center",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Bold,
                                color = LocaColors.TextPrimary
                            )
                        )
                        Text(
                            text = "Real-World Sensor & Impact Pipeline",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = LocaColors.TextSecondary
                            )
                        )
                    }
                }

                // Export Report Button
                IconButton(
                    onClick = {
                        viewModel.generateComprehensiveReport()
                        showReportDialog = true
                    },
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(LocaColors.PrimaryBlue.copy(alpha = 0.2f))
                        .border(1.dp, LocaColors.PrimaryBlue.copy(alpha = 0.4f), CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = "Export Report",
                        tint = LocaColors.PrimaryBlueHover,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Active Safety Check Alert Banner
            uiState.activeSafetyCheckEvent?.let { activeEvent ->
                Spacer(modifier = Modifier.height(8.dp))
                GlassSurface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = GlassCardShape,
                    backgroundColor = Color(0x33EF4444),
                    borderColor = LocaColors.EmergencyRed
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Warning,
                                contentDescription = null,
                                tint = LocaColors.EmergencyRedLight,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "POTENTIAL IMPACT DETECTED",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = LocaColors.EmergencyRedLight
                                )
                                Text(
                                    text = "${activeEvent.eventType.label} (${activeEvent.peakAcceleration.toInt()} m/s²) - ${activeEvent.primaryReason}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { viewModel.respondToImpactEvent(activeEvent.id, UserSafetyResponse.USER_SAFE) },
                                colors = ButtonDefaults.buttonColors(containerColor = LocaColors.SafetyGreen),
                                shape = PillShape,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("I'm Safe", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = { viewModel.dismissSafetyCheck() },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = LocaColors.TextSecondary),
                                shape = PillShape,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Dismiss", color = LocaColors.TextSecondary)
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            // Tab Navigation Segment
            TabRow(
                selectedTabIndex = selectedTab.ordinal,
                containerColor = Color.Transparent,
                contentColor = LocaColors.PrimaryBlue,
                divider = {},
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(PillShape)
                    .background(LocaColors.GlassSurfaceCard)
                    .padding(4.dp)
            ) {
                ImpactCenterTab.entries.forEach { tab ->
                    val isSelected = selectedTab == tab
                    Box(
                        modifier = Modifier
                            .clip(PillShape)
                            .background(if (isSelected) LocaColors.PrimaryBlue else Color.Transparent)
                            .clickable { selectedTab = tab }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                color = if (isSelected) Color.White else LocaColors.TextSecondary,
                                fontSize = 12.sp
                            )
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Main Tab Content
            when (selectedTab) {
                ImpactCenterTab.LIVE_MONITOR -> LiveMonitorTab(uiState, viewModel)
                ImpactCenterTab.TEST_LAB -> TestLabTab(uiState, viewModel, selectedFilter) { selectedFilter = it }
                ImpactCenterTab.REAL_TEST -> RealTestTab(uiState, viewModel)
                ImpactCenterTab.HISTORY -> HistoryTab(uiState, viewModel) {
                    viewModel.generateComprehensiveReport()
                    showReportDialog = true
                }
                ImpactCenterTab.SETTINGS -> SettingsTab(uiState, viewModel)
            }
        }

        // Diagnostic Report Dialog
        if (showReportDialog && uiState.generatedReportText != null) {
            AlertDialog(
                onDismissRequest = { showReportDialog = false },
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Assessment, contentDescription = null, tint = LocaColors.PrimaryBlueHover)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Diagnostic Audit Report", color = Color.White, style = MaterialTheme.typography.titleMedium)
                    }
                },
                text = {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 420.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF0F172A))
                            .border(1.dp, Color(0xFF334155), RoundedCornerShape(8.dp))
                            .padding(12.dp)
                    ) {
                        LazyColumn {
                            item {
                                Text(
                                    text = uiState.generatedReportText ?: "",
                                    color = Color(0xFFE2E8F0),
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    lineHeight = 15.sp
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            clipboardManager.setText(AnnotatedString(uiState.generatedReportText ?: ""))
                            Toast.makeText(context, "Report copied to clipboard", Toast.LENGTH_SHORT).show()
                            showReportDialog = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = LocaColors.PrimaryBlue)
                    ) {
                        Text("Copy to Clipboard")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showReportDialog = false }) {
                        Text("Close", color = LocaColors.TextSecondary)
                    }
                },
                containerColor = Color(0xFF1E293B),
                shape = RoundedCornerShape(16.dp)
            )
        }

        // Test Detail Modal
        uiState.activeTestDetail?.let { detail ->
            TestDetailModal(detail = detail, onDismiss = { viewModel.setActiveTestDetail(null) })
        }
    }
}

// -------------------------------------------------------------------------------------------------
// TAB 1: LIVE MONITOR & DIAGNOSTICS
// -------------------------------------------------------------------------------------------------
@Composable
private fun LiveMonitorTab(uiState: SafetyUiState, viewModel: SafetyViewModel) {
    val stats = uiState.liveStats
    val sample = uiState.liveSample
    val report = uiState.capabilityReport
    val isMonitoring = uiState.isImpactMonitoring
    val isStale = stats.isStale

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Status Card
        item {
            GlassSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = GlassCardShape,
                backgroundColor = LocaColors.GlassSurfaceCard,
                borderColor = when {
                    !isMonitoring -> LocaColors.GlassBorder
                    isStale -> LocaColors.WarningAmber
                    uiState.impactMonitoringState == ImpactMonitoringState.DEGRADED -> LocaColors.WarningAmber
                    else -> LocaColors.SafetyGreen
                }
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            StatusBadge(
                                text = when {
                                    !isMonitoring -> "STOPPED"
                                    isStale -> "STALE STREAM"
                                    uiState.impactMonitoringState == ImpactMonitoringState.DEGRADED -> "DEGRADED"
                                    else -> "ACTIVE"
                                },
                                dotColor = when {
                                    !isMonitoring -> LocaColors.TextTertiary
                                    isStale || uiState.impactMonitoringState == ImpactMonitoringState.DEGRADED -> LocaColors.WarningAmber
                                    else -> LocaColors.SafetyGreen
                                },
                                backgroundColor = when {
                                    !isMonitoring -> Color(0x3364748B)
                                    isStale || uiState.impactMonitoringState == ImpactMonitoringState.DEGRADED -> Color(0x33F59E0B)
                                    else -> Color(0x3310B981)
                                },
                                borderColor = when {
                                    !isMonitoring -> LocaColors.TextTertiary
                                    isStale || uiState.impactMonitoringState == ImpactMonitoringState.DEGRADED -> LocaColors.WarningAmber
                                    else -> LocaColors.SafetyGreen
                                },
                                textColor = Color.White
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (isMonitoring) "Sensor stream active" else "Monitoring paused",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White
                            )
                        }

                        Button(
                            onClick = { viewModel.toggleImpactMonitoring() },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isMonitoring) Color(0x33EF4444) else LocaColors.PrimaryBlue
                            ),
                            shape = PillShape
                        ) {
                            Text(
                                text = if (isMonitoring) "Stop" else "Start",
                                color = if (isMonitoring) LocaColors.EmergencyRedLight else Color.White
                            )
                        }
                    }

                    if (isStale && isMonitoring) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0x33F59E0B))
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Warning, contentDescription = null, tint = LocaColors.WarningAmber, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Sensor stream has stalled (>2000ms since last sample).",
                                color = LocaColors.WarningAmber,
                                fontSize = 11.sp
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Metrics Grid
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MetricBox("Rate", "%.1f Hz".format(stats.samplingRateHz), Modifier.weight(1f))
                        MetricBox("Samples", "${stats.samplesReceived}", Modifier.weight(1f))
                        MetricBox("Buffer", "${stats.bufferCapacity} f", Modifier.weight(1f))
                        MetricBox("Uptime", "${stats.uptimeMs / 1000}s", Modifier.weight(1f))
                    }
                }
            }
        }

        // Audio & Alert Tone Diagnostics (Test Beep)
        item {
            AudioAlertDiagnosticsCard(uiState = uiState, viewModel = viewModel)
        }

        // Hardware Sensor Chips
        item {
            GlassSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = GlassCardShape,
                backgroundColor = LocaColors.GlassSurfaceCard
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Hardware Sensor Availability",
                        style = MaterialTheme.typography.titleSmall,
                        color = LocaColors.TextSecondary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SensorHardwareChip("Accel", report?.hasAccelerometer ?: true, true, Modifier.weight(1f))
                        SensorHardwareChip("LinAccel", report?.hasLinearAcceleration ?: true, false, Modifier.weight(1f))
                        SensorHardwareChip("Gyro", report?.hasGyroscope ?: false, false, Modifier.weight(1f))
                        SensorHardwareChip("Baro", report?.hasBarometer ?: false, false, Modifier.weight(1f))
                    }
                }
            }
        }

        // Live Acceleration Telemetry
        item {
            GlassSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = GlassCardShape,
                backgroundColor = LocaColors.GlassSurfaceCard
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Live Sensor Telemetry",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White
                        )
                        Text(
                            text = "Window: 20ms",
                            style = MaterialTheme.typography.bodySmall,
                            color = LocaColors.TextTertiary
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    val rawMag = sample?.rawAccelMagnitude ?: 9.81f
                    val dynMag = sample?.dynamicAccelMagnitude ?: 0.0f
                    val rawX = sample?.rawAccelX ?: 0f
                    val rawY = sample?.rawAccelY ?: 9.8f
                    val rawZ = sample?.rawAccelZ ?: 0f

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TelemetryCard("X", "%.2f".format(rawX), "m/s²", Modifier.weight(1f))
                        TelemetryCard("Y", "%.2f".format(rawY), "m/s²", Modifier.weight(1f))
                        TelemetryCard("Z", "%.2f".format(rawZ), "m/s²", Modifier.weight(1f))
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TelemetryCard("Raw Magnitude", "%.2f".format(rawMag), "m/s²", Modifier.weight(1f))
                        TelemetryCard("Dynamic Accel", "%.2f".format(dynMag), "m/s²", Modifier.weight(1f), highlight = dynMag >= 16f)
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Dynamic Acceleration Level Meter
                    Text(
                        text = "Dynamic Impulse Level (Candidate Trigger >= 16 m/s²)",
                        style = MaterialTheme.typography.bodySmall,
                        color = LocaColors.TextSecondary
                    )
                    Spacer(modifier = Modifier.height(6.dp))

                    val progress = (dynMag / 50f).coerceIn(0f, 1f)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(PillShape)
                            .background(Color(0x33FFFFFF))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progress)
                                .fillMaxHeight()
                                .clip(PillShape)
                                .background(
                                    when {
                                        dynMag >= 32f -> LocaColors.EmergencyRed
                                        dynMag >= 16f -> LocaColors.WarningAmber
                                        else -> LocaColors.SafetyGreen
                                    }
                                )
                        )
                    }
                }
            }
        }

        // 3. Live Pipeline Diagnostic Trace
        item {
            GlassSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = GlassCardShape,
                backgroundColor = LocaColors.GlassSurfaceCard
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Timeline, contentDescription = null, tint = LocaColors.PrimaryBlueHover, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Live Pipeline Diagnostic Trace",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White
                            )
                        }
                        Text(
                            text = "${uiState.pipelineTraces.size} entries",
                            style = MaterialTheme.typography.labelSmall,
                            color = LocaColors.TextTertiary
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    if (uiState.pipelineTraces.isEmpty()) {
                        Text(
                            text = "Awaiting sensor events... Tap or shake device to view live pipeline execution.",
                            style = MaterialTheme.typography.bodySmall,
                            color = LocaColors.TextSecondary
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            uiState.pipelineTraces.takeLast(7).reversed().forEach { entry ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (entry.isErrorOrWarning) Color(0x22F59E0B) else Color(0x15FFFFFF))
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = entry.formattedTime,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = LocaColors.TextTertiary,
                                        fontSize = 10.sp
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "[${entry.stage.name}]",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = when (entry.stage) {
                                            com.loca.app.core.diagnostics.PipelineStage.CANDIDATE_DETECTOR -> LocaColors.WarningAmber
                                            com.loca.app.core.diagnostics.PipelineStage.CLASSIFIER -> LocaColors.SafetyGreenLight
                                            com.loca.app.core.diagnostics.PipelineStage.DECISION_ENGINE -> LocaColors.PrimaryBlueHover
                                            com.loca.app.core.diagnostics.PipelineStage.VIEWMODEL_UI -> LocaColors.EmergencyRedLight
                                            else -> LocaColors.TextSecondary
                                        },
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = entry.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(20.dp)) }
    }
}

// -------------------------------------------------------------------------------------------------
// TAB 2: IMPACT TEST LAB
// -------------------------------------------------------------------------------------------------
@Composable
private fun TestLabTab(
    uiState: SafetyUiState,
    viewModel: SafetyViewModel,
    filter: String,
    onFilterChange: (String) -> Unit
) {
    val tests = uiState.labTestResults
    val isRunning = uiState.isLabRunning
    val passCount = tests.count { it.passed }

    val filteredTests = when (filter) {
        "PASS" -> tests.filter { it.status == LabTestStatus.PASS }
        "FAIL" -> tests.filter { it.status == LabTestStatus.FAIL }
        else -> tests
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Run All Action Bar
        item {
            GlassSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = GlassCardShape,
                backgroundColor = LocaColors.GlassSurfaceCard
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Test Lab Scenarios",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White
                        )
                        Text(
                            text = "$passCount / ${tests.size} Passed",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (passCount == tests.size && tests.isNotEmpty()) LocaColors.SafetyGreenLight else LocaColors.TextSecondary
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { viewModel.testAlertBeep() },
                            enabled = !uiState.isTestingAudio,
                            shape = PillShape,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                            border = androidx.compose.foundation.BorderStroke(1.dp, LocaColors.PrimaryBlue)
                        ) {
                            if (uiState.isTestingAudio) {
                                CircularProgressIndicator(color = Color.White, modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(16.dp), tint = LocaColors.PrimaryBlueHover)
                            }
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Test Beep", fontSize = 12.sp)
                        }

                        Button(
                            onClick = { viewModel.runAllLabTests() },
                            enabled = !isRunning,
                            colors = ButtonDefaults.buttonColors(containerColor = LocaColors.PrimaryBlue),
                            shape = PillShape
                        ) {
                            if (isRunning) {
                                CircularProgressIndicator(color = Color.White, modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Testing...")
                            } else {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Run All")
                            }
                        }
                    }
                }
            }
        }

        // Filter Pills
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterPill("ALL", filter == "ALL") { onFilterChange("ALL") }
                FilterPill("PASS", filter == "PASS") { onFilterChange("PASS") }
                FilterPill("FAIL", filter == "FAIL") { onFilterChange("FAIL") }
            }
        }

        // Test List
        items(filteredTests, key = { it.id }) { test ->
            LabTestCard(
                test = test,
                onRunSingle = { viewModel.runSingleLabTest(test.id) },
                onClick = { viewModel.setActiveTestDetail(test) }
            )
        }

        item { Spacer(modifier = Modifier.height(20.dp)) }
    }
}

@Composable
private fun LabTestCard(
    test: LabTestResult,
    onRunSingle: () -> Unit,
    onClick: () -> Unit
) {
    GlassSurface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        shape = GlassCardShape,
        backgroundColor = LocaColors.GlassSurfaceCard,
        borderColor = when (test.status) {
            LabTestStatus.PASS -> LocaColors.SafetyGreen.copy(alpha = 0.5f)
            LabTestStatus.FAIL -> LocaColors.EmergencyRed.copy(alpha = 0.5f)
            LabTestStatus.RUNNING -> LocaColors.PrimaryBlue.copy(alpha = 0.6f)
            else -> LocaColors.GlassBorder
        }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusBadge(
                        text = test.status.name,
                        dotColor = when (test.status) {
                            LabTestStatus.PASS -> LocaColors.SafetyGreen
                            LabTestStatus.FAIL -> LocaColors.EmergencyRed
                            LabTestStatus.RUNNING -> LocaColors.PrimaryBlueHover
                            else -> LocaColors.TextTertiary
                        },
                        backgroundColor = when (test.status) {
                            LabTestStatus.PASS -> Color(0x3310B981)
                            LabTestStatus.FAIL -> Color(0x33EF4444)
                            LabTestStatus.RUNNING -> Color(0x333B82F6)
                            else -> Color(0x3364748B)
                        },
                        borderColor = when (test.status) {
                            LabTestStatus.PASS -> LocaColors.SafetyGreen
                            LabTestStatus.FAIL -> LocaColors.EmergencyRed
                            LabTestStatus.RUNNING -> LocaColors.PrimaryBlueHover
                            else -> LocaColors.TextTertiary
                        },
                        textColor = Color.White
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = test.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                        maxLines = 1
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = test.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = LocaColors.TextSecondary,
                    maxLines = 2
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Expected: ${test.expectedResult} | Actual: ${test.actualResult}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (test.passed) LocaColors.SafetyGreenLight else LocaColors.TextTertiary
                )
            }

            IconButton(
                onClick = onRunSingle,
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(LocaColors.GlassSurfaceCard)
            ) {
                if (test.status == LabTestStatus.RUNNING) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), color = LocaColors.PrimaryBlueHover, strokeWidth = 2.dp)
                } else {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Run",
                        tint = LocaColors.PrimaryBlueHover,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

// -------------------------------------------------------------------------------------------------
// TAB 3: REAL HARDWARE SENSOR TEST
// -------------------------------------------------------------------------------------------------
@Composable
private fun RealTestTab(uiState: SafetyUiState, viewModel: SafetyViewModel) {
    val stage = uiState.realSensorTestStage
    val countdown = uiState.realSensorTestCountdown
    val result = uiState.realSensorTestResult

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            GlassSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = GlassCardShape,
                backgroundColor = LocaColors.GlassSurfaceCard
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.PhoneAndroid, contentDescription = null, tint = LocaColors.PrimaryBlueHover)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Real Hardware Sensor Test",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Tests live accelerometer readings using a safe, controlled movement. Evaluates the live recorded frames directly through the production detection and classification pipeline.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LocaColors.TextSecondary
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    // Safe instructions
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0x333B82F6))
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Shield, contentDescription = null, tint = LocaColors.PrimaryBlueHover, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Do NOT drop or throw the device from height. Perform only a gentle, controlled tap on a padded surface.",
                            color = Color(0xFFBAE6FD),
                            fontSize = 11.sp
                        )
                    }
                }
            }
        }

        // Active State Card
        item {
            GlassSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = GlassCardShape,
                backgroundColor = LocaColors.GlassSurfaceCard,
                borderColor = when (stage) {
                    RealSensorTestStage.RECORDING -> LocaColors.EmergencyRed
                    RealSensorTestStage.BASELINE -> LocaColors.WarningAmber
                    RealSensorTestStage.COMPLETED -> LocaColors.SafetyGreen
                    else -> LocaColors.GlassBorder
                }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    when (stage) {
                        RealSensorTestStage.IDLE -> {
                            Text(
                                text = "Ready to Begin Real Test",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Place device on a flat surface or hold steady, then tap Start.",
                                style = MaterialTheme.typography.bodySmall,
                                color = LocaColors.TextSecondary
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Button(
                                onClick = { viewModel.startRealSensorTest() },
                                colors = ButtonDefaults.buttonColors(containerColor = LocaColors.PrimaryBlue),
                                shape = PillShape,
                                modifier = Modifier.fillMaxWidth(0.7f)
                            ) {
                                Text("Start Real Sensor Test")
                            }
                        }
                        RealSensorTestStage.SENSOR_NOT_REGISTERED -> {
                            Icon(Icons.Rounded.Warning, contentDescription = null, tint = LocaColors.EmergencyRedLight, modifier = Modifier.size(36.dp))
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "SENSOR NOT REGISTERED",
                                style = MaterialTheme.typography.titleMedium,
                                color = LocaColors.EmergencyRedLight
                            )
                            Text(
                                text = result?.summary ?: "Accelerometer is unavailable or not registered with Android SensorManager.",
                                style = MaterialTheme.typography.bodySmall,
                                color = LocaColors.TextSecondary,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            Button(onClick = { viewModel.startRealSensorTest() }, shape = PillShape) { Text("Retry Registration") }
                        }
                        RealSensorTestStage.WAITING_FOR_SAMPLES -> {
                            CircularProgressIndicator(color = LocaColors.WarningAmber, modifier = Modifier.size(36.dp))
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "WAITING FOR SAMPLES",
                                style = MaterialTheme.typography.titleMedium,
                                color = LocaColors.WarningAmber
                            )
                            Text(
                                text = "Connecting listener to hardware sensor stream...",
                                style = MaterialTheme.typography.bodySmall,
                                color = LocaColors.TextSecondary
                            )
                        }
                        RealSensorTestStage.MONITORING -> {
                            CircularProgressIndicator(color = LocaColors.PrimaryBlueHover, modifier = Modifier.size(36.dp))
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "MONITORING ACTIVE",
                                style = MaterialTheme.typography.titleMedium,
                                color = LocaColors.PrimaryBlueHover
                            )
                            Text(
                                text = "Receiving live hardware acceleration samples (~63 Hz). Preparing baseline...",
                                style = MaterialTheme.typography.bodySmall,
                                color = LocaColors.TextSecondary
                            )
                        }
                        RealSensorTestStage.BASELINE -> {
                            CircularProgressIndicator(color = LocaColors.WarningAmber, modifier = Modifier.size(36.dp))
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "COLLECTING BASELINE ($countdown s)",
                                style = MaterialTheme.typography.titleMedium,
                                color = LocaColors.WarningAmber
                            )
                            Text(
                                text = "Calibrating gravity baseline. Hold device steady...",
                                style = MaterialTheme.typography.bodySmall,
                                color = LocaColors.TextSecondary
                            )
                        }
                        RealSensorTestStage.RECORDING -> {
                            CircularProgressIndicator(color = LocaColors.EmergencyRed, modifier = Modifier.size(36.dp))
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "RECORDING ($countdown s)",
                                style = MaterialTheme.typography.titleMedium,
                                color = LocaColors.EmergencyRed
                            )
                            Text(
                                text = "Perform a gentle, controlled tap on a padded surface now!",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White
                            )
                        }
                        RealSensorTestStage.CANDIDATE_DETECTED -> {
                            CircularProgressIndicator(color = LocaColors.WarningAmber, modifier = Modifier.size(36.dp))
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "CANDIDATE DETECTED",
                                style = MaterialTheme.typography.titleMedium,
                                color = LocaColors.WarningAmber
                            )
                            Text(
                                text = "Impulse spike identified. Collecting observation window...",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White
                            )
                        }
                        RealSensorTestStage.EVENT_CLASSIFIED, RealSensorTestStage.COMPLETED -> {
                            Text(
                                text = "EVENT CLASSIFIED",
                                style = MaterialTheme.typography.titleMedium,
                                color = LocaColors.SafetyGreenLight
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            if (result != null) {
                                Text(
                                    text = result.verdict,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    MetricBox("Peak Dyn", "%.2f m/s²".format(result.peakDynamicAccel), Modifier.weight(1f))
                                    MetricBox("Peak Raw", "%.2f m/s²".format(result.peakRawAccel), Modifier.weight(1f))
                                    MetricBox("Threshold", "%.1f m/s²".format(result.thresholdMs2), Modifier.weight(1f))
                                    MetricBox("Frames", "${result.samplesRecorded}", Modifier.weight(1f))
                                }

                                Spacer(modifier = Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0x3310B981))
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(
                                            text = "Classification: ${result.classifiedEvent.name} (${result.severity.name})",
                                            color = LocaColors.SafetyGreenLight,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp
                                        )
                                        Text(
                                            text = "Confidence: ${(result.confidence * 100).toInt()}% | Reason: ${result.reason}",
                                            color = Color.White,
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(16.dp))
                            Button(
                                onClick = { viewModel.startRealSensorTest() },
                                colors = ButtonDefaults.buttonColors(containerColor = LocaColors.PrimaryBlue),
                                shape = PillShape
                            ) {
                                Text("Test Again")
                            }
                        }
                        RealSensorTestStage.NO_IMPACT_DETECTED -> {
                            Text(
                                text = "NO IMPACT DETECTED",
                                style = MaterialTheme.typography.titleMedium,
                                color = LocaColors.WarningAmber
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = result?.reason ?: "Measured peak acceleration remained below detection threshold.",
                                style = MaterialTheme.typography.bodySmall,
                                color = LocaColors.TextSecondary,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                            if (result != null) {
                                Spacer(modifier = Modifier.height(12.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    MetricBox("Peak Dyn", "%.2f m/s²".format(result.peakDynamicAccel), Modifier.weight(1f))
                                    MetricBox("Threshold", "%.1f m/s²".format(result.thresholdMs2), Modifier.weight(1f))
                                    MetricBox("Frames", "${result.samplesRecorded}", Modifier.weight(1f))
                                }
                            }
                            Spacer(modifier = Modifier.height(16.dp))
                            Button(
                                onClick = { viewModel.startRealSensorTest() },
                                colors = ButtonDefaults.buttonColors(containerColor = LocaColors.PrimaryBlue),
                                shape = PillShape
                            ) {
                                Text("Try Again with Firm Tap")
                            }
                        }
                        RealSensorTestStage.MONITORING_STOPPED -> {
                            Text(
                                text = "MONITORING STOPPED",
                                style = MaterialTheme.typography.titleMedium,
                                color = LocaColors.TextSecondary
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = { viewModel.startRealSensorTest() },
                                colors = ButtonDefaults.buttonColors(containerColor = LocaColors.PrimaryBlue),
                                shape = PillShape
                            ) {
                                Text("Start Real Sensor Test")
                            }
                        }
                        RealSensorTestStage.DETECTION_ERROR -> {
                            Icon(Icons.Rounded.Warning, contentDescription = null, tint = LocaColors.EmergencyRedLight, modifier = Modifier.size(36.dp))
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "DETECTION ERROR",
                                style = MaterialTheme.typography.titleMedium,
                                color = LocaColors.EmergencyRedLight
                            )
                            Text(
                                text = result?.summary ?: "An unexpected error occurred during sensor recording.",
                                style = MaterialTheme.typography.bodySmall,
                                color = LocaColors.TextSecondary
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            Button(onClick = { viewModel.startRealSensorTest() }, shape = PillShape) { Text("Retry") }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(20.dp)) }
    }
}

// -------------------------------------------------------------------------------------------------
// TAB 4: EVENT HISTORY
// -------------------------------------------------------------------------------------------------
@Composable
private fun HistoryTab(
    uiState: SafetyUiState,
    viewModel: SafetyViewModel,
    onViewReport: () -> Unit
) {
    val events = uiState.recentImpactEvents
    val dateFormat = remember { SimpleDateFormat("MMM d, h:mm:ss a", Locale.getDefault()) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Actions
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${events.size} Recorded Events",
                    style = MaterialTheme.typography.titleSmall,
                    color = LocaColors.TextSecondary
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = onViewReport) {
                        Text("Audit Report", color = LocaColors.PrimaryBlueHover, fontSize = 12.sp)
                    }
                    if (events.isNotEmpty()) {
                        TextButton(onClick = { viewModel.clearEventHistory() }) {
                            Text("Clear All", color = LocaColors.EmergencyRedLight, fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        if (events.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 40.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Rounded.History, contentDescription = null, tint = LocaColors.TextTertiary, modifier = Modifier.size(36.dp))
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("No impact events recorded yet.", color = LocaColors.TextSecondary, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        } else {
            items(events, key = { it.id }) { event ->
                GlassSurface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = GlassCardShape,
                    backgroundColor = LocaColors.GlassSurfaceCard
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                StatusBadge(
                                    text = event.eventType.name,
                                    dotColor = when (event.severity) {
                                        ImpactSeverity.CRITICAL -> LocaColors.EmergencyRed
                                        ImpactSeverity.HIGH -> LocaColors.WarningAmber
                                        else -> LocaColors.SafetyGreen
                                    },
                                    backgroundColor = Color(0x333B82F6),
                                    borderColor = LocaColors.PrimaryBlueHover,
                                    textColor = Color.White
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = event.source.name,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LocaColors.TextTertiary
                                )
                            }

                            IconButton(
                                onClick = { viewModel.deleteImpactEvent(event.id) },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = LocaColors.TextTertiary, modifier = Modifier.size(16.dp))
                            }
                        }

                        val reasonStr = event.primaryReason
                        val peakVal = event.peakAcceleration
                        val confVal = event.confidenceScore
                        val eventTime = event.detectedAtMillis
                        val memberName = event.detectedByUserName ?: "Circle Member"
                        val deviceLabel = event.detectedByDeviceName ?: "Unknown device"

                        Spacer(modifier = Modifier.height(6.dp))
                        // Member & Device Identity Row
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(LocaShapes.small)
                                .background(Color(0x1A3B82F6))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "👤 $memberName",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = LocaColors.PrimaryBlueHover
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "·  📱 $deviceLabel",
                                style = MaterialTheme.typography.labelSmall,
                                color = LocaColors.TextTertiary,
                                maxLines = 1
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = reasonStr,
                            style = MaterialTheme.typography.bodySmall,
                            color = LocaColors.TextSecondary
                        )

                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Peak: %.1f m/s² | Conf: %.2f".format(peakVal, confVal),
                                style = MaterialTheme.typography.labelSmall,
                                color = LocaColors.TextTertiary
                            )
                            Text(
                                text = dateFormat.format(Date(eventTime)),
                                style = MaterialTheme.typography.labelSmall,
                                color = LocaColors.TextTertiary
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(20.dp)) }
    }
}

// -------------------------------------------------------------------------------------------------
// TAB 5: SETTINGS & PERMISSIONS
// -------------------------------------------------------------------------------------------------
@Composable
private fun SettingsTab(uiState: SafetyUiState, viewModel: SafetyViewModel) {
    val sensitivity = uiState.sensitivity

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Sensitivity Selector
        item {
            GlassSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = GlassCardShape,
                backgroundColor = LocaColors.GlassSurfaceCard
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Detection Sensitivity",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Adjusts dynamic acceleration candidate thresholds and debouncing.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LocaColors.TextSecondary
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    AccidentSensitivity.entries.forEach { sens ->
                        val isSelected = sensitivity == sens
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isSelected) LocaColors.PrimaryBlue.copy(alpha = 0.2f) else Color.Transparent)
                                .border(1.dp, if (isSelected) LocaColors.PrimaryBlue else Color(0x22FFFFFF), RoundedCornerShape(8.dp))
                                .clickable { viewModel.setSensitivity(sens) }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    text = sens.name,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                    color = if (isSelected) Color.White else LocaColors.TextSecondary
                                )
                                Text(
                                    text = when (sens) {
                                        AccidentSensitivity.SENSITIVE -> "Trigger: 16 m/s² | Drop free-fall: 60ms (High sensitivity)"
                                        AccidentSensitivity.BALANCED -> "Trigger: 20 m/s² | Drop free-fall: 80ms (Recommended)"
                                        AccidentSensitivity.CONSERVATIVE -> "Trigger: 28 m/s² | Drop free-fall: 120ms (Rejects bumps)"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LocaColors.TextTertiary,
                                    fontSize = 11.sp
                                )
                            }
                            if (isSelected) {
                                Icon(Icons.Rounded.Check, contentDescription = null, tint = LocaColors.PrimaryBlueHover)
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                    }
                }
            }
        }

        // Safeguards & Debouncing
        item {
            GlassSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = GlassCardShape,
                backgroundColor = LocaColors.GlassSurfaceCard
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Safety Safeguards & Pipeline Rules",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    SafeguardRow("Cooldown Holdoff", "1000 ms debounce suppresses repeated shocks after drop.")
                    SafeguardRow("Pre-Impact Buffer", "300 frames (~5s) retained to capture pre-drop state.")
                    SafeguardRow("Emergency Isolation", "Synthetic simulations & replays are strictly prevented from SOS calls.")
                    SafeguardRow("Stationary Rejection", "Nominal 9.81 m/s² gravity vector baseline estimation active.")
                }
            }
        }

        item { Spacer(modifier = Modifier.height(20.dp)) }
    }
}

// -------------------------------------------------------------------------------------------------
// REUSABLE HELPER COMPOSABLES
// -------------------------------------------------------------------------------------------------
@Composable
private fun MetricBox(label: String, value: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0x22FFFFFF))
            .padding(vertical = 8.dp, horizontal = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(text = label, color = LocaColors.TextTertiary, fontSize = 10.sp)
            Text(text = value, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        }
    }
}

@Composable
private fun TelemetryCard(title: String, value: String, unit: String, modifier: Modifier = Modifier, highlight: Boolean = false) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (highlight) Color(0x33EF4444) else Color(0x22FFFFFF))
            .border(1.dp, if (highlight) LocaColors.EmergencyRed else Color(0x11FFFFFF), RoundedCornerShape(8.dp))
            .padding(10.dp)
    ) {
        Column {
            Text(text = title, color = LocaColors.TextTertiary, fontSize = 10.sp)
            Spacer(modifier = Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(text = value, color = if (highlight) LocaColors.EmergencyRedLight else Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Spacer(modifier = Modifier.width(3.dp))
                Text(text = unit, color = LocaColors.TextTertiary, fontSize = 10.sp)
            }
        }
    }
}

@Composable
private fun SensorHardwareChip(name: String, available: Boolean, required: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(
                if (available) Color(0x2210B981)
                else if (required) Color(0x33EF4444)
                else Color(0x2264748B)
            )
            .border(
                1.dp,
                if (available) LocaColors.SafetyGreen.copy(alpha = 0.4f)
                else if (required) LocaColors.EmergencyRed.copy(alpha = 0.4f)
                else Color(0x22FFFFFF),
                RoundedCornerShape(8.dp)
            )
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(text = name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp)
            Text(
                text = if (available) "OK" else if (required) "MISSING" else "OPTIONAL",
                color = if (available) LocaColors.SafetyGreenLight else if (required) LocaColors.EmergencyRedLight else LocaColors.TextTertiary,
                fontSize = 9.sp
            )
        }
    }
}

@Composable
private fun FilterPill(label: String, isSelected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(PillShape)
            .background(if (isSelected) LocaColors.PrimaryBlue else Color(0x22FFFFFF))
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            color = if (isSelected) Color.White else LocaColors.TextSecondary,
            fontSize = 11.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
        )
    }
}

@Composable
private fun AudioAlertDiagnosticsCard(uiState: SafetyUiState, viewModel: SafetyViewModel) {
    val audioDiag = uiState.audioDiagnostics
    val lastAudio = uiState.audioPlaybackResult
    val isTesting = uiState.isTestingAudio

    GlassSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = GlassCardShape,
        backgroundColor = LocaColors.GlassSurfaceCard,
        borderColor = when (lastAudio?.state) {
            com.loca.app.core.audio.AudioPlaybackState.SUCCESS -> LocaColors.SafetyGreen.copy(alpha = 0.5f)
            com.loca.app.core.audio.AudioPlaybackState.MUTED_BY_DEVICE -> LocaColors.WarningAmber.copy(alpha = 0.5f)
            com.loca.app.core.audio.AudioPlaybackState.FAILED -> LocaColors.EmergencyRed.copy(alpha = 0.5f)
            else -> LocaColors.GlassBorder
        }
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = null,
                        tint = LocaColors.PrimaryBlueHover,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Audio & Alert Tone Diagnostics",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color.White
                        )
                        Text(
                            text = "Bundled short alert tone verification",
                            style = MaterialTheme.typography.bodySmall,
                            color = LocaColors.TextSecondary
                        )
                    }
                }

                Button(
                    onClick = { viewModel.testAlertBeep() },
                    enabled = !isTesting,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isTesting) LocaColors.GlassSurfaceCard else LocaColors.PrimaryBlue
                    ),
                    shape = PillShape
                ) {
                    if (isTesting) {
                        CircularProgressIndicator(color = Color.White, modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Playing...", fontSize = 12.sp)
                    } else {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Test Beep", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Audio Configuration Chips
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val ringerMode = audioDiag?.ringerMode ?: "UNKNOWN"
                AudioConfigChip(
                    label = "Ringer Mode",
                    value = ringerMode,
                    isPositive = ringerMode == "NORMAL",
                    isWarning = ringerMode == "VIBRATE",
                    modifier = Modifier.weight(1f)
                )

                val vol = audioDiag?.currentVolume ?: 0
                val maxVol = audioDiag?.maxVolume ?: 15
                AudioConfigChip(
                    label = "Volume",
                    value = "$vol / $maxVol",
                    isPositive = vol > 0 && ringerMode != "SILENT",
                    isWarning = vol == 0,
                    modifier = Modifier.weight(1f)
                )

                val resValid = audioDiag?.bundledResourceValid ?: true
                AudioConfigChip(
                    label = "Bundled WAV",
                    value = if (resValid) "READY" else "MISSING",
                    isPositive = resValid,
                    isWarning = !resValid,
                    modifier = Modifier.weight(1f)
                )
            }

            // Visible Playback Result Banner
            if (lastAudio != null && lastAudio.state != com.loca.app.core.audio.AudioPlaybackState.IDLE) {
                Spacer(modifier = Modifier.height(10.dp))
                val (bgColor, borderColor, textColor, icon) = when (lastAudio.state) {
                    com.loca.app.core.audio.AudioPlaybackState.SUCCESS -> AudioStatusVisuals(Color(0x3310B981), LocaColors.SafetyGreen, LocaColors.SafetyGreenLight, Icons.Rounded.CheckCircle)
                    com.loca.app.core.audio.AudioPlaybackState.MUTED_BY_DEVICE -> AudioStatusVisuals(Color(0x33F59E0B), LocaColors.WarningAmber, LocaColors.WarningAmber, Icons.AutoMirrored.Rounded.VolumeOff)
                    com.loca.app.core.audio.AudioPlaybackState.PLAYING -> AudioStatusVisuals(Color(0x333B82F6), LocaColors.PrimaryBlue, LocaColors.PrimaryBlueHover, Icons.AutoMirrored.Rounded.VolumeUp)
                    com.loca.app.core.audio.AudioPlaybackState.FAILED -> AudioStatusVisuals(Color(0x33EF4444), LocaColors.EmergencyRed, LocaColors.EmergencyRedLight, Icons.Rounded.Error)
                    else -> AudioStatusVisuals(Color(0x22FFFFFF), LocaColors.GlassBorder, Color.White, Icons.Rounded.Info)
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(bgColor)
                        .border(1.dp, borderColor.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(icon, contentDescription = null, tint = textColor, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = lastAudio.state.name,
                                color = textColor,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp
                            )
                            if (lastAudio.playbackMethodUsed != "NONE") {
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "(${lastAudio.playbackMethodUsed})",
                                    color = LocaColors.TextTertiary,
                                    fontSize = 10.sp
                                )
                            }
                        }
                        Text(
                            text = lastAudio.message,
                            color = Color.White,
                            fontSize = 11.sp
                        )
                    }
                }
            }
        }
    }
}

private data class AudioStatusVisuals(val bg: Color, val border: Color, val text: Color, val icon: androidx.compose.ui.graphics.vector.ImageVector)

@Composable
private fun AudioConfigChip(
    label: String,
    value: String,
    isPositive: Boolean,
    isWarning: Boolean,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(
                when {
                    isPositive -> Color(0x2210B981)
                    isWarning -> Color(0x22F59E0B)
                    else -> Color(0x22EF4444)
                }
            )
            .border(
                1.dp,
                when {
                    isPositive -> LocaColors.SafetyGreen.copy(alpha = 0.4f)
                    isWarning -> LocaColors.WarningAmber.copy(alpha = 0.4f)
                    else -> LocaColors.EmergencyRed.copy(alpha = 0.4f)
                },
                RoundedCornerShape(8.dp)
            )
            .padding(vertical = 8.dp, horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(text = label, color = LocaColors.TextTertiary, fontSize = 9.sp)
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                color = when {
                    isPositive -> LocaColors.SafetyGreenLight
                    isWarning -> LocaColors.WarningAmber
                    else -> LocaColors.EmergencyRedLight
                },
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp
            )
        }
    }
}

@Composable
private fun SafeguardRow(title: String, desc: String) {
    Column(modifier = Modifier.padding(vertical = 4.dp)) {
        Text(text = title, color = LocaColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        Text(text = desc, color = LocaColors.TextTertiary, fontSize = 11.sp)
    }
}

@Composable
private fun TestDetailModal(detail: LabTestResult, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusBadge(
                    text = detail.status.name,
                    dotColor = if (detail.passed) LocaColors.SafetyGreen else LocaColors.EmergencyRed,
                    backgroundColor = if (detail.passed) Color(0x3310B981) else Color(0x33EF4444),
                    borderColor = if (detail.passed) LocaColors.SafetyGreen else LocaColors.EmergencyRed,
                    textColor = Color.White
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(text = detail.name, color = Color.White, style = MaterialTheme.typography.titleMedium)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(text = detail.description, color = LocaColors.TextSecondary, fontSize = 12.sp)
                HorizontalDivider(color = Color(0x22FFFFFF))
                Text(text = "Expected: ${detail.expectedResult}", color = LocaColors.SafetyGreenLight, fontSize = 12.sp)
                Text(text = "Actual: ${detail.actualResult}", color = if (detail.passed) Color.White else LocaColors.EmergencyRedLight, fontSize = 12.sp)
                if (detail.failureReason != null) {
                    Text(text = "Failure Reason: ${detail.failureReason}", color = LocaColors.EmergencyRedLight, fontSize = 11.sp)
                }
                if (detail.measuredValues.isNotEmpty()) {
                    HorizontalDivider(color = Color(0x22FFFFFF))
                    Text(text = "Measured Metrics:", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    detail.measuredValues.forEach { (k, v) ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(text = k, color = LocaColors.TextTertiary, fontSize = 11.sp)
                            Text(text = v, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
                Text(text = "Execution Time: ${detail.executionDurationMs} ms (Synthetic=${detail.isSynthetic})", color = LocaColors.TextTertiary, fontSize = 10.sp)
            }
        },
        confirmButton = {
            Button(onClick = onDismiss, colors = ButtonDefaults.buttonColors(containerColor = LocaColors.PrimaryBlue)) {
                Text("Close")
            }
        },
        containerColor = Color(0xFF1E293B),
        shape = RoundedCornerShape(16.dp)
    )
}
