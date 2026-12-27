package com.loca.app.feature.places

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
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.loca.app.core.design.*
import com.loca.app.data.model.Place
import com.loca.app.feature.home.Life360FloatingIconButton

@Composable
fun PlacesScreen(
    onNavigateBack: () -> Unit,
    viewModel: PlacesViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    var newPlaceName by remember { mutableStateOf("") }
    var newPlaceAddress by remember { mutableStateOf("") }
    var newPlaceRadius by remember { mutableFloatStateOf(150f) }

    var editName by remember { mutableStateOf("") }
    var editAddress by remember { mutableStateOf("") }
    var editRadius by remember { mutableFloatStateOf(150f) }
    var editEnabled by remember { mutableStateOf(true) }

    LaunchedEffect(uiState.editingPlace) {
        uiState.editingPlace?.let {
            editName = it.name
            editAddress = it.address
            editRadius = it.radiusMeters.toFloat()
            editEnabled = it.geofenceEnabled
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
                        icon = Icons.Rounded.ArrowBack,
                        contentDescription = "Back",
                        onClick = onNavigateBack,
                        size = 40.dp,
                        iconSize = 20.dp
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column {
                        Text(
                            text = "Places & Geofences",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Bold,
                                color = LocaColors.TextDark,
                                fontSize = 20.sp
                            )
                        )
                        Text(
                            text = "Automatic alerts when circle members arrive or leave",
                            style = MaterialTheme.typography.bodySmall.copy(color = LocaColors.TextDarkSecondary)
                        )
                    }
                }

                Button(
                    onClick = {
                        newPlaceName = ""
                        newPlaceAddress = ""
                        newPlaceRadius = 150f
                        viewModel.setAddPlaceDialogOpen(true)
                    },
                    shape = PillShape,
                    colors = ButtonDefaults.buttonColors(containerColor = LocaColors.Life360Purple),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Icon(imageVector = Icons.Rounded.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = "Add", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = PaddingValues(bottom = 100.dp)
            ) {
                if (uiState.places.isEmpty()) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(CircleShape)
                                    .background(LocaColors.Life360PurpleLight),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LocationOn,
                                    contentDescription = null,
                                    tint = LocaColors.Life360Purple,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = "No saved places yet",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = LocaColors.TextDark
                                )
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Add places like Home, Office, or School to get automated alerts.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = LocaColors.TextDarkSecondary
                            )
                            Spacer(modifier = Modifier.height(20.dp))
                            Button(
                                onClick = { viewModel.setAddPlaceDialogOpen(true) },
                                shape = PillShape,
                                colors = ButtonDefaults.buttonColors(containerColor = LocaColors.Life360Purple)
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Create First Place", color = Color.White, fontWeight = FontWeight.Bold)
                            }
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
                containerColor = LocaColors.ObsidianSurface,
                shape = RoundedCornerShape(24.dp),
                title = { Text("Add Saved Place", color = LocaColors.TextDark, fontWeight = FontWeight.Bold) },
                text = {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = newPlaceName,
                            onValueChange = { newPlaceName = it },
                            label = { Text("Place Name (e.g. Home, Office, Gym)") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedTextField(
                            value = newPlaceAddress,
                            onValueChange = { newPlaceAddress = it },
                            label = { Text("Address or Landmark") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "Geofence Radius: ${newPlaceRadius.toInt()} meters",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                color = LocaColors.TextDark
                            )
                        )
                        Slider(
                            value = newPlaceRadius,
                            onValueChange = { newPlaceRadius = it },
                            valueRange = 50f..500f,
                            steps = 9,
                            colors = SliderDefaults.colors(
                                thumbColor = LocaColors.Life360Purple,
                                activeTrackColor = LocaColors.Life360Purple
                            )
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
                        shape = PillShape,
                        colors = ButtonDefaults.buttonColors(containerColor = LocaColors.Life360Purple)
                    ) {
                        Text("Save Place", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { viewModel.setAddPlaceDialogOpen(false) }) {
                        Text("Cancel", color = LocaColors.TextDarkSecondary)
                    }
                }
            )
        }

        // Edit Place Dialog
        if (uiState.editingPlace != null) {
            AlertDialog(
                onDismissRequest = { viewModel.setEditingPlace(null) },
                containerColor = LocaColors.ObsidianSurface,
                shape = RoundedCornerShape(24.dp),
                title = { Text("Edit Place", color = LocaColors.TextDark, fontWeight = FontWeight.Bold) },
                text = {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = editName,
                            onValueChange = { editName = it },
                            label = { Text("Place Name") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedTextField(
                            value = editAddress,
                            onValueChange = { editAddress = it },
                            label = { Text("Address") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "Geofence Radius: ${editRadius.toInt()} meters",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                color = LocaColors.TextDark
                            )
                        )
                        Slider(
                            value = editRadius,
                            onValueChange = { editRadius = it },
                            valueRange = 50f..500f,
                            steps = 9,
                            colors = SliderDefaults.colors(
                                thumbColor = LocaColors.Life360Purple,
                                activeTrackColor = LocaColors.Life360Purple
                            )
                        )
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
                        shape = PillShape,
                        colors = ButtonDefaults.buttonColors(containerColor = LocaColors.Life360Purple)
                    ) {
                        Text("Save Changes", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { viewModel.setEditingPlace(null) }) {
                        Text("Cancel", color = LocaColors.TextDarkSecondary)
                    }
                }
            )
        }

        // Delete Place Confirmation Dialog
        uiState.deletingPlace?.let { placeToDelete ->
            AlertDialog(
                onDismissRequest = { viewModel.setDeletingPlace(null) },
                containerColor = LocaColors.ObsidianSurface,
                shape = RoundedCornerShape(24.dp),
                title = { Text("Delete Place?", color = LocaColors.TextDark, fontWeight = FontWeight.Bold) },
                text = {
                    Text(
                        text = "Are you sure you want to delete \"${placeToDelete.name}\"? Geofence alerts and arrival notifications for this location will be permanently disabled.",
                        color = LocaColors.TextDarkSecondary,
                        style = MaterialTheme.typography.bodyMedium
                    )
                },
                confirmButton = {
                    Button(
                        onClick = { viewModel.deletePlace(placeToDelete.id) },
                        shape = PillShape,
                        colors = ButtonDefaults.buttonColors(containerColor = LocaColors.EmergencyRed)
                    ) {
                        Text("Delete", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { viewModel.setDeletingPlace(null) }) {
                        Text("Cancel", color = LocaColors.TextDarkSecondary)
                    }
                }
            )
        }

        // Recent Visits & Dwell Durations Dialog
        uiState.selectedPlaceForVisits?.let { placeForVisits ->
            AlertDialog(
                onDismissRequest = { viewModel.selectPlaceForVisits(null) },
                containerColor = LocaColors.ObsidianSurface,
                shape = RoundedCornerShape(24.dp),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(text = "${placeForVisits.icon} ", fontSize = 20.sp)
                        Text(text = "Visits at ${placeForVisits.name}", color = LocaColors.TextDark, fontWeight = FontWeight.Bold)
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
                            color = LocaColors.TextDarkSecondary
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        if (uiState.isLoadingVisits) {
                            Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = LocaColors.Life360Purple, modifier = Modifier.size(28.dp))
                            }
                        } else if (uiState.placeVisits.isEmpty()) {
                            Text(
                                text = "No visits recorded for this place yet. When members enter or leave, their arrival, departure, and dwell time will appear here.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = LocaColors.TextDarkSecondary,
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
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(LocaColors.ObsidianElevated)
                                            .border(1.dp, LocaColors.HairlineSubtle, RoundedCornerShape(12.dp))
                                            .padding(12.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = visit.userName.ifBlank { "Circle Member" },
                                                style = MaterialTheme.typography.titleSmall.copy(
                                                    fontWeight = FontWeight.Bold,
                                                    color = LocaColors.TextDark
                                                )
                                            )
                                            Text(
                                                text = durationText,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (visit.visitStatus == "ACTIVE") LocaColors.SafetyGreen else LocaColors.Life360Purple
                                                )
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
                                            color = LocaColors.TextDarkSecondary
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
                        shape = PillShape,
                        colors = ButtonDefaults.buttonColors(containerColor = LocaColors.Life360Purple)
                    ) {
                        Text("Close", color = Color.White, fontWeight = FontWeight.Bold)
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
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = LocaColors.ObsidianSurface,
        shadowElevation = 2.dp,
        border = androidx.compose.foundation.BorderStroke(1.dp, LocaColors.HairlineSubtle)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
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
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(LocaColors.Life360PurpleLight),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(text = place.icon, fontSize = 22.sp)
                    }

                    Spacer(modifier = Modifier.width(14.dp))

                    Column {
                        Text(
                            text = place.name,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = LocaColors.TextDark,
                                fontSize = 16.sp
                            )
                        )
                        Text(
                            text = place.address,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = LocaColors.TextDarkSecondary,
                                fontSize = 13.sp
                            )
                        )
                        Text(
                            text = "Radius ${place.radiusMeters.toInt()}m · ${if (place.membersInside.isNotEmpty()) "${place.membersInside.joinToString()} inside" else "0 members inside"}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = LocaColors.Life360Purple,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.sp
                            ),
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                }

                Switch(
                    checked = place.geofenceEnabled,
                    onCheckedChange = { onToggle() },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = LocaColors.Life360Purple,
                        uncheckedThumbColor = Color.White,
                        uncheckedTrackColor = LocaColors.HairlineSubtle
                    )
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            HorizontalDivider(color = LocaColors.HairlineSubtle)

            Spacer(modifier = Modifier.height(8.dp))

            // Row of action buttons: Visits, Edit, and Delete
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onVisits) {
                    Icon(
                        imageVector = Icons.Rounded.History,
                        contentDescription = null,
                        tint = LocaColors.Life360Purple,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Visits", color = LocaColors.Life360Purple, fontWeight = FontWeight.SemiBold)
                }

                Spacer(modifier = Modifier.width(6.dp))

                TextButton(onClick = onEdit) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = null,
                        tint = Color(0xFF4B5563),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Edit", color = Color(0xFF4B5563), fontWeight = FontWeight.SemiBold)
                }

                Spacer(modifier = Modifier.width(6.dp))

                TextButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Rounded.Delete,
                        contentDescription = null,
                        tint = LocaColors.EmergencyRed,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Delete", color = LocaColors.EmergencyRed, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
