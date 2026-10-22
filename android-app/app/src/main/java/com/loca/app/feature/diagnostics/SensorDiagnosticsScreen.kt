package com.loca.app.feature.diagnostics

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.loca.app.core.design.*
import com.loca.app.core.diagnostics.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SensorDiagnosticsScreen(
    onNavigateBack: () -> Unit,
    viewModel: SensorDiagnosticsViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val timeFormat = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    // Toast feedback
    LaunchedEffect(uiState.toastMessage) {
        uiState.toastMessage?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            viewModel.dismissToast()
        }
    }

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
            // Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GlassIconButton(
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        onClick = onNavigateBack,
                        size = 40.dp,
                        iconSize = 18.dp
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Sensor Diagnostics",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = LocaColors.TextPrimary
                        )
                        Text(
                            text = "Hardware Audit & Pipeline Verification",
                            style = MaterialTheme.typography.bodySmall,
                            color = LocaColors.TextSecondary
                        )
                    }
                }

                // Overall Status Pill
                StatusPill(status = uiState.overallStatus)
            }

            // Quick Control Action Bar
            QuickActionControlBar(
                isLiveTesting = uiState.isLiveTesting,
                isPipelineRunning = uiState.isPipelineRunning,
                isSimulating = uiState.isSimulating,
                onStartAll = { viewModel.startAllTests() },
                onStopAll = { viewModel.stopAllTests() },
                onRefresh = { viewModel.refreshSensorAvailability() },
                onRunPipeline = { viewModel.runImpactDetectionDiagnostic() },
                onRunSimulation = { viewModel.runSafeSimulatedImpactTest() },
                onClear = { viewModel.clearTestResults() },
                onExport = {
                    val report = viewModel.exportDiagnosticReport()
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("LOCA Diagnostic Report", report))
                    Toast.makeText(context, "Report copied to clipboard!", Toast.LENGTH_LONG).show()
                }
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Navigation Tabs
            TabsRow(
                selectedTab = uiState.selectedTab,
                onSelectTab = { viewModel.setSelectedTab(it) }
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Tab Content
            when (uiState.selectedTab) {
                0 -> HardwareSensorsTab(
                    items = uiState.sensorItems,
                    expandedTypes = uiState.expandedSensorTypes,
                    onToggleExpand = { viewModel.toggleSensorExpanded(it) },
                    onTestSingle = { viewModel.testSelectedSensor(it) },
                    timeFormat = timeFormat
                )
                1 -> PipelineVerificationTab(
                    stages = uiState.pipelineStages,
                    isRunning = uiState.isPipelineRunning,
                    onRunAgain = { viewModel.runImpactDetectionDiagnostic() }
                )
                2 -> SimulatedImpactTab(
                    simulations = uiState.simulationResults,
                    isSimulating = uiState.isSimulating,
                    onRunAgain = { viewModel.runSafeSimulatedImpactTest() }
                )
                3 -> ReportAndSystemTab(
                    report = uiState.exportedReport,
                    permissions = uiState.permissionsStatus,
                    onExportReport = {
                        val report = viewModel.exportDiagnosticReport()
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("LOCA Diagnostic Report", report))
                        Toast.makeText(context, "Copied report to clipboard!", Toast.LENGTH_SHORT).show()
                    },
                    onShareReport = {
                        val report = uiState.exportedReport ?: viewModel.exportDiagnosticReport()
                        val sendIntent = Intent().apply {
                            action = Intent.ACTION_SEND
                            putExtra(Intent.EXTRA_TEXT, report)
                            type = "text/plain"
                        }
                        context.startActivity(Intent.createChooser(sendIntent, "Share Diagnostic Report"))
                    }
                )
            }
        }
    }
}

@Composable
private fun StatusPill(status: DiagnosticOverallStatus) {
    val (bgColor, textColor, icon) = when (status) {
        DiagnosticOverallStatus.NOT_TESTED -> Triple(Color(0x3394A3B8), Color(0xFFCBD5E1), Icons.Rounded.Info)
        DiagnosticOverallStatus.RUNNING -> Triple(Color(0x333B82F6), LocaColors.PrimaryBlueHover, Icons.Rounded.PlayArrow)
        DiagnosticOverallStatus.PASS -> Triple(Color(0x3310B981), LocaColors.SafetyGreenLight, Icons.Rounded.CheckCircle)
        DiagnosticOverallStatus.WARNING -> Triple(Color(0x33F59E0B), LocaColors.WarningAmber, Icons.Rounded.Warning)
        DiagnosticOverallStatus.FAIL -> Triple(Color(0x33EF4444), LocaColors.EmergencyRed, Icons.Rounded.Cancel)
        DiagnosticOverallStatus.UNSUPPORTED -> Triple(Color(0x336B7280), Color(0xFFD1D5DB), Icons.Rounded.NotInterested)
    }

    Row(
        modifier = Modifier
            .clip(PillShape)
            .background(bgColor)
            .border(1.dp, textColor.copy(alpha = 0.5f), PillShape)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = textColor, modifier = Modifier.size(14.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = status.name,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = textColor
        )
    }
}

@Composable
private fun QuickActionControlBar(
    isLiveTesting: Boolean,
    isPipelineRunning: Boolean,
    isSimulating: Boolean,
    onStartAll: () -> Unit,
    onStopAll: () -> Unit,
    onRefresh: () -> Unit,
    onRunPipeline: () -> Unit,
    onRunSimulation: () -> Unit,
    onClear: () -> Unit,
    onExport: () -> Unit
) {
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(vertical = 4.dp)
    ) {
        if (!isLiveTesting) {
            item {
                ActionButton(
                    text = "Start All Tests",
                    icon = Icons.Rounded.PlayArrow,
                    color = LocaColors.SafetyGreen,
                    onClick = onStartAll
                )
            }
        } else {
            item {
                ActionButton(
                    text = "Stop All Tests",
                    icon = Icons.Rounded.Stop,
                    color = LocaColors.EmergencyRed,
                    onClick = onStopAll
                )
            }
        }

        item {
            ActionButton(
                text = "Refresh",
                icon = Icons.Rounded.Refresh,
                color = LocaColors.PrimaryBlueHover,
                onClick = onRefresh
            )
        }

        item {
            ActionButton(
                text = if (isPipelineRunning) "Running Pipeline..." else "Audit Pipeline",
                icon = Icons.Rounded.Timeline,
                color = Color(0xFF8B5CF6),
                enabled = !isPipelineRunning,
                onClick = onRunPipeline
            )
        }

        item {
            ActionButton(
                text = if (isSimulating) "Simulating..." else "Simulated Impact",
                icon = Icons.Rounded.Science,
                color = Color(0xFFEC4899),
                enabled = !isSimulating,
                onClick = onRunSimulation
            )
        }

        item {
            ActionButton(
                text = "Export Report",
                icon = Icons.Rounded.ContentCopy,
                color = LocaColors.TextPrimary,
                onClick = onExport
            )
        }

        item {
            ActionButton(
                text = "Clear Results",
                icon = Icons.Rounded.DeleteOutline,
                color = LocaColors.TextTertiary,
                onClick = onClear
            )
        }
    }
}

@Composable
private fun ActionButton(
    text: String,
    icon: ImageVector,
    color: Color,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = PillShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = color.copy(alpha = 0.2f),
            disabledContainerColor = Color(0x1AFFFFFF)
        ),
        border = androidx.compose.foundation.BorderStroke(1.dp, color.copy(alpha = 0.5f)),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        modifier = Modifier.height(36.dp)
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(text = text, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold), color = color)
    }
}

@Composable
private fun TabsRow(
    selectedTab: Int,
    onSelectTab: (Int) -> Unit
) {
    val tabs = listOf("Hardware Sensors", "Pipeline Audit", "Safe Simulation", "Report & OS")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(PillShape)
            .background(LocaColors.GlassSurfaceCard)
            .border(1.dp, LocaColors.GlassBorderLight, PillShape)
            .padding(4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        tabs.forEachIndexed { index, title ->
            val isSelected = selectedTab == index
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(PillShape)
                    .background(if (isSelected) LocaColors.PrimaryBlue else Color.Transparent)
                    .clickable { onSelectTab(index) }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        fontSize = 11.sp
                    ),
                    color = if (isSelected) Color.White else LocaColors.TextSecondary,
                    maxLines = 1
                )
            }
        }
    }
}

// TAB 0: HARDWARE SENSORS
@Composable
private fun HardwareSensorsTab(
    items: List<SensorDiagnosticItem>,
    expandedTypes: Set<Int>,
    onToggleExpand: (Int) -> Unit,
    onTestSingle: (Int) -> Unit,
    timeFormat: SimpleDateFormat
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 90.dp)
    ) {
        item {
            GlassSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = LocaShapes.medium,
                backgroundColor = LocaColors.GlassSurfaceCard
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Sensors Found: ${items.count { it.isAvailable }} / ${items.size}",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = LocaColors.TextPrimary
                        )
                        Text(
                            text = "Tap any sensor to view vendor specs, live values & safe test motions",
                            style = MaterialTheme.typography.bodySmall,
                            color = LocaColors.TextTertiary
                        )
                    }
                }
            }
        }

        items(items) { sensorItem ->
            val isExpanded = expandedTypes.contains(sensorItem.sensorType)
            SensorAccordionCard(
                item = sensorItem,
                isExpanded = isExpanded,
                onToggleExpand = { onToggleExpand(sensorItem.sensorType) },
                onTestSingle = { onTestSingle(sensorItem.sensorType) },
                timeFormat = timeFormat
            )
        }
    }
}

@Composable
private fun SensorAccordionCard(
    item: SensorDiagnosticItem,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onTestSingle: () -> Unit,
    timeFormat: SimpleDateFormat
) {
    val reqColor = when (item.requirement) {
        SensorRequirement.REQUIRED -> LocaColors.EmergencyRed
        SensorRequirement.RECOMMENDED -> LocaColors.WarningAmber
        SensorRequirement.OPTIONAL -> LocaColors.TextTertiary
    }

    val statusColor = when (item.testStatus) {
        SensorTestStatus.NOT_TESTED -> LocaColors.TextTertiary
        SensorTestStatus.TESTING -> LocaColors.PrimaryBlueHover
        SensorTestStatus.PASS -> LocaColors.SafetyGreenLight
        SensorTestStatus.WARNING -> LocaColors.WarningAmber
        SensorTestStatus.FAIL -> LocaColors.EmergencyRed
        SensorTestStatus.UNSUPPORTED -> Color(0xFF6B7280)
    }

    GlassSurface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(LocaShapes.medium)
            .clickable { onToggleExpand() },
        shape = LocaShapes.medium,
        backgroundColor = LocaColors.GlassSurfaceCard
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            // Header Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(statusColor)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = item.typeName,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = LocaColors.TextPrimary
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = item.requirement.name,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                                color = reqColor
                            )
                        }
                        Text(
                            text = if (item.isAvailable) item.name else "Hardware Not Present",
                            style = MaterialTheme.typography.bodySmall,
                            color = LocaColors.TextSecondary,
                            maxLines = 1
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .clip(PillShape)
                            .background(statusColor.copy(alpha = 0.2f))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = item.testStatus.name,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = statusColor
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = LocaColors.TextSecondary
                    )
                }
            }

            // Live Values Preview (compact bar)
            item.liveReading?.let { live ->
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(LocaShapes.small)
                        .background(Color(0x33000000))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val valStr = live.values.take(3).joinToString("  ") { "%.2f".format(it) }
                    Text(
                        text = "Val: [$valStr]",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold),
                        color = LocaColors.TextPrimary
                    )
                    Text(
                        text = "${live.eventCount} evts @ ${"%.1f".format(live.currentSamplingRateHz)} Hz",
                        style = MaterialTheme.typography.bodySmall,
                        color = LocaColors.PrimaryBlueHover
                    )
                }
            }

            // Expanded Details
            AnimatedVisibility(visible = isExpanded) {
                Column(modifier = Modifier.padding(top = 12.dp)) {
                    HorizontalDivider(color = LocaColors.GlassBorderLight)
                    Spacer(modifier = Modifier.height(10.dp))

                    // Explanation
                    Text(
                        text = "Status: ${item.statusExplanation}",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = LocaColors.TextPrimary
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    // Safe Test Motion Instructions
                    if (item.safeTestInstruction.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(LocaShapes.small)
                                .background(Color(0x263B82F6))
                                .padding(10.dp)
                        ) {
                            Row(verticalAlignment = Alignment.Top) {
                                Icon(
                                    imageVector = Icons.Rounded.TouchApp,
                                    contentDescription = null,
                                    tint = LocaColors.PrimaryBlueHover,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = "Safe Manual Motion Check:",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = LocaColors.PrimaryBlueHover
                                    )
                                    Text(
                                        text = item.safeTestInstruction,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = LocaColors.TextSecondary
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }

                    // Hardware Specs Grid
                    if (item.isAvailable) {
                        Text(
                            text = "HARDWARE SPECIFICATIONS",
                            style = MaterialTheme.typography.labelSmall,
                            color = LocaColors.TextTertiary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        SpecRow("Vendor", item.vendor)
                        SpecRow("Version", "${item.version}")
                        SpecRow("Power", "${item.powerMa} mA")
                        SpecRow("Max Range", "${item.maxRange}")
                        SpecRow("Resolution", "${item.resolution}")
                        SpecRow("Min Delay", "${item.minDelayMicros} µs")
                        SpecRow("Registration", item.registrationResult)

                        item.lastTestedMillis?.let {
                            SpecRow("Last Event Time", timeFormat.format(Date(it)))
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Single sensor test button
                        Button(
                            onClick = onTestSingle,
                            modifier = Modifier.fillMaxWidth(),
                            shape = PillShape,
                            colors = ButtonDefaults.buttonColors(containerColor = LocaColors.PrimaryBlue.copy(alpha = 0.3f)),
                            border = androidx.compose.foundation.BorderStroke(1.dp, LocaColors.PrimaryBlue)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Test This Sensor Individually", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SpecRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, style = MaterialTheme.typography.bodySmall, color = LocaColors.TextSecondary)
        Text(text = value, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium), color = LocaColors.TextPrimary)
    }
}

// TAB 1: PIPELINE VERIFICATION
@Composable
private fun PipelineVerificationTab(
    stages: List<PipelineStageReport>,
    isRunning: Boolean,
    onRunAgain: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 90.dp)
    ) {
        item {
            GlassSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = LocaShapes.medium,
                backgroundColor = LocaColors.GlassSurfaceCard
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Impact Detection Pipeline",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = LocaColors.TextPrimary
                            )
                            Text(
                                text = "Verifies SensorManager -> Engine -> Features -> Classifier -> SQLite",
                                style = MaterialTheme.typography.bodySmall,
                                color = LocaColors.TextTertiary
                            )
                        }
                        Button(
                            onClick = onRunAgain,
                            enabled = !isRunning,
                            shape = PillShape,
                            colors = ButtonDefaults.buttonColors(containerColor = LocaColors.PrimaryBlue)
                        ) {
                            Text(if (isRunning) "Auditing..." else "Run Audit")
                        }
                    }
                }
            }
        }

        if (stages.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Rounded.Timeline, contentDescription = null, tint = LocaColors.TextTertiary, modifier = Modifier.size(48.dp))
                        Spacer(modifier = Modifier.height(12.dp))
                        Text("Pipeline audit not yet executed.", style = MaterialTheme.typography.bodyMedium, color = LocaColors.TextSecondary)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Tap 'Run Audit' above to trace all detection stages.", style = MaterialTheme.typography.bodySmall, color = LocaColors.TextTertiary)
                    }
                }
            }
        } else {
            items(stages) { stage ->
                PipelineStageCard(stage = stage)
            }
        }
    }
}

@Composable
private fun PipelineStageCard(stage: PipelineStageReport) {
    val (statusColor, icon) = when (stage.status) {
        PipelineStageStatus.PASS -> Pair(LocaColors.SafetyGreenLight, Icons.Rounded.CheckCircle)
        PipelineStageStatus.WARNING -> Pair(LocaColors.WarningAmber, Icons.Rounded.Warning)
        PipelineStageStatus.FAIL -> Pair(LocaColors.EmergencyRed, Icons.Rounded.Cancel)
        PipelineStageStatus.NOT_IMPLEMENTED -> Pair(Color(0xFF94A3B8), Icons.Rounded.Build)
        PipelineStageStatus.NOT_VERIFIED -> Pair(Color(0xFF6B7280), Icons.Rounded.HelpOutline)
        PipelineStageStatus.RUNNING -> Pair(LocaColors.PrimaryBlueHover, Icons.Rounded.Sync)
        PipelineStageStatus.NOT_TESTED -> Pair(LocaColors.TextTertiary, Icons.Rounded.Info)
    }

    GlassSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = LocaShapes.medium,
        backgroundColor = LocaColors.GlassSurfaceCard
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(imageVector = icon, contentDescription = null, tint = statusColor, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = stage.stageName,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = LocaColors.TextPrimary
                        )
                        Text(
                            text = stage.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = LocaColors.TextTertiary
                        )
                    }
                }

                stage.executionTimeMs?.let { ms ->
                    Text(
                        text = "${ms}ms",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = LocaColors.TextSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(LocaShapes.small)
                    .background(statusColor.copy(alpha = 0.1f))
                    .padding(8.dp)
            ) {
                Text(
                    text = stage.details,
                    style = MaterialTheme.typography.bodySmall,
                    color = LocaColors.TextPrimary
                )
            }
        }
    }
}

// TAB 2: SIMULATED IMPACT
@Composable
private fun SimulatedImpactTab(
    simulations: List<SimulatedScenarioResult>,
    isSimulating: Boolean,
    onRunAgain: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 90.dp)
    ) {
        item {
            // Prominent Simulation Disclaimer Card
            GlassSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = LocaShapes.medium,
                backgroundColor = Color(0x33EC4899),
                borderColor = Color(0x66EC4899),
                borderWidth = 1.dp
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Science, contentDescription = null, tint = Color(0xFFF472B6), modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "SIMULATION - TEST ONLY",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black),
                            color = Color(0xFFF472B6)
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Feeds synthetic sensor traces into LOCA's real classifier and feature extractor. No physical impact required. Real SOS emergency dispatch and network alerts are strictly disabled.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LocaColors.TextSecondary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = onRunAgain,
                        enabled = !isSimulating,
                        shape = PillShape,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEC4899))
                    ) {
                        Text(if (isSimulating) "Simulating Scenarios..." else "Run All Simulated Scenarios")
                    }
                }
            }
        }

        if (simulations.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Tap 'Run All Simulated Scenarios' above to test classification rules safely.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = LocaColors.TextTertiary
                    )
                }
            }
        } else {
            items(simulations) { sim ->
                SimulatedScenarioCard(result = sim)
            }
        }
    }
}

@Composable
private fun SimulatedScenarioCard(result: SimulatedScenarioResult) {
    val passColor = if (result.passed) LocaColors.SafetyGreenLight else LocaColors.EmergencyRed
    var showStages by remember { mutableStateOf(false) }

    GlassSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = LocaShapes.medium,
        backgroundColor = LocaColors.GlassSurfaceCard
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = result.scenarioName,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = LocaColors.TextPrimary
                    )
                    Text(
                        text = "Classified as: ${result.classifiedEvent} (Severity: ${result.severity})",
                        style = MaterialTheme.typography.bodySmall,
                        color = LocaColors.TextSecondary
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(PillShape)
                        .background(passColor.copy(alpha = 0.2f))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = if (result.passed) "PASS" else "FAIL",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = passColor
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Reason: ${result.primaryReason}",
                style = MaterialTheme.typography.bodySmall,
                color = LocaColors.TextPrimary
            )
            Text(
                text = "Confidence: ${"%.2f".format(result.confidenceScore)} · Candidate Detected: ${result.candidateDetected} · Free-Fall: ${result.freeFallObserved}",
                style = MaterialTheme.typography.bodySmall,
                color = LocaColors.TextTertiary
            )

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = { showStages = !showStages }) {
                    Text(
                        text = if (showStages) "Hide Stage Breakdown" else "View Stage Breakdown",
                        style = MaterialTheme.typography.labelSmall,
                        color = LocaColors.PrimaryBlueHover
                    )
                }
            }

            AnimatedVisibility(visible = showStages) {
                Column(modifier = Modifier.padding(top = 8.dp)) {
                    result.stageReports.forEach { stage ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stage.stageName,
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = LocaColors.TextPrimary
                            )
                            Text(
                                text = stage.details,
                                style = MaterialTheme.typography.bodySmall,
                                color = LocaColors.TextSecondary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

// TAB 3: REPORT & SYSTEM
@Composable
private fun ReportAndSystemTab(
    report: String?,
    permissions: Map<String, Boolean>,
    onExportReport: () -> Unit,
    onShareReport: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 90.dp)
    ) {
        // Permissions Card
        item {
            GlassSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = LocaShapes.medium,
                backgroundColor = LocaColors.GlassSurfaceCard
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "ANDROID PERMISSIONS AUDIT",
                        style = MaterialTheme.typography.labelSmall,
                        color = LocaColors.TextTertiary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    permissions.forEach { (perm, granted) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(text = perm, style = MaterialTheme.typography.bodyMedium, color = LocaColors.TextPrimary)
                            val (badgeBg, badgeText, badgeColor) = if (granted) {
                                Triple(Color(0x3310B981), "GRANTED", LocaColors.SafetyGreenLight)
                            } else {
                                Triple(Color(0x33EF4444), "DENIED", LocaColors.EmergencyRed)
                            }
                            Box(
                                modifier = Modifier
                                    .clip(PillShape)
                                    .background(badgeBg)
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(badgeText, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = badgeColor)
                            }
                        }
                    }
                }
            }
        }

        // Export Actions
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onExportReport,
                    modifier = Modifier.weight(1f),
                    shape = PillShape,
                    colors = ButtonDefaults.buttonColors(containerColor = LocaColors.PrimaryBlue)
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Copy Report")
                }

                Button(
                    onClick = onShareReport,
                    modifier = Modifier.weight(1f),
                    shape = PillShape,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0x333B82F6)),
                    border = androidx.compose.foundation.BorderStroke(1.dp, LocaColors.PrimaryBlue)
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Share Intent")
                }
            }
        }

        // Text Viewer
        item {
            report?.let { text ->
                GlassSurface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = LocaShapes.medium,
                    backgroundColor = Color(0xD90F172A)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "DIAGNOSTIC REPORT OUTPUT",
                            style = MaterialTheme.typography.labelSmall,
                            color = LocaColors.TextTertiary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = text,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontSize = 10.sp),
                            color = LocaColors.TextPrimary
                        )
                    }
                }
            }
        }
    }
}
