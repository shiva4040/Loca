package com.loca.app.core.design

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Obsidian Glass Surface (dark, crisp hairline border, minimal depth)
 */
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = GlassCardShape,
    backgroundColor: Color = LocaColors.GlassSurfaceCard,
    borderColor: Color = LocaColors.Hairline,
    borderWidth: Dp = 1.dp,
    elevation: Dp = 6.dp,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .shadow(
                elevation = elevation,
                shape = shape,
                ambientColor = Color(0x88000000),
                spotColor = Color(0x99000000)
            )
            .clip(shape)
            .background(backgroundColor)
            .border(BorderStroke(borderWidth, borderColor), shape),
        content = content
    )
}

@Composable
fun GlassButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = PillShape,
    backgroundColor: Color = LocaColors.ObsidianElevated,
    borderColor: Color = LocaColors.Hairline,
    contentColor: Color = LocaColors.TextPrimary,
    leadingIcon: ImageVector? = null,
    text: String
) {
    NeuButton(
        text = text,
        onClick = onClick,
        modifier = modifier,
        leadingIcon = leadingIcon,
        isPrimary = false,
        enabled = enabled,
        shape = shape
    )
}

@Composable
fun GlassPrimaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    text: String,
    leadingIcon: ImageVector? = null
) {
    NeuButton(
        text = text,
        onClick = onClick,
        modifier = modifier,
        leadingIcon = leadingIcon,
        isPrimary = true,
        enabled = enabled
    )
}

@Composable
fun GlassEmergencyButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    text: String = "SOS"
) {
    NeuButton(
        text = text,
        onClick = onClick,
        modifier = modifier,
        isEmergency = true
    )
}

@Composable
fun GlassIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 46.dp,
    iconSize: Dp = 20.dp,
    isActive: Boolean = false,
    tint: Color = if (isActive) LocaColors.VioletBright else LocaColors.TextPrimary
) {
    NeuIconButton(
        icon = icon,
        contentDescription = contentDescription,
        onClick = onClick,
        modifier = modifier,
        size = size,
        iconSize = iconSize,
        iconTint = tint,
        isActive = isActive
    )
}

/**
 * Minimal Status Pill Badge (Online, Driving, Emergency, Offline)
 */
@Composable
fun StatusBadge(
    text: String,
    dotColor: Color = LocaColors.SafetyGreen,
    backgroundColor: Color = dotColor.copy(alpha = 0.14f),
    borderColor: Color = dotColor.copy(alpha = 0.35f),
    textColor: Color = dotColor,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(PillShape)
            .background(backgroundColor)
            .border(1.dp, borderColor, PillShape)
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                color = textColor,
                fontSize = 11.sp
            )
        )
    }
}
