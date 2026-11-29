package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import com.example.ui.theme.BurnishedMarigold
import com.example.ui.theme.DarkGoldContainer
import com.example.ui.theme.DarkSaffronContainer
import com.example.ui.theme.DeepTempleSaffron
import com.example.ui.theme.LuminousSaffron
import com.example.ui.theme.SandhyaBackground
import com.example.ui.theme.SandhyaElevated
import com.example.ui.theme.WarmGoldAccent
import com.example.ui.theme.WarmIvoryCard
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Animated Jetpack Compose Canvas audio visualization displaying a sacred glowing Diya
 * surrounded by breathing golden aura halos, a 40-ray circular harmonic spectrum ring,
 * a flickering multi-layered flame, and gently rising light motes while Gita recitation plays.
 *
 * Uses [DrawScope] dimensions exclusively so it adapts cleanly across compact mini-thumbnails,
 * phones, foldables, and tablets without hardcoded pixel sizes.
 */
@Composable
fun DiyaGlowAudioVisualizer(
    isPlaying: Boolean,
    isPreparing: Boolean,
    playbackProgress: Float,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val energy by animateFloatAsState(
        targetValue = when {
            isPlaying -> 1f
            isPreparing -> 0.52f
            else -> 0.16f
        },
        animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
        label = "diya_energy"
    )

    val infinite = rememberInfiniteTransition(label = "diya_canvas_anim")

    val breathPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "diya_breath"
    )

    val flameFlicker by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1550, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "diya_flicker"
    )

    val wavePhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "diya_wave"
    )

    val emberDrift by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "diya_embers"
    )

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .testTag(if (compact) "diya_glow_visualizer_compact" else "diya_glow_visualizer")
    ) {
        val minDim = size.minDimension.coerceAtLeast(1f)
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val flameCenterY = cy - minDim * 0.055f

        val breathWave = 0.5f + 0.5f * sin(breathPhase)
        val sway = sin(flameFlicker) * (0.35f + 0.65f * energy)
        val stretch = sin(flameFlicker * 1.7f + 0.6f) * (0.25f + 0.75f * energy)

        // 1. Atmospheric deep Sandhya backdrop with warm temple glow
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    DarkSaffronContainer.copy(alpha = 0.42f + 0.34f * energy),
                    SandhyaElevated.copy(alpha = 0.96f),
                    SandhyaBackground
                ),
                center = Offset(cx, flameCenterY),
                radius = minDim * 0.78f
            )
        )

        // 2. Multi-layered breathing Diya Glow aura halos
        val outerHaloRadius = minDim * (0.38f + 0.14f * energy + 0.05f * breathWave * energy)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    WarmGoldAccent.copy(alpha = 0.32f * energy + 0.08f),
                    LuminousSaffron.copy(alpha = 0.20f * energy + 0.04f),
                    DeepTempleSaffron.copy(alpha = 0.08f * energy),
                    Color.Transparent
                ),
                center = Offset(cx, flameCenterY),
                radius = outerHaloRadius.coerceAtLeast(1f)
            ),
            radius = outerHaloRadius,
            center = Offset(cx, flameCenterY)
        )

        val coreHaloRadius = minDim * (0.20f + 0.07f * energy + 0.025f * stretch)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    WarmIvoryCard.copy(alpha = 0.35f * energy + 0.06f),
                    WarmGoldAccent.copy(alpha = 0.28f * energy + 0.05f),
                    Color.Transparent
                ),
                center = Offset(cx, flameCenterY),
                radius = coreHaloRadius.coerceAtLeast(1f)
            ),
            radius = coreHaloRadius,
            center = Offset(cx, flameCenterY)
        )

        // 3. Expanding sacred pulse ripples & 40-ray circular audio spectrum (full mode)
        if (!compact) {
            drawSacredPulseRipples(
                center = Offset(cx, flameCenterY),
                minDim = minDim,
                emberDrift = emberDrift,
                energy = energy
            )
            drawCircularAudioSpectrum(
                center = Offset(cx, cy),
                minDim = minDim,
                wavePhase = wavePhase,
                playbackProgress = playbackProgress,
                energy = energy
            )
            drawRisingEmbers(
                flameTip = Offset(cx, flameCenterY - minDim * 0.11f),
                minDim = minDim,
                emberDrift = emberDrift,
                energy = energy
            )
        } else {
            // Delicate glowing ring for compact YT Music mini-header thumbnail
            drawCircle(
                color = WarmGoldAccent.copy(alpha = 0.25f + 0.35f * energy),
                radius = minDim * 0.42f,
                center = Offset(cx, cy),
                style = Stroke(width = minDim * 0.045f)
            )
        }

        // 4. Sculpted Earthen Terracotta Diya Bowl
        drawTerracottaDiya(
            cx = cx,
            baseY = cy + minDim * (if (compact) 0.14f else 0.13f),
            scale = minDim * (if (compact) 0.44f else 0.32f),
            energy = energy
        )

        // 5. Living Multi-Layered Flickering Flame
        drawDiyaFlame(
            baseCenter = Offset(cx, cy + minDim * (if (compact) 0.05f else 0.045f)),
            scale = minDim * (if (compact) 0.38f else 0.29f),
            sway = sway,
            stretch = stretch,
            energy = energy
        )
    }
}

private fun DrawScope.drawSacredPulseRipples(
    center: Offset,
    minDim: Float,
    emberDrift: Float,
    energy: Float
) {
    if (energy < 0.25f) return
    val baseR = minDim * 0.22f
    val maxExpand = minDim * 0.24f

    for (i in 0..1) {
        val phase = (emberDrift + i * 0.5f) % 1f
        val radius = baseR + phase * maxExpand
        val alpha = (1f - phase) * (1f - phase) * 0.28f * energy
        drawCircle(
            color = WarmGoldAccent.copy(alpha = alpha),
            radius = radius,
            center = center,
            style = Stroke(width = (1.8f + (1f - phase) * 1.5f))
        )
    }
}

private fun DrawScope.drawCircularAudioSpectrum(
    center: Offset,
    minDim: Float,
    wavePhase: Float,
    playbackProgress: Float,
    energy: Float
) {
    val barCount = 40
    val innerRadius = minDim * 0.335f
    val maxBarLength = minDim * 0.095f
    val strokeWidth = (minDim * 0.0115f).coerceIn(2.2f, 5.5f)

    // Subtle sacred inner orbit guide ring
    drawCircle(
        color = WarmGoldAccent.copy(alpha = 0.10f + 0.10f * energy),
        radius = innerRadius - strokeWidth * 1.4f,
        center = center,
        style = Stroke(width = strokeWidth * 0.45f)
    )

    val progressAngleOffset = playbackProgress * (2.0 * PI).toFloat()
    for (i in 0 until barCount) {
        val angle = (i.toFloat() / barCount.toFloat()) * (2.0 * PI).toFloat() - (PI / 2.0).toFloat()
        val harmonic1 = 0.5f + 0.5f * sin(wavePhase * 2f + i * 0.65f + progressAngleOffset)
        val harmonic2 = 0.5f + 0.5f * cos(wavePhase * 3f - i * 1.15f)
        val harmonic3 = 0.5f + 0.5f * sin(wavePhase + i * 0.32f)
        val combined = (harmonic1 * 0.45f + harmonic2 * 0.35f + harmonic3 * 0.20f)

        val barLength = minDim * 0.012f + (maxBarLength * combined * energy)
        val cosA = cos(angle)
        val sinA = sin(angle)

        val start = Offset(
            x = center.x + cosA * innerRadius,
            y = center.y + sinA * innerRadius
        )
        val end = Offset(
            x = center.x + cosA * (innerRadius + barLength),
            y = center.y + sinA * (innerRadius + barLength)
        )

        val barColor = if (i % 2 == 0) {
            WarmGoldAccent.copy(alpha = 0.28f + 0.62f * combined * energy)
        } else {
            LuminousSaffron.copy(alpha = 0.24f + 0.58f * combined * energy)
        }

        drawLine(
            color = barColor,
            start = start,
            end = end,
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawTerracottaDiya(
    cx: Float,
    baseY: Float,
    scale: Float,
    energy: Float
) {
    val halfWidth = scale * 0.58f
    val bowlHeight = scale * 0.29f
    val rimY = baseY - bowlHeight * 0.42f

    // Warm base shadow beneath the lamp
    drawOval(
        color = Color.Black.copy(alpha = 0.38f),
        topLeft = Offset(cx - halfWidth * 0.85f, baseY + bowlHeight * 0.42f),
        size = androidx.compose.ui.geometry.Size(halfWidth * 1.7f, bowlHeight * 0.34f)
    )

    // Sculpted terracotta lamp bowl
    val bowlPath = Path().apply {
        moveTo(cx - halfWidth, rimY)
        cubicTo(
            cx - halfWidth * 0.92f, baseY + bowlHeight * 0.52f,
            cx - halfWidth * 0.35f, baseY + bowlHeight * 0.62f,
            cx, baseY + bowlHeight * 0.62f
        )
        cubicTo(
            cx + halfWidth * 0.35f, baseY + bowlHeight * 0.62f,
            cx + halfWidth * 0.92f, baseY + bowlHeight * 0.52f,
            cx + halfWidth, rimY
        )
        quadraticTo(cx, rimY + bowlHeight * 0.36f, cx - halfWidth, rimY)
        close()
    }

    drawPath(
        path = bowlPath,
        brush = Brush.verticalGradient(
            colors = listOf(
                LuminousSaffron,
                DeepTempleSaffron,
                DarkSaffronContainer
            ),
            startY = rimY,
            endY = baseY + bowlHeight * 0.65f
        )
    )

    // Luminous oil pool ellipse inside the lamp rim
    val rimHeight = bowlHeight * 0.46f
    drawOval(
        brush = Brush.radialGradient(
            colors = listOf(
                WarmGoldAccent.copy(alpha = 0.78f + 0.22f * energy),
                BurnishedMarigold.copy(alpha = 0.85f),
                DarkGoldContainer
            ),
            center = Offset(cx, rimY),
            radius = halfWidth
        ),
        topLeft = Offset(cx - halfWidth * 0.96f, rimY - rimHeight * 0.48f),
        size = androidx.compose.ui.geometry.Size(halfWidth * 1.92f, rimHeight)
    )

    // Delicate golden rim highlight arc
    drawOval(
        color = WarmGoldAccent.copy(alpha = 0.55f + 0.3f * energy),
        topLeft = Offset(cx - halfWidth, rimY - rimHeight * 0.5f),
        size = androidx.compose.ui.geometry.Size(halfWidth * 2f, rimHeight),
        style = Stroke(width = (scale * 0.028f).coerceAtLeast(1.4f))
    )
}

private fun DrawScope.drawDiyaFlame(
    baseCenter: Offset,
    scale: Float,
    sway: Float,
    stretch: Float,
    energy: Float
) {
    val flameHeight = scale * (0.64f + 0.14f * energy + 0.055f * stretch)
    val flameHalfW = scale * (0.21f + 0.03f * energy)
    val tipX = baseCenter.x + sway * scale * 0.065f
    val tipY = baseCenter.y - flameHeight

    // Outer luminous saffron flame teardrop
    val outerPath = Path().apply {
        moveTo(baseCenter.x, baseCenter.y)
        cubicTo(
            baseCenter.x - flameHalfW * 1.25f, baseCenter.y - flameHeight * 0.26f,
            baseCenter.x - flameHalfW * 0.85f + sway * scale * 0.02f, baseCenter.y - flameHeight * 0.72f,
            tipX, tipY
        )
        cubicTo(
            baseCenter.x + flameHalfW * 0.85f + sway * scale * 0.02f, baseCenter.y - flameHeight * 0.72f,
            baseCenter.x + flameHalfW * 1.25f, baseCenter.y - flameHeight * 0.26f,
            baseCenter.x, baseCenter.y
        )
        close()
    }
    drawPath(
        path = outerPath,
        brush = Brush.verticalGradient(
            colors = listOf(
                WarmGoldAccent.copy(alpha = 0.95f),
                LuminousSaffron,
                DeepTempleSaffron
            ),
            startY = tipY,
            endY = baseCenter.y
        )
    )

    // Middle bright marigold flame
    val midHeight = flameHeight * 0.72f
    val midHalfW = flameHalfW * 0.66f
    val midTipX = baseCenter.x + sway * scale * 0.04f
    val midTipY = baseCenter.y - midHeight
    val midPath = Path().apply {
        moveTo(baseCenter.x, baseCenter.y - scale * 0.02f)
        cubicTo(
            baseCenter.x - midHalfW * 1.2f, baseCenter.y - midHeight * 0.3f,
            baseCenter.x - midHalfW * 0.7f, baseCenter.y - midHeight * 0.75f,
            midTipX, midTipY
        )
        cubicTo(
            baseCenter.x + midHalfW * 0.7f, baseCenter.y - midHeight * 0.75f,
            baseCenter.x + midHalfW * 1.2f, baseCenter.y - midHeight * 0.3f,
            baseCenter.x, baseCenter.y - scale * 0.02f
        )
        close()
    }
    drawPath(
        path = midPath,
        brush = Brush.verticalGradient(
            colors = listOf(
                WarmIvoryCard,
                WarmGoldAccent,
                LuminousSaffron
            ),
            startY = midTipY,
            endY = baseCenter.y
        )
    )

    // Incandescent ivory-gold flame core
    val coreHeight = flameHeight * 0.42f
    val coreHalfW = flameHalfW * 0.34f
    val corePath = Path().apply {
        moveTo(baseCenter.x, baseCenter.y - scale * 0.03f)
        cubicTo(
            baseCenter.x - coreHalfW * 1.2f, baseCenter.y - coreHeight * 0.38f,
            baseCenter.x - coreHalfW * 0.5f, baseCenter.y - coreHeight * 0.82f,
            baseCenter.x + sway * scale * 0.02f, baseCenter.y - coreHeight
        )
        cubicTo(
            baseCenter.x + coreHalfW * 0.5f, baseCenter.y - coreHeight * 0.82f,
            baseCenter.x + coreHalfW * 1.2f, baseCenter.y - coreHeight * 0.38f,
            baseCenter.x, baseCenter.y - scale * 0.03f
        )
        close()
    }
    drawPath(
        path = corePath,
        color = WarmIvoryCard.copy(alpha = 0.88f + 0.12f * energy)
    )
}

private fun DrawScope.drawRisingEmbers(
    flameTip: Offset,
    minDim: Float,
    emberDrift: Float,
    energy: Float
) {
    if (energy < 0.3f) return
    val emberCount = 7
    for (i in 0 until emberCount) {
        val phase = (emberDrift + i * (1f / emberCount)) % 1f
        val rise = phase * minDim * 0.28f
        val xWobble = sin(phase * 6.28f + i * 1.4f) * minDim * (0.035f + 0.02f * (i % 3))
        val alpha = sin(phase * PI.toFloat()).coerceIn(0f, 1f) * 0.72f * energy
        val radius = (minDim * 0.0085f) * (1f - phase * 0.55f)

        drawCircle(
            color = if (i % 2 == 0) WarmGoldAccent.copy(alpha = alpha) else WarmIvoryCard.copy(alpha = alpha),
            radius = radius.coerceAtLeast(1.2f),
            center = Offset(flameTip.x + xWobble, flameTip.y - rise)
        )
    }
}
