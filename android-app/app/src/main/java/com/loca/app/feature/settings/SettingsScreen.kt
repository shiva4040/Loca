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
import com.loca.app.core.location.LocaLocationService
import com.loca.app.data.model.AccidentSensitivity
import com.loca.app.data.model.TrackingMode
import com.loca.app.feature.home.RealLocationHelper

@Composable
fun SettingsScreen(
    onNavigateBack: () -> Unit,
    onNavigateToDiagnostics: () -> Unit = {},
    onLogout: () -> Unit = {},
    viewModel: SettingsViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val user = uiState.currentUser
    val userName = user?.name ?: "Shiva Prasad"
    val userEmail = user?.email ?: "shiva@loca.app"
    val userInitials = userName.split(" ").mapNotNull { it.firstOrNull()?.toString() }.take(2).joinToString("").uppercase().ifBlank { "SP" }
    val memberId = user?.memberId ?: ""
    val context = androidx.compose.ui.platform.LocalContext.current

    var editNameInput by remember(userName) { mutableStateOf(userName) }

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
                .padding(horizontal = 20.dp)
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                GlassIconButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    onClick = onNavigateBack,
                    size = 40.dp,
                    iconSize = 18.dp
                )
                Spacer(modifier = Modifier.width(14.dp))
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.titleLarge,
                    color = LocaColors.TextPrimary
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
                        Text(text = "ACCOUNT & PROFILE", style = MaterialTheme.typography.labelSmall, color = LocaColors.TextTertiary)
                        TextButton(
                            onClick = {
                                editNameInput = userName
                                viewModel.setEditProfileDialogOpen(true)
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = null, tint = LocaColors.PrimaryBlueHover, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Edit Profile", color = LocaColors.PrimaryBlueHover, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    GlassSurface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = LocaShapes.medium,
                        backgroundColor = LocaColors.GlassSurfaceCard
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
                                            .background(LocaColors.PrimaryBlue),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(userInitials, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                    }
                                    Spacer(modifier = Modifier.width(14.dp))
                                    Column {
                                        Text(userName, style = MaterialTheme.typography.titleMedium, color = LocaColors.TextPrimary)
                                        Text("$userEmail · Active Session", style = MaterialTheme.typography.bodyMedium, color = LocaColors.TextSecondary)
                                    }
                                }
                                StatusBadge(text = "Active", dotColor = LocaColors.SafetyGreen)
                            }

                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                color = LocaColors.GlassBorder
                            )

                            // Permanent Public Member ID
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp)
                                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
                                    .background(Color(0x221E293B))
                                    .border(1.dp, LocaColors.GlassBorder, androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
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
                                        color = LocaColors.TextTertiary
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = memberId.ifBlank { "LOC-••••-••••" },
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 1.5.sp
                                        ),
                                        color = LocaColors.PrimaryBlueHover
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
                                        tint = LocaColors.PrimaryBlueHover,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // 2. Accident Protection Settings
                item {
                    Text(text = "ACCIDENT PROTECTION HEURISTICS", style = MaterialTheme.typography.labelSmall, color = LocaColors.TextTertiary)
                    Spacer(modifier = Modifier.height(8.dp))
                    GlassSurface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = LocaShapes.medium,
                        backgroundColor = LocaColors.GlassSurfaceCard
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("Impact Sensitivity Threshold", style = MaterialTheme.typography.titleMedium, color = LocaColors.TextPrimary)
                            Text("Calibrates motion heuristics for vehicle impact vs severe bumps", style = MaterialTheme.typography.bodyMedium, color = LocaColors.TextSecondary)

                            Spacer(modifier = Modifier.height(12.dp))

                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AccidentSensitivity.values().forEach { sens ->
                                    val isSelected = sens == uiState.sensitivity
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(PillShape)
                                            .background(if (isSelected) LocaColors.PrimaryBlue else Color(0x1FFFFFFF))
                                            .clickable { viewModel.setSensitivity(sens) }
                                            .padding(vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = sens.name.lowercase().replaceFirstChar { it.uppercase() },
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                color = Color.White,
                                                fontWeight = FontWeight.Bold
                                            )
                                        )
                                    }
                                }
                            }

                            HorizontalDivider(modifier = Modifier.padding(vertical = 14.dp), color = LocaColors.GlassBorder)

                            Text("SOS Countdown Duration", style = MaterialTheme.typography.titleMedium, color = LocaColors.TextPrimary)
                            Text("Seconds before automated SOS alert broadcasts to Circle", style = MaterialTheme.typography.bodyMedium, color = LocaColors.TextSecondary)

                            Spacer(modifier = Modifier.height(12.dp))

                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(10, 15, 20).forEach { sec ->
                                    val isSelected = sec == uiState.sosCountdownDuration
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(PillShape)
                                            .background(if (isSelected) LocaColors.PrimaryBlue else Color(0x1FFFFFFF))
                                            .clickable { viewModel.setCountdownDuration(sec) }
                                            .padding(vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "$sec sec",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                color = Color.White,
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
                    Text(text = "LOCATION & PRIVACY", style = MaterialTheme.typography.labelSmall, color = LocaColors.TextTertiary)
                    Spacer(modifier = Modifier.height(8.dp))
                    GlassSurface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = LocaShapes.medium,
                        backgroundColor = LocaColors.GlassSurfaceCard
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Precise Location Sharing", style = MaterialTheme.typography.titleMedium, color = LocaColors.TextPrimary)
                                    Text("Share high-accuracy GPS with active Circle members", style = MaterialTheme.typography.bodyMedium, color = LocaColors.TextSecondary)
                                }
                                Switch(
                                    checked = uiState.locationSharingEnabled,
                                    onCheckedChange = { viewModel.toggleLocationSharing() },
                                    colors = SwitchDefaults.colors(checkedTrackColor = LocaColors.PrimaryBlue)
                                )
                            }

                            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = LocaColors.GlassBorder)

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Driving Analytics Logging", style = MaterialTheme.typography.titleMedium, color = LocaColors.TextPrimary)
                                    Text("Calculate safety scores and speed metrics during trips", style = MaterialTheme.typography.bodyMedium, color = LocaColors.TextSecondary)
                                }
                                Switch(
                                    checked = uiState.drivingAnalyticsEnabled,
                                    onCheckedChange = { viewModel.toggleDrivingAnalytics() },
                                    colors = SwitchDefaults.colors(checkedTrackColor = LocaColors.PrimaryBlue)
                                )
                            }
                        }
                    }
                }

                // 3b. Tracking Health & Power Modes (Phase 3 & Phase 18)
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

                    Text(text = "TRACKING HEALTH & POWER MODES", style = MaterialTheme.typography.labelSmall, color = LocaColors.TextTertiary)
                    Spacer(modifier = Modifier.height(8.dp))
                    GlassSurface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = LocaShapes.medium,
                        backgroundColor = LocaColors.GlassSurfaceCard
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("Tracking Frequency Mode", style = MaterialTheme.typography.titleMedium, color = LocaColors.TextPrimary)
                            Text("Adapts GPS interval and displacement thresholds", style = MaterialTheme.typography.bodyMedium, color = LocaColors.TextSecondary)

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
                                            .background(if (isSelected) LocaColors.PrimaryBlue else Color(0x1FFFFFFF))
                                            .clickable {
                                                LocaLocationService.setMode(context, mode)
                                            }
                                            .padding(vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                color = Color.White,
                                                fontWeight = FontWeight.Bold
                                            )
                                        )
                                    }
                                }
                            }

                            HorizontalDivider(modifier = Modifier.padding(vertical = 14.dp), color = LocaColors.GlassBorder)

                            // Status & Diagnostics
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    val statusDotColor = when {
                                        !isTracking -> LocaColors.TextTertiary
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
                                    Text(statusText, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = LocaColors.TextPrimary)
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
                                            Text(if (isPaused) "Resume" else "Pause", color = LocaColors.PrimaryBlueHover, style = MaterialTheme.typography.labelMedium)
                                        }
                                        TextButton(
                                            onClick = { LocaLocationService.stop(context) },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                        ) {
                                            Text("Stop", color = LocaColors.EmergencyRed, style = MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                } else {
                                    TextButton(
                                        onClick = { LocaLocationService.start(context) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Text("Start Tracking", color = LocaColors.PrimaryBlueHover, style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            // Telemetry Grid: Last GPS fix & Last Upload
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                GlassSurface(
                                    modifier = Modifier.weight(1f),
                                    shape = LocaShapes.small,
                                    backgroundColor = Color(0x0FFFFFFF)
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Text("Last GPS Fix", style = MaterialTheme.typography.labelSmall, color = LocaColors.TextTertiary)
                                        Text(
                                            text = formatTimeAgo(locaPrefs.lastGpsFixTimestamp),
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                            color = LocaColors.TextPrimary
                                        )
                                    }
                                }
                                GlassSurface(
                                    modifier = Modifier.weight(1f),
                                    shape = LocaShapes.small,
                                    backgroundColor = Color(0x0FFFFFFF)
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Text("Last Server Sync", style = MaterialTheme.typography.labelSmall, color = LocaColors.TextTertiary)
                                        Text(
                                            text = formatTimeAgo(locaPrefs.lastSuccessfulUploadTimestamp),
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                            color = LocaColors.TextPrimary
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
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0x26FFFFFF)),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                                ) {
                                    Icon(Icons.Rounded.Security, contentDescription = null, modifier = Modifier.size(14.dp), tint = LocaColors.TextPrimary)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("App Permissions", style = MaterialTheme.typography.labelSmall, color = LocaColors.TextPrimary)
                                }

                                Button(
                                    onClick = {
                                        val intent = Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS).apply {
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                        context.startActivity(intent)
                                    },
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0x26FFFFFF)),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                                ) {
                                    Icon(Icons.Rounded.LocationSearching, contentDescription = null, modifier = Modifier.size(14.dp), tint = LocaColors.TextPrimary)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("GPS Settings", style = MaterialTheme.typography.labelSmall, color = LocaColors.TextPrimary)
                                }
                            }
                        }
                    }
                }

                // 4. Account Actions / Logout
                item {
                    Text(text = "SESSION & ACTIONS", style = MaterialTheme.typography.labelSmall, color = LocaColors.TextTertiary)
                    Spacer(modifier = Modifier.height(8.dp))
                    GlassSurface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.setLogoutConfirmOpen(true) },
                        shape = LocaShapes.medium,
                        backgroundColor = Color(0x26EF4444),
                        borderColor = Color(0x66EF4444)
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
                                color = LocaColors.TextSecondary
                            )
                        }
                    }
                }

                // 4b. Hardware & Sensor Diagnostics
                item {
                    Text(text = "HARDWARE & SENSORS", style = MaterialTheme.typography.labelSmall, color = LocaColors.TextTertiary)
                    Spacer(modifier = Modifier.height(8.dp))
                    GlassSurface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onNavigateToDiagnostics() },
                        shape = LocaShapes.medium,
                        backgroundColor = LocaColors.GlassSurfaceCard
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
                                    imageVector = Icons.Rounded.Speed,
                                    contentDescription = "Sensor Diagnostics",
                                    tint = LocaColors.PrimaryBlueHover,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = "Sensor Diagnostic Center",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = LocaColors.TextPrimary
                                    )
                                    Text(
                                        text = "Verify phone sensors & run pipeline diagnostic",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = LocaColors.TextSecondary
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = LocaColors.TextSecondary
                            )
                        }
                    }
                }

                // 5. About Product
                item {
                    Text(text = "ABOUT PRODUCT", style = MaterialTheme.typography.labelSmall, color = LocaColors.TextTertiary)
                    Spacer(modifier = Modifier.height(8.dp))
                    GlassSurface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = LocaShapes.medium,
                        backgroundColor = LocaColors.GlassSurfaceCard
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("Loca Safety Platform", style = MaterialTheme.typography.titleMedium, color = LocaColors.TextPrimary)
                            Text("Version 2.4.0-prod · Native Android Kotlin Edition", style = MaterialTheme.typography.bodyMedium, color = LocaColors.TextSecondary)
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Stay connected. Know where they are. Know when something changes. Get help when it matters.",
                                style = MaterialTheme.typography.bodyMedium.copy(color = LocaColors.TextTertiary)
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
                containerColor = LocaColors.GlassSurfaceSheet,
                title = { Text("Edit Profile & Preferences", color = LocaColors.TextPrimary, fontWeight = FontWeight.Bold) },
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
                                    focusedTextColor = LocaColors.TextPrimary,
                                    unfocusedTextColor = LocaColors.TextPrimary,
                                    focusedBorderColor = LocaColors.PrimaryBlue,
                                    unfocusedBorderColor = LocaColors.GlassBorder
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
                                    focusedTextColor = LocaColors.TextPrimary,
                                    unfocusedTextColor = LocaColors.TextPrimary,
                                    focusedBorderColor = LocaColors.PrimaryBlue,
                                    unfocusedBorderColor = LocaColors.GlassBorder
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        item {
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = LocaColors.GlassBorder)
                            Text("Emergency Contact", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = LocaColors.TextTertiary)
                        }

                        item {
                            OutlinedTextField(
                                value = emergencyNameVal,
                                onValueChange = { emergencyNameVal = it },
                                label = { Text("Emergency Contact Name") },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = LocaColors.TextPrimary,
                                    unfocusedTextColor = LocaColors.TextPrimary,
                                    focusedBorderColor = LocaColors.PrimaryBlue,
                                    unfocusedBorderColor = LocaColors.GlassBorder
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
                                    focusedTextColor = LocaColors.TextPrimary,
                                    unfocusedTextColor = LocaColors.TextPrimary,
                                    focusedBorderColor = LocaColors.PrimaryBlue,
                                    unfocusedBorderColor = LocaColors.GlassBorder
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        item {
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = LocaColors.GlassBorder)
                            Text("Preferred Speed Unit", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = LocaColors.TextTertiary)
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                listOf("kmh" to "Metric (km/h)", "mph" to "Imperial (mph)").forEach { (unit, label) ->
                                    val isSel = speedUnitVal == unit
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(PillShape)
                                            .background(if (isSel) LocaColors.PrimaryBlue else Color(0x22FFFFFF))
                                            .clickable { speedUnitVal = unit }
                                            .padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(label, color = if (isSel) Color.White else LocaColors.TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        item {
                            Text("Speed Warning Threshold: ${speedThreshVal.toInt()} km/h", style = MaterialTheme.typography.bodySmall, color = LocaColors.TextSecondary)
                            Slider(
                                value = speedThreshVal,
                                onValueChange = { speedThreshVal = it },
                                valueRange = 40f..150f,
                                steps = 10,
                                colors = SliderDefaults.colors(thumbColor = LocaColors.PrimaryBlue, activeTrackColor = LocaColors.PrimaryBlue)
                            )
                        }

                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Location Sharing with Circle", style = MaterialTheme.typography.bodySmall, color = LocaColors.TextPrimary)
                                Switch(checked = locSharingVal, onCheckedChange = { locSharingVal = it })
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
                        colors = ButtonDefaults.buttonColors(containerColor = LocaColors.PrimaryBlue)
                    ) {
                        if (uiState.isSavingProfile) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Text("Save")
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { viewModel.setEditProfileDialogOpen(false) },
                        enabled = !uiState.isSavingProfile
                    ) {
                        Text("Cancel", color = LocaColors.TextPrimary)
                    }
                }
            )
        }

        // Logout Confirmation Dialog
        if (uiState.isLogoutConfirmOpen) {
            AlertDialog(
                onDismissRequest = { viewModel.setLogoutConfirmOpen(false) },
                containerColor = LocaColors.GlassSurfaceSheet,
                title = { Text("Log Out of Loca?", color = LocaColors.TextPrimary, fontWeight = FontWeight.Bold) },
                text = {
                    Text(
                        text = "Are you sure you want to log out? You will need to sign in again to access your live location, circles, and emergency alerts.",
                        color = LocaColors.TextSecondary,
                        style = MaterialTheme.typography.bodyMedium
                    )
                },
                confirmButton = {
                    Button(
                        onClick = { viewModel.logout(onLogout) },
                        colors = ButtonDefaults.buttonColors(containerColor = LocaColors.EmergencyRed)
                    ) {
                        Text("Log Out", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { viewModel.setLogoutConfirmOpen(false) }) {
                        Text("Cancel", color = LocaColors.TextPrimary)
                    }
                }
            )
        }
    }
}
