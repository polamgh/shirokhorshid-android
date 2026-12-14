package com.psiphon3.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.psiphon3.R
import com.psiphon3.ui.theme.AppColors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

private enum class PowerVisual { IDLE, BUSY, CONNECTED, ERROR }

/**
 * The dashboard power button, a port of the iOS `ConnectPowerButton`: a glossy disc
 * with a power glyph and state-driven energy effects (idle sheen, connecting comets,
 * connected ripples and sparkles, and a burst when the tunnel comes up).
 *
 * Geometry uses the iOS design space (220pt wide, 132pt disc) scaled to [size].
 */
@Composable
fun ConnectPowerButton(
    status: VpnConnectionStatus,
    isEnabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 124.dp
) {
    val haptic = LocalHapticFeedback.current
    val visual = when (status) {
        VpnConnectionStatus.CONNECTED -> PowerVisual.CONNECTED
        VpnConnectionStatus.CONNECTING,
        VpnConnectionStatus.WAITING_FOR_NETWORK,
        VpnConnectionStatus.WAITING -> PowerVisual.BUSY
        VpnConnectionStatus.ERROR -> PowerVisual.ERROR
        VpnConnectionStatus.DISCONNECTED -> PowerVisual.IDLE
    }
    val energy = when (visual) {
        PowerVisual.CONNECTED, PowerVisual.BUSY -> AppColors.IranGreenBright
        else -> AppColors.IranRed
    }
    val discColors = when (visual) {
        PowerVisual.CONNECTED -> listOf(AppColors.IranGreenBright, AppColors.IranGreen)
        PowerVisual.BUSY -> listOf(AppColors.IranWhite.copy(alpha = 0.95f), Color(0xFFBFC7CC))
        PowerVisual.ERROR -> listOf(AppColors.IranRed, AppColors.IranRedDeep)
        PowerVisual.IDLE -> listOf(AppColors.IranRed.copy(alpha = 0.85f), AppColors.IranRedDeep)
    }

    var seconds by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        while (true) {
            withFrameNanos { now -> seconds = (now - start) / 1_000_000_000f }
        }
    }

    // One-shot burst when the tunnel becomes connected.
    val burst = remember { Animatable(1f) }
    var lastVisual by remember { mutableStateOf(visual) }
    LaunchedEffect(visual) {
        if (visual == PowerVisual.CONNECTED && lastVisual != PowerVisual.CONNECTED) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            burst.snapTo(0f)
            burst.animateTo(1f, tween(1100, easing = LinearEasing))
        }
        lastVisual = visual
    }

    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.9f else 1f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 500f),
        label = "powerPress"
    )

    val label = stringResource(
        if (status == VpnConnectionStatus.DISCONNECTED || status == VpnConnectionStatus.ERROR) {
            R.string.ios_accessibility_connect
        } else {
            R.string.ios_accessibility_disconnect
        }
    )

    Box(
        modifier = modifier
            .size(size)
            .alpha(if (isEnabled) 1f else 0.42f),
        contentAlignment = Alignment.Center
    ) {
        // Effects are drawn on a larger canvas so auras and ripples can spill outside the layout box.
        Canvas(modifier = Modifier.requiredSize(size * (320f / 220f))) {
            val unit = this.size.width / 320f
            val center = Offset(this.size.width / 2, this.size.height / 2)
            drawAura(center, unit, energy, visual, seconds)
            when (visual) {
                PowerVisual.IDLE, PowerVisual.ERROR -> drawIdle(center, unit, energy, seconds)
                PowerVisual.BUSY -> drawBusy(center, unit, seconds)
                PowerVisual.CONNECTED -> drawConnected(center, unit, energy, seconds)
            }
            if (burst.value < 1f) drawBurst(center, unit, energy, burst.value)
        }

        Canvas(
            modifier = Modifier
                .requiredSize(size * (132f / 220f))
                .scale(pressScale)
                .clip(CircleShape)
                .semantics { contentDescription = label }
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    enabled = isEnabled,
                    role = Role.Button
                ) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onClick()
                }
        ) {
            drawDisc(discColors, energy, visual, seconds)
        }
    }
}

private fun DrawScope.drawAura(center: Offset, unit: Float, energy: Color, visual: PowerVisual, t: Float) {
    val breathe = 0.5f + 0.5f * sin(t * 2f * PI.toFloat() / 3.2f)
    val strength = when (visual) {
        PowerVisual.CONNECTED -> 0.34f + 0.10f * breathe
        PowerVisual.BUSY -> 0.26f + 0.12f * breathe
        else -> 0.20f + 0.08f * breathe
    }
    val radius = (118f + 10f * breathe) * unit
    drawCircle(
        brush = Brush.radialGradient(
            0f to energy.copy(alpha = strength),
            0.55f to energy.copy(alpha = strength * 0.45f),
            1f to Color.Transparent,
            center = center,
            radius = radius
        ),
        radius = radius,
        center = center
    )
}

private fun DrawScope.drawIdle(center: Offset, unit: Float, energy: Color, t: Float) {
    // Conic sheen sweeping around the ring.
    val radius = 88f * unit
    rotate(degrees = (t * 60f) % 360f, pivot = center) {
        drawCircle(
            brush = Brush.sweepGradient(
                0f to Color.Transparent,
                0.55f to Color.Transparent,
                0.85f to energy.copy(alpha = 0.75f),
                0.97f to Color.White.copy(alpha = 0.9f),
                1f to Color.Transparent,
                center = center
            ),
            radius = radius,
            center = center,
            style = Stroke(width = 2.4f * unit, cap = StrokeCap.Round)
        )
    }
    drawCircle(
        color = energy.copy(alpha = 0.16f),
        radius = radius,
        center = center,
        style = Stroke(width = 1f * unit)
    )
    // Breathing outline.
    val breathe = 0.5f + 0.5f * sin(t * 2f * PI.toFloat() / 2.6f)
    drawCircle(
        color = energy.copy(alpha = 0.10f + 0.16f * (1 - breathe)),
        radius = (96f + 3f * breathe) * unit,
        center = center,
        style = Stroke(width = 1.2f * unit)
    )
}

private fun DrawScope.drawComet(
    center: Offset,
    radius: Float,
    color: Color,
    width: Float,
    headAngle: Float,
    direction: Float,
    segments: Int = 26
) {
    val step = 0.085f
    for (i in 0 until segments) {
        val fade = 1f - i.toFloat() / segments
        val a0 = headAngle - direction * i * step
        val a1 = headAngle - direction * (i + 1) * step
        drawLine(
            color = color.copy(alpha = 0.9f * fade * fade),
            start = Offset(center.x + radius * cos(a0), center.y + radius * sin(a0)),
            end = Offset(center.x + radius * cos(a1), center.y + radius * sin(a1)),
            strokeWidth = width * (0.35f + 0.65f * fade),
            cap = StrokeCap.Round
        )
    }
    val head = Offset(center.x + radius * cos(headAngle), center.y + radius * sin(headAngle))
    drawCircle(color.copy(alpha = 0.35f), width * 1.9f, head)
    drawCircle(Color.White, width * 0.62f, head)
}

private fun DrawScope.drawBusy(center: Offset, unit: Float, t: Float) {
    val green = AppColors.IranGreenBright
    drawCircle(green.copy(alpha = 0.12f), 82f * unit, center, style = Stroke(width = 1f * unit))
    drawCircle(Color.White.copy(alpha = 0.08f), 98f * unit, center, style = Stroke(width = 1f * unit))
    drawComet(center, 82f * unit, green, 4.2f * unit, t * 2.8f, 1f)
    drawComet(center, 98f * unit, Color.White, 3.0f * unit, -t * 2.0f + 1.3f, -1f)
    // Particles spiralling inwards.
    val count = 16
    for (i in 0 until count) {
        val seed = i * 0.618f
        val life = ((t * 0.42f + seed) % 1f)
        val radius = (128f - 58f * life) * unit
        val angle = seed * 2f * PI.toFloat() * 3f + life * 2.4f + t * 0.5f
        val alpha = (if (life < 0.2f) life / 0.2f else 1f - (life - 0.2f) / 0.8f) * 0.8f
        drawCircle(
            color = (if (i % 3 == 0) Color.White else green).copy(alpha = alpha.coerceIn(0f, 1f)),
            radius = (1.2f + 1.4f * (1 - life)) * unit,
            center = Offset(center.x + radius * cos(angle), center.y + radius * sin(angle))
        )
    }
}

private fun DrawScope.drawConnected(center: Offset, unit: Float, energy: Color, t: Float) {
    // Ripples.
    val period = 2.8f
    for (i in 0 until 3) {
        val phase = ((t / period) + i / 3f) % 1f
        drawCircle(
            color = energy.copy(alpha = 0.55f * (1 - phase) * (1 - phase)),
            radius = (72f + 62f * phase) * unit,
            center = center,
            style = Stroke(width = (2.2f - 1.4f * phase) * unit)
        )
    }
    // Rotating conic halo.
    rotate(degrees = (t * 48f) % 360f, pivot = center) {
        drawCircle(
            brush = Brush.sweepGradient(
                0f to energy.copy(alpha = 0.05f),
                0.35f to energy.copy(alpha = 0.85f),
                0.5f to Color.White.copy(alpha = 0.9f),
                0.65f to energy.copy(alpha = 0.85f),
                1f to energy.copy(alpha = 0.05f),
                center = center
            ),
            radius = 88f * unit,
            center = center,
            style = Stroke(width = 2.6f * unit)
        )
    }
    // Twinkling sparkles.
    for (i in 0 until 10) {
        val angle = i * (2f * PI.toFloat() / 10f) + t * 0.22f
        val radius = (100f + 6f * sin(t * 1.3f + i * 1.7f)) * unit
        val twinkle = 0.5f + 0.5f * sin(t * 2.6f + i * 2.1f)
        drawCircle(
            color = Color.White.copy(alpha = 0.15f + 0.7f * twinkle),
            radius = (0.9f + 1.5f * twinkle) * unit,
            center = Offset(center.x + radius * cos(angle), center.y + radius * sin(angle))
        )
    }
}

private fun DrawScope.drawBurst(center: Offset, unit: Float, energy: Color, progress: Float) {
    val ease = 1f - (1f - progress) * (1f - progress)
    drawCircle(
        color = energy.copy(alpha = 0.8f * (1 - progress)),
        radius = (66f + 84f * ease) * unit,
        center = center,
        style = Stroke(width = (5f - 4f * progress) * unit)
    )
    val second = max(0f, progress - 0.15f) / 0.85f
    drawCircle(
        color = Color.White.copy(alpha = 0.6f * (1 - second)),
        radius = (66f + 64f * (1f - (1f - second) * (1f - second))) * unit,
        center = center,
        style = Stroke(width = (3f - 2.4f * second) * unit)
    )
    for (i in 0 until 24) {
        val angle = i * (2f * PI.toFloat() / 24f) + (i % 3) * 0.09f
        val reach = (70f + (78f + 14f * (i % 4)) * ease) * unit
        drawCircle(
            color = (if (i % 2 == 0) energy else Color.White).copy(alpha = (1 - progress).coerceIn(0f, 1f)),
            radius = (2.4f - 1.6f * progress) * unit,
            center = Offset(center.x + reach * cos(angle), center.y + reach * sin(angle))
        )
    }
}

private fun DrawScope.drawDisc(colors: List<Color>, energy: Color, visual: PowerVisual, t: Float) {
    val radius = size.minDimension / 2
    val center = Offset(size.width / 2, size.height / 2)
    val unit = size.minDimension / 132f

    drawCircle(Brush.linearGradient(colors, start = Offset(0f, 0f), end = Offset(size.width, size.height)), radius, center)
    // Angular specular sheen.
    rotate(degrees = (t * 22f) % 360f, pivot = center) {
        drawCircle(
            brush = Brush.sweepGradient(
                0f to Color.White.copy(alpha = 0f),
                0.18f to Color.White.copy(alpha = 0.22f),
                0.36f to Color.White.copy(alpha = 0f),
                0.68f to Color.White.copy(alpha = 0.10f),
                1f to Color.White.copy(alpha = 0f),
                center = center
            ),
            radius = radius,
            center = center
        )
    }
    // Top-to-bottom depth.
    drawCircle(
        brush = Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.26f), Color.Transparent, Color.Black.copy(alpha = 0.22f))
        ),
        radius = radius,
        center = center
    )
    // Border and inner energy ring.
    drawCircle(
        brush = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.7f), Color.White.copy(alpha = 0.12f))),
        radius = radius - 1f * unit,
        center = center,
        style = Stroke(width = 2f * unit)
    )
    val ringColor = if (visual == PowerVisual.BUSY) AppColors.IranGreen else Color.White
    drawCircle(
        color = ringColor.copy(alpha = if (visual == PowerVisual.BUSY) 0.35f else 0.22f),
        radius = radius - 9f * unit,
        center = center,
        style = Stroke(width = 1f * unit)
    )

    // Power glyph (SF Symbols "power", heavy).
    val pulse = if (visual == PowerVisual.BUSY) 0.62f + 0.38f * abs(sin(t * 2.4f)) else 1f
    val glyphBrush = if (visual == PowerVisual.BUSY) {
        Brush.verticalGradient(
            listOf(AppColors.IranGreenBright, AppColors.IranGreen),
            startY = center.y - 23f * unit,
            endY = center.y + 23f * unit
        )
    } else {
        Brush.verticalGradient(listOf(Color.White, Color.White))
    }
    val stroke = 6.4f * unit
    val glyphRadius = 16.5f * unit
    val glyphCenter = Offset(center.x, center.y + 2.5f * unit)
    if (visual != PowerVisual.BUSY) {
        // Soft drop shadow for legibility on the coloured disc.
        drawArc(
            color = Color.Black.copy(alpha = 0.18f),
            startAngle = -56f,
            sweepAngle = 292f,
            useCenter = false,
            topLeft = Offset(glyphCenter.x - glyphRadius, glyphCenter.y - glyphRadius + 1.5f * unit),
            size = Size(glyphRadius * 2, glyphRadius * 2),
            style = Stroke(width = stroke, cap = StrokeCap.Round)
        )
    }
    drawArc(
        brush = glyphBrush,
        startAngle = -56f,
        sweepAngle = 292f,
        useCenter = false,
        topLeft = Offset(glyphCenter.x - glyphRadius, glyphCenter.y - glyphRadius),
        size = Size(glyphRadius * 2, glyphRadius * 2),
        alpha = pulse,
        style = Stroke(width = stroke, cap = StrokeCap.Round)
    )
    drawLine(
        brush = glyphBrush,
        start = Offset(center.x, center.y - 21f * unit),
        end = Offset(center.x, center.y - 1.5f * unit),
        strokeWidth = stroke,
        cap = StrokeCap.Round,
        alpha = pulse
    )
}
