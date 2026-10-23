package com.loca.app.feature.home

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.MapStyleOptions
import com.google.maps.android.compose.*
import com.loca.app.LocaApplication
import com.loca.app.core.design.*
import com.loca.app.data.model.EmergencyStatus
import kotlinx.coroutines.launch

@OptIn(MapsComposeExperimentalApi::class)
@Composable
fun HomeScreen(
    onNavigateToDriving: () -> Unit,
    onNavigateToSafety: () -> Unit,
    onNavigateToMembers: () -> Unit,
    onNavigateToPlaces: () -> Unit,
    onNavigateToHistory: () -> Unit,
    onNavigateToNotifications: () -> Unit,
    onNavigateToSettings: () -> Unit,
    viewModel: HomeViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    // Google Maps Camera Position & State - Restored from LocaPreferences
    val savedCam = remember { LocaApplication.instance.locaPreferences.getLastCameraPosition() }
    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(savedCam.first, savedCam.second)
    }

    // Persist camera position on idle
    LaunchedEffect(cameraPositionState.isMoving) {
        if (!cameraPositionState.isMoving) {
            val target = cameraPositionState.position.target
            val zoom = cameraPositionState.position.zoom
            LocaApplication.instance.locaPreferences.saveLastCameraPosition(
                target,
                zoom
            )
        }
    }

    // Location Permission Handling & Continuous GPS Tracking
    var hasLocationPermission by remember {
        mutableStateOf(RealLocationHelper.hasLocationPermission(context))
    }
    var hasCenteredInitially by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val granted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        hasLocationPermission = granted
        if (granted) {
            com.loca.app.core.location.LocaLocationService.start(context)
        }
    }

    DisposableEffect(hasLocationPermission) {
        if (hasLocationPermission) {
            com.loca.app.core.location.LocaLocationService.start(context)
        }
        onDispose {}
    }

    // Center on current location once on startup
    LaunchedEffect(uiState.realUserLocation) {
        val userLoc = uiState.realUserLocation
        if (userLoc != null && !hasCenteredInitially) {
            hasCenteredInitially = true
            cameraPositionState.animate(
                CameraUpdateFactory.newLatLngZoom(userLoc, 16f)
            )
        }
    }

    // Following member camera tracking without snap-back
    val followedMember = uiState.members.find { it.id == uiState.followingMemberId && it.hasValidLocation }
    LaunchedEffect(followedMember?.latitude, followedMember?.longitude) {
        if (followedMember != null && followedMember.hasValidLocation) {
            val isUserInteracting = cameraPositionState.isMoving &&
                    cameraPositionState.cameraMoveStartedReason == CameraMoveStartedReason.GESTURE
            if (!isUserInteracting) {
                cameraPositionState.animate(
                    CameraUpdateFactory.newLatLng(LatLng(followedMember.latitude!!, followedMember.longitude!!))
                )
            }
        }
    }

    // Cancel follow mode immediately if user pans or zooms the map manually
    LaunchedEffect(cameraPositionState.isMoving) {
        if (cameraPositionState.isMoving &&
            cameraPositionState.cameraMoveStartedReason == CameraMoveStartedReason.GESTURE &&
            uiState.followingMemberId != null
        ) {
            viewModel.setFollowingMember(null)
            viewModel.showToast("Follow paused (map explored)")
        }
    }

    LaunchedEffect(Unit) {
        if (!hasLocationPermission) {
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }


    // Show transient toasts
    LaunchedEffect(uiState.toastMessage) {
        uiState.toastMessage?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            viewModel.clearToast()
        }
    }

    // Native map tile loading detection
    var isMapLoaded by remember { mutableStateOf(false) }
    var mapLoadTimeout by remember { mutableStateOf(false) }

    LaunchedEffect(isMapLoaded) {
        if (!isMapLoaded) {
            kotlinx.coroutines.delay(6000)
            if (!isMapLoaded) {
                mapLoadTimeout = true
            }
        } else {
            mapLoadTimeout = false
        }
    }

    // Map Properties - Single source of truth from ViewModel (isMyLocationEnabled = false to prevent duplicate native blue circle)
    val googleMapProperties = remember(uiState.selectedMapType, uiState.isTrafficEnabled) {
        MapProperties(
            mapType = uiState.selectedMapType,
            isTrafficEnabled = uiState.isTrafficEnabled,
            isMyLocationEnabled = false
        )
    }

    val mapUiSettings = remember {
        MapUiSettings(
            zoomControlsEnabled = false,
            myLocationButtonEnabled = false,
            mapToolbarEnabled = false,
            compassEnabled = false,
            scrollGesturesEnabled = true,
            zoomGesturesEnabled = true,
            rotationGesturesEnabled = true,
            tiltGesturesEnabled = true
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // 1. FULL-SCREEN 100% VIEWPORT GOOGLE MAP
        GoogleMap(
            modifier = Modifier.fillMaxSize(),
            cameraPositionState = cameraPositionState,
            properties = googleMapProperties,
            uiSettings = mapUiSettings,
            onMapLoaded = {
                isMapLoaded = true
                mapLoadTimeout = false
            },
            onMapClick = {
                viewModel.selectMember(null)
                viewModel.setLayersMenuOpen(false)
            }
        ) {
            // Real Member Markers on Map with Dynamic Clustering (Reference Design)
            val clusters = remember(uiState.members, uiState.places) {
                clusterMembers(uiState.members, uiState.places)
            }
            clusters.forEach { cluster ->
                val primaryMember = cluster.primaryMember
                val animatedLat by androidx.compose.animation.core.animateFloatAsState(
                    targetValue = primaryMember.latitude!!.toFloat(),
                    animationSpec = androidx.compose.animation.core.tween(durationMillis = 1000, easing = androidx.compose.animation.core.LinearEasing),
                    label = "clusterLat_${cluster.id}"
                )
                val animatedLng by androidx.compose.animation.core.animateFloatAsState(
                    targetValue = primaryMember.longitude!!.toFloat(),
                    animationSpec = androidx.compose.animation.core.tween(durationMillis = 1000, easing = androidx.compose.animation.core.LinearEasing),
                    label = "clusterLng_${cluster.id}"
                )
                val animatedPos = LatLng(animatedLat.toDouble(), animatedLng.toDouble())
                val isSelected = uiState.selectedMember != null && cluster.members.any { it.id == uiState.selectedMember?.id }
                val isFollowingThis = uiState.followingMemberId != null && cluster.members.any { it.id == uiState.followingMemberId }
                val markerState = rememberMarkerState(key = cluster.id, position = animatedPos)
                LaunchedEffect(animatedPos) {
                    markerState.position = animatedPos
                }

                MarkerComposable(
                    cluster.id, cluster.labelTitle, cluster.labelSubtitle, isSelected,
                    state = markerState,
                    anchor = androidx.compose.ui.geometry.Offset(0.5f, 1.0f),
                    zIndex = if (isSelected || isFollowingThis) 10f else 1f,
                    onClick = {
                        val memberToSelect = if (uiState.selectedMember?.id == cluster.primaryMember.id && cluster.secondaryMember != null) {
                            cluster.secondaryMember
                        } else {
                            cluster.primaryMember
                        }
                        viewModel.selectMember(memberToSelect)
                        coroutineScope.launch {
                            cameraPositionState.animate(CameraUpdateFactory.newLatLngZoom(animatedPos, 15f))
                        }
                        true
                    }
                ) {
                    CombinedMemberMapMarker(
                        cluster = cluster,
                        isSelected = isSelected,
                        onClick = {
                            val memberToSelect = if (uiState.selectedMember?.id == cluster.primaryMember.id && cluster.secondaryMember != null) {
                                cluster.secondaryMember
                            } else {
                                cluster.primaryMember
                            }
                            viewModel.selectMember(memberToSelect)
                        }
                    )
                }
            }


            // Geofence Circles & Markers for Saved Places / Bubbles
            uiState.places.forEach { place ->
                Circle(
                    center = LatLng(place.latitude, place.longitude),
                    radius = place.radiusMeters,
                    fillColor = Color(0x1A8B5CF6),
                    strokeColor = LocaColors.GeofencePurple,
                    strokeWidth = 3f,
                    clickable = true,
                    onClick = {
                        viewModel.selectBubble(place)
                    }
                )
                Marker(
                    state = rememberMarkerState(key = "bubble_${place.id}", position = LatLng(place.latitude, place.longitude)),
                    title = place.name,
                    snippet = "${place.radiusMeters.toInt()}m safety bubble",
                    onClick = {
                        viewModel.selectBubble(place)
                        true
                    }
                )
            }
        }

        // 2. TOP FLOATING GLASS BAR
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Left: Server Connection Indicator Pill
            Row(
                modifier = Modifier
                    .clip(PillShape)
                    .background(LocaColors.GlassSurfaceDark)
                    .border(1.dp, LocaColors.GlassBorder, PillShape)
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val connDotColor = when (uiState.serverConnectionState) {
                    com.loca.app.data.model.ServerConnectionState.CONNECTED -> LocaColors.SafetyGreen
                    com.loca.app.data.model.ServerConnectionState.RECONNECTING -> LocaColors.WarningAmber
                    com.loca.app.data.model.ServerConnectionState.DISCONNECTED -> LocaColors.EmergencyRed
                }
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(connDotColor)
                )
                Spacer(modifier = Modifier.width(7.dp))
                val connText = when (uiState.serverConnectionState) {
                    com.loca.app.data.model.ServerConnectionState.CONNECTED -> "Live Sync"
                    com.loca.app.data.model.ServerConnectionState.RECONNECTING -> "Reconnecting..."
                    com.loca.app.data.model.ServerConnectionState.DISCONNECTED -> "Offline"
                }
                Text(
                    text = connText,
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = LocaColors.TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp
                    )
                )
            }

            // Top Center: Floating Circle Selector Pill
            Row(
                modifier = Modifier
                    .clip(PillShape)
                    .background(LocaColors.GlassSurfaceDark)
                    .border(1.dp, LocaColors.GlassBorder, PillShape)
                    .clickable { viewModel.setCircleSelectorOpen(true) }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(LocaColors.SafetyGreen)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = uiState.currentCircle?.name ?: "Home Circle",
                    style = MaterialTheme.typography.titleMedium.copy(
                        color = LocaColors.TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    )
                )
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = null,
                    tint = LocaColors.TextSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }

            // Top Right: Places, Notifications & Settings
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassIconButton(
                    icon = Icons.Rounded.Place,
                    contentDescription = "Saved Places",
                    size = 40.dp,
                    iconSize = 18.dp,
                    onClick = onNavigateToPlaces
                )

                Box {
                    GlassIconButton(
                        icon = Icons.Rounded.Notifications,
                        contentDescription = "Notifications",
                        size = 40.dp,
                        iconSize = 18.dp,
                        onClick = onNavigateToNotifications
                    )
                    if (uiState.unreadNotificationsCount > 0) {
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .align(Alignment.TopEnd)
                                .clip(CircleShape)
                                .background(LocaColors.EmergencyRed),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${uiState.unreadNotificationsCount}",
                                color = Color.White,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                GlassIconButton(
                    icon = Icons.Rounded.Settings,
                    contentDescription = "Settings",
                    size = 40.dp,
                    iconSize = 18.dp,
                    onClick = onNavigateToSettings
                )
            }
        }

        // Following Member Indicator Chip
        AnimatedVisibility(
            visible = uiState.followingMemberId != null && followedMember != null,
            enter = fadeIn() + slideInVertically(),
            exit = fadeOut() + slideOutVertically(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 65.dp)
        ) {
            followedMember?.let { fm ->
                GlassSurface(
                    shape = PillShape,
                    backgroundColor = LocaColors.GlassSurfaceDark,
                    borderColor = LocaColors.PrimaryBlue,
                    elevation = 6.dp
                ) {
                    Row(
                        modifier = Modifier
                            .clickable { viewModel.setFollowingMember(null) }
                            .padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MyLocation,
                            contentDescription = null,
                            tint = LocaColors.PrimaryBlue,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Following ${fm.name}",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = LocaColors.TextPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Stop following",
                            tint = LocaColors.TextSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }

        // 3. TOP EMERGENCY ACTIVE BANNER (When SOS / Accident active)
        AnimatedVisibility(
            visible = uiState.emergencyStatus == EmergencyStatus.ACTIVE && uiState.activeEmergencyEvent != null,
            enter = slideInVertically() + fadeIn(),
            exit = slideOutVertically() + fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 65.dp, start = 16.dp, end = 16.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(GlassCardShape)
                    .background(LocaColors.EmergencyRed)
                    .border(1.dp, Color(0x66FECACA), GlassCardShape)
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Warning,
                        contentDescription = "Emergency",
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "EMERGENCY ACTIVE",
                            style = MaterialTheme.typography.titleMedium.copy(
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        )
                        Text(
                            text = "${uiState.activeEmergencyEvent?.initiatedBy} triggered SOS · ${uiState.activeEmergencyEvent?.location}",
                            style = MaterialTheme.typography.bodyMedium.copy(color = Color(0xFFFEE2E2))
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            val curUser = uiState.members.find { it.isCurrentUser }
                            if (curUser?.hasValidLocation == true) {
                                coroutineScope.launch {
                                    cameraPositionState.animate(CameraUpdateFactory.newLatLngZoom(LatLng(curUser.latitude!!, curUser.longitude!!), 16f))
                                }
                            }
                        },

                        colors = ButtonDefaults.buttonColors(containerColor = Color(0x40FFFFFF)),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text("View", color = Color.White, fontSize = 12.sp)
                    }

                    Button(
                        onClick = { viewModel.resolveEmergency() },
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text("Resolve", color = LocaColors.EmergencyRed, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }
        }

        val showAllMembersAction: () -> Unit = {
            val validMembers = uiState.members.filter { it.hasValidLocation }
            if (validMembers.isEmpty()) {
                viewModel.showToast("No circle members currently reporting GPS location")
            } else if (validMembers.size == 1) {
                val single = validMembers.first()
                coroutineScope.launch {
                    cameraPositionState.animate(
                        CameraUpdateFactory.newLatLngZoom(LatLng(single.latitude!!, single.longitude!!), 16f)
                    )
                }
                viewModel.showToast("Centered on ${single.name}")
            } else {
                val builder = com.google.android.gms.maps.model.LatLngBounds.Builder()
                validMembers.forEach { m ->
                    builder.include(LatLng(m.latitude!!, m.longitude!!))
                }
                coroutineScope.launch {
                    try {
                        cameraPositionState.animate(
                            CameraUpdateFactory.newLatLngBounds(builder.build(), 120)
                        )
                    } catch (_: Exception) {
                        val first = validMembers.first()
                        cameraPositionState.animate(
                            CameraUpdateFactory.newLatLngZoom(LatLng(first.latitude!!, first.longitude!!), 14f)
                        )
                    }
                }
                viewModel.showToast("Showing all ${validMembers.size} circle members")
            }
        }

        // Empty State: No valid GPS coordinates in this circle
        if (uiState.members.isNotEmpty() && uiState.members.none { it.hasValidLocation }) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 70.dp, start = 16.dp, end = 16.dp)
            ) {
                GlassSurface(
                    shape = PillShape,
                    backgroundColor = LocaColors.GlassSurfaceDark,
                    borderColor = LocaColors.GlassBorder,
                    elevation = 4.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LocationOff,
                            contentDescription = null,
                            tint = LocaColors.TextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "No GPS locations reported yet for this circle",
                            style = MaterialTheme.typography.bodySmall.copy(color = LocaColors.TextSecondary)
                        )
                    }
                }
            }
        }

        // 4. RIGHT FLOATING MAP CONTROLS
        MapControls(
            onMyLocationClick = {
                if (!hasLocationPermission) {
                    permissionLauncher.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                        )
                    )
                } else {
                    RealLocationHelper.requestRealLocation(
                        context = context,
                        onLocationReceived = { realLatLng ->
                            viewModel.updateRealLocation(realLatLng)
                            coroutineScope.launch {
                                cameraPositionState.animate(
                                    CameraUpdateFactory.newLatLngZoom(realLatLng, 16f)
                                )
                            }
                            viewModel.showToast("Centered on your current location")
                        },
                        onUnavailable = { reason ->
                            if (reason == "PERMISSION_REQUIRED") {
                                permissionLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION
                                    )
                                )
                            } else {
                                viewModel.showToast(reason)
                            }
                        }
                    )
                }
            },
            onShowAllMembersClick = showAllMembersAction,
            onLayersClick = {
                viewModel.setLayersMenuOpen(!uiState.isLayersMenuOpen)
            },
            onZoomIn = {
                coroutineScope.launch {
                    cameraPositionState.animate(CameraUpdateFactory.zoomIn())
                }
            },
            onZoomOut = {
                coroutineScope.launch {
                    cameraPositionState.animate(CameraUpdateFactory.zoomOut())
                }
            },
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 16.dp)
        )

        // Premium Glassmorphism Map Mode Selector
        if (uiState.isLayersMenuOpen) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 72.dp)
            ) {
                MapModeSelector(
                    currentMode = uiState.selectedMapMode,
                    onSelectMode = { selectedMode ->
                        viewModel.setMapMode(selectedMode)
                    },
                    onDismiss = {
                        viewModel.setLayersMenuOpen(false)
                    }
                )
            }
        }
        // Subtle Diagnostic Pill (Shows only when Google Map tiles fail to load after timeout)
        AnimatedVisibility(
            visible = mapLoadTimeout && !isMapLoaded,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 24.dp)
        ) {
            GlassSurface(
                shape = PillShape,
                backgroundColor = LocaColors.GlassSurfaceDark,
                borderColor = LocaColors.GlassBorderLight,
                elevation = 6.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        tint = LocaColors.WarningAmber,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Map tiles unavailable · Checking authorization",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = LocaColors.TextPrimary,
                            fontSize = 12.sp
                        )
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Retry",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = LocaColors.PrimaryBlue,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        ),
                        modifier = Modifier
                            .clip(PillShape)
                            .clickable {
                                mapLoadTimeout = false
                                coroutineScope.launch {
                                    cameraPositionState.animate(CameraUpdateFactory.zoomBy(0.01f))
                                }
                            }
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }

        // 5. LEFT FLOATING QUICK ACTIONS (Check In, Bubble, SOS, Simulate Impact)
        QuickActions(
            onCheckInClick = { viewModel.checkIn() },
            onSosClick = { viewModel.setSosConfirmOpen(true) },
            onCreateBubbleClick = { viewModel.setCreateBubbleOpen(true) },
            onSimulateImpactClick = { viewModel.simulateAccident() },
            modifier = Modifier
                .align(Alignment.BottomStart)
                .navigationBarsPadding()
                .padding(start = 16.dp, bottom = 95.dp)
        )

        // 5b. FLOATING MEMBER LIST PILL (Bottom Center)
        val liveCount = uiState.members.count { it.locationState == com.loca.app.data.model.LocationState.LIVE }
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 95.dp)
        ) {
            GlassSurface(
                modifier = Modifier
                    .clip(PillShape)
                    .clickable { viewModel.setMemberListSheetOpen(true) },
                shape = PillShape,
                backgroundColor = LocaColors.GlassSurfaceDark,
                borderColor = LocaColors.GlassBorderLight,
                elevation = 6.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (liveCount > 0) LocaColors.SafetyGreen else LocaColors.TextTertiary)
                    )
                    Text(
                        text = "Members (${uiState.members.size})" + if (liveCount > 0) " · $liveCount Live" else "",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = LocaColors.TextPrimary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp
                        )
                    )
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowUp,
                        contentDescription = "Expand Members",
                        tint = LocaColors.TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        // 6. SOS CONFIRMATION DIALOG
        if (uiState.isSosConfirmOpen) {
            SosConfirmationDialog(
                onConfirm = { viewModel.triggerSOS() },
                onDismiss = { viewModel.setSosConfirmOpen(false) }
            )
        }

        // 7. ACCIDENT COUNTDOWN MODAL (Triggered by impact simulation / threshold)
        if (uiState.emergencyStatus == EmergencyStatus.COUNTDOWN) {
            AccidentCountdownDialog(
                countdownRemaining = uiState.countdownRemaining,
                onImSafeClick = { viewModel.markSafe() },
                onSendSosNowClick = { viewModel.triggerSOS() }
            )
        }

        // 8. CIRCLE SELECTOR BOTTOM SHEET
        if (uiState.isCircleSelectorOpen) {
            CircleSelectorSheet(
                circles = uiState.circles,
                selectedCircle = uiState.currentCircle,
                onSelectCircle = { viewModel.selectCircle(it) },
                onDismiss = { viewModel.setCircleSelectorOpen(false) },
                onCreateCircle = {
                    viewModel.setCircleSelectorOpen(false)
                    viewModel.setCreateCircleDialogOpen(true)
                },
                onEditCircle = { circle ->
                    viewModel.setCircleSelectorOpen(false)
                    viewModel.setEditingCircle(circle)
                },
                onDeleteCircle = { circle ->
                    viewModel.setCircleSelectorOpen(false)
                    viewModel.setDeletingCircle(circle)
                },
                onLeaveCircle = { circle ->
                    viewModel.setCircleSelectorOpen(false)
                    viewModel.setLeavingCircle(circle)
                },
                onManageMembers = {
                    viewModel.setCircleSelectorOpen(false)
                    onNavigateToMembers()
                },
                onJoinCircle = {
                    viewModel.setCircleSelectorOpen(false)
                    viewModel.setJoinCircleDialogOpen(true)
                }
            )
        }

        // Join Circle Dialog
        if (uiState.isJoinCircleDialogOpen) {
            JoinCircleDialog(
                isSubmitting = uiState.isSubmittingJoinCode,
                joinResult = uiState.joinCircleResult,
                onSubmitCode = { viewModel.submitJoinCode(it) },
                onCircleJoined = { circle ->
                    viewModel.selectCircle(circle.id)
                },
                onDismiss = { viewModel.setJoinCircleDialogOpen(false) }
            )
        }

        // Create Circle Dialog
        if (uiState.isCreateCircleDialogOpen) {
            var newCircleName by remember { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = { viewModel.setCreateCircleDialogOpen(false) },
                containerColor = LocaColors.GlassSurfaceSheet,
                title = { Text("Create New Circle", color = LocaColors.TextPrimary) },
                text = {
                    OutlinedTextField(
                        value = newCircleName,
                        onValueChange = { newCircleName = it },
                        label = { Text("Circle Name (e.g. Family, Roadtrip)") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = LocaColors.TextPrimary,
                            unfocusedTextColor = LocaColors.TextPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            if (newCircleName.isNotBlank()) {
                                viewModel.createCircle(newCircleName.trim())
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = LocaColors.PrimaryBlue)
                    ) {
                        Text("Create")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { viewModel.setCreateCircleDialogOpen(false) }) {
                        Text("Cancel", color = LocaColors.TextPrimary)
                    }
                }
            )
        }

        // Edit Circle Dialog
        if (uiState.editingCircle != null) {
            val circle = uiState.editingCircle!!
            var editCircleName by remember(circle) { mutableStateOf(circle.name) }
            AlertDialog(
                onDismissRequest = { viewModel.setEditingCircle(null) },
                containerColor = LocaColors.GlassSurfaceSheet,
                title = { Text("Edit Circle", color = LocaColors.TextPrimary) },
                text = {
                    OutlinedTextField(
                        value = editCircleName,
                        onValueChange = { editCircleName = it },
                        label = { Text("Circle Name") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = LocaColors.TextPrimary,
                            unfocusedTextColor = LocaColors.TextPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            if (editCircleName.isNotBlank()) {
                                viewModel.updateCircle(circle.id, editCircleName.trim())
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = LocaColors.PrimaryBlue)
                    ) {
                        Text("Save")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { viewModel.setEditingCircle(null) }) {
                        Text("Cancel", color = LocaColors.TextPrimary)
                    }
                }
            )
        }

        // Delete Circle Confirmation Dialog
        if (uiState.deletingCircle != null) {
            val circle = uiState.deletingCircle!!
            AlertDialog(
                onDismissRequest = { viewModel.setDeletingCircle(null) },
                containerColor = LocaColors.GlassSurfaceSheet,
                title = { Text("Delete Circle?", color = LocaColors.TextPrimary) },
                text = {
                    Text(
                        text = "Are you sure you want to delete \"${circle.name}\"? This will disband the circle for all members and erase circle geofences and history.",
                        color = LocaColors.TextSecondary,
                        style = MaterialTheme.typography.bodyMedium
                    )
                },
                confirmButton = {
                    Button(
                        onClick = { viewModel.deleteCircle(circle.id) },
                        colors = ButtonDefaults.buttonColors(containerColor = LocaColors.EmergencyRed)
                    ) {
                        Text("Delete", color = Color.White)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { viewModel.setDeletingCircle(null) }) {
                        Text("Cancel", color = LocaColors.TextPrimary)
                    }
                }
            )
        }

        // Leave Circle Confirmation Dialog
        if (uiState.leavingCircle != null) {
            val circle = uiState.leavingCircle!!
            AlertDialog(
                onDismissRequest = { viewModel.setLeavingCircle(null) },
                containerColor = LocaColors.GlassSurfaceSheet,
                title = { Text("Leave Circle?", color = LocaColors.TextPrimary) },
                text = {
                    Text(
                        text = "Are you sure you want to leave \"${circle.name}\"? You will stop sharing your location and will no longer receive alerts from this circle.",
                        color = LocaColors.TextSecondary,
                        style = MaterialTheme.typography.bodyMedium
                    )
                },
                confirmButton = {
                    Button(
                        onClick = { viewModel.leaveCircle(circle.id) },
                        colors = ButtonDefaults.buttonColors(containerColor = LocaColors.EmergencyRed)
                    ) {
                        Text("Leave", color = Color.White)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { viewModel.setLeavingCircle(null) }) {
                        Text("Cancel", color = LocaColors.TextPrimary)
                    }
                }
            )
        }

        // 9. MEMBER DETAIL BOTTOM SHEET
        if (uiState.isMemberDetailOpen && uiState.selectedMember != null) {
            val member = uiState.selectedMember!!
            val isFollowing = uiState.followingMemberId == member.id
            MemberDetailSheet(
                member = member,
                isFollowing = isFollowing,
                onDismiss = { viewModel.setMemberDetailOpen(false) },
                onViewOnMap = {
                    if (member.hasValidLocation) {
                        coroutineScope.launch {
                            cameraPositionState.animate(
                                CameraUpdateFactory.newLatLngZoom(LatLng(member.latitude!!, member.longitude!!), 16f)
                            )
                        }
                        viewModel.setMemberDetailOpen(false)
                    } else {
                        viewModel.showToast("${member.name}'s location is currently unavailable")
                    }
                },
                onFollowMember = {
                    if (isFollowing) {
                        viewModel.setFollowingMember(null)
                        viewModel.showToast("Stopped following ${member.name}")
                    } else {
                        if (member.hasValidLocation) {
                            viewModel.setFollowingMember(member.id)
                            coroutineScope.launch {
                                cameraPositionState.animate(
                                    CameraUpdateFactory.newLatLngZoom(LatLng(member.latitude!!, member.longitude!!), 16f)
                                )
                            }
                            viewModel.setMemberDetailOpen(false)
                            viewModel.showToast("Now following ${member.name}")
                        } else {
                            viewModel.showToast("Cannot follow: ${member.name} has no valid GPS fix")
                        }
                    }
                },

                onNavigate = {
                    if (member.hasValidLocation) {
                        val navUri = Uri.parse("google.navigation:q=${member.latitude},${member.longitude}")
                        val navIntent = Intent(Intent.ACTION_VIEW, navUri).apply {
                            setPackage("com.google.android.apps.maps")
                        }
                        try {
                            context.startActivity(navIntent)
                        } catch (e: Exception) {
                            val geoIntent = Intent(
                                Intent.ACTION_VIEW,
                                Uri.parse("geo:${member.latitude},${member.longitude}?q=${member.latitude},${member.longitude}(${Uri.encode(member.name)})")
                            )
                            context.startActivity(geoIntent)
                        }
                    } else {
                        viewModel.showToast("Cannot navigate: ${member.name} has no valid GPS fix")
                    }
                },
                onOpenHistory = {
                    LocaApplication.instance.focusedMember = member
                    viewModel.setMemberDetailOpen(false)
                    onNavigateToHistory()
                },
                onOpenDriving = {
                    LocaApplication.instance.focusedMember = member
                    viewModel.setMemberDetailOpen(false)
                    onNavigateToDriving()
                },
                onRefreshLocation = {
                    viewModel.refreshCircleMembers()
                },
                onFitAllMembers = {
                    viewModel.setMemberDetailOpen(false)
                    showAllMembersAction()
                },
                onOpenSafety = {
                    viewModel.setMemberDetailOpen(false)
                    onNavigateToSafety()
                },
                onOpenPlaces = {
                    viewModel.setMemberDetailOpen(false)
                    onNavigateToPlaces()
                },
                onOpenStreetView = {
                    viewModel.openStreetViewForMember(member)
                }
            )
        }

        // 9b. ALL CIRCLE MEMBERS BOTTOM SHEET
        if (uiState.isMemberListSheetOpen) {
            CircleMembersSheet(
                circle = uiState.currentCircle,
                members = uiState.members,
                onDismiss = { viewModel.setMemberListSheetOpen(false) },
                onMemberClick = { member ->
                    viewModel.setMemberListSheetOpen(false)
                    viewModel.selectMember(member)
                    if (member.hasValidLocation) {
                        coroutineScope.launch {
                            cameraPositionState.animate(
                                CameraUpdateFactory.newLatLngZoom(LatLng(member.latitude!!, member.longitude!!), 16f)
                            )
                        }
                    } else {
                        viewModel.showToast("${member.name}'s location is currently unavailable")
                    }
                },
                onShowAllMembers = {
                    viewModel.setMemberListSheetOpen(false)
                    showAllMembersAction()
                },
                onInviteClick = {
                    viewModel.setMemberListSheetOpen(false)
                    onNavigateToMembers()
                }
            )
        }

        // 10. NATIVE STREET VIEW OVERLAY
        if (uiState.isStreetViewOpen) {
            val streetViewTarget = uiState.streetViewTargetLocation
                ?: uiState.selectedMember?.let { m ->
                    if (m.hasValidLocation) LatLng(m.latitude!!, m.longitude!!) else null
                }
                ?: uiState.realUserLocation
                ?: cameraPositionState.position.target

            val targetTitle = uiState.streetViewTargetTitle
                ?: uiState.selectedMember?.name
                ?: if (uiState.realUserLocation != null && streetViewTarget == uiState.realUserLocation) "My Location" else null

            StreetViewOverlay(
                targetLocation = streetViewTarget,
                title = targetTitle,
                onClose = { viewModel.closeStreetView() }
            )
        }

        // 11. BUBBLE MANAGEMENT DIALOGS (Create, Detail, Edit, Delete)
        if (uiState.isCreateBubbleOpen) {
            CreateBubbleDialog(
                currentLocation = uiState.realUserLocation,
                onDismiss = { viewModel.setCreateBubbleOpen(false) },
                onSave = { name, category, lat, lng, radius ->
                    viewModel.createBubble(name, lat, lng, radius)
                }
            )
        }

        uiState.selectedBubble?.let { bubble ->
            BubbleDetailDialog(
                place = bubble,
                onDismiss = { viewModel.selectBubble(null) },
                onEdit = { viewModel.setEditingBubble(bubble) },
                onDelete = { viewModel.setDeletingBubble(bubble) }
            )
        }

        uiState.editingBubble?.let { bubble ->
            EditBubbleDialog(
                place = bubble,
                onDismiss = { viewModel.setEditingBubble(null) },
                onSave = { name, radius, enabled ->
                    viewModel.updateBubble(bubble.id, name, radius, enabled)
                }
            )
        }

        uiState.deletingBubble?.let { bubble ->
            DeleteBubbleDialog(
                place = bubble,
                onConfirm = { viewModel.deleteBubble(bubble.id) },
                onDismiss = { viewModel.setDeletingBubble(null) }
            )
        }
    }
}
