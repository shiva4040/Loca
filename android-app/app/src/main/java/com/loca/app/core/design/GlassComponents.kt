package com.loca.app.core.design

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.ripple.rememberRipple
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Neu-Skeuomorphic Tactile Surface:
 * Features satin convex dome gradient, chamfered light-reflecting bevel,
 * and diffused dual-depth drop shadow.
 */
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = GlassCardShape,
    backgroundColor: Color = LocaColors.GlassSurfaceDark,
    borderColor: Color = LocaColors.GlassBorder,
    borderWidth: Dp = 1.dp,
    elevation: Dp = 6.dp,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .shadow(
                elevation = elevation,
                shape = shape,
                ambientColor = NeuColors.ShadowDarkSoft,
                spotColor = NeuColors.ShadowDark
            )
            .clip(shape)
            .background(neuConvexBrush())
            .border(skeuoBevelBorder(width = borderWidth), shape),
        content = content
    )
}

/**
 * Neu-Skeuomorphic Glass/Ceramic Button:
 * Tactile pill button with convex surface, skeuomorphic upper gloss sheen,
 * and realistic press reaction.
 */
@Composable
fun GlassButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = PillShape,
    backgroundColor: Color = LocaColors.GlassSurfaceDark,
    borderColor: Color = LocaColors.GlassBorderLight,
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

/**
 * Primary Accent Button:
 * Luxurious 3D tactile electric purple button with specular top reflection,
 * subtle chamfer bevel, and rich purple depth drop shadow.
 */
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

/**
 * Emergency SOS Button:
 * 3D convex crimson button with specular reflection, bright alert bevel,
 * and deep red ambient glow shadow.
 */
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

/**
 * Circular Neu-Skeuomorphic Icon Button:
 * Tactile extruded ceramic disc with dual-ring bezel and embossed icon.
 */
@Composable
fun GlassIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 46.dp,
    iconSize: Dp = 20.dp,
    isActive: Boolean = false,
    tint: Color = if (isActive) LocaColors.PrimaryBlue else LocaColors.TextPrimary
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
 * Status Pill Badge (Online, Driving, Emergency, Offline)
 */
@Composable
fun StatusBadge(
    text: String,
    dotColor: Color = LocaColors.SafetyGreen,
    backgroundColor: Color = Color(0x2610B981),
    borderColor: Color = Color(0x4D10B981),
    textColor: Color = LocaColors.SafetyGreenLight,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(PillShape)
            .background(backgroundColor)
            .border(1.dp, borderColor, PillShape)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                color = textColor,
                fontSize = 11.sp
            )
        )
    }
}
