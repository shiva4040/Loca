package com.loca.app.feature.places

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.loca.app.core.design.*
import com.loca.app.data.model.Place

@Composable
fun PlacesScreen(
    onNavigateBack: () -> Unit,
    viewModel: PlacesViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var newPlaceName by remember { mutableStateOf("") }
    var newPlaceAddress by remember { mutableStateOf("") }
    var newPlaceRadius by remember { mutableFloatStateOf(150f) }

    // State for editing place
    var editName by remember { mutableStateOf("") }
    var editAddress by remember { mutableStateOf("") }
    var editRadius by remember { mutableFloatStateOf(150f) }
    var editEnabled by remember { mutableStateOf(true) }

    LaunchedEffect(uiState.editingPlace) {
        uiState.editingPlace?.let { p ->
            editName = p.name
            editAddress = p.address
            editRadius = p.radiusMeters.toFloat()
            editEnabled = p.geofenceEnabled
        }
    }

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
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GlassIconButton(
                        icon = Icons.Rounded.ArrowBack,
                        contentDescription = "Back",
                        onClick = onNavigateBack,
                        size = 40.dp,
                        iconSize = 18.dp
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Text(
                        text = "Saved Places & Geofences",
                        style = MaterialTheme.typography.titleLarge,
                        color = LocaColors.TextPrimary
                    )
                }

                GlassPrimaryButton(
                    onClick = {
                        newPlaceName = ""
                        newPlaceAddress = ""
                        newPlaceRadius = 150f
                        viewModel.setAddPlaceDialogOpen(true)
                    },
                    leadingIcon = Icons.Rounded.Add,
                    text = "Add Place"
                )
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = PaddingValues(bottom = 100.dp)
            ) {
                item {
                    Text(
                        text = "Loca sends arrival and departure notifications when circle members enter or leave these zones.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = LocaColors.TextSecondary
                    )
                }

                if (uiState.places.isEmpty()) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 40.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(PillShape)
                                    .background(Color(0x228B5CF6)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LocationOn,
                                    contentDescription = null,
                                    tint = LocaColors.GeofencePurple,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = "No saved places yet",
                                style = MaterialTheme.typography.titleMedium,
                                color = LocaColors.TextPrimary
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Add places like Home, Office, or School to get automated alerts.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = LocaColors.TextSecondary
                            )
                            Spacer(modifier = Modifier.height(20.dp))
                            GlassPrimaryButton(
                                onClick = { viewModel.setAddPlaceDialogOpen(true) },
                                leadingIcon = Icons.Rounded.Add,
                                text = "Create First Place"
                            )
                        }
                    }
                } else {
                    items(uiState.places, key = { it.id }) { place ->
                        PlaceRowCard(
                            place = place,
                            onToggle = { viewModel.toggleGeofence(place.id, !place.geofenceEnabled) },
                            onEdit = { viewModel.setEditingPlace(place) },
                            onDelete = { viewModel.setDeletingPlace(place) },
                            onVisits = { viewModel.selectPlaceForVisits(place) }
                        )
                    }
                }
            }
        }

        // Add Place Dialog
        if (uiState.isAddPlaceDialogOpen) {
            AlertDialog(
                onDismissRequest = { viewModel.setAddPlaceDialogOpen(false) },
                containerColor = LocaColors.GlassSurfaceSheet,
                title = { Text("Add Saved Place", color = LocaColors.TextPrimary) },
                text = {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = newPlaceName,
                            onValueChange = { newPlaceName = it },
                            label = { Text("Place Name (e.g. Gym, Office, Library)") },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = LocaColors.TextPrimary,
                                unfocusedTextColor = LocaColors.TextPrimary
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedTextField(
                            value = newPlaceAddress,
                            onValueChange = { newPlaceAddress = it },
                            label = { Text("Address or Landmark") },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = LocaColors.TextPrimary,
                                unfocusedTextColor = LocaColors.TextPrimary
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "Geofence Radius: ${newPlaceRadius.toInt()} meters",
                            style = MaterialTheme.typography.bodyMedium,
                            color = LocaColors.TextSecondary
                        )
                        Slider(
                            value = newPlaceRadius,
                            onValueChange = { newPlaceRadius = it },
                            valueRange = 50f..500f,
                            steps = 9
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            if (newPlaceName.isNotBlank()) {
                                viewModel.addPlace(
                                    name = newPlaceName.trim(),
                                    address = newPlaceAddress.trim().ifBlank { "Custom Location" },
                                    radius = newPlaceRadius.toDouble()
                                )
                                newPlaceName = ""
                                newPlaceAddress = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = LocaColors.PrimaryBlue)
                    ) {
                        Text("Save Place")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { viewModel.setAddPlaceDialogOpen(false) }) {
                        Text("Cancel", color = LocaColors.TextPrimary)
                    }
                }
            )
        }

        // Edit Place Dialog
        if (uiState.editingPlace != null) {
            AlertDialog(
                onDismissRequest = { viewModel.setEditingPlace(null) },
                containerColor = LocaColors.GlassSurfaceSheet,
                title = { Text("Edit Place", color = LocaColors.TextPrimary) },
                text = {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = editName,
                            onValueChange = { editName = it },
                            label = { Text("Place Name") },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = LocaColors.TextPrimary,
                                unfocusedTextColor = LocaColors.TextPrimary
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedTextField(
                            value = editAddress,
                            onValueChange = { editAddress = it },
                            label = { Text("Address") },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = LocaColors.TextPrimary,
                                unfocusedTextColor = LocaColors.TextPrimary
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "Geofence Radius: ${editRadius.toInt()} meters",
                            style = MaterialTheme.typography.bodyMedium,
                            color = LocaColors.TextSecondary
                        )
                        Slider(
                            value = editRadius,
                            onValueChange = { editRadius = it },
                            valueRange = 50f..500f,
                            steps = 9
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Geofence Monitoring Enabled",
                                style = MaterialTheme.typography.bodyMedium,
                                color = LocaColors.TextPrimary
                            )
                            Switch(
                                checked = editEnabled,
                                onCheckedChange = { editEnabled = it },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = LocaColors.GeofencePurple
                                )
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val place = uiState.editingPlace
                            if (place != null && editName.isNotBlank()) {
                                viewModel.updatePlace(
                                    placeId = place.id,
                                    name = editName.trim(),
                                    address = editAddress.trim().ifBlank { place.address },
                                    radius = editRadius.toDouble(),
                                    enabled = editEnabled
                                )
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = LocaColors.PrimaryBlue)
                    ) {
                        Text("Save Changes")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { viewModel.setEditingPlace(null) }) {
                        Text("Cancel", color = LocaColors.TextPrimary)
                    }
                }
            )
        }

        // Delete Place Confirmation Dialog
        uiState.deletingPlace?.let { placeToDelete ->
            AlertDialog(
                onDismissRequest = { viewModel.setDeletingPlace(null) },
                containerColor = LocaColors.GlassSurfaceSheet,
                title = { Text("Delete Place?", color = LocaColors.TextPrimary) },
                text = {
                    Text(
                        text = "Are you sure you want to delete \"${placeToDelete.name}\"? Geofence alerts and arrival notifications for this location will be permanently disabled.",
                        color = LocaColors.TextSecondary,
                        style = MaterialTheme.typography.bodyMedium
                    )
                },
                confirmButton = {
                    Button(
                        onClick = { viewModel.deletePlace(placeToDelete.id) },
                        colors = ButtonDefaults.buttonColors(containerColor = LocaColors.EmergencyRed)
                    ) {
                        Text("Delete", color = Color.White)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { viewModel.setDeletingPlace(null) }) {
                        Text("Cancel", color = LocaColors.TextPrimary)
                    }
                }
            )
        }

        // Recent Visits & Dwell Durations Dialog
        uiState.selectedPlaceForVisits?.let { placeForVisits ->
            AlertDialog(
                onDismissRequest = { viewModel.selectPlaceForVisits(null) },
                containerColor = LocaColors.GlassSurfaceSheet,
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(text = "${placeForVisits.icon} ", fontSize = 20.sp)
                        Text(text = "Visits at ${placeForVisits.name}", color = LocaColors.TextPrimary)
                    }
                },
                text = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 350.dp)
                    ) {
                        Text(
                            text = placeForVisits.address,
                            style = MaterialTheme.typography.bodySmall,
                            color = LocaColors.TextSecondary
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        if (uiState.isLoadingVisits) {
                            Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = LocaColors.GeofencePurple, modifier = Modifier.size(28.dp))
                            }
                        } else if (uiState.placeVisits.isEmpty()) {
                            Text(
                                text = "No visits recorded for this place yet. When members enter or leave, their arrival, departure, and dwell time will appear here.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = LocaColors.TextSecondary,
                                modifier = Modifier.padding(vertical = 16.dp)
                            )
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(uiState.placeVisits, key = { it.id }) { visit ->
                                    val durationText = if (visit.durationSeconds != null && visit.durationSeconds > 0) {
                                        val mins = visit.durationSeconds / 60
                                        val hrs = mins / 60
                                        val remMins = mins % 60
                                        if (hrs > 0) "${hrs}h ${remMins}m dwell" else "${mins}m dwell"
                                    } else if (visit.visitStatus == "ACTIVE") {
                                        "Currently inside"
                                    } else {
                                        "Brief stop"
                                    }

                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(LocaShapes.small)
                                            .background(LocaColors.GlassSurfaceCard)
                                            .padding(12.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = visit.userName.ifBlank { "Circle Member" },
                                                style = MaterialTheme.typography.titleSmall,
                                                color = LocaColors.TextPrimary
                                            )
                                            Text(
                                                text = durationText,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (visit.visitStatus == "ACTIVE") LocaColors.SafetyGreen else LocaColors.GeofencePurpleLight
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        val arrText = if (visit.arrivalAt.length >= 19) visit.arrivalAt.take(19).replace('T', ' ') else visit.arrivalAt
                                        val depText = if (!visit.departureAt.isNullOrBlank()) {
                                            if (visit.departureAt.length >= 19) visit.departureAt.take(19).replace('T', ' ') else visit.departureAt
                                        } else null
                                        Text(
                                            text = "Arrived: $arrText" + if (depText != null) "\nLeft: $depText" else "",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = LocaColors.TextSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { viewModel.selectPlaceForVisits(null) },
                        colors = ButtonDefaults.buttonColors(containerColor = LocaColors.PrimaryBlue)
                    ) {
                        Text("Close")
                    }
                }
            )
        }
    }
}

@Composable
private fun PlaceRowCard(
    place: Place,
    onToggle: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onVisits: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(LocaShapes.medium)
            .background(LocaColors.GlassSurfaceCard)
            .border(1.dp, LocaColors.GlassBorder, LocaShapes.medium)
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(PillShape)
                        .background(Color(0x338B5CF6))
                        .border(1.dp, LocaColors.GeofencePurple, PillShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = place.icon, fontSize = 20.sp)
                }

                Spacer(modifier = Modifier.width(14.dp))

                Column {
                    Text(
                        text = place.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = LocaColors.TextPrimary
                    )
                    Text(
                        text = place.address,
                        style = MaterialTheme.typography.bodyMedium,
                        color = LocaColors.TextSecondary
                    )
                    Text(
                        text = "Radius ${place.radiusMeters.toInt()}m · ${if (place.membersInside.isNotEmpty()) "${place.membersInside.joinToString()} inside" else "0 members inside"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = LocaColors.GeofencePurpleLight,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }

            Switch(
                checked = place.geofenceEnabled,
                onCheckedChange = { onToggle() },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = LocaColors.GeofencePurple,
                    uncheckedThumbColor = Color.LightGray,
                    uncheckedTrackColor = Color(0x33FFFFFF)
                )
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        HorizontalDivider(color = LocaColors.GlassBorder)

        Spacer(modifier = Modifier.height(8.dp))

        // Row of action buttons: Visits, Edit, and Delete
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(
                onClick = onVisits,
                colors = ButtonDefaults.textButtonColors(contentColor = LocaColors.GeofencePurpleLight)
            ) {
                Icon(
                    imageVector = Icons.Rounded.History,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Visits")
            }

            Spacer(modifier = Modifier.width(6.dp))

            TextButton(
                onClick = onEdit,
                colors = ButtonDefaults.textButtonColors(contentColor = LocaColors.PrimaryBlue)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Edit")
            }

            Spacer(modifier = Modifier.width(8.dp))

            TextButton(
                onClick = onDelete,
                colors = ButtonDefaults.textButtonColors(contentColor = LocaColors.EmergencyRed)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Delete,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Delete")
            }
        }
    }
}

