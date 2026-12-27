package com.loca.app.feature.home

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.zIndex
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
            RealLocationHelper.requestRealLocation(
                context = context,
                onLocationReceived = { realLatLng ->
                    viewModel.updateRealLocation(realLatLng)
                    if (!hasCenteredInitially) {
                        hasCenteredInitially = true
                        coroutineScope.launch {
                            cameraPositionState.animate(
                                CameraUpdateFactory.newLatLngZoom(realLatLng, 16f)
                            )
                        }
                    }
                },
                onUnavailable = {}
            )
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

    val darkMapStyle = remember(context) {
        runCatching {
            MapStyleOptions.loadRawResourceStyle(context, com.loca.app.R.raw.loca_dark_map_style)
        }.getOrNull()
    }

    // Map Properties - Single source of truth from ViewModel
    val googleMapProperties = remember(uiState.selectedMapType, uiState.isTrafficEnabled, hasLocationPermission, darkMapStyle) {
        MapProperties(
            mapType = uiState.selectedMapType,
            isTrafficEnabled = uiState.isTrafficEnabled,
            isMyLocationEnabled = hasLocationPermission,
            mapStyleOptions = if (uiState.selectedMapType == MapType.NORMAL) darkMapStyle else null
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

            // Current user fallback pin when not part of any selected circle cluster
            val currentUserInMembers = uiState.members.any { it.isCurrentUser }
            val realLoc = uiState.realUserLocation
            if (!currentUserInMembers && realLoc != null) {
                val userMarkerState = rememberMarkerState(key = "current_user_pin", position = realLoc)
                LaunchedEffect(realLoc) {
                    userMarkerState.position = realLoc
                }
                MarkerComposable(
                    keys = arrayOf("current_user_pin", realLoc.latitude, realLoc.longitude),
                    state = userMarkerState,
                    anchor = androidx.compose.ui.geometry.Offset(0.5f, 1.0f),
                    zIndex = 15f
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        FloatingSpeechBubbleLabel(
                            title = "You",
                            subtitle = "Current Location",
                            activity = com.loca.app.data.model.ActivityState.STATIONARY,
                            hasPlace = false,
                            isEmergency = false
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(LocaColors.PrimaryBlue)
                                .border(2.dp, Color.White, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Person,
                                contentDescription = "You",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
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

        // 2. TOP FLOATING LIFE360 BAR
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .zIndex(10f)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Left: Settings Glass Orb
            Life360FloatingIconButton(
                icon = Icons.Rounded.Settings,
                contentDescription = "Settings",
                size = 40.dp,
                iconSize = 19.dp,
                onClick = onNavigateToSettings
            )

            // Top Center: Dynamic-Island-style Circle Selector Pill
            NeuPill(
                text = uiState.currentCircle?.name ?: "Family",
                dotColor = LocaColors.SafetyGreenLight,
                trailingIcon = Icons.Rounded.KeyboardArrowDown,
                onClick = { viewModel.setCircleSelectorOpen(true) },
                elevation = 8.dp
            )

            // Top Right: Sound toggle (muted by default), Places & Notifications
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val soundController = LocalLocaSound.current
                Life360FloatingIconButton(
                    icon = if (soundController.enabled) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeOff,
                    contentDescription = if (soundController.enabled) "Mute UI sounds" else "Enable UI sounds",
                    iconTint = if (soundController.enabled) LocaColors.VioletBright else LocaColors.TextSecondary,
                    size = 40.dp,
                    iconSize = 18.dp,
                    onClick = soundController.onToggle
                )

                Life360FloatingIconButton(
                    icon = Icons.Rounded.Place,
                    contentDescription = "Saved Places",
                    size = 40.dp,
                    iconSize = 19.dp,
                    onClick = onNavigateToPlaces
                )

                Box {
                    Life360FloatingIconButton(
                        icon = Icons.Rounded.Notifications,
                        contentDescription = "Notifications",
                        size = 40.dp,
                        iconSize = 19.dp,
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
        // 3. TOP EMERGENCY ACTIVE BANNER
        AnimatedVisibility(
            visible = uiState.emergencyStatus == EmergencyStatus.ACTIVE && uiState.activeEmergencyEvent != null,
            enter = slideInVertically() + fadeIn(),
            exit = slideOutVertically() + fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 62.dp, start = 16.dp, end = 16.dp)
                .zIndex(9f)
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = LocaColors.EmergencyRed,
                shadowElevation = 6.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Warning,
                            contentDescription = "Emergency",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "EMERGENCY ACTIVE",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                            )
                            Text(
                                text = "${uiState.activeEmergencyEvent?.initiatedBy ?: "Member"} triggered SOS",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = Color(0xFFFEE2E2),
                                    fontSize = 11.sp
                                ),
                                maxLines = 1
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Button(
                        onClick = { viewModel.resolveEmergency() },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = LocaColors.EmergencyRed
                        ),
                        shape = PillShape,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Text(
                            text = "I'm Safe",
                            color = LocaColors.EmergencyRed,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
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
                        text = "Map tiles unavailable · Check Maps API key & SHA-1",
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
                .padding(start = 16.dp, bottom = 180.dp)
        )

        // 5b. PERSISTENT SWIPEABLE LIFE360 BOTTOM SHEET
        val isSheetExpanded = uiState.isMemberListSheetOpen
        val animatedSheetHeight by animateDpAsState(
            targetValue = if (isSheetExpanded) 520.dp else 165.dp,
            animationSpec = spring(
                dampingRatio = 0.82f,
                stiffness = Spring.StiffnessMediumLow
            ),
            label = "bottomSheetHeight"
        )

        // Dim scrim over map when bottom sheet is expanded (tap outside to collapse)
        if (isSheetExpanded) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x33000000))
                    .zIndex(15f)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { viewModel.setMemberListSheetOpen(false) }
            )
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .zIndex(20f)
                .padding(bottom = 56.dp)
        ) {
            var dragAccumulator by remember { mutableFloatStateOf(0f) }
            var selectedCategory by remember { mutableStateOf("Members") }

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(animatedSheetHeight)
                    .shadow(
                        elevation = 16.dp,
                        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                        ambientColor = NeuColors.ShadowDarkSoft,
                        spotColor = NeuColors.ShadowDark
                    )
                    .pointerInput(isSheetExpanded) {
                        detectVerticalDragGestures(
                            onDragStart = { dragAccumulator = 0f },
                            onDragEnd = {
                                if (dragAccumulator < -25f) {
                                    viewModel.setMemberListSheetOpen(true)
                                } else if (dragAccumulator > 25f) {
                                    viewModel.setMemberListSheetOpen(false)
                                }
                                dragAccumulator = 0f
                            },
                            onDragCancel = { dragAccumulator = 0f },
                            onVerticalDrag = { change, dragAmount ->
                                dragAccumulator += dragAmount
                                if (dragAccumulator < -50f && !isSheetExpanded) {
                                    viewModel.setMemberListSheetOpen(true)
                                } else if (dragAccumulator > 50f && isSheetExpanded) {
                                    viewModel.setMemberListSheetOpen(false)
                                }
                            }
                        )
                    },
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                color = LocaColors.GlassSurfaceSheet,
                border = BorderStroke(1.dp, LocaColors.Hairline)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // 1. Minimal Drag Handle (Tap to toggle expand/collapse)
                    Box(
                        modifier = Modifier
                            .padding(vertical = 4.dp)
                            .width(42.dp)
                            .height(4.dp)
                            .clip(PillShape)
                            .background(Color(0x33FFFFFF))
                            .clickable { viewModel.setMemberListSheetOpen(!isSheetExpanded) }
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    // 2. Apple Find My-style Segmented Control (Members | Places | Safety)
                    val categories = listOf("Members", "Places", "Safety")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF1C1C21))
                            .border(1.dp, Color(0x14FFFFFF), RoundedCornerShape(14.dp))
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        categories.forEach { category ->
                            val isSelected = selectedCategory == category
                            val pillBg = if (isSelected) Color(0xFF2E2E36) else Color.Transparent
                            val contentColor = if (isSelected) Color.White else LocaColors.TextSecondary

                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(pillBg)
                                    .border(
                                        BorderStroke(
                                            if (isSelected) 0.8.dp else 0.dp,
                                            if (isSelected) Color(0x28FFFFFF) else Color.Transparent
                                        ),
                                        RoundedCornerShape(11.dp)
                                    )
                                    .clickable {
                                        when (category) {
                                            "Places" -> onNavigateToPlaces()
                                            "Safety" -> onNavigateToSafety()
                                            else -> selectedCategory = category
                                        }
                                    }
                                    .padding(horizontal = 8.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = when (category) {
                                        "Members" -> Icons.Rounded.People
                                        "Places" -> Icons.Rounded.Place
                                        else -> Icons.Rounded.Shield
                                    },
                                    contentDescription = null,
                                    tint = if (isSelected) LocaColors.VioletBright else contentColor,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = if (category == "Members") "Members (${uiState.members.size})" else category,
                                    color = contentColor,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // 3. Card Content: Collapsed Peek vs Expanded Full List
                    if (!isSheetExpanded) {
                        // COLLAPSED PEEK VIEW: Preview top member or CTA to create circle
                        val previewMember = uiState.members.firstOrNull { it.isCurrentUser } ?: uiState.members.firstOrNull()
                        if (previewMember != null) {
                            Life360MemberRowItem(
                                member = previewMember,
                                onClick = {
                                    viewModel.setMemberListSheetOpen(true)
                                }
                            )
                        } else {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(LocaColors.VioletSoftBg)
                                    .border(1.dp, LocaColors.VioletBorder.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                                    .clickable { viewModel.setCreateCircleDialogOpen(true) }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.AddCircleOutline,
                                        contentDescription = null,
                                        tint = LocaColors.VioletBright,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        "Create or join your family circle",
                                        color = LocaColors.TextPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Icon(
                                    Icons.Rounded.ChevronRight,
                                    contentDescription = null,
                                    tint = LocaColors.VioletBright,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    } else {
                        // EXPANDED VIEW: Header with Show All + Scrollable Members List + Add Person Button
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${uiState.currentCircle?.name ?: "Family"} · ${uiState.members.size} people",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    color = LocaColors.TextDarkSecondary,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp
                                )
                            )
                            Text(
                                text = "Show All",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = LocaColors.Life360Purple,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                ),
                                modifier = Modifier
                                    .clip(PillShape)
                                    .clickable {
                                        viewModel.setMemberListSheetOpen(false)
                                        showAllMembersAction()
                                    }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }

                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            items(uiState.members, key = { it.id }) { member ->
                                Life360MemberRowItem(
                                    member = member,
                                    onClick = {
                                        viewModel.selectMember(member)
                                        viewModel.setMemberDetailOpen(true)
                                        if (member.hasValidLocation) {
                                            coroutineScope.launch {
                                                cameraPositionState.animate(
                                                    CameraUpdateFactory.newLatLngZoom(
                                                        LatLng(member.latitude!!, member.longitude!!),
                                                        16f
                                                    )
                                                )
                                            }
                                        }
                                    }
                                )
                            }

                            // Add Person Button
                            item {
                                Spacer(modifier = Modifier.height(10.dp))
                                NeuButton(
                                    text = "Add a person",
                                    leadingIcon = Icons.Rounded.PersonAddAlt1,
                                    onClick = {
                                        viewModel.setMemberListSheetOpen(false)
                                        onNavigateToMembers()
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp),
                                    isPrimary = true,
                                    elevation = 6.dp
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                            }
                        }
                    }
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
