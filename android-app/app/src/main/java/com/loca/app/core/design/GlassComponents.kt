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
 * Reusable Frosted Glass Surface with subtle borders & soft drop shadow
 */
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = GlassCardShape,
    backgroundColor: Color = LocaColors.GlassSurfaceDark,
    borderColor: Color = LocaColors.GlassBorder,
    borderWidth: Dp = 1.dp,
    elevation: Dp = 8.dp,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .shadow(elevation, shape, clip = false)
            .clip(shape)
            .background(backgroundColor)
            .border(borderWidth, borderColor, shape),
        content = content
    )
}

/**
 * Glass Button with hover/press scale animation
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
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(if (isPressed && enabled) 0.96f else 1.0f, label = "button_scale")

    val effectiveContentColor = if (enabled) contentColor else contentColor.copy(alpha = 0.4f)
    val effectiveBorderColor = if (enabled) borderColor else borderColor.copy(alpha = 0.2f)

    GlassSurface(
        modifier = modifier
            .scale(scale)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = rememberRipple(color = Color.White),
                onClick = onClick
            ),
        shape = shape,
        backgroundColor = if (enabled) backgroundColor else backgroundColor.copy(alpha = 0.3f),
        borderColor = effectiveBorderColor
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = effectiveContentColor,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge.copy(
                    color = effectiveContentColor,
                    fontSize = 14.sp
                )
            )
        }
    }
}

/**
 * Primary Accent Button (Electric Blue gradient with subtle border)
 */
@Composable
fun GlassPrimaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    text: String,
    leadingIcon: ImageVector? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(if (isPressed && enabled) 0.96f else 1.0f, label = "primary_btn_scale")

    val baseModifier = if (enabled) {
        modifier
            .scale(scale)
            .shadow(12.dp, PillShape, ambientColor = LocaColors.PrimaryBlueGlow, spotColor = LocaColors.PrimaryBlue)
    } else {
        modifier.scale(scale)
    }

    val buttonBg = if (enabled) {
        Brush.linearGradient(colors = listOf(LocaColors.PrimaryBlue, Color(0xFF1D4ED8)))
    } else {
        Brush.linearGradient(colors = listOf(Color(0xFF334155), Color(0xFF1E293B)))
    }
    val borderColor = if (enabled) Color(0x6693C5FD) else Color(0x33475569)
    val contentColor = if (enabled) Color.White else Color(0x66FFFFFF)

    Box(
        modifier = baseModifier
            .clip(PillShape)
            .background(buttonBg)
            .border(1.dp, borderColor, PillShape)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = rememberRipple(color = Color.White),
                onClick = onClick
            )
            .padding(horizontal = 18.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.titleMedium.copy(
                    color = contentColor,
                    fontSize = 14.sp
                )
            )
        }
    }
}

/**
 * Emergency SOS Button (Vivid Crimson with alert glow)
 */
@Composable
fun GlassEmergencyButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    text: String = "SOS"
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(if (isPressed) 0.94f else 1.0f, label = "sos_scale")

    Box(
        modifier = modifier
            .scale(scale)
            .shadow(16.dp, PillShape, ambientColor = LocaColors.EmergencyRedGlow, spotColor = LocaColors.EmergencyRed)
            .clip(PillShape)
            .background(
                Brush.linearGradient(
                    colors = listOf(LocaColors.EmergencyRed, LocaColors.EmergencyRedDark)
                )
            )
            .border(1.5.dp, Color(0x99FECACA), PillShape)
            .clickable(
                interactionSource = interactionSource,
                indication = rememberRipple(color = Color.White),
                onClick = onClick
            )
            .padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(Color.White)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.titleMedium.copy(
                    color = Color.White,
                    fontSize = 14.sp
                )
            )
        }
    }
}

/**
 * Circular Glass Icon Button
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
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(if (isPressed) 0.92f else 1.0f, label = "icon_btn_scale")

    val bg = if (isActive) Color(0x333B82F6) else LocaColors.GlassSurfaceDark
    val border = if (isActive) LocaColors.PrimaryBlue else LocaColors.GlassBorder

    GlassSurface(
        modifier = modifier
            .size(size)
            .scale(scale)
            .clickable(
                interactionSource = interactionSource,
                indication = rememberRipple(bounded = false, color = Color.White),
                onClick = onClick
            ),
        shape = CircleShape,
        backgroundColor = bg,
        borderColor = border,
        elevation = 8.dp
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier
                .size(iconSize)
                .align(Alignment.Center)
        )
    }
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
