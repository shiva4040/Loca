package com.loca.app.core.design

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
import androidx.compose.material.ripple.rememberRipple
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Neu-Skeuomorphic Color Palette
 * Designed for soft tactile extruded surfaces, light specular reflections,
 * and realistic physical material depth.
 */
object NeuColors {
    // Alabaster/Ceramic Canvas that allows bright white specular highlights to gleam
    val CanvasBackground = Color(0xFFEFF3F8)
    val CanvasBackgroundSubtle = Color(0xFFF4F7FB)

    // Extruded Convex Ceramic Tile
    val SurfaceConvexTop = Color(0xFFFFFFFF)
    val SurfaceConvexBottom = Color(0xFFE9EEF5)

    // Recessed / Debossed Inset Well
    val SurfaceDebossedTop = Color(0xFFDDE4EE)
    val SurfaceDebossedBottom = Color(0xFFF1F5F9)

    // Shadows & Specular Bevels
    val ShadowDark = Color(0x3564748B)
    val ShadowDarkSoft = Color(0x2264748B)
    val ShadowLight = Color(0xFFFFFFFF)

    val BevelLight = Color(0xEEFFFFFF)
    val BevelMid = Color(0x55E2E8F0)
    val BevelDark = Color(0x3594A3B8)

    // Tactile Skeuomorphic Button Colors
    val PurpleTop = Color(0xFF8252FE)
    val PurpleMid = Color(0xFF6B38FB)
    val PurpleBottom = Color(0xFF501CDE)
    val PurpleShadow = Color(0x556B38FB)

    val RedTop = Color(0xFFFF4D4D)
    val RedMid = Color(0xFFEF4444)
    val RedBottom = Color(0xFFB91C1C)
    val RedShadow = Color(0x66EF4444)

    val GreenTop = Color(0xFF34D399)
    val GreenMid = Color(0xFF10B981)
    val GreenBottom = Color(0xFF047857)

    val AmberTop = Color(0xFFFBBF24)
    val AmberBottom = Color(0xFFD97706)
}

/**
 * Skeuomorphic Chamfer Border:
 * Simulates a physical 3D beveled edge that catches light at top-left
 * and dips into ambient shadow at bottom-right.
 */
fun skeuoBevelBorder(
    width: Dp = 1.2.dp,
    lightColor: Color = NeuColors.BevelLight,
    darkColor: Color = NeuColors.BevelDark
): BorderStroke {
    return BorderStroke(
        width = width,
        brush = Brush.linearGradient(
            colors = listOf(lightColor, lightColor.copy(alpha = 0.5f), darkColor.copy(alpha = 0.1f), darkColor),
            start = Offset(0f, 0f),
            end = Offset.Infinite
        )
    )
}

/**
 * Convex Surface Gradient:
 * Mimics a softly domed, extruded ceramic or high-gloss polymer surface.
 */
fun neuConvexBrush(
    topColor: Color = NeuColors.SurfaceConvexTop,
    bottomColor: Color = NeuColors.SurfaceConvexBottom
): Brush {
    return Brush.verticalGradient(
        colors = listOf(topColor, bottomColor)
    )
}

/**
 * Debossed Inset Well Gradient:
 * Mimics a carved or pressed physical well (search bars, inset tracks).
 */
fun neuDebossedBrush(
    topColor: Color = NeuColors.SurfaceDebossedTop,
    bottomColor: Color = NeuColors.SurfaceDebossedBottom
): Brush {
    return Brush.verticalGradient(
        colors = listOf(topColor, bottomColor)
    )
}

/**
 * Tactile Neu-Skeuomorphic Card:
 * Features dual shadow depth, chamfered light-catching rim, and satin convex dome.
 */
@Composable
fun NeuCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(20.dp),
    elevation: Dp = 6.dp,
    borderWidth: Dp = 1.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && onClick != null) 0.98f else 1.0f,
        animationSpec = tween(durationMillis = 100),
        label = "neuCardScale"
    )

    val currentElevation = if (isPressed && onClick != null) (elevation / 2) else elevation

    val cardModifier = if (onClick != null) {
        modifier
            .scale(scale)
            .shadow(
                elevation = currentElevation,
                shape = shape,
                ambientColor = NeuColors.ShadowDarkSoft,
                spotColor = NeuColors.ShadowDark
            )
            .clip(shape)
            .background(neuConvexBrush())
            .border(skeuoBevelBorder(width = borderWidth), shape)
            .clickable(
                interactionSource = interactionSource,
                indication = rememberRipple(color = Color(0x1A6B38FB)),
                onClick = onClick
            )
    } else {
        modifier
            .shadow(
                elevation = elevation,
                shape = shape,
                ambientColor = NeuColors.ShadowDarkSoft,
                spotColor = NeuColors.ShadowDark
            )
            .clip(shape)
            .background(neuConvexBrush())
            .border(skeuoBevelBorder(width = borderWidth), shape)
    }

    Box(
        modifier = cardModifier,
        content = content
    )
}

/**
 * Inset / Debossed Well:
 * Sunken container for search fields, category pills background, and sensor chips.
 */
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
            .border(
                BorderStroke(
                    width = borderWidth,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color(0x3564748B),
                            Color(0x1564748B),
                            Color(0xAAFFFFFF)
                        ),
                        start = Offset(0f, 0f),
                        end = Offset.Infinite
                    )
                ),
                shape = shape
            ),
        content = content
    )
}

/**
 * Tactile Floating Icon Button:
 * Extruded ceramic circular disc with chamfered rim, soft shadow,
 * and tactile push reaction.
 */
@Composable
fun NeuIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    iconSize: Dp = 20.dp,
    iconTint: Color = LocaColors.TextDark,
    isActive: Boolean = false,
    elevation: Dp = 5.dp
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.92f else 1.0f,
        animationSpec = tween(durationMillis = 80),
        label = "neuIconBtnScale"
    )

    val bgBrush = if (isActive) {
        Brush.verticalGradient(listOf(Color(0xFFEDE9FE), Color(0xFFDDD6FE)))
    } else {
        neuConvexBrush()
    }

    val currentTint = if (isActive) LocaColors.Life360Purple else iconTint

    Box(
        modifier = modifier
            .size(size)
            .scale(scale)
            .shadow(
                elevation = if (isPressed) 2.dp else elevation,
                shape = CircleShape,
                ambientColor = NeuColors.ShadowDarkSoft,
                spotColor = NeuColors.ShadowDark
            )
            .clip(CircleShape)
            .background(bgBrush)
            .border(
                skeuoBevelBorder(
                    width = 1.2.dp,
                    lightColor = if (isActive) Color(0xCC6B38FB) else NeuColors.BevelLight,
                    darkColor = if (isActive) Color(0x336B38FB) else NeuColors.BevelDark
                ),
                CircleShape
            )
            .clickable(
                interactionSource = interactionSource,
                indication = rememberRipple(bounded = false, color = LocaColors.Life360Purple),
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        // Skeuomorphic subtle top gloss sheen
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.48f)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0x33FFFFFF), Color.Transparent)
                    )
                )
        )

        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = currentTint,
            modifier = Modifier.size(iconSize)
        )
    }
}

/**
 * Tactile Skeuomorphic Button (Primary Purple / Emergency Red / Ceramic White):
 * Features physical 3D dome, specular top highlight reflection curve,
 * chamfered bevel, and colored depth drop shadow.
 */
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
    elevation: Dp = 6.dp
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) 0.95f else 1.0f,
        animationSpec = tween(durationMillis = 80),
        label = "neuBtnScale"
    )

    val currentElevation = if (isPressed && enabled) 2.dp else elevation

    val (bgBrush, shadowColor, borderColor, textColor) = when {
        !enabled -> Quad(
            Brush.verticalGradient(listOf(Color(0xFFE2E8F0), Color(0xFFCBD5E1))),
            Color(0x15000000),
            Color(0xFFCBD5E1),
            Color(0xFF94A3B8)
        )
        isEmergency -> Quad(
            Brush.verticalGradient(listOf(NeuColors.RedTop, NeuColors.RedMid, NeuColors.RedBottom)),
            NeuColors.RedShadow,
            Color(0x99FECACA),
            Color.White
        )
        isPrimary -> Quad(
            Brush.verticalGradient(listOf(NeuColors.PurpleTop, NeuColors.PurpleMid, NeuColors.PurpleBottom)),
            NeuColors.PurpleShadow,
            Color(0x99DDD6FE),
            Color.White
        )
        else -> Quad(
            neuConvexBrush(),
            NeuColors.ShadowDark,
            NeuColors.BevelLight,
            LocaColors.TextDark
        )
    }

    Box(
        modifier = modifier
            .scale(scale)
            .shadow(
                elevation = currentElevation,
                shape = shape,
                ambientColor = shadowColor,
                spotColor = shadowColor
            )
            .clip(shape)
            .background(bgBrush)
            .border(
                BorderStroke(
                    width = 1.2.dp,
                    brush = Brush.linearGradient(
                        colors = listOf(borderColor, borderColor.copy(alpha = 0.4f), Color(0x33000000)),
                        start = Offset(0f, 0f),
                        end = Offset.Infinite
                    )
                ),
                shape = shape
            )
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = rememberRipple(color = Color.White),
                onClick = onClick
            )
            .padding(horizontal = 18.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        // Skeuomorphic Top Half Specular Gloss Highlight
        Box(
            modifier = Modifier
                .matchParentSize()
                .drawBehind {
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(Color(0x40FFFFFF), Color(0x05FFFFFF), Color.Transparent),
                            startY = 0f,
                            endY = size.height * 0.55f
                        ),
                        size = Size(size.width, size.height * 0.55f)
                    )
                }
        )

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
                    fontWeight = FontWeight.Bold,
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

/**
 * Tactile Neumorphic Pill (for Circle Selector, filters, and Quick Actions)
 */
@Composable
fun NeuPill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    iconColor: Color = LocaColors.Life360Purple,
    trailingIcon: ImageVector? = null,
    trailingColor: Color = Color(0xFF71717A),
    dotColor: Color? = null,
    elevation: Dp = 4.dp
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.94f else 1.0f,
        animationSpec = tween(durationMillis = 80),
        label = "neuPillScale"
    )

    Box(
        modifier = modifier
            .scale(scale)
            .shadow(
                elevation = if (isPressed) 1.dp else elevation,
                shape = PillShape,
                ambientColor = NeuColors.ShadowDarkSoft,
                spotColor = NeuColors.ShadowDark
            )
            .clip(PillShape)
            .background(neuConvexBrush())
            .border(skeuoBevelBorder(width = 1.dp), PillShape)
            .clickable(
                interactionSource = interactionSource,
                indication = rememberRipple(color = LocaColors.Life360Purple),
                onClick = onClick
            )
            .padding(horizontal = 14.dp, vertical = 9.dp)
    ) {
        // Specular top gloss
        Box(
            modifier = Modifier
                .matchParentSize()
                .drawBehind {
                    drawRect(
                        brush = Brush.verticalGradient(
                            listOf(Color(0x35FFFFFF), Color.Transparent),
                            startY = 0f,
                            endY = size.height * 0.5f
                        ),
                        size = Size(size.width, size.height * 0.5f)
                    )
                }
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            if (dotColor != null) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .shadow(2.dp, CircleShape, ambientColor = dotColor, spotColor = dotColor)
                        .clip(CircleShape)
                        .background(dotColor)
                )
            }

            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = text,
                    tint = iconColor,
                    modifier = Modifier.size(18.dp)
                )
            }

            Text(
                text = text,
                style = MaterialTheme.typography.titleMedium.copy(
                    color = LocaColors.TextDark,
                    fontWeight = FontWeight.Bold,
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

/**
 * Skeuomorphic Emergency SOS Button:
 * Tactile concave/convex red acrylic dome with concentric metallic collar,
 * specular curved highlight, and radiant warning pulse depth.
 */
@Composable
fun NeuSosButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 100.dp
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.90f else 1.0f,
        animationSpec = tween(durationMillis = 80),
        label = "sosScale"
    )

    Box(
        modifier = modifier
            .size(size)
            .scale(scale)
            // Outer collar bevel
            .shadow(
                elevation = if (isPressed) 4.dp else 14.dp,
                shape = CircleShape,
                ambientColor = NeuColors.RedShadow,
                spotColor = Color(0x99EF4444)
            )
            .clip(CircleShape)
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFFE2E8F0), Color(0xFFCBD5E1), Color(0xFF94A3B8))
                )
            )
            .border(
                BorderStroke(
                    width = 2.dp,
                    brush = Brush.linearGradient(
                        listOf(Color.White, Color(0xFF64748B))
                    )
                ),
                CircleShape
            )
            .padding(6.dp),
        contentAlignment = Alignment.Center
    ) {
        // Inner red acrylic dome
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            Color(0xFFFF6B6B),
                            Color(0xFFEF4444),
                            Color(0xFFDC2626),
                            Color(0xFF991B1B)
                        ),
                        center = Offset(Float.POSITIVE_INFINITY, 0f)
                    )
                )
                .border(
                    BorderStroke(
                        width = 1.5.dp,
                        brush = Brush.verticalGradient(
                            listOf(Color(0x99FFFFFF), Color(0x40000000))
                        )
                    ),
                    CircleShape
                )
                .clickable(
                    interactionSource = interactionSource,
                    indication = rememberRipple(color = Color.White),
                    onClick = onClick
                ),
            contentAlignment = Alignment.Center
        ) {
            // Specular light crescent reflection on upper dome
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.75f)
                    .fillMaxHeight(0.38f)
                    .align(Alignment.TopCenter)
                    .padding(top = 4.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0x88FFFFFF), Color(0x10FFFFFF), Color.Transparent)
                        )
                    )
            )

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
                        letterSpacing = 1.sp
                    )
                )
                Text(
                    text = "HOLD",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = Color(0xFFFFD1D1),
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.sp
                    )
                )
            }
        }
    }
}

/**
 * Skeuomorphic Tactile Toggle Switch:
 * Recessed debossed track with a physical 3D sliding knob that has a tactile shine.
 */
@Composable
fun NeuSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val trackWidth = 50.dp
    val trackHeight = 28.dp
    val thumbSize = 22.dp

    val trackBrush = if (checked) {
        Brush.verticalGradient(listOf(Color(0xFF6B38FB), Color(0xFF4C1D95)))
    } else {
        neuDebossedBrush()
    }

    val thumbOffset by animateFloatAsState(
        targetValue = if (checked) 22f else 0f,
        animationSpec = tween(durationMillis = 150),
        label = "switchThumb"
    )

    Box(
        modifier = modifier
            .size(width = trackWidth, height = trackHeight)
            .clip(PillShape)
            .background(trackBrush)
            .border(
                BorderStroke(
                    1.dp,
                    if (checked) Color(0x66DDD6FE) else Color(0x3564748B)
                ),
                PillShape
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = { onCheckedChange(!checked) }
            )
            .padding(3.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset.dp)
                .size(thumbSize)
                .shadow(3.dp, CircleShape, ambientColor = Color(0x40000000), spotColor = Color(0x40000000))
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFFFFFFFF), Color(0xFFF1F5F9), Color(0xFFE2E8F0))
                    )
                )
                .border(
                    BorderStroke(0.8.dp, Color(0x88FFFFFF)),
                    CircleShape
                )
        )
    }
}

/**
 * Style container for tactile category pills
 */
data class NeuPillStyle(
    val bg: Brush,
    val border: BorderStroke,
    val shadow: Color,
    val contentColor: Color
)

/**
 * Helper container tuple
 */
data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
