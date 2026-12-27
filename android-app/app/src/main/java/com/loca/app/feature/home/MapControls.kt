package com.loca.app.feature.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.loca.app.core.design.*

@Composable
fun Life360FloatingIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconTint: Color = LocaColors.TextPrimary,
    size: androidx.compose.ui.unit.Dp = 44.dp,
    iconSize: androidx.compose.ui.unit.Dp = 20.dp
) {
    NeuIconButton(
        icon = icon,
        contentDescription = contentDescription,
        onClick = onClick,
        modifier = modifier,
        size = size,
        iconSize = iconSize,
        iconTint = iconTint
    )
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
            iconTint = LocaColors.VioletBright,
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
    val playSound = rememberInteractionSound()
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
        color = Color(0xF5111115),
        shadowElevation = 14.dp,
        border = BorderStroke(1.dp, LocaColors.Hairline)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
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
                        color = LocaColors.TextPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                )
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Close",
                    tint = LocaColors.TextSecondary,
                    modifier = Modifier
                        .size(16.dp)
                        .clickable { onDismiss() }
                )
            }

            modes.forEach { item ->
                val isSelected = currentMode == item.mode
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isSelected) LocaColors.VioletSoftBg else Color.Transparent)
                        .clickable {
                            playSound()
                            onSelectMode(item.mode)
                            onDismiss()
                        }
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
                            tint = if (isSelected) LocaColors.VioletBright else LocaColors.TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = if (isSelected) LocaColors.TextPrimary else LocaColors.TextSecondary,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                fontSize = 13.sp
                            )
                        )
                    }

                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Selected",
                            tint = LocaColors.VioletBright,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}
