package com.loca.app.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.loca.app.core.design.*

@Composable
fun Life360FloatingIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconTint: Color = Color(0xFF18181B),
    size: androidx.compose.ui.unit.Dp = 44.dp,
    iconSize: androidx.compose.ui.unit.Dp = 20.dp
) {
    Box(
        modifier = modifier
            .size(size)
            .shadow(4.dp, CircleShape, ambientColor = Color(0x20000000), spotColor = Color(0x25000000))
            .clip(CircleShape)
            .background(Color.White)
            .border(0.8.dp, Color(0xFFE5E7EB), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = iconTint,
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
fun MapControls(
    onMyLocationClick: () -> Unit,
    onShowAllMembersClick: () -> Unit,
    onLayersClick: () -> Unit,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.End
    ) {
        Life360FloatingIconButton(
            icon = Icons.Rounded.MyLocation,
            contentDescription = "My Location",
            iconTint = LocaColors.Life360Purple,
            onClick = onMyLocationClick
        )

        Life360FloatingIconButton(
            icon = Icons.Rounded.ZoomOutMap,
            contentDescription = "Show All Members",
            onClick = onShowAllMembersClick
        )

        Life360FloatingIconButton(
            icon = Icons.Rounded.Layers,
            contentDescription = "Map Layers",
            onClick = onLayersClick
        )

        Life360FloatingIconButton(
            icon = Icons.Rounded.Add,
            contentDescription = "Zoom In",
            onClick = onZoomIn
        )

        Life360FloatingIconButton(
            icon = Icons.Rounded.Remove,
            contentDescription = "Zoom Out",
            onClick = onZoomOut
        )
    }
}

private data class MapModeOption(
    val mode: LocaMapMode,
    val title: String,
    val icon: ImageVector
)

@Composable
fun MapModeSelector(
    currentMode: LocaMapMode,
    onSelectMode: (LocaMapMode) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val modes = listOf(
        MapModeOption(LocaMapMode.NORMAL, "Default", Icons.Rounded.Map),
        MapModeOption(LocaMapMode.SATELLITE, "Satellite", Icons.Rounded.Satellite),
        MapModeOption(LocaMapMode.TERRAIN, "Terrain", Icons.Rounded.Terrain),
        MapModeOption(LocaMapMode.HYBRID, "Hybrid", Icons.Rounded.Layers),
        MapModeOption(LocaMapMode.STREET_VIEW, "Street View", Icons.Rounded.Streetview)
    )

    Surface(
        modifier = modifier.width(220.dp),
        shape = RoundedCornerShape(20.dp),
        color = Color.White,
        shadowElevation = 8.dp,
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE5E7EB))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Map Style",
                    style = MaterialTheme.typography.titleSmall.copy(
                        color = LocaColors.TextDark,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                    )
                )
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Close",
                    tint = Color(0xFF71717A),
                    modifier = Modifier
                        .size(16.dp)
                        .clickable { onDismiss() }
                )
            }

            // Mode items
            modes.forEach { item ->
                val isSelected = currentMode == item.mode
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isSelected) Color(0xFFF5F3FF) else Color.Transparent)
                        .clickable {
                            onSelectMode(item.mode)
                            onDismiss()
                        }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = item.title,
                            tint = if (isSelected) LocaColors.Life360Purple else Color(0xFF6B7280),
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = if (isSelected) LocaColors.Life360Purple else LocaColors.TextDark,
                                fontWeight = if (isSelected) androidx.compose.ui.text.font.FontWeight.Bold else androidx.compose.ui.text.font.FontWeight.Medium,
                                fontSize = 13.sp
                            )
                        )
                    }

                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Selected",
                            tint = LocaColors.Life360Purple,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}
