package com.loca.app.core.design

import android.view.SoundEffectConstants
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Unified native Jetpack Compose motion & visual kit implementing the design
 * language of the 10 requested UI systems on Android without web dependencies:
 * - HorizonX: [HorizonShaderBackground]
 * - Libraries.dev: [BorderBeamContainer], [ThinkingOrbIndicator]
 * - affectUI: [AgentStatusPill]
 * - Bencho & Kobra: [LocaSoundController], [LocalLocaSound], [LocaMotionDefaults]
 * - beUI: [BeCard]
 * - Transitions.dev: [LocaTransitions]
 * - Arc UI: [ArcHoloCard], [ArcStatBlock]
 * - BoardUI: [BoardSectionHeader], [BoardMetricTile]
 * - Evil Charts: [EvilAreaSparkline], [EvilBarChart]
 */

// ---------------------------------------------------------------------------
// Transitions.dev & Kobra — Unified timing specs (150–300ms, never sluggish)
// ---------------------------------------------------------------------------
object LocaTransitions {
    const val FastMs = 150
    const val NormalMs = 220
    const val MediumMs = 280
    val Easing = FastOutSlowInEasing
    fun <T> snappy() = tween<T>(durationMillis = FastMs, easing = Easing)
    fun <T> smooth() = tween<T>(durationMillis = NormalMs, easing = Easing)
    fun <T> modal() = tween<T>(durationMillis = MediumMs, easing = Easing)
}

object LocaMotionDefaults {
    fun pressSpring() = spring<Float>(
        dampingRatio = Spring.DampingRatioMediumBouncy,
        stiffness = Spring.StiffnessMediumLow
    )
}

// ---------------------------------------------------------------------------
// Bencho & Kobra — Interaction sound toggle (MUTED by default, never autoplay)
// ---------------------------------------------------------------------------
class LocaSoundController(
    val enabled: Boolean,
    val onToggle: () -> Unit
)

val LocalLocaSound = compositionLocalOf {
    LocaSoundController(enabled = false, onToggle = {})
}

@Composable
fun rememberInteractionSound(): () -> Unit {
    val controller = LocalLocaSound.current
    val view = LocalView.current
    return remember(controller.enabled, view) {
        {
            if (controller.enabled) {
                view.playSoundEffect(SoundEffectConstants.CLICK)
            }
        }
    }
}

// ---------------------------------------------------------------------------
// HorizonX — Ambient animated shader/mesh backdrop (hero & auth ONLY)
// ---------------------------------------------------------------------------
@Composable
fun HorizonShaderBackground(
    modifier: Modifier = Modifier,
    primaryGlow: Color = LocaColors.VioletCore,
    secondaryGlow: Color = Color(0xFF4F46E5),
    baseColor: Color = LocaColors.ObsidianBg
) {
    val infinite = rememberInfiniteTransition(label = "horizonShader")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shaderPhase"
    )

    Canvas(modifier = modifier.fillMaxSize()) {
        drawRect(color = baseColor)

        val w = size.width
        val h = size.height

        // Subtle animated violet orb top-left/center
        val cx1 = w * (0.35f + 0.14f * cos(phase))
        val cy1 = h * (0.18f + 0.08f * sin(phase))
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(primaryGlow.copy(alpha = 0.24f), Color.Transparent),
                center = Offset(cx1, cy1),
                radius = w * 0.85f
            ),
            radius = w * 0.85f,
            center = Offset(cx1, cy1)
        )

        // Subtle indigo counterweight orb bottom-right
        val cx2 = w * (0.78f - 0.12f * sin(phase))
        val cy2 = h * (0.68f + 0.10f * cos(phase))
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(secondaryGlow.copy(alpha = 0.16f), Color.Transparent),
                center = Offset(cx2, cy2),
                radius = w * 0.72f
            ),
            radius = w * 0.72f,
            center = Offset(cx2, cy2)
        )

        // Ultra-subtle architectural grid overlay
        val step = 48.dp.toPx()
        val gridColor = Color.White.copy(alpha = 0.025f)
        var x = 0f
        while (x < w) {
            drawLine(gridColor, Offset(x, 0f), Offset(x, h), strokeWidth = 1f)
            x += step
        }
        var y = 0f
        while (y < h) {
            drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 1f)
            y += step
        }
    }
}

// ---------------------------------------------------------------------------
// Libraries.dev — Travelling Border Beam & 9-Dot Thinking Orb
// ---------------------------------------------------------------------------
@Composable
fun BorderBeamContainer(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 22.dp,
    beamColor: Color = LocaColors.VioletBright,
    secondaryColor: Color = LocaColors.VioletCore,
    backgroundColor: Color = LocaColors.ObsidianSurface,
    active: Boolean = true,
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val infinite = rememberInfiniteTransition(label = "borderBeam")
    val angle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "beamAngle"
    )

    Box(
        modifier = modifier
            .clip(shape)
            .background(backgroundColor)
            .drawWithContent {
                drawContent()
                val strokePx = 1.2.dp.toPx()
                val radiusPx = cornerRadius.toPx()
                if (active) {
                    val rad = Math.toRadians(angle.toDouble())
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val r = maxOf(size.width, size.height) * 0.72f
                    val start = Offset(
                        cx + (cos(rad) * r).toFloat(),
                        cy + (sin(rad) * r).toFloat()
                    )
                    val end = Offset(
                        cx - (cos(rad) * r).toFloat(),
                        cy - (sin(rad) * r).toFloat()
                    )
                    drawRoundRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                beamColor.copy(alpha = 0.9f),
                                secondaryColor.copy(alpha = 0.25f),
                                Color.White.copy(alpha = 0.06f),
                                Color.White.copy(alpha = 0.06f)
                            ),
                            start = start,
                            end = end
                        ),
                        cornerRadius = CornerRadius(radiusPx, radiusPx),
                        style = Stroke(width = strokePx)
                    )
                } else {
                    drawRoundRect(
                        color = LocaColors.Hairline,
                        cornerRadius = CornerRadius(radiusPx, radiusPx),
                        style = Stroke(width = strokePx)
                    )
                }
            },
        content = content
    )
}

@Composable
fun ThinkingOrbIndicator(
    modifier: Modifier = Modifier,
    color: Color = LocaColors.VioletBright,
    size: Dp = 20.dp
) {
    val infinite = rememberInfiniteTransition(label = "thinkingOrb")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orbPhase"
    )

    Canvas(modifier = modifier.size(size)) {
        val center = Offset(this.size.width / 2f, this.size.height / 2f)
        val ringR = this.size.minDimension * 0.34f
        val dotCount = 8
        for (i in 0 until dotCount) {
            val a = (2 * PI * i / dotCount).toFloat() + phase * 0.45f
            val wave = ((sin(phase * 2f - i * 0.78f) + 1f) / 2f)
            val dotR = this.size.minDimension * (0.05f + 0.045f * wave)
            val pos = Offset(
                center.x + ringR * cos(a),
                center.y + ringR * sin(a)
            )
            drawCircle(
                color = color.copy(alpha = 0.3f + 0.7f * wave),
                radius = dotR,
                center = pos
            )
        }
        drawCircle(
            color = color.copy(alpha = 0.85f),
            radius = this.size.minDimension * 0.085f,
            center = center
        )
    }
}

// ---------------------------------------------------------------------------
// affectUI — Compact Engine / Agent Monitoring Status Pill
// ---------------------------------------------------------------------------
@Composable
fun AgentStatusPill(
    label: String,
    active: Boolean = true,
    accentColor: Color = if (active) LocaColors.SafetyGreen else LocaColors.TextTertiary,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(PillShape)
            .background(accentColor.copy(alpha = 0.12f))
            .border(1.dp, accentColor.copy(alpha = 0.32f), PillShape)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (active) {
            ThinkingOrbIndicator(color = accentColor, size = 14.dp)
        } else {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(accentColor)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                color = accentColor,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.5.sp
            )
        )
    }
}

// ---------------------------------------------------------------------------
// beUI — Dark Hairline Interactive Card
// ---------------------------------------------------------------------------
@Composable
fun BeCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(20.dp),
    containerColor: Color = LocaColors.ObsidianSurface,
    borderColor: Color = LocaColors.HairlineSubtle,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val playSound = rememberInteractionSound()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && onClick != null) 0.98f else 1f,
        animationSpec = tween(durationMillis = LocaTransitions.FastMs),
        label = "beCardScale"
    )

    val clickMod = if (onClick != null) {
        Modifier.clickable(
            interactionSource = interactionSource,
            indication = null,
            onClick = {
                playSound()
                onClick()
            }
        )
    } else Modifier

    Box(
        modifier = modifier
            .scale(scale)
            .clip(shape)
            .background(containerColor)
            .border(BorderStroke(1.dp, borderColor), shape)
            .then(clickMod),
        content = content
    )
}

// ---------------------------------------------------------------------------
// Arc UI — Calm Holo Card & Stat Block
// ---------------------------------------------------------------------------
@Composable
fun ArcHoloCard(
    modifier: Modifier = Modifier,
    accentColor: Color = LocaColors.VioletCore,
    shape: Shape = RoundedCornerShape(22.dp),
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        accentColor.copy(alpha = 0.16f),
                        LocaColors.ObsidianSurface,
                        LocaColors.ObsidianElevated
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(900f, 900f)
                )
            )
            .border(
                BorderStroke(
                    width = 1.dp,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            accentColor.copy(alpha = 0.55f),
                            LocaColors.HairlineSubtle,
                            Color.White.copy(alpha = 0.08f)
                        )
                    )
                ),
                shape
            ),
        content = content
    )
}

@Composable
fun ArcStatBlock(
    label: String,
    value: String,
    accentColor: Color = LocaColors.VioletBright,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(LocaColors.ObsidianElevated)
            .border(1.dp, LocaColors.HairlineSubtle, RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(14.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    color = LocaColors.TextSecondary,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.2.sp
                ),
                maxLines = 1
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(
                color = LocaColors.TextPrimary,
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum"
            ),
            maxLines = 1
        )
    }
}

// ---------------------------------------------------------------------------
// BoardUI — Crisp Data Section Header & Metric Tile
// ---------------------------------------------------------------------------
@Composable
fun BoardSectionHeader(
    title: String,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    color = LocaColors.TextPrimary,
                    fontWeight = FontWeight.SemiBold
                )
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = LocaColors.TextSecondary
                    )
                )
            }
        }
        trailing?.invoke()
    }
}

@Composable
fun BoardMetricTile(
    title: String,
    value: String,
    accent: Color,
    icon: ImageVector,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(LocaColors.ObsidianSurface)
            .border(1.dp, LocaColors.HairlineSubtle, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(accent.copy(alpha = 0.14f))
                .border(1.dp, accent.copy(alpha = 0.28f), RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall.copy(
                    color = LocaColors.TextSecondary,
                    fontWeight = FontWeight.Medium
                ),
                maxLines = 1
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(
                    color = LocaColors.TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum"
                ),
                maxLines = 1
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Evil Charts — Clean Compose Canvas Animated Charts (data-driven only)
// ---------------------------------------------------------------------------
@Composable
fun EvilAreaSparkline(
    values: List<Float>,
    modifier: Modifier = Modifier,
    lineColor: Color = LocaColors.VioletBright,
    fillColor: Color = LocaColors.VioletCore,
    strokeWidth: Dp = 2.dp
) {
    if (values.isEmpty()) return
    val maxVal = (values.maxOrNull() ?: 1f).coerceAtLeast(1f)
    val minVal = (values.minOrNull() ?: 0f)
    val range = (maxVal - minVal).coerceAtLeast(1f)

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val gridLines = 3
        for (i in 0..gridLines) {
            val gy = h * i / gridLines
            drawLine(
                color = Color.White.copy(alpha = 0.05f),
                start = Offset(0f, gy),
                end = Offset(w, gy),
                strokeWidth = 1f
            )
        }

        val pts = if (values.size == 1) {
            listOf(Offset(0f, h * 0.5f), Offset(w, h * 0.5f))
        } else {
            values.mapIndexed { idx, v ->
                val x = w * idx / (values.size - 1)
                val normalized = (v - minVal) / range
                val y = h - (normalized * h * 0.82f) - h * 0.09f
                Offset(x, y)
            }
        }

        val linePath = Path().apply {
            moveTo(pts.first().x, pts.first().y)
            for (i in 0 until pts.size - 1) {
                val p0 = pts[i]
                val p1 = pts[i + 1]
                val midX = (p0.x + p1.x) / 2f
                cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
            }
        }

        val fillPath = Path().apply {
            addPath(linePath)
            lineTo(pts.last().x, h)
            lineTo(pts.first().x, h)
            close()
        }

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(fillColor.copy(alpha = 0.32f), Color.Transparent)
            )
        )
        drawPath(
            path = linePath,
            color = lineColor,
            style = Stroke(width = strokeWidth.toPx(), cap = StrokeCap.Round)
        )
        val last = pts.last()
        drawCircle(color = lineColor.copy(alpha = 0.28f), radius = 8.dp.toPx(), center = last)
        drawCircle(color = Color.White, radius = 3.dp.toPx(), center = last)
    }
}

@Composable
fun EvilBarChart(
    bars: List<Pair<String, Float>>,
    barColor: Color = LocaColors.VioletCore,
    modifier: Modifier = Modifier
) {
    if (bars.isEmpty()) return
    val maxVal = (bars.maxOfOrNull { it.second } ?: 1f).coerceAtLeast(1f)

    Column(modifier = modifier) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(84.dp)
        ) {
            val count = bars.size
            val gap = 10.dp.toPx()
            val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(8.dp.toPx())
            val radius = 6.dp.toPx()

            bars.forEachIndexed { idx, (_, value) ->
                val x = idx * (barWidth + gap)
                val barH = ((value / maxVal) * (size.height - 6.dp.toPx())).coerceAtLeast(4.dp.toPx())
                val y = size.height - barH

                drawRoundRect(
                    color = Color.White.copy(alpha = 0.04f),
                    topLeft = Offset(x, 0f),
                    size = Size(barWidth, size.height),
                    cornerRadius = CornerRadius(radius, radius)
                )
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(LocaColors.VioletBright, barColor),
                        startY = y,
                        endY = size.height
                    ),
                    topLeft = Offset(x, y),
                    size = Size(barWidth, barH),
                    cornerRadius = CornerRadius(radius, radius)
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            bars.forEach { (label, _) ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = LocaColors.TextTertiary,
                        fontSize = 10.sp
                    )
                )
            }
        }
    }
}
