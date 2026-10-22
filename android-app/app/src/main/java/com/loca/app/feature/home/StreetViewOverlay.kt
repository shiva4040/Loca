package com.loca.app.feature.home

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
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
import com.google.android.gms.maps.StreetViewPanoramaView
import com.google.android.gms.maps.model.LatLng
import com.loca.app.core.design.*
import kotlinx.coroutines.delay

enum class StreetViewStatus {
    LOADING,
    LOADED,
    UNAVAILABLE
}

@Composable
fun StreetViewOverlay(
    targetLocation: LatLng,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var status by remember { mutableStateOf(StreetViewStatus.LOADING) }
    var panoLocationName by remember { mutableStateOf<String?>(null) }
    var streetViewPanoramaView by remember { mutableStateOf<StreetViewPanoramaView?>(null) }

    // Intercept back button to close Street View
    BackHandler(enabled = true) {
        onClose()
    }

    // Safety timeout: if imagery doesn't load within 7 seconds, show unavailable state
    LaunchedEffect(targetLocation) {
        status = StreetViewStatus.LOADING
        delay(7000)
        if (status == StreetViewStatus.LOADING) {
            status = StreetViewStatus.UNAVAILABLE
        }
    }

    // Forward lifecycle events to StreetViewPanoramaView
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
            // If already resumed, ensure view is started & resumed
            if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                view.onStart()
                view.onResume()
            }
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(observer)
                view.onPause()
                view.onStop()
                view.onDestroy()
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // Native Google Maps Street View View
        AndroidView(
            factory = { ctx ->
                StreetViewPanoramaView(ctx).apply {
                    onCreate(Bundle())
                    onStart()
                    onResume()
                    getStreetViewPanoramaAsync { panorama ->
                        panorama.isUserNavigationEnabled = true
                        panorama.isZoomGesturesEnabled = true
                        panorama.isPanningGesturesEnabled = true
                        panorama.isStreetNamesEnabled = true

                        panorama.setOnStreetViewPanoramaChangeListener { location ->
                            if (location != null) {
                                status = StreetViewStatus.LOADED
                                panoLocationName = "Lat: %.4f, Lng: %.4f".format(
                                    location.position.latitude,
                                    location.position.longitude
                                )
                            } else {
                                status = StreetViewStatus.UNAVAILABLE
                            }
                        }

                        // Search within 100 meters radius for nearest Street View panorama
                        panorama.setPosition(targetLocation, 100)
                    }
                    streetViewPanoramaView = this
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // Top Glass Navigation Bar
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

            // Street View Location Banner
            GlassSurface(
                modifier = Modifier
                    .clip(PillShape)
                    .padding(horizontal = 4.dp),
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
                        modifier = Modifier.size(18.dp)
                    )
                    Column {
                        Text(
                            text = "STREET VIEW",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp
                            ),
                            color = LocaColors.TextTertiary
                        )
                        Text(
                            text = panoLocationName ?: "Lat: %.4f, Lng: %.4f".format(
                                targetLocation.latitude,
                                targetLocation.longitude
                            ),
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = Color.White
                        )
                    }
                }
            }

            // Close (X) button
            GlassIconButton(
                icon = Icons.Rounded.Close,
                contentDescription = "Close",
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
                        text = "Loading Street View imagery...",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.Medium
                        ),
                        color = Color.White
                    )
                }
            }
        }

        // Street View Unavailable State
        if (status == StreetViewStatus.UNAVAILABLE) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xCC0B111E)),
                contentAlignment = Alignment.Center
            ) {
                GlassSurface(
                    modifier = Modifier
                        .fillMaxWidth(0.88f)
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
                                imageVector = Icons.Rounded.Streetview,
                                contentDescription = null,
                                tint = LocaColors.EmergencyRed,
                                modifier = Modifier.size(28.dp)
                            )
                        }

                        Text(
                            text = "Street View Unavailable Here",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 17.sp
                            ),
                            color = Color.White,
                            textAlign = TextAlign.Center
                        )

                        Text(
                            text = "Google Street View panoramic coverage is not available at this exact location (Lat: %.4f, Lng: %.4f).".format(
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
                            GlassButton(
                                text = "Return to Map",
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
