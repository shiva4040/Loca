package com.loca.app.feature.home

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.google.android.gms.maps.StreetViewPanorama
import com.google.android.gms.maps.StreetViewPanoramaView
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.StreetViewSource
import com.loca.app.core.design.*
import kotlinx.coroutines.delay

enum class StreetViewStatus {
    LOADING,
    LOADED,
    UNAVAILABLE,
    TIMEOUT,
    OFFLINE,
    INVALID_COORDINATES
}

private const val TAG = "LocaStreetView"

@Composable
fun StreetViewOverlay(
    targetLocation: LatLng,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var searchRadius by remember { mutableIntStateOf(150) }
    var retryCount by remember { mutableIntStateOf(0) }
    var status by remember { mutableStateOf(StreetViewStatus.LOADING) }
    var panoLocationName by remember { mutableStateOf<String?>(null) }
    var streetViewPanoramaView by remember { mutableStateOf<StreetViewPanoramaView?>(null) }
    var streetViewPanoramaInstance by remember { mutableStateOf<StreetViewPanorama?>(null) }

    // Intercept back button to return to map
    BackHandler(enabled = true) {
        onClose()
    }

    // Validate coordinates
    val isValidLocation = remember(targetLocation) {
        !(targetLocation.latitude == 0.0 && targetLocation.longitude == 0.0) &&
                targetLocation.latitude in -90.0..90.0 &&
                targetLocation.longitude in -180.0..180.0
    }

    // Connectivity probe helper
    fun isConnected(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    // Coordinate & radius search trigger with adaptive timeout
    LaunchedEffect(targetLocation, searchRadius, retryCount) {
        if (!isValidLocation) {
            status = StreetViewStatus.INVALID_COORDINATES
            return@LaunchedEffect
        }

        if (!isConnected()) {
            status = StreetViewStatus.OFFLINE
            return@LaunchedEffect
        }

        status = StreetViewStatus.LOADING
        Log.d(TAG, "Requesting Street View for ${targetLocation.latitude}, ${targetLocation.longitude} with radius=${searchRadius}m")

        streetViewPanoramaInstance?.let { panorama ->
            try {
                panorama.setPosition(targetLocation, searchRadius, StreetViewSource.DEFAULT)
            } catch (e: Exception) {
                Log.e(TAG, "Error setting panorama position: ${e.message}")
            }
        }

        // Adaptive timeout: 15 seconds to allow cellular photosphere download
        delay(15000)
        if (status == StreetViewStatus.LOADING) {
            Log.w(TAG, "Street View request timed out after 15s")
            status = StreetViewStatus.TIMEOUT
        }
    }

    // Forward Android lifecycle events to StreetViewPanoramaView cleanly
    DisposableEffect(lifecycleOwner, streetViewPanoramaView) {
        val view = streetViewPanoramaView
        if (view == null) {
            onDispose { }
        } else {
            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_START -> view.onStart()
                    Lifecycle.Event.ON_RESUME -> view.onResume()
                    Lifecycle.Event.ON_PAUSE -> view.onPause()
                    Lifecycle.Event.ON_STOP -> view.onStop()
                    Lifecycle.Event.ON_DESTROY -> view.onDestroy()
                    else -> {}
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                view.onStart()
                view.onResume()
            }
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(observer)
                try {
                    view.onPause()
                    view.onStop()
                    view.onDestroy()
                } catch (e: Exception) {
                    Log.w(TAG, "Error disposing panorama view: ${e.message}")
                }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // Native Google Maps Street View View
        if (isValidLocation) {
            AndroidView(
                factory = { ctx ->
                    StreetViewPanoramaView(ctx).apply {
                        onCreate(null)
                        onStart()
                        onResume()
                        getStreetViewPanoramaAsync { panorama ->
                            streetViewPanoramaInstance = panorama
                            panorama.isUserNavigationEnabled = true
                            panorama.isZoomGesturesEnabled = true
                            panorama.isPanningGesturesEnabled = true
                            panorama.isStreetNamesEnabled = true

                            panorama.setOnStreetViewPanoramaChangeListener { location ->
                                if (location != null) {
                                    status = StreetViewStatus.LOADED
                                    panoLocationName = "Lat: %.5f, Lng: %.5f".format(
                                        location.position.latitude,
                                        location.position.longitude
                                    )
                                    Log.d(TAG, "Panorama loaded successfully at ${location.position}")
                                } else {
                                    status = StreetViewStatus.UNAVAILABLE
                                    Log.d(TAG, "No panorama imagery available within ${searchRadius}m")
                                }
                            }

                            // Trigger position search on initial creation
                            panorama.setPosition(targetLocation, searchRadius, StreetViewSource.DEFAULT)
                        }
                        streetViewPanoramaView = this
                    }
                },
                update = { view ->
                    streetViewPanoramaInstance?.let { panorama ->
                        if (status == StreetViewStatus.LOADING) {
                            panorama.setPosition(targetLocation, searchRadius, StreetViewSource.DEFAULT)
                        }
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        // Top Navigation Bar with Location Details
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Close / Back Button
            GlassIconButton(
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Back to Map",
                size = 42.dp,
                iconSize = 20.dp,
                onClick = onClose
            )

            // Street View Header Banner
            GlassSurface(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp),
                shape = PillShape,
                backgroundColor = LocaColors.GlassSurfaceDark,
                borderColor = LocaColors.GlassBorderLight,
                elevation = 6.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Streetview,
                        contentDescription = "Street View",
                        tint = LocaColors.PrimaryBlue,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (!title.isNullOrBlank()) "STREET VIEW · ${title.uppercase()}" else "STREET VIEW",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp
                            ),
                            color = LocaColors.TextTertiary,
                            maxLines = 1
                        )
                        Text(
                            text = panoLocationName ?: "Lat: %.4f, Lng: %.4f".format(
                                targetLocation.latitude,
                                targetLocation.longitude
                            ),
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = Color.White,
                            maxLines = 1
                        )
                    }
                }
            }

            // Close (X) button
            GlassIconButton(
                icon = Icons.Rounded.Close,
                contentDescription = "Close Street View",
                size = 42.dp,
                iconSize = 20.dp,
                onClick = onClose
            )
        }

        // Loading Badge (shown while acquiring Street View photosphere)
        if (status == StreetViewStatus.LOADING) {
            GlassSurface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 32.dp),
                shape = PillShape,
                backgroundColor = LocaColors.GlassSurfaceDark,
                borderColor = LocaColors.GlassBorderLight,
                elevation = 8.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = LocaColors.PrimaryBlue
                    )
                    Text(
                        text = if (!title.isNullOrBlank()) "Loading Street View for $title..." else "Loading Street View imagery...",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.Medium
                        ),
                        color = Color.White
                    )
                }
            }
        }

        // Street View Unavailable State Card
        if (status == StreetViewStatus.UNAVAILABLE) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xD90B111E)),
                contentAlignment = Alignment.Center
            ) {
                GlassSurface(
                    modifier = Modifier
                        .fillMaxWidth(0.90f)
                        .padding(20.dp),
                    shape = RoundedCornerShape(22.dp),
                    backgroundColor = LocaColors.GlassSurfaceDark,
                    borderColor = LocaColors.GlassBorderLight,
                    elevation = 12.dp
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(Color(0x26F59E0B))
                                .border(1.dp, Color(0x40F59E0B), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Streetview,
                                contentDescription = null,
                                tint = LocaColors.WarningAmber,
                                modifier = Modifier.size(28.dp)
                            )
                        }

                        Text(
                            text = "Street View Imagery Unavailable",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 17.sp
                            ),
                            color = Color.White,
                            textAlign = TextAlign.Center
                        )

                        Text(
                            text = "Google Street View panoramic coverage is not available within ${searchRadius}m of this location (Lat: %.4f, Lng: %.4f).".format(
                                targetLocation.latitude,
                                targetLocation.longitude
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = LocaColors.TextSecondary,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            // Expand search radius button if under 1000m
                            if (searchRadius < 500) {
                                GlassPrimaryButton(
                                    text = "Try Nearby Road (500m radius)",
                                    leadingIcon = Icons.Rounded.Explore,
                                    onClick = {
                                        searchRadius = 500
                                        retryCount++
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            } else if (searchRadius < 1000) {
                                GlassPrimaryButton(
                                    text = "Expand Search (1000m radius)",
                                    leadingIcon = Icons.Rounded.Explore,
                                    onClick = {
                                        searchRadius = 1000
                                        retryCount++
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            GlassButton(
                                text = "Return to Live Map",
                                leadingIcon = Icons.AutoMirrored.Rounded.ArrowBack,
                                onClick = onClose,
                                modifier = Modifier.fillMaxWidth()
                            )

                            // External Google Maps fallback
                            TextButton(
                                onClick = {
                                    openExternalStreetView(context, targetLocation)
                                }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                        contentDescription = null,
                                        tint = LocaColors.PrimaryBlue,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "Open in Google Maps App",
                                        color = LocaColors.PrimaryBlue,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Offline / Network Error State
        if (status == StreetViewStatus.OFFLINE) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xD90B111E)),
                contentAlignment = Alignment.Center
            ) {
                GlassSurface(
                    modifier = Modifier
                        .fillMaxWidth(0.90f)
                        .padding(20.dp),
                    shape = RoundedCornerShape(22.dp),
                    backgroundColor = LocaColors.GlassSurfaceDark,
                    borderColor = LocaColors.GlassBorderLight,
                    elevation = 12.dp
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(Color(0x26EF4444))
                                .border(1.dp, Color(0x40EF4444), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WifiOff,
                                contentDescription = null,
                                tint = LocaColors.EmergencyRed,
                                modifier = Modifier.size(28.dp)
                            )
                        }

                        Text(
                            text = "Network Unavailable",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 17.sp
                            ),
                            color = Color.White,
                            textAlign = TextAlign.Center
                        )

                        Text(
                            text = "Google Street View requires an active internet connection to download photosphere imagery. Please check your Wi-Fi or cellular network.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = LocaColors.TextSecondary,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            GlassPrimaryButton(
                                text = "Retry Connection",
                                leadingIcon = Icons.Rounded.Refresh,
                                onClick = { retryCount++ },
                                modifier = Modifier.fillMaxWidth()
                            )

                            GlassButton(
                                text = "Return to Map",
                                leadingIcon = Icons.AutoMirrored.Rounded.ArrowBack,
                                onClick = onClose,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }

        // Timeout State
        if (status == StreetViewStatus.TIMEOUT) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xD90B111E)),
                contentAlignment = Alignment.Center
            ) {
                GlassSurface(
                    modifier = Modifier
                        .fillMaxWidth(0.90f)
                        .padding(20.dp),
                    shape = RoundedCornerShape(22.dp),
                    backgroundColor = LocaColors.GlassSurfaceDark,
                    borderColor = LocaColors.GlassBorderLight,
                    elevation = 12.dp
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(Color(0x26F59E0B))
                                .border(1.dp, Color(0x40F59E0B), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Schedule,
                                contentDescription = null,
                                tint = LocaColors.WarningAmber,
                                modifier = Modifier.size(28.dp)
                            )
                        }

                        Text(
                            text = "Street View Loading Timed Out",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 17.sp
                            ),
                            color = Color.White,
                            textAlign = TextAlign.Center
                        )

                        Text(
                            text = "Street View imagery took longer than expected to download from Google servers. You can retry or open the location in Google Maps.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = LocaColors.TextSecondary,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            GlassPrimaryButton(
                                text = "Retry Loading",
                                leadingIcon = Icons.Rounded.Refresh,
                                onClick = { retryCount++ },
                                modifier = Modifier.fillMaxWidth()
                            )

                            GlassButton(
                                text = "Return to Map",
                                leadingIcon = Icons.AutoMirrored.Rounded.ArrowBack,
                                onClick = onClose,
                                modifier = Modifier.fillMaxWidth()
                            )

                            TextButton(
                                onClick = { openExternalStreetView(context, targetLocation) }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                        contentDescription = null,
                                        tint = LocaColors.PrimaryBlue,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "Open in Google Maps",
                                        color = LocaColors.PrimaryBlue,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Invalid Coordinates State
        if (status == StreetViewStatus.INVALID_COORDINATES) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xD90B111E)),
                contentAlignment = Alignment.Center
            ) {
                GlassSurface(
                    modifier = Modifier
                        .fillMaxWidth(0.90f)
                        .padding(20.dp),
                    shape = RoundedCornerShape(22.dp),
                    backgroundColor = LocaColors.GlassSurfaceDark,
                    borderColor = LocaColors.GlassBorderLight,
                    elevation = 12.dp
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(Color(0x26EF4444))
                                .border(1.dp, Color(0x40EF4444), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LocationOff,
                                contentDescription = null,
                                tint = LocaColors.EmergencyRed,
                                modifier = Modifier.size(28.dp)
                            )
                        }

                        Text(
                            text = "Invalid GPS Location",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 17.sp
                            ),
                            color = Color.White,
                            textAlign = TextAlign.Center
                        )

                        Text(
                            text = "The location coordinates are invalid or not currently reporting GPS (Lat: %.4f, Lng: %.4f). Please select a member with an active location fix.".format(
                                targetLocation.latitude,
                                targetLocation.longitude
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = LocaColors.TextSecondary,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        GlassButton(
                            text = "Return to Map",
                            leadingIcon = Icons.AutoMirrored.Rounded.ArrowBack,
                            onClick = onClose,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

private fun openExternalStreetView(context: Context, location: LatLng) {
    try {
        val uri = Uri.parse("google.streetview:cbll=${location.latitude},${location.longitude}")
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            setPackage("com.google.android.apps.maps")
        }
        if (intent.resolveActivity(context.packageManager) != null) {
            context.startActivity(intent)
        } else {
            val webUri = Uri.parse("https://www.google.com/maps/@?api=1&map_action=pano&viewpoint=${location.latitude},${location.longitude}")
            context.startActivity(Intent(Intent.ACTION_VIEW, webUri))
        }
    } catch (_: Exception) {
        val webUri = Uri.parse("https://www.google.com/maps/@?api=1&map_action=pano&viewpoint=${location.latitude},${location.longitude}")
        context.startActivity(Intent(Intent.ACTION_VIEW, webUri))
    }
}
