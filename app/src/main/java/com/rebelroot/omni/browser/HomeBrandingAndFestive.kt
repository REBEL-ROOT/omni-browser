/*
 * Omni Browser - A premium, private, and secure web browser.
 * Copyright (C) 2026 RebelRoot Ltd
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.rebelroot.omni.browser

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.rebelroot.omni.R
import kotlinx.coroutines.launch
import java.io.File
import java.util.Calendar
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

// Refined seasonal palette — warm, cozy, theme-safe.
val FestiveCrimson = Color(0xFFD63B43)
val FestiveCrimsonDeep = Color(0xFF9E2027)
val FestiveGold = Color(0xFFEFC668)

/** True during the Christmas & New Year holiday window (Dec 15 – Jan 5). */
fun isChristmasSeasonNow(): Boolean {
    val cal = Calendar.getInstance()
    val month = cal.get(Calendar.MONTH) // 0-indexed: Dec = 11, Jan = 0
    val day = cal.get(Calendar.DAY_OF_MONTH)
    return (month == Calendar.DECEMBER && day >= 15) || (month == Calendar.JANUARY && day <= 5)
}

fun formatCompactCount(count: Long): String = when {
    count >= 1_000_000L -> String.format(Locale.US, "%.1fM", count / 1_000_000f)
    count >= 1_000L -> String.format(Locale.US, "%.1fK", count / 1_000f)
    else -> count.toString()
}

fun formatEstDataSaved(trackers: Long): String {
    val totalKb = trackers * 140L
    return when {
        totalKb >= 1_048_576L -> String.format(Locale.US, "%.1f GB", totalKb / 1_048_576f)
        totalKb >= 1_024L -> {
            val mb = totalKb / 1024f
            if (mb >= 10f) String.format(Locale.US, "%.0f MB", mb)
            else String.format(Locale.US, "%.1f MB", mb)
        }
        else -> "$totalKb KB"
    }
}

fun formatEstTimeSaved(trackers: Long): String {
    val seconds = trackers * 0.05
    return when {
        seconds >= 3600 -> String.format(Locale.US, "%.1fh", seconds / 3600.0)
        seconds >= 60 -> String.format(Locale.US, "%.1fm", seconds / 60.0)
        else -> String.format(Locale.US, "%.1fs", seconds)
    }
}

private data class SnowflakeSpec(
    val xFraction: Float,
    val yOffset: Float,
    val radiusDp: Float,
    val speedCycles: Int,
    val swayAmplitudeDp: Float,
    val swayPhase: Float,
    val alpha: Float,
    val isAccentStar: Boolean
)

/**
 * Lightweight, zero-GC-in-draw snowfall overlay that blends naturally on
 * Dark, AMOLED, Light, Creamy, and Custom Wallpaper themes.
 */
@Composable
fun OmniFestiveSnowOverlay(
    isDark: Boolean,
    hasWallpaper: Boolean,
    modifier: Modifier = Modifier
) {
    val flakes = remember {
        List(18) { i ->
            val seed = (i * 0.6180339f) % 1f
            val yOff = ((i * 0.381966f) + 0.13f) % 1f
            val speed = when (i % 4) {
                0 -> 1
                1 -> 2
                2 -> 2
                else -> 3
            }
            val radius = when (i % 5) {
                0 -> 2.6f
                1 -> 1.9f
                2 -> 1.4f
                3 -> 2.2f
                else -> 1.2f
            }
            val alpha = when {
                radius >= 2.3f -> 0.36f
                radius >= 1.8f -> 0.24f
                else -> 0.16f
            }
            SnowflakeSpec(
                xFraction = seed,
                yOffset = yOff,
                radiusDp = radius,
                speedCycles = speed,
                swayAmplitudeDp = 5f + (i % 4) * 2.8f,
                swayPhase = i * 1.17f,
                alpha = alpha,
                isAccentStar = (i == 4 || i == 11)
            )
        }
    }

    val transition = rememberInfiniteTransition(label = "omni_snow")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 40_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "snow_phase"
    )

    val onBg = MaterialTheme.colorScheme.onBackground
    val accent = MaterialTheme.colorScheme.primary
    val flakeColor = if (isDark || hasWallpaper) Color.White else lerp(onBg, accent, 0.25f)
    val starColor = if (isDark || hasWallpaper) FestiveGold else lerp(FestiveGold, onBg, 0.22f)

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        val densityPx = density

        for (i in flakes.indices) {
            val f = flakes[i]
            val progress = (phase * f.speedCycles + f.yOffset) % 1f
            val y = progress * (h + 24f) - 12f
            val sway = sin((progress * 2.0 * PI + f.swayPhase)).toFloat() * f.swayAmplitudeDp * densityPx
            val x = f.xFraction * w + sway

            val edgeFade = when {
                progress < 0.08f -> progress / 0.08f
                progress > 0.90f -> (1f - progress) / 0.10f
                else -> 1f
            }.coerceIn(0f, 1f)

            val drawAlpha = f.alpha * edgeFade * (if (isDark || hasWallpaper) 1f else 0.50f)
            val r = f.radiusDp * densityPx

            if (f.isAccentStar) {
                val c = starColor.copy(alpha = drawAlpha * 0.85f)
                drawLine(c, Offset(x - r * 1.4f, y), Offset(x + r * 1.4f, y), strokeWidth = 1f * densityPx, cap = StrokeCap.Round)
                drawLine(c, Offset(x, y - r * 1.4f), Offset(x, y + r * 1.4f), strokeWidth = 1f * densityPx, cap = StrokeCap.Round)
            } else {
                drawCircle(
                    color = flakeColor.copy(alpha = drawAlpha),
                    radius = r,
                    center = Offset(x, y)
                )
            }
        }
    }
}

/**
 * Top-level Home Screen brand mark.
 * - During Christmas season (when enabled): crisp, theme-aware animated **"Omni"**
 *   wordmark doodle with a plush tilted **Santa cap** on the `O` and a leaping
 *   **Rudolph reindeer** gliding playfully over the letters.
 * - Outside the holiday window (or when toggled off): official spinning **Omni**
 *   vortex ring + crisp wordmark.
 */
@Composable
fun AnimatedOmniLogo(
    isDark: Boolean,
    hasWallpaper: Boolean,
    accentColor: Color,
    isFestive: Boolean,
    customIconPath: String?,
    logoHeight: Dp = 96.dp,
    modifier: Modifier = Modifier
) {
    if (customIconPath != null) {
        AsyncImage(
            model = File(customIconPath),
            contentDescription = "Omni Browser Custom Logo",
            modifier = modifier
                .size(logoHeight - 10.dp)
                .clip(CircleShape)
                .border(1.5.dp, accentColor.copy(alpha = 0.5f), CircleShape),
            contentScale = ContentScale.Crop
        )
    } else if (isFestive) {
        FestiveOmniWordmarkDoodle(
            isDark = isDark,
            hasWallpaper = hasWallpaper,
            accentColor = accentColor,
            modifier = modifier
        )
    } else {
        ClassicSpinningOmniRing(
            isDark = isDark,
            hasWallpaper = hasWallpaper,
            accentColor = accentColor,
            logoHeight = logoHeight,
            modifier = modifier
        )
    }
}

/**
 * Calm, iconic Christmas "Omni" wordmark doodle — designed around restraint and
 * physical believability:
 * - Solid, confident wordmark baseline (no distracting letter jitter or fade effects)
 * - Single warm focal accent: a plush Santa cap seated snugly on the "O"
 * - Gentle slow-in/slow-out pom-pom sway + crisp tactile tap bounce
 */
@Composable
private fun FestiveOmniWordmarkDoodle(
    isDark: Boolean,
    hasWallpaper: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val tapSpring = remember { Animatable(0f) }

    val infinite = rememberInfiniteTransition(label = "omni_santa_sway")
    // Slow, calming pendulum sway for just the drooping cap tail & pom-pom.
    val swayPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 5_200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "cap_sway"
    )

    val onBg = MaterialTheme.colorScheme.onBackground
    val letterColor = if (hasWallpaper) Color.White else onBg
    val capShadowColor = if (isDark || hasWallpaper) Color.Black.copy(alpha = 0.42f) else Color.Black.copy(alpha = 0.16f)
    val brimColor = if (isDark || hasWallpaper) Color(0xFFF7F5F2) else Color(0xFFFFFFFF)
    val brimEdge = if (isDark || hasWallpaper) Color(0xFFDCD8D0).copy(alpha = 0.35f) else Color.Black.copy(alpha = 0.12f)
    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .width(220.dp)
            .height(106.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = null
            ) {
                scope.launch {
                    tapSpring.snapTo(1f)
                    tapSpring.animateTo(
                        0f,
                        spring(dampingRatio = 0.46f, stiffness = Spring.StiffnessMediumLow)
                    )
                }
            },
        contentAlignment = Alignment.BottomCenter
    ) {
        // ── Grounded, razor-sharp "Omni" wordmark (single confident baseline) ──
        Text(
            text = "Omni",
            fontSize = 60.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.SansSerif,
            letterSpacing = (-2.4).sp,
            color = letterColor,
            style = TextStyle(
                shadow = if (hasWallpaper) Shadow(
                    color = Color.Black.copy(alpha = 0.55f),
                    offset = Offset(0f, 3f),
                    blurRadius = 10f
                ) else null
            ),
            modifier = Modifier
                .padding(bottom = 6.dp)
                .graphicsLayer {
                    val scale = 1f + tapSpring.value * 0.035f
                    scaleX = scale
                    scaleY = scale
                }
        )

        // ── Plush Santa Cap seated snugly onto the crown of the "O" ──
        Canvas(modifier = Modifier.fillMaxSize()) {
            val d = density
            val gentleSway = sin(swayPhase)
            // Subtle follow-through sway on the tip only — cap stays firmly seated.
            val capTilt = -21f + gentleSway * 1.4f - tapSpring.value * 7f
            val tapLift = -tapSpring.value * 7.5f * d
            val pomOffsetX = gentleSway * 2.6f * d + tapSpring.value * 3.5f * d
            val pomOffsetY = abs(gentleSway) * 0.9f * d - tapSpring.value * 2.5f * d

            val anchor = Offset(size.width * 0.285f, size.height * 0.445f)
            translate(left = 0f, top = tapLift) {
                rotate(degrees = capTilt, pivot = anchor) {
                    drawSantaCap(
                        anchor = anchor,
                        scalePx = d * 1.06f,
                        pomOffsetX = pomOffsetX,
                        pomOffsetY = pomOffsetY,
                        brimColor = brimColor,
                        brimEdge = brimEdge,
                        shadowColor = capShadowColor
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawSantaCap(
    anchor: Offset,
    scalePx: Float,
    pomOffsetX: Float,
    pomOffsetY: Float,
    brimColor: Color,
    brimEdge: Color,
    shadowColor: Color
) {
    val s = scalePx
    val cx = anchor.x
    val cy = anchor.y

    // Soft grounded shadow where the brim rests across the rounded top of "O"
    drawOval(
        color = shadowColor,
        topLeft = Offset(cx - 21f * s, cy + 0.5f * s),
        size = Size(42f * s, 9.5f * s)
    )

    // Plush velvet crimson crown curving naturally into a cozy drooping fold
    val body = Path().apply {
        moveTo(cx - 19f * s, cy + 1.5f * s)
        cubicTo(
            cx - 19f * s, cy - 22f * s,
            cx + 4f * s, cy - 31f * s,
            cx + 20f * s, cy - 17f * s
        )
        cubicTo(
            cx + 26f * s, cy - 11f * s,
            cx + 29f * s + pomOffsetX * 0.25f, cy - 3f * s,
            cx + 28f * s + pomOffsetX * 0.55f, cy + 1.5f * s + pomOffsetY * 0.5f
        )
        cubicTo(
            cx + 21f * s, cy - 4f * s,
            cx + 14f * s, cy - 1.5f * s,
            cx + 18f * s, cy + 1.5f * s
        )
        close()
    }
    drawPath(
        path = body,
        brush = Brush.linearGradient(
            colors = listOf(Color(0xFFEA4C55), FestiveCrimson, FestiveCrimsonDeep),
            start = Offset(cx - 14f * s, cy - 26f * s),
            end = Offset(cx + 20f * s, cy + 2f * s)
        )
    )

    // Soft fabric highlight ridge for tactile velvet volume
    val highlight = Path().apply {
        moveTo(cx - 12.5f * s, cy - 6.5f * s)
        quadraticTo(cx - 3f * s, cy - 22.5f * s, cx + 11.5f * s, cy - 17.5f * s)
    }
    drawPath(
        path = highlight,
        color = Color.White.copy(alpha = 0.24f),
        style = Stroke(width = 2.8f * s, cap = StrokeCap.Round)
    )

    // Fluffy white brim made of overlapping rounded puffs hugging the curve
    val brimPuffs = listOf(-16.5f to 2.0f, -8.5f to 0.4f, 0f to -0.3f, 8.5f to 0.4f, 16.5f to 2.0f)
    brimPuffs.forEach { (ox, oy) ->
        drawCircle(
            color = brimEdge,
            radius = 7.1f * s,
            center = Offset(cx + ox * s, cy + oy * s + 0.8f * s)
        )
    }
    brimPuffs.forEach { (ox, oy) ->
        drawCircle(
            color = brimColor,
            radius = 6.4f * s,
            center = Offset(cx + ox * s, cy + oy * s)
        )
    }

    // Swaying fluffy pom-pom at the cap tip
    val px = cx + 29f * s + pomOffsetX
    val py = cy + 3.2f * s + pomOffsetY
    drawCircle(color = brimEdge, radius = 6.5f * s, center = Offset(px, py + 0.8f * s))
    drawCircle(color = brimColor, radius = 5.8f * s, center = Offset(px, py))
}

/**
 * Clean non-seasonal brand mark: official spinning Omni vortex ring
 * harmonized with the active theme + crisp wordmark underneath.
 */
@Composable
private fun ClassicSpinningOmniRing(
    isDark: Boolean,
    hasWallpaper: Boolean,
    accentColor: Color,
    logoHeight: Dp,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val tapScale = remember { Animatable(1f) }
    val tapSpin = remember { Animatable(0f) }

    val infinite = rememberInfiniteTransition(label = "omni_ring_motion")
    val spinAngle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 18_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ring_spin"
    )
    val orbitAngle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 9_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orbit_sweep"
    )

    val onBg = MaterialTheme.colorScheme.onBackground
    val vortexTint = when {
        hasWallpaper -> lerp(Color.White, accentColor, 0.14f)
        isDark -> lerp(Color.White, accentColor, 0.22f)
        else -> lerp(onBg, accentColor, 0.26f)
    }
    val wordmarkColor = if (hasWallpaper) Color.White else onBg
    val ringSize = (logoHeight - 22.dp).coerceAtLeast(64.dp)
    val haloSize = ringSize + 18.dp
    val interactionSource = remember { MutableInteractionSource() }

    Column(
        modifier = modifier.clickable(
            interactionSource = interactionSource,
            indication = null
        ) {
            scope.launch {
                launch {
                    tapScale.snapTo(0.88f)
                    tapScale.animateTo(1f, spring(dampingRatio = 0.52f, stiffness = Spring.StiffnessMedium))
                }
                launch {
                    tapSpin.animateTo(tapSpin.value + 360f, spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessLow))
                }
            }
        },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(haloSize)
                .graphicsLayer {
                    scaleX = tapScale.value
                    scaleY = tapScale.value
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val d = density
                val center = Offset(size.width / 2f, size.height / 2f)
                val inset = 3f * d
                val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
                val topLeft = Offset(inset, inset)

                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            accentColor.copy(alpha = if (isDark || hasWallpaper) 0.14f else 0.08f),
                            Color.Transparent
                        ),
                        center = center,
                        radius = size.minDimension * 0.5f
                    ),
                    radius = size.minDimension * 0.5f,
                    center = center
                )
                drawArc(
                    color = onBg.copy(alpha = if (hasWallpaper) 0.16f else if (isDark) 0.08f else 0.07f),
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = 0.8f * d)
                )
                rotate(degrees = orbitAngle + tapSpin.value * 0.5f) {
                    drawArc(
                        brush = Brush.sweepGradient(
                            0.00f to Color.Transparent,
                            0.18f to accentColor.copy(alpha = if (isDark || hasWallpaper) 0.80f else 0.72f),
                            0.28f to Color.Transparent,
                            1.00f to Color.Transparent
                        ),
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = 1.6f * d, cap = StrokeCap.Round)
                    )
                }
            }
            Image(
                painter = painterResource(id = R.drawable.ic_omni_logo),
                contentDescription = "Omni Browser Logo",
                colorFilter = ColorFilter.tint(vortexTint),
                modifier = Modifier
                    .size(ringSize)
                    .graphicsLayer { rotationZ = spinAngle + tapSpin.value },
                contentScale = ContentScale.Fit
            )
        }
        Text(
            text = "Omni",
            fontSize = 22.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.5).sp,
            color = wordmarkColor,
            style = TextStyle(
                shadow = if (hasWallpaper) Shadow(
                    color = Color.Black.copy(alpha = 0.55f),
                    offset = Offset(0f, 1.5f),
                    blurRadius = 6f
                ) else null
            )
        )
    }
}
