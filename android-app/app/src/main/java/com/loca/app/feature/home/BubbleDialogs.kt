package com.loca.app.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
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
import com.google.android.gms.maps.model.LatLng
import com.loca.app.core.design.*
import com.loca.app.data.model.Place

@Composable
fun CreateBubbleDialog(
    currentLocation: LatLng?,
    onDismiss: () -> Unit,
    onSave: (name: String, category: String, lat: Double, lng: Double, radius: Double) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("BUBBLE") }
    var radius by remember { mutableFloatStateOf(150f) }
    var useCurrentLocation by remember { mutableStateOf(true) }
    var customLat by remember { mutableStateOf(currentLocation?.latitude?.toString() ?: "37.7749") }
    var customLng by remember { mutableStateOf(currentLocation?.longitude?.toString() ?: "-122.4194") }
    var arrivalAlert by remember { mutableStateOf(true) }
    var departureAlert by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val categories = listOf(
        Triple("HOME", "Home", "⌂"),
        Triple("WORK", "Work", "🏢"),
        Triple("SCHOOL", "School", "🎓"),
        Triple("GYM", "Gym", "🏋️"),
        Triple("BUBBLE", "Bubble", "🫧"),
        Triple("OTHER", "Custom", "📍")
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LocaColors.GlassSurfaceDark,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color(0x338B5CF6)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = categories.find { it.first == selectedCategory }?.third ?: "🫧",
                        fontSize = 18.sp
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = "Create Safety Bubble",
                        style = MaterialTheme.typography.titleLarge.copy(
                            color = LocaColors.TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    Text(
                        text = "Geofenced zone with automated alerts",
                        style = MaterialTheme.typography.bodySmall.copy(color = LocaColors.TextSecondary)
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Name Input
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        errorMessage = null
                    },
                    label = { Text("Bubble Name") },
                    placeholder = { Text("e.g. Home, School, Downtown Gym") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = LocaColors.TextPrimary,
                        unfocusedTextColor = LocaColors.TextPrimary,
                        focusedBorderColor = LocaColors.PrimaryBlue,
                        unfocusedBorderColor = LocaColors.GlassBorder
                    ),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                // Category selector
                Text(
                    text = "Category & Icon",
                    style = MaterialTheme.typography.bodySmall.copy(color = LocaColors.TextSecondary)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    categories.forEach { (catKey, catLabel, catIcon) ->
                        val isSelected = selectedCategory == catKey
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isSelected) Color(0x338B5CF6) else Color.Transparent)
                                .border(
                                    1.dp,
                                    if (isSelected) LocaColors.GeofencePurple else Color(0x22FFFFFF),
                                    RoundedCornerShape(8.dp)
                                )
                                .clickable { selectedCategory = catKey }
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Text(text = catIcon, fontSize = 20.sp)
                            Text(
                                text = catLabel,
                                fontSize = 10.sp,
                                color = if (isSelected) LocaColors.TextPrimary else LocaColors.TextSecondary
                            )
                        }
                    }
                }

                // Radius Slider
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Geofence Radius",
                            style = MaterialTheme.typography.bodySmall.copy(color = LocaColors.TextSecondary)
                        )
                        Text(
                            text = "${radius.toInt()} meters",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = LocaColors.GeofencePurple,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                    Slider(
                        value = radius,
                        onValueChange = { radius = it },
                        valueRange = 50f..1000f,
                        steps = 18,
                        colors = SliderDefaults.colors(
                            thumbColor = LocaColors.GeofencePurple,
                            activeTrackColor = LocaColors.GeofencePurple,
                            inactiveTrackColor = Color(0x338B5CF6)
                        )
                    )
                }

                // Location mode
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(LocaColors.GlassSurfaceCard)
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Use Current Location",
                            style = MaterialTheme.typography.bodyMedium.copy(color = LocaColors.TextPrimary)
                        )
                        val locDesc = if (currentLocation != null) {
                            "%.4f, %.4f".format(currentLocation.latitude, currentLocation.longitude)
                        } else {
                            "Current GPS coordinates"
                        }
                        Text(
                            text = locDesc,
                            style = MaterialTheme.typography.bodySmall.copy(color = LocaColors.TextSecondary)
                        )
                    }
                    Switch(
                        checked = useCurrentLocation,
                        onCheckedChange = { useCurrentLocation = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = LocaColors.PrimaryBlue)
                    )
                }

                if (!useCurrentLocation) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = customLat,
                            onValueChange = { customLat = it },
                            label = { Text("Latitude") },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = customLng,
                            onValueChange = { customLng = it },
                            label = { Text("Longitude") },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                    }
                }

                // Alerts toggles
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Alert circle members on entry",
                        style = MaterialTheme.typography.bodySmall.copy(color = LocaColors.TextSecondary)
                    )
                    Switch(
                        checked = arrivalAlert,
                        onCheckedChange = { arrivalAlert = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = LocaColors.SafetyGreen)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Alert circle members on exit",
                        style = MaterialTheme.typography.bodySmall.copy(color = LocaColors.TextSecondary)
                    )
                    Switch(
                        checked = departureAlert,
                        onCheckedChange = { departureAlert = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = LocaColors.SafetyGreen)
                    )
                }

                // Error message if any
                if (errorMessage != null) {
                    Text(
                        text = errorMessage!!,
                        color = LocaColors.EmergencyRed,
                        fontSize = 12.sp
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isBlank()) {
                        errorMessage = "Please enter a bubble name"
                        return@Button
                    }
                    val lat = if (useCurrentLocation) {
                        currentLocation?.latitude ?: 37.7749
                    } else {
                        customLat.toDoubleOrNull() ?: run {
                            errorMessage = "Invalid latitude value"
                            return@Button
                        }
                    }
                    val lng = if (useCurrentLocation) {
                        currentLocation?.longitude ?: -122.4194
                    } else {
                        customLng.toDoubleOrNull() ?: run {
                            errorMessage = "Invalid longitude value"
                            return@Button
                        }
                    }
                    onSave(name.trim(), selectedCategory, lat, lng, radius.toDouble())
                },
                colors = ButtonDefaults.buttonColors(containerColor = LocaColors.PrimaryBlue)
            ) {
                Text("Create Bubble", color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = LocaColors.TextSecondary)
            }
        }
    )
}

@Composable
fun BubbleDetailDialog(
    place: Place,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LocaColors.GlassSurfaceDark,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color(0x338B5CF6)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = place.icon.ifBlank { "🫧" }, fontSize = 20.sp)
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = place.name,
                        style = MaterialTheme.typography.titleLarge.copy(
                            color = LocaColors.TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    Text(
                        text = "Saved Bubble Zone",
                        style = MaterialTheme.typography.bodySmall.copy(color = LocaColors.GeofencePurple)
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Boundary Radius:", color = LocaColors.TextSecondary, fontSize = 13.sp)
                    Text("${place.radiusMeters.toInt()} meters", color = LocaColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Center Coordinates:", color = LocaColors.TextSecondary, fontSize = 13.sp)
                    Text("%.4f, %.4f".format(place.latitude, place.longitude), color = LocaColors.TextPrimary, fontSize = 13.sp)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Geofence Monitoring:", color = LocaColors.TextSecondary, fontSize = 13.sp)
                    Text(
                        if (place.geofenceEnabled) "Active" else "Disabled",
                        color = if (place.geofenceEnabled) LocaColors.SafetyGreen else LocaColors.TextTertiary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Automated Alerts:", color = LocaColors.TextSecondary, fontSize = 13.sp)
                    Text("Arrival & Departure", color = LocaColors.TextPrimary, fontSize = 13.sp)
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onEdit,
                    colors = ButtonDefaults.buttonColors(containerColor = LocaColors.PrimaryBlue)
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Edit")
                }
                Button(
                    onClick = onDelete,
                    colors = ButtonDefaults.buttonColors(containerColor = LocaColors.EmergencyRed)
                ) {
                    Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Delete")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = LocaColors.TextSecondary)
            }
        }
    )
}

@Composable
fun EditBubbleDialog(
    place: Place,
    onDismiss: () -> Unit,
    onSave: (name: String, radius: Double, enabled: Boolean) -> Unit
) {
    var name by remember { mutableStateOf(place.name) }
    var radius by remember { mutableFloatStateOf(place.radiusMeters.toFloat()) }
    var enabled by remember { mutableStateOf(place.geofenceEnabled) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LocaColors.GlassSurfaceDark,
        title = {
            Text(
                text = "Edit Bubble Zone",
                style = MaterialTheme.typography.titleLarge.copy(
                    color = LocaColors.TextPrimary,
                    fontWeight = FontWeight.Bold
                )
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Bubble Name") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = LocaColors.TextPrimary,
                        unfocusedTextColor = LocaColors.TextPrimary,
                        focusedBorderColor = LocaColors.PrimaryBlue,
                        unfocusedBorderColor = LocaColors.GlassBorder
                    ),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Radius", color = LocaColors.TextSecondary, fontSize = 12.sp)
                        Text("${radius.toInt()} m", color = LocaColors.GeofencePurple, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                    Slider(
                        value = radius,
                        onValueChange = { radius = it },
                        valueRange = 50f..1000f,
                        steps = 18,
                        colors = SliderDefaults.colors(
                            thumbColor = LocaColors.GeofencePurple,
                            activeTrackColor = LocaColors.GeofencePurple
                        )
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Geofence Monitoring Enabled", color = LocaColors.TextPrimary, fontSize = 13.sp)
                    Switch(
                        checked = enabled,
                        onCheckedChange = { enabled = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = LocaColors.SafetyGreen)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank()) {
                        onSave(name.trim(), radius.toDouble(), enabled)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = LocaColors.PrimaryBlue)
            ) {
                Text("Save Changes", color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = LocaColors.TextSecondary)
            }
        }
    )
}

@Composable
fun DeleteBubbleDialog(
    place: Place,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LocaColors.GlassSurfaceDark,
        title = {
            Text(
                text = "Delete Bubble Zone?",
                style = MaterialTheme.typography.titleLarge.copy(
                    color = LocaColors.EmergencyRed,
                    fontWeight = FontWeight.Bold
                )
            )
        },
        text = {
            Text(
                text = "Are you sure you want to delete '${place.name}'? Geofencing arrival and departure alerts for this zone will be removed for all circle members.",
                style = MaterialTheme.typography.bodyMedium.copy(color = LocaColors.TextSecondary)
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = LocaColors.EmergencyRed)
            ) {
                Text("Delete", color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = LocaColors.TextSecondary)
            }
        }
    )
}
