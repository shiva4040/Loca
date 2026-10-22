package com.loca.app.feature.driving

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
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.*
import com.loca.app.core.design.*
import com.loca.app.data.model.*

@Composable
fun DrivingScreen(
    onNavigateBack: () -> Unit,
    onNavigateToHistory: () -> Unit,
    viewModel: DrivingViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val member = uiState.member
    val weekly = uiState.weeklyReport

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
            // 1. TOP BAR WITH MEMBER PROFILE HEADER
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp),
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

                    // Member Avatar Circle
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(if (member?.isCurrentUser == true) LocaColors.PrimaryBlue else Color(0xFF2563EB)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = member?.initials ?: "ME",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    Column {
                        Text(
                            text = member?.name ?: "Driver Profile",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = LocaColors.TextPrimary
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val badgeText = when (member?.locationState) {
                                LocationState.LIVE -> "LIVE"
                                LocationState.LAST_KNOWN -> "LAST KNOWN"
                                else -> "OFFLINE"
                            }
                            val badgeColor = when (member?.locationState) {
                                LocationState.LIVE -> LocaColors.SafetyGreen
                                LocationState.LAST_KNOWN -> LocaColors.WarningAmber
                                else -> LocaColors.TextTertiary
                            }
                            StatusBadge(
                                text = badgeText,
                                dotColor = badgeColor,
                                backgroundColor = badgeColor.copy(alpha = 0.15f),
                                borderColor = badgeColor.copy(alpha = 0.4f),
                                textColor = badgeColor
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "· ${member?.lastUpdatedText ?: "No location reported"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = LocaColors.TextSecondary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(bottom = 90.dp)
            ) {
                // 2. MEMBER LOCATION SNIPPET
                item {
                    if (member?.hasValidLocation == true) {
                        val pos = LatLng(member.latitude!!, member.longitude!!)
                        val cameraState = rememberCameraPositionState {
                            position = CameraPosition.fromLatLngZoom(pos, 14.5f)
                        }
                        LaunchedEffect(pos) {
                            cameraState.position = CameraPosition.fromLatLngZoom(pos, 14.5f)
                        }
                        GlassSurface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = LocaShapes.medium,
                            backgroundColor = LocaColors.GlassSurfaceCard
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(110.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                ) {
                                    GoogleMap(
                                        modifier = Modifier.fillMaxSize(),
                                        cameraPositionState = cameraState,
                                        uiSettings = MapUiSettings(
                                            zoomControlsEnabled = false,
                                            myLocationButtonEnabled = false,
                                            scrollGesturesEnabled = false,
                                            zoomGesturesEnabled = false,
                                            tiltGesturesEnabled = false,
                                            rotationGesturesEnabled = false
                                        )
                                    ) {
                                        Marker(state = rememberMarkerState(position = pos), title = member.name)
                                    }
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = member.address.ifBlank { "GPS: ${String.format("%.4f, %.4f", pos.latitude, pos.longitude)}" },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = LocaColors.TextSecondary,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1
                                    )
                                    Text(
                                        text = "${member.speedKmh} km/h",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            color = LocaColors.PrimaryBlueHover,
                                            fontWeight = FontWeight.Bold
                                        )
                                    )
                                }
                            }
                        }
                    }
                }

                // 3. DATE SELECTOR WITH TODAY NAVIGATION
                item {
                    GlassSurface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = PillShape,
                        backgroundColor = LocaColors.GlassSurfaceSheet
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            IconButton(
                                onClick = { viewModel.setDateOffset(uiState.dateOffsetDays - 1) },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(Icons.Rounded.ChevronLeft, contentDescription = "Previous Day", tint = LocaColors.TextPrimary)
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.CalendarToday, contentDescription = null, tint = LocaColors.PrimaryBlue, modifier = Modifier.size(16.dp))
                                Text(
                                    text = uiState.selectedDateDisplay,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = LocaColors.TextPrimary
                                )
                                if (uiState.dateOffsetDays != 0) {
                                    Box(
                                        modifier = Modifier
                                            .clip(PillShape)
                                            .background(LocaColors.PrimaryBlue)
                                            .clickable { viewModel.setDateOffset(0) }
                                            .padding(horizontal = 8.dp, vertical = 3.dp)
                                    ) {
                                        Text("Today", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }

                            IconButton(
                                onClick = { viewModel.setDateOffset(uiState.dateOffsetDays + 1) },
                                enabled = uiState.dateOffsetDays < 0,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.ChevronRight,
                                    contentDescription = "Next Day",
                                    tint = if (uiState.dateOffsetDays < 0) LocaColors.TextPrimary else LocaColors.TextTertiary
                                )
                            }
                        }
                    }
                }

                // 4. WEEKLY DRIVE REPORT
                item {
                    WeeklyReportCard(
                        report = weekly,
                        weekOffset = uiState.weekOffset,
                        onPrevWeek = { viewModel.setWeekOffset(uiState.weekOffset + 1) },
                        onNextWeek = { viewModel.setWeekOffset(uiState.weekOffset - 1) }
                    )
                }

                // 5. DRIVING SAFETY DASHBOARD CARDS
                item {
                    Text(
                        text = "SAFETY EVENTS (${uiState.selectedDateDisplay})",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.sp),
                        color = LocaColors.TextTertiary
                    )
                }

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        // Card A: Speeding
                        DrivingSafetyCard(
                            icon = "⚡",
                            title = "Speeding",
                            count = uiState.speedingCount,
                            subtitle = "Warning limit: ${uiState.speedThresholdKmh.toInt()} km/h",
                            statusColor = if (uiState.speedingCount > 0) LocaColors.WarningAmberLight else LocaColors.SafetyGreenLight,
                            onClick = { viewModel.selectEventCategory("SPEEDING") }
                        )

                        // Card B: Distracted Driving (Labelled unavailable without fake sensor data)
                        DrivingSafetyCard(
                            icon = "📱",
                            title = "Distracted Driving",
                            count = 0,
                            subtitle = "Unavailable · Telematics sensor required",
                            isUnavailable = true,
                            onClick = { viewModel.selectEventCategory("DISTRACTED") }
                        )

                        // Card C: Rapid Acceleration
                        DrivingSafetyCard(
                            icon = "🚀",
                            title = "Rapid Acceleration",
                            count = uiState.rapidAccelCount,
                            subtitle = "Sudden throttle > 3.0 m/s²",
                            statusColor = if (uiState.rapidAccelCount > 0) LocaColors.WarningAmberLight else LocaColors.SafetyGreenLight,
                            onClick = { viewModel.selectEventCategory("RAPID_ACCEL") }
                        )

                        // Card D: Hard Braking
                        DrivingSafetyCard(
                            icon = "🛑",
                            title = "Hard Braking",
                            count = uiState.hardBrakingCount,
                            subtitle = "Sudden deceleration > 3.5 m/s²",
                            statusColor = if (uiState.hardBrakingCount > 0) LocaColors.EmergencyRed else LocaColors.SafetyGreenLight,
                            onClick = { viewModel.selectEventCategory("HARD_BRAKING") }
                        )
                    }
                }

                // 6. RECORDED TRIPS & ROUTE MAP FOR SELECTED DATE
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "RECORDED TRIPS (${uiState.dayTrips.size})",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.sp),
                            color = LocaColors.TextTertiary
                        )
                        if (uiState.dayTrips.isNotEmpty()) {
                            Text(
                                text = "Route Playback ▶",
                                style = MaterialTheme.typography.labelSmall.copy(color = LocaColors.PrimaryBlueHover, fontWeight = FontWeight.Bold),
                                modifier = Modifier.clickable(onClick = onNavigateToHistory)
                            )
                        }
                    }
                }

                if (uiState.dayTrips.isEmpty()) {
                    item {
                        GlassSurface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = LocaShapes.medium,
                            backgroundColor = LocaColors.GlassSurfaceCard
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 28.dp, horizontal = 20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DirectionsCar,
                                    contentDescription = null,
                                    tint = LocaColors.TextTertiary,
                                    modifier = Modifier.size(36.dp)
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = "No trips recorded on ${uiState.selectedDateDisplay}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = LocaColors.TextPrimary
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Trips are automatically logged when driving speed >= 13 km/h.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LocaColors.TextSecondary
                                )
                            }
                        }
                    }
                } else {
                    items(uiState.dayTrips, key = { it.id }) { trip ->
                        TripRouteCard(
                            trip = trip,
                            onClick = { viewModel.selectTrip(trip) }
                        )
                    }
                }
            }
        }

        // 7. CATEGORY DETAIL BOTTOM SHEET / DIALOG
        uiState.selectedCategory?.let { categoryType ->
            CategoryDetailSheet(
                categoryType = categoryType,
                events = uiState.dayEvents.filter {
                    when (categoryType) {
                        "SPEEDING" -> it.type == "SPEEDING"
                        "RAPID_ACCEL" -> it.type == "HARSH_ACCELERATION"
                        "HARD_BRAKING" -> it.type == "HARSH_BRAKING"
                        else -> false
                    }
                },
                speedThreshold = uiState.speedThresholdKmh,
                speedAlertEnabled = uiState.speedAlertEnabled,
                rapidAccelAlertEnabled = uiState.rapidAccelAlertEnabled,
                hardBrakingAlertEnabled = uiState.hardBrakingAlertEnabled,
                onUpdateSpeedThreshold = { viewModel.updateSpeedThreshold(it) },
                onToggleSpeedAlert = { viewModel.toggleSpeedAlert(it) },
                onToggleRapidAccelAlert = { viewModel.toggleRapidAccelAlert(it) },
                onToggleHardBrakingAlert = { viewModel.toggleHardBrakingAlert(it) },
                onDismiss = { viewModel.selectEventCategory(null) }
            )
        }

        // 8. TRIP DETAIL SHEET
        if (uiState.isTripDetailOpen && uiState.selectedTrip != null) {
            TripDetailSheet(
                trip = uiState.selectedTrip!!,
                onDismiss = { viewModel.setTripDetailOpen(false) },
                onViewRoute = {
                    viewModel.setTripDetailOpen(false)
                    onNavigateToHistory()
                }
            )
        }
    }
}

@Composable
private fun WeeklyReportCard(
    report: WeeklyDriveReport?,
    weekOffset: Int,
    onPrevWeek: () -> Unit,
    onNextWeek: () -> Unit
) {
    GlassSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = GlassCardShape,
        backgroundColor = Color(0xD9162038),
        borderColor = LocaColors.PrimaryBlue.copy(alpha = 0.6f),
        borderWidth = 1.2.dp
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            // Header with week switcher
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(PillShape)
                            .background(Color(0x333B82F6)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Assessment, contentDescription = null, tint = LocaColors.PrimaryBlue, modifier = Modifier.size(16.dp))
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "WEEKLY DRIVE REPORT",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontSize = 13.sp),
                        color = LocaColors.TextPrimary
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onPrevWeek, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Rounded.ChevronLeft, contentDescription = "Earlier Week", tint = LocaColors.TextSecondary)
                    }
                    Text(
                        text = if (weekOffset == 0) "This Week" else "$weekOffset wks ago",
                        style = MaterialTheme.typography.labelSmall.copy(color = LocaColors.PrimaryBlueHover, fontWeight = FontWeight.Bold)
                    )
                    IconButton(onClick = onNextWeek, enabled = weekOffset > 0, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Rounded.ChevronRight, contentDescription = "Later Week", tint = if (weekOffset > 0) LocaColors.TextSecondary else LocaColors.TextTertiary)
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (report == null || report.status == "INSUFFICIENT_DATA") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Insufficient Driving Data",
                        style = MaterialTheme.typography.titleMedium,
                        color = LocaColors.TextPrimary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Complete trips with GPS active to calculate weekly distance, averages, and safety scores.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LocaColors.TextSecondary
                    )
                }
            } else {
                // Key Metrics 4-Column Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(text = "DISTANCE", style = MaterialTheme.typography.labelSmall, color = LocaColors.TextTertiary)
                        Text(
                            text = "${report.totalDistanceKm} km",
                            style = MaterialTheme.typography.displayLarge.copy(fontSize = 20.sp, fontWeight = FontWeight.Bold),
                            color = LocaColors.TextPrimary
                        )
                    }
                    Column {
                        Text(text = "DURATION", style = MaterialTheme.typography.labelSmall, color = LocaColors.TextTertiary)
                        Text(
                            text = "${report.totalDurationMinutes} min",
                            style = MaterialTheme.typography.displayLarge.copy(fontSize = 20.sp, fontWeight = FontWeight.Bold),
                            color = LocaColors.TextPrimary
                        )
                    }
                    Column {
                        Text(text = "TRIPS", style = MaterialTheme.typography.labelSmall, color = LocaColors.TextTertiary)
                        Text(
                            text = "${report.tripCount}",
                            style = MaterialTheme.typography.displayLarge.copy(fontSize = 20.sp, fontWeight = FontWeight.Bold),
                            color = LocaColors.TextPrimary
                        )
                    }
                    Column {
                        Text(text = "SCORE", style = MaterialTheme.typography.labelSmall, color = LocaColors.TextTertiary)
                        Text(
                            text = "${report.safetyScore ?: "--"}",
                            style = MaterialTheme.typography.displayLarge.copy(fontSize = 20.sp, fontWeight = FontWeight.Bold),
                            color = LocaColors.SafetyGreenLight
                        )
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = LocaColors.GlassBorder)

                // Comparison delta pill
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val distDelta = report.distanceDeltaKm
                    val deltaText = if (distDelta >= 0) "+${distDelta} km vs last week" else "${distDelta} km vs last week"
                    Text(
                        text = deltaText,
                        style = MaterialTheme.typography.labelSmall.copy(color = LocaColors.PrimaryBlueHover, fontWeight = FontWeight.SemiBold)
                    )

                    Text(
                        text = "⚡${report.speedingCount}  🚀${report.harshAccelerationCount}  🛑${report.harshBrakingCount}",
                        style = MaterialTheme.typography.labelSmall,
                        color = LocaColors.TextSecondary
                    )
                }

                // Daily Activity Mini Chart
                if (report.trends.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        val maxDist = report.trends.maxOfOrNull { it.distanceKm }?.coerceAtLeast(1f) ?: 1f
                        report.trends.forEach { tr ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                val barHeight = (tr.distanceKm / maxDist * 32).coerceIn(4f, 32f).dp
                                Box(
                                    modifier = Modifier
                                        .width(16.dp)
                                        .height(barHeight)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(if (tr.trips > 0) LocaColors.PrimaryBlue else Color(0x33FFFFFF))
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(tr.day, fontSize = 9.sp, color = LocaColors.TextTertiary)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DrivingSafetyCard(
    icon: String,
    title: String,
    count: Int,
    subtitle: String,
    statusColor: Color = LocaColors.TextPrimary,
    isUnavailable: Boolean = false,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(LocaShapes.medium)
            .background(LocaColors.GlassSurfaceCard)
            .border(1.dp, LocaColors.GlassBorder, LocaShapes.medium)
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = icon, fontSize = 24.sp)
            Spacer(modifier = Modifier.width(14.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = LocaColors.TextPrimary
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isUnavailable) LocaColors.TextTertiary else LocaColors.TextSecondary
                )
            }
        }

        if (isUnavailable) {
            StatusBadge(
                text = "N/A",
                dotColor = LocaColors.TextTertiary,
                backgroundColor = Color(0x22FFFFFF),
                borderColor = LocaColors.GlassBorder,
                textColor = LocaColors.TextSecondary
            )
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "$count",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = statusColor
                )
                Spacer(modifier = Modifier.width(6.dp))
                Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = LocaColors.TextTertiary, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun TripRouteCard(
    trip: Trip,
    onClick: () -> Unit
) {
    GlassSurface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = LocaShapes.medium,
        backgroundColor = LocaColors.GlassSurfaceCard
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(trip.title, style = MaterialTheme.typography.titleMedium, color = LocaColors.TextPrimary)
                    Text("${trip.startTime} · ${trip.duration}", style = MaterialTheme.typography.bodySmall, color = LocaColors.TextSecondary)
                }

                StatusBadge(
                    text = "Score ${trip.safetyScore}",
                    dotColor = LocaColors.SafetyGreen,
                    backgroundColor = Color(0x2610B981),
                    borderColor = Color(0x4D10B981),
                    textColor = LocaColors.SafetyGreenLight
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Route Polyline snippet if waypoints exist
            if (trip.routePoints.size >= 2) {
                val start = trip.routePoints.first()
                val end = trip.routePoints.last()
                val pts = trip.routePoints.map { LatLng(it.latitude, it.longitude) }
                val cameraState = rememberCameraPositionState {
                    position = CameraPosition.fromLatLngZoom(LatLng(start.latitude, start.longitude), 13f)
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(95.dp)
                        .clip(RoundedCornerShape(8.dp))
                ) {
                    GoogleMap(
                        modifier = Modifier.fillMaxSize(),
                        cameraPositionState = cameraState,
                        uiSettings = MapUiSettings(
                            zoomControlsEnabled = false,
                            myLocationButtonEnabled = false,
                            scrollGesturesEnabled = false,
                            zoomGesturesEnabled = false
                        )
                    ) {
                        Polyline(points = pts, color = LocaColors.PrimaryBlue, width = 8f)
                        Marker(state = rememberMarkerState(position = LatLng(start.latitude, start.longitude)), title = "Start")
                        Marker(state = rememberMarkerState(position = LatLng(end.latitude, end.longitude)), title = "End")
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(text = "Distance: ${trip.distance}", style = MaterialTheme.typography.bodySmall, color = LocaColors.TextSecondary)
                Text(text = "Avg: ${trip.avgSpeedKmh} km/h", style = MaterialTheme.typography.bodySmall, color = LocaColors.TextSecondary)
                Text(text = "Max: ${trip.maxSpeedKmh} km/h", style = MaterialTheme.typography.bodySmall, color = LocaColors.WarningAmberLight)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoryDetailSheet(
    categoryType: String,
    events: List<DrivingSafetyEventDetail>,
    speedThreshold: Float,
    speedAlertEnabled: Boolean,
    rapidAccelAlertEnabled: Boolean,
    hardBrakingAlertEnabled: Boolean,
    onUpdateSpeedThreshold: (Float) -> Unit,
    onToggleSpeedAlert: (Boolean) -> Unit,
    onToggleRapidAccelAlert: (Boolean) -> Unit,
    onToggleHardBrakingAlert: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = LocaColors.GlassSurfaceSheet,
        contentColor = LocaColors.TextPrimary,
        shape = SheetShape
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 36.dp)
        ) {
            val (title, icon) = when (categoryType) {
                "SPEEDING" -> "Speeding Safety" to "⚡"
                "DISTRACTED" -> "Distracted Driving" to "📱"
                "RAPID_ACCEL" -> "Rapid Acceleration" to "🚀"
                "HARD_BRAKING" -> "Hard Braking" to "🛑"
                else -> "Driving Safety" to "🛡️"
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(icon, fontSize = 24.sp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(title, style = MaterialTheme.typography.titleLarge, color = LocaColors.TextPrimary)
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = LocaColors.TextSecondary)
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (categoryType == "DISTRACTED") {
                GlassSurface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = LocaShapes.medium,
                    backgroundColor = Color(0x223B82F6)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Feature Unavailable",
                            style = MaterialTheme.typography.titleMedium,
                            color = LocaColors.PrimaryBlueHover
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Reliable distracted driving detection requires vehicle OBD-II telematics or in-cabin camera sensor inputs. LOCA does not fabricate driver attention without certified sensors.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = LocaColors.TextSecondary
                        )
                    }
                }
            } else if (categoryType == "SPEEDING") {
                // Configurable Speed Threshold Slider & Alert Toggle
                Text("Configurable Speed Warning Limit: ${speedThreshold.toInt()} km/h", style = MaterialTheme.typography.bodyMedium, color = LocaColors.TextPrimary)
                Slider(
                    value = speedThreshold,
                    onValueChange = onUpdateSpeedThreshold,
                    valueRange = 40f..150f,
                    steps = 10,
                    colors = SliderDefaults.colors(thumbColor = LocaColors.PrimaryBlue, activeTrackColor = LocaColors.PrimaryBlue)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Instant Speeding Alerts", style = MaterialTheme.typography.bodyMedium, color = LocaColors.TextSecondary)
                    Switch(checked = speedAlertEnabled, onCheckedChange = onToggleSpeedAlert)
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = LocaColors.GlassBorder)
            } else if (categoryType == "RAPID_ACCEL") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Rapid Acceleration Alerts", style = MaterialTheme.typography.bodyMedium, color = LocaColors.TextSecondary)
                    Switch(checked = rapidAccelAlertEnabled, onCheckedChange = onToggleRapidAccelAlert)
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = LocaColors.GlassBorder)
            } else if (categoryType == "HARD_BRAKING") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Hard Braking Alerts", style = MaterialTheme.typography.bodyMedium, color = LocaColors.TextSecondary)
                    Switch(checked = hardBrakingAlertEnabled, onCheckedChange = onToggleHardBrakingAlert)
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = LocaColors.GlassBorder)
            }

            if (categoryType != "DISTRACTED") {
                Text(
                    text = "RECORDED EVENTS (${events.size})",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.sp),
                    color = LocaColors.TextTertiary
                )
                Spacer(modifier = Modifier.height(8.dp))

                if (events.isEmpty()) {
                    Text(
                        text = "No recorded events on this date. Excellent driving!",
                        style = MaterialTheme.typography.bodyMedium,
                        color = LocaColors.SafetyGreenLight,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 240.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(events) { ev ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0x11FFFFFF))
                                    .padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(ev.title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = LocaColors.TextPrimary)
                                    Text("${ev.timestamp.take(19)} · ${ev.location}", style = MaterialTheme.typography.bodySmall, color = LocaColors.TextTertiary)
                                }
                                StatusBadge(
                                    text = ev.severity,
                                    dotColor = if (ev.severity == "HIGH") LocaColors.EmergencyRed else LocaColors.WarningAmber,
                                    textColor = LocaColors.TextPrimary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
