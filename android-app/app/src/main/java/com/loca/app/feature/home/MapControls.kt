package com.loca.app.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.loca.app.core.design.*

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
        GlassIconButton(
            icon = Icons.Rounded.MyLocation,
            contentDescription = "My Location",
            onClick = onMyLocationClick
        )

        GlassIconButton(
            icon = Icons.Rounded.ZoomOutMap,
            contentDescription = "Show All Members",
            onClick = onShowAllMembersClick
        )

        GlassIconButton(
            icon = Icons.Rounded.Layers,
            contentDescription = "Map Layers",
            onClick = onLayersClick
        )

        GlassIconButton(
            icon = Icons.Rounded.Add,
            contentDescription = "Zoom In",
            onClick = onZoomIn
        )

        GlassIconButton(
            icon = Icons.Rounded.Remove,
            contentDescription = "Zoom Out",
            onClick = onZoomOut
        )
    }
}

private data class MapModeOption(
    val mode: LocaMapMode,
    val title: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector
)

@Composable
fun MapModeSelector(
    currentMode: LocaMapMode,
    onSelectMode: (LocaMapMode) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val modes = listOf(
        MapModeOption(LocaMapMode.NORMAL, "Normal", Icons.Rounded.Map),
        MapModeOption(LocaMapMode.SATELLITE, "Satellite", Icons.Rounded.Satellite),
        MapModeOption(LocaMapMode.TERRAIN, "Terrain", Icons.Rounded.Terrain),
        MapModeOption(LocaMapMode.HYBRID, "Hybrid", Icons.Rounded.Layers),
        MapModeOption(LocaMapMode.STREET_VIEW, "Street View", Icons.Rounded.Streetview)
    )

    GlassSurface(
        modifier = modifier.width(210.dp),
        shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp),
        backgroundColor = LocaColors.GlassSurfaceDark,
        borderColor = LocaColors.GlassBorderLight,
        elevation = 8.dp
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "MAP TYPE",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                        letterSpacing = 1.sp
                    ),
                    color = LocaColors.TextTertiary
                )
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Close",
                    tint = LocaColors.TextSecondary,
                    modifier = Modifier
                        .size(16.dp)
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                        .clickable(onClick = onDismiss)
                )
            }

            Spacer(modifier = Modifier.height(2.dp))

            // Mode Items
            modes.forEach { item ->
                val isSelected = item.mode == currentMode
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                        .background(
                            if (isSelected) Color(0x2E3B82F6) else Color.Transparent
                        )
                        .then(
                            if (isSelected) {
                                Modifier.border(
                                    1.dp,
                                    Color(0x553B82F6),
                                    androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
                                )
                            } else Modifier
                        )
                        .clickable { onSelectMode(item.mode) }
                        .padding(horizontal = 10.dp, vertical = 9.dp),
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
                            tint = if (isSelected) LocaColors.PrimaryBlue else LocaColors.TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = if (isSelected) androidx.compose.ui.text.font.FontWeight.SemiBold else androidx.compose.ui.text.font.FontWeight.Normal
                            ),
                            color = if (isSelected) Color.White else LocaColors.TextPrimary
                        )
                    }

                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Selected",
                            tint = LocaColors.PrimaryBlue,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}
