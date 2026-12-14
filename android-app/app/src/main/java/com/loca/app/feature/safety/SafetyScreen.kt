package com.loca.app.feature.safety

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
import com.loca.app.feature.home.Life360FloatingIconButton
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.ChevronRight
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.loca.app.core.design.*
import com.loca.app.core.detection.*
import com.loca.app.data.model.AccidentSensitivity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SafetyScreen(
    onNavigateBack: () -> Unit,
    viewModel: SafetyViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val safety = uiState.safetyScore
    val dateFormat = remember { SimpleDateFormat("h:mm a, MMM d", Locale.getDefault()) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF8FAFC))
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp)
        ) {
            // Life360 Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Life360FloatingIconButton(
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        onClick = onNavigateBack,
                        size = 38.dp
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Driving Safety",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Bold,
                                color = LocaColors.TextDark,
                                fontSize = 20.sp
                            )
                        )
                        Text(
                            text = "Crash detection, SOS & emergency tools",
                            style = MaterialTheme.typography.bodySmall.copy(color = LocaColors.TextDarkSecondary)
                        )
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(bottom = 100.dp)
            ) {
                // 1. Life360 Crash Alerts Top Card (Neu-Skeuomorphic Tile)
                item {
                    NeuCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        elevation = 6.dp
                    ) {
                        Column(modifier = Modifier.padding(20.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .shadow(3.dp, CircleShape, ambientColor = Color(0x3310B981), spotColor = Color(0x3310B981))
                                            .clip(CircleShape)
                                            .background(
                                                Brush.radialGradient(
                                                    listOf(Color(0xFFDCFCE7), Color(0xFFBBF7D0))
                                                )
                                            )
                                            .border(skeuoBevelBorder(width = 1.dp, lightColor = Color.White), CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = "Enabled",
                                            tint = Color(0xFF16A34A),
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Column {
                                        Text(
                                            text = "Crash Detection",
                                            style = MaterialTheme.typography.titleMedium.copy(
                                                fontWeight = FontWeight.Bold,
                                                color = LocaColors.TextDark
                                            )
                                        )
                                        Text(
                                            text = "Active for this circle",
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                color = Color(0xFF16A34A),
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        )
                                    }
                                }

                                StatusBadge(
                                    text = "ACTIVE",
                                    dotColor = LocaColors.SafetyGreen
                                )
                            }

                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "Loca continuously fuses accelerometer and gyroscopic telemetry to detect high-speed impacts and alert your circle.",
                                style = MaterialTheme.typography.bodySmall.copy(color = LocaColors.TextDarkSecondary)
                            )
                        }
                    }
                }

                // 1b. Loca Safety Score Card (Skeuomorphic Gauge Card)
                item {
                    NeuCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        elevation = 6.dp
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            // Skeuomorphic Gauge Bezel
                            Box(
                                modifier = Modifier
                                    .size(105.dp)
                                    .shadow(6.dp, CircleShape, ambientColor = NeuColors.ShadowDarkSoft, spotColor = NeuColors.ShadowDark)
                                    .clip(CircleShape)
                                    .background(
                                        Brush.radialGradient(
                                            listOf(Color.White, Color(0xFFF1F5F9), Color(0xFFE2E8F0))
                                        )
                                    )
                                    .border(
                                        skeuoBevelBorder(width = 2.dp, lightColor = Color.White, darkColor = Color(0x6664748B)),
                                        CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = "${safety.score}",
                                        style = MaterialTheme.typography.displaySmall.copy(
                                            fontSize = 38.sp,
                                            fontWeight = FontWeight.Black,
                                            color = LocaColors.SafetyGreen
                                        )
                                    )
                                    Text(
                                        text = "SCORE",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            color = LocaColors.TextDarkSecondary,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 9.sp,
                                            letterSpacing = 1.sp
                                        )
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Text(
                                text = safety.status,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    color = LocaColors.TextDark,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                            Text(
                                text = "Loca Safety Analytics · Continuous Sensor Fusion",
                                style = MaterialTheme.typography.bodySmall.copy(color = LocaColors.TextDarkSecondary),
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                    }
                }

                // 2. Active Safety Check Confirmation Banner (if pending)
                uiState.activeSafetyCheckEvent?.let { activeEvent ->
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0xFFFEF2F2),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFCA5A5)),
                            shadowElevation = 1.dp
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(18.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    StatusBadge(
                                        text = activeEvent.eventType.label.uppercase(),
                                        dotColor = LocaColors.EmergencyRed,
                                        backgroundColor = Color(0xFFFEE2E2),
                                        borderColor = LocaColors.EmergencyRed,
                                        textColor = LocaColors.EmergencyRed
                                    )
                                    IconButton(
                                        onClick = { viewModel.dismissSafetyCheck() },
                                        modifier = Modifier.size(24.dp)
                                    ) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = LocaColors.TextDarkSecondary)
                                    }
                                }

                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = "Are you safe?",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = LocaColors.TextDark
                                )
                                Text(
                                    text = (activeEvent.evidenceSummary["primaryReason"] as? String)
                                        ?: "Sudden motion or impact impulse detected.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = LocaColors.TextDarkSecondary,
                                    modifier = Modifier.padding(vertical = 6.dp)
                                )

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = { viewModel.respondToImpactEvent(activeEvent.id, UserSafetyResponse.USER_SAFE) },
                                        colors = ButtonDefaults.buttonColors(containerColor = LocaColors.SafetyGreen),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("I'm Safe", color = Color.White, fontWeight = FontWeight.Bold)
                                    }
                                    OutlinedButton(
                                        onClick = { viewModel.respondToImpactEvent(activeEvent.id, UserSafetyResponse.NO_DAMAGE) },
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = LocaColors.TextDark),
                                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFD1D5DB)),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("No Damage")
                                    }
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    TextButton(
                                        onClick = { viewModel.respondToImpactEvent(activeEvent.id, UserSafetyResponse.PHONE_DAMAGED) },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Report Damage", color = Color(0xFFB45309), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                    if (activeEvent.eventType == ImpactEventType.POSSIBLE_VEHICLE_COLLISION) {
                                        TextButton(
                                            onClick = { viewModel.respondToImpactEvent(activeEvent.id, UserSafetyResponse.NEED_HELP) },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("Need Help (SOS)", color = LocaColors.EmergencyRed, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 3. Impact & Sensor Protection Card (Clean White Modern Card)
                item {
                    val active = uiState.isImpactMonitoring
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        color = Color.White,
                        shadowElevation = 2.dp,
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            if (active) Color(0xFFBBF7D0) else Color(0xFFE2E8F0)
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "Impact Protection",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = LocaColors.TextDark
                                    )
                                    StatusBadge(
                                        text = if (active) "ON" else "OFF",
                                        dotColor = if (active) LocaColors.SafetyGreen else Color(0xFF94A3B8)
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = if (active) "Automatically detects severe impacts & notifies your circle." else "Turn on to enable real-time impact detection.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF64748B)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Switch(
                                checked = active,
                                onCheckedChange = { viewModel.toggleImpactMonitoring() },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = LocaColors.Life360Purple
                                )
                            )
                        }
                    }
                }

                // 4. Detection Sensitivity Selector (Clean Light Card)
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        color = Color.White,
                        shadowElevation = 2.dp,
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0))
                    ) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            Text(
                                text = "DETECTION SENSITIVITY",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.8.sp
                                ),
                                color = Color(0xFF64748B)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AccidentSensitivity.values().forEach { sens ->
                                    val isSelected = uiState.sensitivity == sens
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(PillShape)
                                            .background(if (isSelected) LocaColors.Life360Purple else Color(0xFFF1F5F9))
                                            .border(
                                                1.dp,
                                                if (isSelected) LocaColors.Life360Purple else Color(0xFFE2E8F0),
                                                PillShape
                                            )
                                            .clickable { viewModel.setSensitivity(sens) }
                                            .padding(vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = sens.name,
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = if (isSelected) Color.White else Color(0xFF475569)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 4b. Emergency Countdown Duration (Clean Light Card)
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        color = Color.White,
                        shadowElevation = 2.dp,
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0))
                    ) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Rounded.Timer,
                                    contentDescription = null,
                                    tint = LocaColors.Life360Purple,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "EMERGENCY COUNTDOWN",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.8.sp
                                    ),
                                    color = Color(0xFF64748B)
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Seconds to respond before your circle receives an SOS alert.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF64748B)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(10, 15, 30).forEach { seconds ->
                                    val isSelected = uiState.countdownDurationSec == seconds
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(PillShape)
                                            .background(if (isSelected) Color(0xFFDC2626) else Color(0xFFF1F5F9))
                                            .border(
                                                1.dp,
                                                if (isSelected) Color(0xFFDC2626) else Color(0xFFE2E8F0),
                                                PillShape
                                            )
                                            .clickable { viewModel.setCountdownDuration(seconds) }
                                            .padding(vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "$seconds SEC",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = if (isSelected) Color.White else Color(0xFF475569)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Developer Diagnostics & Replay Bottom Sheet / Dialog
        if (uiState.isDiagnosticsOpen) {
            AlertDialog(
                onDismissRequest = { viewModel.setDiagnosticsOpen(false) },
                containerColor = LocaColors.GlassSurfaceSheet,
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Sensors, contentDescription = null, tint = LocaColors.PrimaryBlue)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = "Sensor Diagnostics & Replay", color = LocaColors.TextPrimary)
                    }
                },
                text = {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Text(
                                text = "TEST DETECTION PIPELINE (SAFE MODE)",
                                style = MaterialTheme.typography.labelSmall,
                                color = LocaColors.TextTertiary
                            )
                            Text(
                                text = "Replay synthetic sensor traces through the detection engine without real SOS alerts.",
                                style = MaterialTheme.typography.bodySmall,
                                color = LocaColors.TextSecondary
                            )
                        }

                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Button(
                                    onClick = { viewModel.runDiagnosticReplay(ImpactEventType.POSSIBLE_PHONE_DROP) },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0x333B82F6)),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Replay Drop", fontSize = 11.sp, color = LocaColors.PrimaryBlueHover)
                                }
                                Button(
                                    onClick = { viewModel.runDiagnosticReplay(ImpactEventType.MINOR_IMPACT) },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0x3310B981)),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Replay Tap", fontSize = 11.sp, color = LocaColors.SafetyGreenLight)
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Button(
                                    onClick = { viewModel.runDiagnosticReplay(ImpactEventType.POSSIBLE_VEHICLE_COLLISION) },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0x33EF4444)),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Replay Crash", fontSize = 11.sp, color = Color(0xFFFCA5A5))
                                }
                                Button(
                                    onClick = { viewModel.runDiagnosticReplay(ImpactEventType.NORMAL_MOTION) },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0x3364748B)),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Normal Walk", fontSize = 11.sp, color = LocaColors.TextSecondary)
                                }
                            }
                        }

                        uiState.diagnosticReport?.let { report ->
                            item {
                                GlassSurface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = LocaShapes.small,
                                    backgroundColor = Color(0x33000000),
                                    borderColor = LocaColors.PrimaryBlue
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Text(
                                            text = "Replay Output: ${report.classifiedEvent.label}",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = Color.White
                                        )
                                        Text(
                                            text = "Confidence: ${(report.confidenceScore * 100).toInt()}% · FreeFall: ${report.freeFallObserved}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = LocaColors.SafetyGreenLight
                                        )
                                        Text(
                                            text = "Peak: ${"%.2f".format(report.extractedFeatures.peakDynamicAccelMagnitude)} m/s² in ${report.executionDurationMs}ms",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = LocaColors.TextTertiary
                                        )
                                        Text(
                                            text = report.primaryReason,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = LocaColors.TextSecondary,
                                            modifier = Modifier.padding(top = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { viewModel.setDiagnosticsOpen(false) }) {
                        Text("Close", color = LocaColors.PrimaryBlue)
                    }
                }
            )
        }
    }
}

@Composable
private fun SensorChip(name: String, available: Boolean) {
    Box(
        modifier = Modifier
            .clip(PillShape)
            .background(if (available) Color(0x2610B981) else Color(0x26EF4444))
            .border(1.dp, if (available) Color(0x6610B981) else Color(0x66EF4444), PillShape)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            text = if (available) "✓ $name" else "✕ $name",
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                color = if (available) LocaColors.SafetyGreenLight else Color(0xFFFCA5A5)
            )
        )
    }
}
