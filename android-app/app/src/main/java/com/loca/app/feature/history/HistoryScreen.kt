package com.loca.app.feature.history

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
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.*
import com.loca.app.core.design.*
import com.loca.app.data.model.RoutePoint
import com.loca.app.data.model.TimelineEvent
import com.loca.app.data.model.Trip
import com.loca.app.feature.home.Life360FloatingIconButton
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(
    onNavigateBack: () -> Unit,
    viewModel: HistoryViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val trip = uiState.selectedTrip

    val initialPosition = remember(trip) {
        val firstPoint = trip?.routePoints?.firstOrNull()
        if (firstPoint != null) {
            LatLng(firstPoint.latitude, firstPoint.longitude)
        } else {
            LatLng(28.691629, 77.452779)
        }
    }

    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(initialPosition, 14f)
    }

    val playbackMarkerState = rememberMarkerState(position = initialPosition)
    val currentPlaybackPoint: RoutePoint? = remember(trip, uiState.playbackProgress) {
        val pts = trip?.routePoints ?: emptyList()
        if (pts.isNotEmpty()) {
            val idx = ((pts.size - 1) * uiState.playbackProgress).toInt().coerceIn(0, pts.size - 1)
            pts[idx]
        } else {
            null
        }
    }

    LaunchedEffect(currentPlaybackPoint) {
        currentPlaybackPoint?.let { pt ->
            playbackMarkerState.position = LatLng(pt.latitude, pt.longitude)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(LocaColors.ObsidianBg)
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
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Life360FloatingIconButton(
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        onClick = onNavigateBack,
                        size = 40.dp,
                        iconSize = 20.dp
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column {
                        Text(
                            text = if (uiState.focusedMember != null) "${uiState.focusedMember!!.name}'s History" else "Activity & History",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Bold,
                                color = LocaColors.TextDark,
                                fontSize = 20.sp
                            )
                        )
                        Text(
                            text = if (uiState.selectedTab == HistoryTab.TIMELINE) "Family timeline & place transitions" else "Driving routes and trip replay",
                            style = MaterialTheme.typography.bodySmall.copy(color = LocaColors.TextDarkSecondary)
                        )
                    }
                }
                Life360FloatingIconButton(
                    icon = Icons.Rounded.Refresh,
                    contentDescription = "Refresh",
                    onClick = { viewModel.refreshHistory() },
                    size = 40.dp,
                    iconSize = 20.dp
                )
            }

            // Tab Selector (Segmented control)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(PillShape)
                    .background(LocaColors.HairlineSubtle)
                    .padding(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(PillShape)
                        .background(if (uiState.selectedTab == HistoryTab.TIMELINE) LocaColors.Life360Purple else Color.Transparent)
                        .clickable { viewModel.selectTab(HistoryTab.TIMELINE) }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Timeline,
                            contentDescription = null,
                            tint = if (uiState.selectedTab == HistoryTab.TIMELINE) Color.White else Color(0xFF4B5563),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Activity Timeline",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (uiState.selectedTab == HistoryTab.TIMELINE) FontWeight.Bold else FontWeight.Medium,
                                color = if (uiState.selectedTab == HistoryTab.TIMELINE) Color.White else Color(0xFF4B5563)
                            )
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(PillShape)
                        .background(if (uiState.selectedTab == HistoryTab.TRIPS) LocaColors.Life360Purple else Color.Transparent)
                        .clickable { viewModel.selectTab(HistoryTab.TRIPS) }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.DirectionsCar,
                            contentDescription = null,
                            tint = if (uiState.selectedTab == HistoryTab.TRIPS) Color.White else Color(0xFF4B5563),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Trips & Routes",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (uiState.selectedTab == HistoryTab.TRIPS) FontWeight.Bold else FontWeight.Medium,
                                color = if (uiState.selectedTab == HistoryTab.TRIPS) Color.White else Color(0xFF4B5563)
                            )
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (uiState.selectedTab == HistoryTab.TIMELINE) {
                // ACTIVITY TIMELINE VIEW
                if (uiState.isLoading && uiState.timelineEvents.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 40.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = LocaColors.Life360Purple)
                    }
                } else if (uiState.timelineEvents.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 40.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Rounded.History,
                                contentDescription = null,
                                tint = LocaColors.TextTertiary,
                                modifier = Modifier.size(48.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "No timeline events recorded yet",
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                                color = LocaColors.TextDark
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Arrivals, departures, sharing changes, and family alerts will appear here in chronological order.",
                                style = MaterialTheme.typography.bodySmall,
                                color = LocaColors.TextDarkSecondary,
                                modifier = Modifier.padding(horizontal = 24.dp),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 100.dp)
                    ) {
                        items(uiState.timelineEvents, key = { it.id }) { event ->
                            TimelineEventCard(event = event)
                        }
                    }
                }
            } else {
                // TRIPS & ROUTES VIEW
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .border(1.dp, LocaColors.HairlineSubtle, RoundedCornerShape(20.dp))
                ) {
                    GoogleMap(
                        modifier = Modifier.fillMaxSize(),
                        cameraPositionState = cameraPositionState,
                        uiSettings = MapUiSettings(
                            zoomControlsEnabled = false,
                            myLocationButtonEnabled = false,
                            compassEnabled = false
                        )
                    ) {
                        trip?.routePoints?.let { pts ->
                            val latLngs = pts.map { LatLng(it.latitude, it.longitude) }
                            Polyline(
                                points = latLngs,
                                color = LocaColors.Life360Purple,
                                width = 10f
                            )

                            if (currentPlaybackPoint != null) {
                                Marker(
                                    state = playbackMarkerState,
                                    title = "Playback: ${currentPlaybackPoint.speedKmh} km/h",
                                    snippet = currentPlaybackPoint.timeText
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Playback Control Bar
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = LocaColors.ObsidianSurface,
                    shadowElevation = 2.dp,
                    border = androidx.compose.foundation.BorderStroke(1.dp, LocaColors.HairlineSubtle)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { viewModel.togglePlayPause() },
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(LocaColors.Life360Purple)
                                ) {
                                    Icon(
                                        imageVector = if (uiState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = if (uiState.isPlaying) "Pause" else "Play",
                                        tint = Color.White,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = trip?.title ?: "Trip Playback",
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.Bold,
                                            color = LocaColors.TextDark
                                        )
                                    )
                                    Text(
                                        text = "${trip?.duration ?: "0m"} · ${trip?.distance ?: "0 km"}",
                                        style = MaterialTheme.typography.bodyMedium.copy(color = LocaColors.TextDarkSecondary)
                                    )
                                }
                            }

                            // Speed multiplier pills
                            Row(
                                modifier = Modifier
                                    .clip(PillShape)
                                    .background(LocaColors.ObsidianElevated)
                                    .padding(2.dp)
                            ) {
                                listOf(1, 2, 5).forEach { speed ->
                                    Box(
                                        modifier = Modifier
                                            .clip(PillShape)
                                            .background(if (uiState.playbackSpeed == speed) LocaColors.Life360Purple else Color.Transparent)
                                            .clickable { viewModel.setSpeed(speed) }
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = "${speed}x",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.Bold,
                                                color = if (uiState.playbackSpeed == speed) Color.White else Color(0xFF4B5563)
                                            )
                                        )
                                    }
                                }
                            }
                        }

                        if (trip?.routePoints?.isNotEmpty() == true) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Slider(
                                value = uiState.playbackProgress,
                                onValueChange = { viewModel.setProgress(it) },
                                valueRange = 0f..1f,
                                colors = SliderDefaults.colors(
                                    thumbColor = LocaColors.Life360Purple,
                                    activeTrackColor = LocaColors.Life360Purple
                                )
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Trips List
                if (uiState.trips.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Rounded.Timeline,
                                contentDescription = null,
                                tint = LocaColors.TextTertiary,
                                modifier = Modifier.size(40.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = if (uiState.focusedMember != null) "No recorded trips for ${uiState.focusedMember!!.name}" else "No recorded trips found",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                color = LocaColors.TextDark
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Trips are recorded automatically when driving is detected.",
                                style = MaterialTheme.typography.bodySmall,
                                color = LocaColors.TextDarkSecondary
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 100.dp)
                    ) {
                        items(uiState.trips) { t ->
                            val isSelected = t.id == trip?.id
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { viewModel.selectTrip(t) },
                                shape = RoundedCornerShape(16.dp),
                                color = LocaColors.ObsidianSurface,
                                shadowElevation = 2.dp,
                                border = androidx.compose.foundation.BorderStroke(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) LocaColors.Life360Purple else LocaColors.HairlineSubtle
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column {
                                        Text(
                                            text = t.title,
                                            style = MaterialTheme.typography.titleMedium.copy(
                                                fontWeight = FontWeight.Bold,
                                                color = LocaColors.TextDark
                                            )
                                        )
                                        Text(
                                            text = "${t.date} · ${t.distance} (${t.duration})",
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                color = LocaColors.TextDarkSecondary,
                                                fontSize = 13.sp
                                            )
                                        )
                                    }

                                    Box(
                                        modifier = Modifier
                                            .clip(PillShape)
                                            .background(LocaColors.SafetyGreenBg)
                                            .border(1.dp, LocaColors.SafetyGreen.copy(alpha = 0.4f), PillShape)
                                            .padding(horizontal = 10.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = "Score ${t.safetyScore}",
                                            color = LocaColors.SafetyGreen,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TimelineEventCard(event: TimelineEvent) {
    val (icon: ImageVector, iconTint: Color, bgTint: Color) = when (event.eventType) {
        "SHARING_STARTED", "SHARING_RESUMED" -> Triple(Icons.Rounded.PlayArrow, LocaColors.SafetyGreenLight, LocaColors.SafetyGreenBg)
        "SHARING_PAUSED" -> Triple(Icons.Rounded.Pause, LocaColors.WarningAmberLight, LocaColors.WarningAmberBg)
        "SHARING_STOPPED" -> Triple(Icons.Rounded.Stop, LocaColors.EmergencyRedLight, LocaColors.EmergencyRedBg)
        "PLACE_VISIT_ARRIVAL", "ARRIVAL" -> Triple(Icons.Rounded.Place, LocaColors.VioletBright, LocaColors.VioletSoftBg)
        "PLACE_VISIT_DEPARTURE", "DEPARTURE" -> Triple(Icons.AutoMirrored.Rounded.DirectionsWalk, Color(0xFFC084FC), Color(0x1FA855F7))
        "TRIP_STARTED", "TRIP_COMPLETED" -> Triple(Icons.Rounded.DirectionsCar, LocaColors.VioletBright, LocaColors.VioletSoftBg)
        "CONNECTION_LOST" -> Triple(Icons.Rounded.WifiOff, LocaColors.WarningAmberLight, LocaColors.WarningAmberBg)
        "CONNECTION_RESTORED" -> Triple(Icons.Rounded.Wifi, LocaColors.SafetyGreenLight, LocaColors.SafetyGreenBg)
        "GPS_LOST" -> Triple(Icons.Rounded.GpsOff, LocaColors.EmergencyRedLight, LocaColors.EmergencyRedBg)
        "GPS_RESTORED" -> Triple(Icons.Rounded.GpsFixed, LocaColors.SafetyGreenLight, LocaColors.SafetyGreenBg)
        "SOS_TRIGGERED" -> Triple(Icons.Rounded.Warning, LocaColors.EmergencyRedLight, LocaColors.EmergencyRedBg)
        "SOS_RESOLVED" -> Triple(Icons.Rounded.Shield, LocaColors.SafetyGreenLight, LocaColors.SafetyGreenBg)
        else -> Triple(Icons.Rounded.Info, LocaColors.TextSecondary, LocaColors.ObsidianElevated)
    }

    val timeFormatted = remember(event.timestamp) {
        val raw = event.timestamp
        if (raw.isNotBlank()) {
            try {
                val epoch = raw.toLongOrNull()
                if (epoch != null && epoch > 0) {
                    val sdf = SimpleDateFormat("MMM dd · hh:mm a", Locale.getDefault())
                    sdf.format(Date(epoch))
                } else {
                    val cleanIso = raw.substringBefore(".")
                    val isoParser = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.getDefault())
                    val d = isoParser.parse(cleanIso)
                    if (d != null) {
                        val sdf = SimpleDateFormat("MMM dd · hh:mm a", Locale.getDefault())
                        sdf.format(d)
                    } else {
                        raw
                    }
                }
            } catch (_: Exception) {
                raw
            }
        } else {
            "Just now"
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = LocaColors.ObsidianSurface,
        shadowElevation = 2.dp,
        border = androidx.compose.foundation.BorderStroke(1.dp, LocaColors.HairlineSubtle)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(bgTint),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = event.title,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = LocaColors.TextDark,
                            fontSize = 15.sp
                        )
                    )
                    Text(
                        text = timeFormatted,
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = LocaColors.TextTertiary,
                            fontSize = 11.sp
                        )
                    )
                }

                if (!event.description.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = event.description,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = LocaColors.TextDarkSecondary,
                            fontSize = 13.sp
                        )
                    )
                }

                if (!event.userName.isNullOrBlank() || event.source != "SYSTEM") {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (!event.userName.isNullOrBlank()) {
                            Text(
                                text = event.userName,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp
                                ),
                                color = LocaColors.Life360Purple
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Box(
                            modifier = Modifier
                                .clip(PillShape)
                                .background(LocaColors.ObsidianElevated)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = event.source,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = LocaColors.TextTertiary
                            )
                        }
                    }
                }
            }
        }
    }
}
