package com.loca.app.feature.settings

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.loca.app.LocaApplication
import com.loca.app.core.design.*
import com.loca.app.core.update.AppUpdateChecker
import com.loca.app.core.update.AppUpdateInfo
import kotlinx.coroutines.launch
import com.loca.app.core.location.LocaLocationService
import com.loca.app.data.model.AccidentSensitivity
import com.loca.app.data.model.TrackingMode

@Composable
fun SettingsScreen(
    onNavigateBack: () -> Unit,
    onNavigateToDiagnostics: () -> Unit = {},
    onLogout: () -> Unit = {},
    viewModel: SettingsViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val user = uiState.currentUser
    val userName = user?.name ?: "Demo User"
    val userEmail = user?.email ?: "demo@loca.app"
    val userInitials = userName.split(" ").mapNotNull { it.firstOrNull()?.toString() }.take(2).joinToString("").uppercase().ifBlank { "DU" }
    val memberId = user?.memberId ?: ""
    val context = androidx.compose.ui.platform.LocalContext.current

    var editNameInput by remember(userName) { mutableStateOf(userName) }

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
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .border(1.dp, Color(0xFFE5E7EB), CircleShape)
                        .clickable { onNavigateBack() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = LocaColors.TextDark,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(14.dp))
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                        color = LocaColors.TextDark
                    )
                )
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(18.dp),
                contentPadding = PaddingValues(bottom = 100.dp)
            ) {
                // 1. Account Card with Edit Profile action
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "ACCOUNT & PROFILE",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 1.sp,
                                color = Color(0xFF6B7280)
                            )
                        )
                        TextButton(
                            onClick = {
                                editNameInput = userName
                                viewModel.setEditProfileDialogOpen(true)
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = null, tint = LocaColors.Life360Purple, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Edit Profile", color = LocaColors.Life360Purple, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White,
                        shadowElevation = 1.dp,
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE5E7EB))
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(46.dp)
                                            .clip(CircleShape)
                                            .background(LocaColors.Life360Purple),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(userInitials, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                    }
                                    Spacer(modifier = Modifier.width(14.dp))
                                    Column {
                                        Text(userName, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = LocaColors.TextDark)
                                        Text("$userEmail · Active Session", style = MaterialTheme.typography.bodyMedium, color = Color(0xFF6B7280))
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(PillShape)
                                        .background(Color(0xFFDCFCE7))
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text("Active", color = Color(0xFF15803D), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }

                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                color = Color(0xFFF3F4F6)
                            )

                            // Permanent Public Member ID
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFFF5F3FF))
                                    .border(1.dp, Color(0xFFDDD6FE), RoundedCornerShape(12.dp))
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(
                                        text = "PUBLIC MEMBER ID",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 1.sp
                                        ),
                                        color = Color(0xFF6B7280)
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = memberId.ifBlank { "LOC-••••-••••" },
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 1.5.sp
                                        ),
                                        color = LocaColors.Life360Purple
                                    )
                                }

                                IconButton(
                                    onClick = {
                                        if (memberId.isNotBlank()) {
                                            val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                            clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Loca Member ID", memberId))
                                            android.widget.Toast.makeText(context, "Copied Member ID '$memberId'", android.widget.Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ContentCopy,
                                        contentDescription = "Copy Member ID",
                                        tint = LocaColors.Life360Purple,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // 2. Accident Protection Settings
                item {
                    Text(
                        text = "ACCIDENT PROTECTION HEURISTICS",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.sp,
                            color = Color(0xFF6B7280)
                        )
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White,
                        shadowElevation = 1.dp,
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE5E7EB))
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("Impact Sensitivity Threshold", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = LocaColors.TextDark)
                            Text("Calibrates motion heuristics for vehicle impact vs severe bumps", style = MaterialTheme.typography.bodyMedium, color = Color(0xFF6B7280))

                            Spacer(modifier = Modifier.height(12.dp))

                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AccidentSensitivity.values().forEach { sens ->
                                    val isSelected = sens == uiState.sensitivity
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(PillShape)
                                            .background(if (isSelected) LocaColors.Life360Purple else Color(0xFFF3F4F6))
                                            .clickable { viewModel.setSensitivity(sens) }
                                            .padding(vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = sens.name.lowercase().replaceFirstChar { it.uppercase() },
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                color = if (isSelected) Color.White else Color(0xFF374151),
                                                fontWeight = FontWeight.Bold
                                            )
                                        )
                                    }
                                }
                            }

                            HorizontalDivider(modifier = Modifier.padding(vertical = 14.dp), color = Color(0xFFF3F4F6))

                            Text("SOS Countdown Duration", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = LocaColors.TextDark)
                            Text("Seconds before automated SOS alert broadcasts to Circle", style = MaterialTheme.typography.bodyMedium, color = Color(0xFF6B7280))

                            Spacer(modifier = Modifier.height(12.dp))

                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(10, 15, 20).forEach { sec ->
                                    val isSelected = sec == uiState.sosCountdownDuration
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(PillShape)
                                            .background(if (isSelected) LocaColors.Life360Purple else Color(0xFFF3F4F6))
                                            .clickable { viewModel.setCountdownDuration(sec) }
                                            .padding(vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "$sec sec",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                color = if (isSelected) Color.White else Color(0xFF374151),
                                                fontWeight = FontWeight.Bold
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 3. Location & Privacy
                item {
                    Text(
                        text = "LOCATION & PRIVACY",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.sp,
                            color = Color(0xFF6B7280)
                        )
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White,
                        shadowElevation = 1.dp,
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE5E7EB))
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Precise Location Sharing", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = LocaColors.TextDark)
                                    Text("Share high-accuracy GPS with active Circle members", style = MaterialTheme.typography.bodyMedium, color = Color(0xFF6B7280))
                                }
                                Switch(
                                    checked = uiState.locationSharingEnabled,
                                    onCheckedChange = { viewModel.toggleLocationSharing() },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = LocaColors.Life360Purple,
                                        uncheckedTrackColor = Color(0xFFE5E7EB)
                                    )
                                )
                            }

                            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = Color(0xFFF3F4F6))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Driving Analytics Logging", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = LocaColors.TextDark)
                                    Text("Calculate safety scores and speed metrics during trips", style = MaterialTheme.typography.bodyMedium, color = Color(0xFF6B7280))
                                }
                                Switch(
                                    checked = uiState.drivingAnalyticsEnabled,
                                    onCheckedChange = { viewModel.toggleDrivingAnalytics() },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = LocaColors.Life360Purple,
                                        uncheckedTrackColor = Color(0xFFE5E7EB)
                                    )
                                )
                            }
                        }
                    }
                }

                // 3b. Tracking Health & Power Modes
                item {
                    val isTracking by LocaLocationService.isServiceRunning.collectAsStateWithLifecycle()
                    val isPaused by LocaLocationService.isPaused.collectAsStateWithLifecycle()
                    val currentTrackingMode by LocaLocationService.currentMode.collectAsStateWithLifecycle()
                    val locaPrefs = remember { LocaApplication.instance.locaPreferences }

                    fun formatTimeAgo(ts: Long): String {
                        if (ts <= 0L) return "Never"
                        val diff = (System.currentTimeMillis() - ts) / 1000
                        return when {
                            diff < 10 -> "Just now"
                            diff < 60 -> "${diff}s ago"
                            diff < 3600 -> "${diff / 60}m ago"
                            else -> "${diff / 3600}h ago"
                        }
                    }

                    Text(
                        text = "TRACKING HEALTH & POWER MODES",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.sp,
                            color = Color(0xFF6B7280)
                        )
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White,
                        shadowElevation = 1.dp,
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE5E7EB))
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("Tracking Frequency Mode", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = LocaColors.TextDark)
                            Text("Adapts GPS interval and displacement thresholds", style = MaterialTheme.typography.bodyMedium, color = Color(0xFF6B7280))

                            Spacer(modifier = Modifier.height(12.dp))

                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TrackingMode.values().forEach { mode ->
                                    val isSelected = mode == currentTrackingMode
                                    val label = when (mode) {
                                        TrackingMode.HIGH_ACCURACY -> "High (5s)"
                                        TrackingMode.BALANCED -> "Balanced (15s)"
                                        TrackingMode.BATTERY_SAVER -> "Battery (45s)"
                                    }
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(PillShape)
                                            .background(if (isSelected) LocaColors.Life360Purple else Color(0xFFF3F4F6))
                                            .clickable {
                                                LocaLocationService.setMode(context, mode)
                                            }
                                            .padding(vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                color = if (isSelected) Color.White else Color(0xFF374151),
                                                fontWeight = FontWeight.Bold
                                            )
                                        )
                                    }
                                }
                            }

                            HorizontalDivider(modifier = Modifier.padding(vertical = 14.dp), color = Color(0xFFF3F4F6))

                            // Status & Diagnostics
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    val statusDotColor = when {
                                        !isTracking -> Color(0xFF9CA3AF)
                                        isPaused -> LocaColors.WarningAmber
                                        else -> LocaColors.SafetyGreen
                                    }
                                    val statusText = when {
                                        !isTracking -> "Service Inactive"
                                        isPaused -> "Sharing Paused"
                                        else -> "Foreground Tracking Live"
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(statusDotColor)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(statusText, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = LocaColors.TextDark)
                                }

                                if (isTracking) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        TextButton(
                                            onClick = {
                                                if (isPaused) LocaLocationService.resume(context)
                                                else LocaLocationService.pause(context)
                                            },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                        ) {
                                            Text(if (isPaused) "Resume" else "Pause", color = LocaColors.Life360Purple, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                                        }
                                        TextButton(
                                            onClick = { LocaLocationService.stop(context) },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                        ) {
                                            Text("Stop", color = LocaColors.EmergencyRed, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                                        }
                                    }
                                } else {
                                    TextButton(
                                        onClick = { LocaLocationService.start(context) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Text("Start Tracking", color = LocaColors.Life360Purple, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            // Telemetry Grid: Last GPS fix & Last Upload
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color(0xFFF9FAFB),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE5E7EB))
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Text("Last GPS Fix", style = MaterialTheme.typography.labelSmall, color = Color(0xFF6B7280))
                                        Text(
                                            text = formatTimeAgo(locaPrefs.lastGpsFixTimestamp),
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                            color = LocaColors.TextDark
                                        )
                                    }
                                }
                                Surface(
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color(0xFFF9FAFB),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE5E7EB))
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Text("Last Server Sync", style = MaterialTheme.typography.labelSmall, color = Color(0xFF6B7280))
                                        Text(
                                            text = formatTimeAgo(locaPrefs.lastSuccessfulUploadTimestamp),
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                            color = LocaColors.TextDark
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            // System Shortcuts: Permissions & Location Settings
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                            data = Uri.fromParts("package", context.packageName, null)
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                        context.startActivity(intent)
                                    },
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF3F4F6)),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                                ) {
                                    Icon(Icons.Rounded.Security, contentDescription = null, modifier = Modifier.size(14.dp), tint = LocaColors.TextDark)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Permissions", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold), color = LocaColors.TextDark)
                                }

                                Button(
                                    onClick = {
                                        val intent = Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS).apply {
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                        context.startActivity(intent)
                                    },
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF3F4F6)),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                                ) {
                                    Icon(Icons.Rounded.LocationSearching, contentDescription = null, modifier = Modifier.size(14.dp), tint = LocaColors.TextDark)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("GPS Settings", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold), color = LocaColors.TextDark)
                                }
                            }
                        }
                    }
                }

                // 4. Session & Actions / Logout
                item {
                    Text(
                        text = "SESSION & ACTIONS",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.sp,
                            color = Color(0xFF6B7280)
                        )
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.setLogoutConfirmOpen(true) },
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFFFEF2F2),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFEE2E2))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.ExitToApp,
                                    contentDescription = "Log Out",
                                    tint = LocaColors.EmergencyRed,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = "Log Out",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = LocaColors.EmergencyRed
                                )
                            }
                            Text(
                                text = "Sign out of account",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF991B1B)
                            )
                        }
                    }
                }

                // 4b. Hardware & Sensor Diagnostics
                item {
                    Text(
                        text = "HARDWARE & SENSORS",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.sp,
                            color = Color(0xFF6B7280)
                        )
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onNavigateToDiagnostics() },
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White,
                        shadowElevation = 1.dp,
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE5E7EB))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(LocaColors.Life360PurpleLight),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Speed,
                                        contentDescription = "Sensor Diagnostics",
                                        tint = LocaColors.Life360Purple,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = "Sensor Diagnostic Center",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = LocaColors.TextDark
                                    )
                                    Text(
                                        text = "Verify phone sensors & run pipeline diagnostic",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFF6B7280)
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = Color(0xFF9CA3AF)
                            )
                        }
                    }
                }

                // 5. Security, Safety & In-App Updates
                item {
                    val prefs = LocaApplication.instance.locaPreferences
                    var autoLogoutEnabled by remember { mutableStateOf(prefs.autoLogoutOnScreenOff) }
                    var phoneDropEnabled by remember { mutableStateOf(prefs.phoneDropAlertEnabled) }

                    var checkingUpdate by remember { mutableStateOf(false) }
                    var foundUpdate by remember { mutableStateOf<AppUpdateInfo?>(null) }
                    var updateStatusText by remember { mutableStateOf("Current version: v${AppUpdateChecker.getCurrentVersionName(context)}") }
                    var isDownloadingApk by remember { mutableStateOf(false) }
                    var apkProgress by remember { mutableIntStateOf(0) }
                    val updateScope = rememberCoroutineScope()

                    Text(
                        text = "SECURITY & SAFETY",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.sp,
                            color = Color(0xFF6B7280)
                        )
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White,
                        shadowElevation = 1.dp,
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE5E7EB))
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Auto-Logout on Screen Off", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = LocaColors.TextDark)
                                    Text("Requires login again when screen locks or app closes", style = MaterialTheme.typography.bodySmall, color = Color(0xFF6B7280))
                                }
                                Switch(
                                    checked = autoLogoutEnabled,
                                    onCheckedChange = {
                                        autoLogoutEnabled = it
                                        prefs.autoLogoutOnScreenOff = it
                                    },
                                    colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = LocaColors.Life360Purple)
                                )
                            }
                            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = Color(0xFFF3F4F6))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Phone-Drop Impact Alert", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = LocaColors.TextDark)
                                    Text("Record & surface a check-in prompt on high-G phone drops", style = MaterialTheme.typography.bodySmall, color = Color(0xFF6B7280))
                                }
                                Switch(
                                    checked = phoneDropEnabled,
                                    onCheckedChange = {
                                        phoneDropEnabled = it
                                        prefs.phoneDropAlertEnabled = it
                                    },
                                    colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = LocaColors.Life360Purple)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    Text(
                        text = "APP UPDATES",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.sp,
                            color = Color(0xFF6B7280)
                        )
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White,
                        shadowElevation = 1.dp,
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE5E7EB))
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("In-App Updates", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = LocaColors.TextDark)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(updateStatusText, style = MaterialTheme.typography.bodySmall, color = Color(0xFF6B7280))

                            if (isDownloadingApk) {
                                Spacer(modifier = Modifier.height(10.dp))
                                LinearProgressIndicator(
                                    progress = { apkProgress / 100f },
                                    modifier = Modifier.fillMaxWidth(),
                                    color = LocaColors.Life360Purple
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text("Downloading loca.apk ($apkProgress%)...", style = MaterialTheme.typography.bodySmall, color = LocaColors.Life360Purple)
                            }

                            Spacer(modifier = Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedButton(
                                    enabled = !checkingUpdate && !isDownloadingApk,
                                    shape = PillShape,
                                    onClick = {
                                        checkingUpdate = true
                                        updateStatusText = "Checking for updates..."
                                        updateScope.launch {
                                            val info = AppUpdateChecker.checkForUpdate(context)
                                            checkingUpdate = false
                                            foundUpdate = info
                                            updateStatusText = if (info != null) {
                                                "Update v${info.versionName} available: ${info.releaseNotes}"
                                            } else {
                                                "You are on the latest version (v${AppUpdateChecker.getCurrentVersionName(context)})."
                                            }
                                        }
                                    }
                                ) {
                                    Text(if (checkingUpdate) "Checking..." else "Check Updates")
                                }

                                foundUpdate?.let { info ->
                                    Button(
                                        enabled = !isDownloadingApk,
                                        shape = PillShape,
                                        colors = ButtonDefaults.buttonColors(containerColor = LocaColors.Life360Purple),
                                        onClick = {
                                            isDownloadingApk = true
                                            updateScope.launch {
                                                AppUpdateChecker.downloadAndInstallApk(
                                                    context = context,
                                                    downloadUrl = info.downloadUrl,
                                                    onProgress = { pct -> apkProgress = pct },
                                                    onError = { err ->
                                                        isDownloadingApk = false
                                                        updateStatusText = "Update error: $err"
                                                    }
                                                )
                                                isDownloadingApk = false
                                            }
                                        }
                                    ) {
                                        Text(if (isDownloadingApk) "Downloading..." else "Download & Install")
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))
                }

                // 6. About Product
                item {
                    Text(
                        text = "ABOUT PRODUCT",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.sp,
                            color = Color(0xFF6B7280)
                        )
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White,
                        shadowElevation = 1.dp,
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE5E7EB))
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("Loca Safety Platform", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = LocaColors.TextDark)
                            Text("Version ${AppUpdateChecker.getCurrentVersionName(context)} · Native Android Kotlin Edition", style = MaterialTheme.typography.bodyMedium, color = Color(0xFF6B7280))
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Stay connected. Know where they are. Know when something changes. Get help when it matters.",
                                style = MaterialTheme.typography.bodyMedium.copy(color = Color(0xFF9CA3AF))
                            )
                        }
                    }
                }
            }
        }

        // Edit Profile Dialog
        if (uiState.isEditProfileDialogOpen) {
            var nameVal by remember(user) { mutableStateOf(user?.name?.takeIf { it != "null" } ?: "") }
            var phoneVal by remember(user) { mutableStateOf(user?.phone?.takeIf { it != "null" } ?: "") }
            var emergencyNameVal by remember(user) { mutableStateOf(user?.emergencyContactName?.takeIf { it != "null" } ?: "") }
            var emergencyPhoneVal by remember(user) { mutableStateOf(user?.emergencyContactPhone?.takeIf { it != "null" } ?: "") }
            var speedUnitVal by remember(user) { mutableStateOf(user?.speedUnit ?: "kmh") }
            var speedThreshVal by remember(user) { mutableFloatStateOf(user?.speedThresholdKmh ?: 90.0f) }
            var locSharingVal by remember(user) { mutableStateOf(user?.locationSharingEnabled ?: true) }

            AlertDialog(
                onDismissRequest = { if (!uiState.isSavingProfile) viewModel.setEditProfileDialogOpen(false) },
                containerColor = Color.White,
                shape = RoundedCornerShape(20.dp),
                title = { Text("Edit Profile & Preferences", color = LocaColors.TextDark, fontWeight = FontWeight.Bold) },
                text = {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            uiState.profileErrorMessage?.let { errMsg ->
                                Text(
                                    text = errMsg,
                                    color = LocaColors.EmergencyRed,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(bottom = 6.dp)
                                )
                            }
                            OutlinedTextField(
                                value = nameVal,
                                onValueChange = { nameVal = it },
                                label = { Text("Display Name") },
                                singleLine = true,
                                isError = nameVal.isBlank(),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = LocaColors.TextDark,
                                    unfocusedTextColor = LocaColors.TextDark,
                                    focusedBorderColor = LocaColors.Life360Purple,
                                    unfocusedBorderColor = Color(0xFFE5E7EB)
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        item {
                            OutlinedTextField(
                                value = phoneVal,
                                onValueChange = { phoneVal = it },
                                label = { Text("Phone Number") },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = LocaColors.TextDark,
                                    unfocusedTextColor = LocaColors.TextDark,
                                    focusedBorderColor = LocaColors.Life360Purple,
                                    unfocusedBorderColor = Color(0xFFE5E7EB)
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        item {
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = Color(0xFFF3F4F6))
                            Text("Emergency Contact", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = Color(0xFF6B7280))
                        }

                        item {
                            OutlinedTextField(
                                value = emergencyNameVal,
                                onValueChange = { emergencyNameVal = it },
                                label = { Text("Emergency Contact Name") },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = LocaColors.TextDark,
                                    unfocusedTextColor = LocaColors.TextDark,
                                    focusedBorderColor = LocaColors.Life360Purple,
                                    unfocusedBorderColor = Color(0xFFE5E7EB)
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        item {
                            OutlinedTextField(
                                value = emergencyPhoneVal,
                                onValueChange = { emergencyPhoneVal = it },
                                label = { Text("Emergency Contact Phone") },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = LocaColors.TextDark,
                                    unfocusedTextColor = LocaColors.TextDark,
                                    focusedBorderColor = LocaColors.Life360Purple,
                                    unfocusedBorderColor = Color(0xFFE5E7EB)
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        item {
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = Color(0xFFF3F4F6))
                            Text("Preferred Speed Unit", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = Color(0xFF6B7280))
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                listOf("kmh" to "Metric (km/h)", "mph" to "Imperial (mph)").forEach { (unit, label) ->
                                    val isSel = speedUnitVal == unit
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(PillShape)
                                            .background(if (isSel) LocaColors.Life360Purple else Color(0xFFF3F4F6))
                                            .clickable { speedUnitVal = unit }
                                            .padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(label, color = if (isSel) Color.White else Color(0xFF374151), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        item {
                            Text("Speed Warning Threshold: ${speedThreshVal.toInt()} km/h", style = MaterialTheme.typography.bodySmall, color = Color(0xFF6B7280))
                            Slider(
                                value = speedThreshVal,
                                onValueChange = { speedThreshVal = it },
                                valueRange = 40f..150f,
                                steps = 10,
                                colors = SliderDefaults.colors(thumbColor = LocaColors.Life360Purple, activeTrackColor = LocaColors.Life360Purple)
                            )
                        }

                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Location Sharing with Circle", style = MaterialTheme.typography.bodySmall, color = LocaColors.TextDark)
                                Switch(
                                    checked = locSharingVal,
                                    onCheckedChange = { locSharingVal = it },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = LocaColors.Life360Purple,
                                        uncheckedTrackColor = Color(0xFFE5E7EB)
                                    )
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            viewModel.saveFullProfile(
                                name = nameVal,
                                phone = phoneVal,
                                emergencyName = emergencyNameVal,
                                emergencyPhone = emergencyPhoneVal,
                                speedUnit = speedUnitVal,
                                speedThresholdKmh = speedThreshVal,
                                locationSharing = locSharingVal
                            )
                        },
                        enabled = !uiState.isSavingProfile && nameVal.isNotBlank(),
                        shape = PillShape,
                        colors = ButtonDefaults.buttonColors(containerColor = LocaColors.Life360Purple)
                    ) {
                        if (uiState.isSavingProfile) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Text("Save", fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { viewModel.setEditProfileDialogOpen(false) },
                        enabled = !uiState.isSavingProfile
                    ) {
                        Text("Cancel", color = Color(0xFF6B7280))
                    }
                }
            )
        }

        // Logout Confirmation Dialog
        if (uiState.isLogoutConfirmOpen) {
            AlertDialog(
                onDismissRequest = { viewModel.setLogoutConfirmOpen(false) },
                containerColor = Color.White,
                shape = RoundedCornerShape(20.dp),
                title = { Text("Log Out of Loca?", color = LocaColors.TextDark, fontWeight = FontWeight.Bold) },
                text = {
                    Text(
                        text = "Are you sure you want to log out? You will need to sign in again to access your live location, circles, and emergency alerts.",
                        color = Color(0xFF6B7280),
                        style = MaterialTheme.typography.bodyMedium
                    )
                },
                confirmButton = {
                    Button(
                        onClick = { viewModel.logout(onLogout) },
                        shape = PillShape,
                        colors = ButtonDefaults.buttonColors(containerColor = LocaColors.EmergencyRed)
                    ) {
                        Text("Log Out", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { viewModel.setLogoutConfirmOpen(false) }) {
                        Text("Cancel", color = Color(0xFF6B7280))
                    }
                }
            )
        }
    }
}
