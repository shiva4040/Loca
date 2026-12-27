package com.loca.app.core.design

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Re-engineered dark obsidian tactile primitives (Linear / Arc / Apple style).
 * Replaces legacy light-mode ceramic/skeuomorphic surfaces while keeping the
 * public composable names & signatures intact so existing logic compiles unchanged.
 */
object NeuColors {
    val CanvasBackground = LocaColors.ObsidianBg
    val CanvasBackgroundSubtle = LocaColors.ObsidianVoid

    val SurfaceConvexTop = Color(0xFF15151A)
    val SurfaceConvexBottom = Color(0xFF111115)

    val SurfaceDebossedTop = Color(0xFF0B0B0E)
    val SurfaceDebossedBottom = Color(0xFF101014)

    val ShadowDark = Color(0xAA000000)
    val ShadowDarkSoft = Color(0x66000000)
    val ShadowLight = Color(0x18FFFFFF)

    val BevelLight = Color(0x22FFFFFF)
    val BevelMid = Color(0x18FFFFFF)
    val BevelDark = Color(0x12FFFFFF)

    val PurpleTop = Color(0xFF9366F9)
    val PurpleMid = Color(0xFF8B5CF6)
    val PurpleBottom = Color(0xFF6D28D9)
    val PurpleShadow = Color(0x558B5CF6)

    val RedTop = Color(0xFFF87171)
    val RedMid = Color(0xFFEF4444)
    val RedBottom = Color(0xFFB91C1C)
    val RedShadow = Color(0x66EF4444)

    val GreenTop = Color(0xFF34D399)
    val GreenMid = Color(0xFF10B981)
    val GreenBottom = Color(0xFF059669)

    val AmberTop = Color(0xFFFBBF24)
    val AmberBottom = Color(0xFFD97706)
}

fun skeuoBevelBorder(
    width: Dp = 1.dp,
    lightColor: Color = LocaColors.Hairline,
    darkColor: Color = LocaColors.HairlineSubtle
): BorderStroke {
    return BorderStroke(
        width = width,
        brush = Brush.verticalGradient(listOf(lightColor, darkColor))
    )
}

fun neuConvexBrush(
    topColor: Color = NeuColors.SurfaceConvexTop,
    bottomColor: Color = NeuColors.SurfaceConvexBottom
): Brush {
    return Brush.verticalGradient(colors = listOf(topColor, bottomColor))
}

fun neuDebossedBrush(
    topColor: Color = NeuColors.SurfaceDebossedTop,
    bottomColor: Color = NeuColors.SurfaceDebossedBottom
): Brush {
    return Brush.verticalGradient(colors = listOf(topColor, bottomColor))
}

@Composable
fun NeuCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(20.dp),
    elevation: Dp = 4.dp,
    borderWidth: Dp = 1.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val playSound = rememberInteractionSound()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && onClick != null) 0.98f else 1.0f,
        animationSpec = tween(durationMillis = LocaTransitions.FastMs),
        label = "obsidianCardScale"
    )

    val baseMod = modifier
        .scale(scale)
        .shadow(
            elevation = if (isPressed && onClick != null) 1.dp else elevation,
            shape = shape,
            ambientColor = NeuColors.ShadowDarkSoft,
            spotColor = NeuColors.ShadowDark
        )
        .clip(shape)
        .background(neuConvexBrush())
        .border(skeuoBevelBorder(width = borderWidth), shape)

    val finalMod = if (onClick != null) {
        baseMod.clickable(
            interactionSource = interactionSource,
            indication = null,
            onClick = {
                playSound()
                onClick()
            }
        )
    } else baseMod

    Box(modifier = finalMod, content = content)
}

@Composable
fun NeuWell(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(16.dp),
    borderWidth: Dp = 1.dp,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(neuDebossedBrush())
            .border(BorderStroke(borderWidth, LocaColors.HairlineSubtle), shape),
        content = content
    )
}

@Composable
fun NeuIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    iconSize: Dp = 20.dp,
    iconTint: Color = LocaColors.TextPrimary,
    isActive: Boolean = false,
    elevation: Dp = 4.dp
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val haptic = LocalHapticFeedback.current
    val playSound = rememberInteractionSound()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.92f else 1.0f,
        animationSpec = tween(durationMillis = 120),
        label = "obsidianIconBtnScale"
    )

    val bgBrush = if (isActive) {
        Brush.verticalGradient(listOf(Color(0xFF2E1065), Color(0xFF1E1B4B)))
    } else {
        Brush.verticalGradient(listOf(Color(0xEE18181D), Color(0xEE101014)))
    }

    val currentTint = if (isActive) LocaColors.VioletBright else iconTint
    val borderColor = if (isActive) LocaColors.VioletBorder else LocaColors.Hairline

    Box(
        modifier = modifier
            .size(size)
            .scale(scale)
            .shadow(
                elevation = if (isPressed) 1.dp else elevation,
                shape = CircleShape,
                ambientColor = if (isActive) NeuColors.PurpleShadow else NeuColors.ShadowDarkSoft,
                spotColor = if (isActive) NeuColors.PurpleShadow else NeuColors.ShadowDark
            )
            .clip(CircleShape)
            .background(bgBrush)
            .border(BorderStroke(1.dp, borderColor), CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    playSound()
                    onClick()
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = currentTint,
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
fun NeuButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    trailingIcon: ImageVector? = null,
    isPrimary: Boolean = true,
    isEmergency: Boolean = false,
    enabled: Boolean = true,
    shape: Shape = PillShape,
    elevation: Dp = 4.dp
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val haptic = LocalHapticFeedback.current
    val playSound = rememberInteractionSound()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) 0.96f else 1.0f,
        animationSpec = tween(durationMillis = 120),
        label = "obsidianBtnScale"
    )

    val (bgBrush, shadowColor, borderColor, textColor) = when {
        !enabled -> Quad(
            Brush.verticalGradient(listOf(Color(0xFF1A1A20), Color(0xFF141418))),
            Color.Transparent,
            Color(0x14FFFFFF),
            LocaColors.TextTertiary
        )
        isEmergency -> Quad(
            Brush.verticalGradient(listOf(NeuColors.RedTop, NeuColors.RedMid, NeuColors.RedBottom)),
            NeuColors.RedShadow,
            Color(0x66FCA5A5),
            Color.White
        )
        isPrimary -> Quad(
            Brush.verticalGradient(listOf(NeuColors.PurpleTop, NeuColors.PurpleMid, NeuColors.PurpleBottom)),
            NeuColors.PurpleShadow,
            Color(0x80C4B5FD),
            Color.White
        )
        else -> Quad(
            Brush.verticalGradient(listOf(Color(0xFF1C1C22), Color(0xFF15151A))),
            NeuColors.ShadowDarkSoft,
            LocaColors.Hairline,
            LocaColors.TextPrimary
        )
    }

    Box(
        modifier = modifier
            .scale(scale)
            .shadow(
                elevation = if (isPressed && enabled) 1.dp else elevation,
                shape = shape,
                ambientColor = shadowColor,
                spotColor = shadowColor
            )
            .clip(shape)
            .background(bgBrush)
            .border(BorderStroke(1.dp, borderColor), shape)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    playSound()
                    onClick()
                }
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
                    tint = textColor,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
            }

            Text(
                text = text,
                style = MaterialTheme.typography.titleMedium.copy(
                    color = textColor,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp
                )
            )

            if (trailingIcon != null) {
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = trailingIcon,
                    contentDescription = null,
                    tint = textColor,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun NeuPill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    iconColor: Color = LocaColors.VioletBright,
    trailingIcon: ImageVector? = null,
    trailingColor: Color = LocaColors.TextSecondary,
    dotColor: Color? = null,
    elevation: Dp = 6.dp
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val haptic = LocalHapticFeedback.current
    val playSound = rememberInteractionSound()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.95f else 1.0f,
        animationSpec = tween(durationMillis = 120),
        label = "obsidianPillScale"
    )

    Box(
        modifier = modifier
            .scale(scale)
            .shadow(
                elevation = if (isPressed) 2.dp else elevation,
                shape = PillShape,
                ambientColor = NeuColors.ShadowDarkSoft,
                spotColor = NeuColors.ShadowDark
            )
            .clip(PillShape)
            .background(Color(0xEB111115))
            .border(BorderStroke(1.dp, LocaColors.Hairline), PillShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    playSound()
                    onClick()
                }
            )
            .padding(horizontal = 14.dp, vertical = 9.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            if (dotColor != null) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
            }

            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = text,
                    tint = iconColor,
                    modifier = Modifier.size(17.dp)
                )
            }

            Text(
                text = text,
                style = MaterialTheme.typography.titleMedium.copy(
                    color = LocaColors.TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp
                )
            )

            if (trailingIcon != null) {
                Icon(
                    imageVector = trailingIcon,
                    contentDescription = null,
                    tint = trailingColor,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
fun NeuSosButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 104.dp
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val haptic = LocalHapticFeedback.current
    val playSound = rememberInteractionSound()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.91f else 1.0f,
        animationSpec = tween(durationMillis = 120),
        label = "sosScale"
    )

    Box(
        modifier = modifier
            .size(size)
            .scale(scale)
            .shadow(
                elevation = if (isPressed) 4.dp else 18.dp,
                shape = CircleShape,
                ambientColor = NeuColors.RedShadow,
                spotColor = Color(0xAAEF4444)
            )
            .clip(CircleShape)
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0x55EF4444), Color(0x22EF4444), Color(0xFF141418))
                )
            )
            .border(BorderStroke(1.5.dp, Color(0x88EF4444)), CircleShape)
            .padding(8.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color(0xFFF87171), Color(0xFFEF4444), Color(0xFF991B1B))
                    )
                )
                .border(BorderStroke(1.dp, Color(0x99FECACA)), CircleShape)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        playSound()
                        onClick()
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "SOS",
                    style = MaterialTheme.typography.titleLarge.copy(
                        color = Color.White,
                        fontWeight = FontWeight.Black,
                        fontSize = 22.sp,
                        letterSpacing = 1.2.sp
                    )
                )
                Text(
                    text = "HOLD",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = Color(0xFFFECACA),
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.sp,
                        letterSpacing = 1.sp
                    )
                )
            }
        }
    }
}

@Composable
fun NeuSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val haptic = LocalHapticFeedback.current
    val playSound = rememberInteractionSound()
    val trackWidth = 48.dp
    val trackHeight = 28.dp
    val thumbSize = 22.dp

    val trackColor by animateColorAsState(
        targetValue = if (checked) LocaColors.VioletCore else Color(0xFF27272A),
        animationSpec = tween(durationMillis = LocaTransitions.FastMs),
        label = "switchTrackColor"
    )
    val borderColor by animateColorAsState(
        targetValue = if (checked) LocaColors.VioletBright.copy(alpha = 0.7f) else LocaColors.Hairline,
        animationSpec = tween(durationMillis = LocaTransitions.FastMs),
        label = "switchBorderColor"
    )
    val thumbOffset by animateFloatAsState(
        targetValue = if (checked) 20f else 0f,
        animationSpec = tween(durationMillis = LocaTransitions.FastMs),
        label = "switchThumbOffset"
    )

    Box(
        modifier = modifier
            .size(width = trackWidth, height = trackHeight)
            .clip(PillShape)
            .background(trackColor)
            .border(BorderStroke(1.dp, borderColor), PillShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    playSound()
                    onCheckedChange(!checked)
                }
            )
            .padding(3.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset.dp)
                .size(thumbSize)
                .shadow(2.dp, CircleShape)
                .clip(CircleShape)
                .background(if (checked) Color.White else Color(0xFFD4D4D8))
        )
    }
}

data class NeuPillStyle(
    val bg: Brush,
    val border: BorderStroke,
    val shadow: Color,
    val contentColor: Color
)

data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
