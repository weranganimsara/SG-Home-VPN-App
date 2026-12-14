package com.sghome.vpn.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sghome.vpn.ui.theme.*
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

private data class CyberParticle(
    val x: Float,
    val y: Float,
    val vx: Float,
    val vy: Float,
    val radius: Float,
    val alpha: Float
)

@Composable
fun LiquidGlassBackground(
    darkIntensity: Float = 1.0f,
    isConnected: Boolean = false,
    isConnecting: Boolean = false,
    themePreset: String = "CYBER_CYAN",
    reducedMotion: Boolean = false,
    content: @Composable BoxScope.() -> Unit
) {
    val isLight = LocalIsLightMode.current
    val bgBase = when {
        isLight -> Color(0xFFEFF6FF)
        darkIntensity >= 0.9f -> Color(0xFF03060E)
        else -> Color(0xFF090F1E)
    }
    val presetPrimary = when (themePreset) {
        "AURORA_VIOLET" -> Color(0xFFA855F7)
        "EMERALD_MATRIX" -> Color(0xFF10B981)
        else -> NeonCyan
    }
    val glowColor by animateColorAsState(
        targetValue = when {
            isConnected -> ConnectedGreen
            isConnecting -> WarningAmber
            else -> presetPrimary
        },
        animationSpec = tween(if (reducedMotion) 100 else 700),
        label = "bgGlow"
    )
    val auroraSecondary = when (themePreset) {
        "EMERALD_MATRIX" -> Color(0xFF06B6D4)
        else -> Color(0xFF7C3AED)
    }

    val particles = remember {
        List(24) { idx ->
            val angle = (idx * 137.5f) * (PI / 180.0)
            val speed = 0.00045f + (idx % 5) * 0.00018f
            CyberParticle(
                x = ((idx * 43) % 100) / 100f,
                y = ((idx * 71) % 100) / 100f,
                vx = (cos(angle) * speed).toFloat(),
                vy = (sin(angle) * speed).toFloat(),
                radius = 1.6f + (idx % 4) * 1.1f,
                alpha = 0.25f + (idx % 5) * 0.12f
            )
        }
    }

    var tick by remember { mutableFloatStateOf(0f) }
    if (!reducedMotion) {
        LaunchedEffect(isConnected, isConnecting) {
            while (true) {
                withFrameNanos { frameTime ->
                    tick = (frameTime / 1_000_000_000f)
                }
            }
        }
    }

    val speedMult = when {
        isConnecting -> 2.8f
        isConnected -> 1.5f
        else -> 1.0f
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgBase)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val phase = tick * 0.35f * speedMult

            // 1. Moving Aurora Waves
            val aurora1Center = Offset(
                w * (0.5f + 0.18f * cos(phase)),
                h * (0.24f + 0.06f * sin(phase * 1.3f))
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(glowColor.copy(alpha = if (isConnected) 0.20f else 0.14f), Color.Transparent),
                    center = aurora1Center,
                    radius = w * 0.9f
                ),
                radius = w * 0.9f,
                center = aurora1Center
            )

            val aurora2Center = Offset(
                w * (0.8f - 0.16f * sin(phase * 0.8f)),
                h * (0.78f + 0.05f * cos(phase))
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(auroraSecondary.copy(alpha = 0.11f), Color.Transparent),
                    center = aurora2Center,
                    radius = w * 0.78f
                ),
                radius = w * 0.78f,
                center = aurora2Center
            )

            // 2. Subtle Perspective Digital Grid at Bottom
            val horizonY = h * 0.68f
            val gridColor = glowColor.copy(alpha = 0.055f)
            for (i in 0..6) {
                val frac = i / 6f
                val y = horizonY + (h - horizonY) * (frac * frac)
                drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 1.dp.toPx())
            }
            for (i in -3..3) {
                val topX = w * 0.5f + i * (w * 0.08f)
                val botX = w * 0.5f + i * (w * 0.32f)
                drawLine(gridColor, Offset(topX, horizonY), Offset(botX, h), strokeWidth = 1.dp.toPx())
            }

            // 3. Galaxy Particles & Connected Digital Mesh
            if (!reducedMotion) {
                val positions = particles.map { p ->
                    val px = ((p.x + tick * p.vx * 18f * speedMult) % 1f).let { if (it < 0f) it + 1f else it } * w
                    val py = ((p.y + tick * p.vy * 18f * speedMult) % 1f).let { if (it < 0f) it + 1f else it } * h
                    Offset(px, py)
                }
                val maxDist = w * 0.26f
                for (i in positions.indices) {
                    for (j in i + 1 until positions.size) {
                        val dx = positions[i].x - positions[j].x
                        val dy = positions[i].y - positions[j].y
                        val dist = sqrt(dx * dx + dy * dy)
                        if (dist < maxDist) {
                            val lineAlpha = (1f - dist / maxDist) * (if (isConnected) 0.18f else 0.10f)
                            drawLine(
                                color = glowColor.copy(alpha = lineAlpha),
                                start = positions[i],
                                end = positions[j],
                                strokeWidth = 1.dp.toPx()
                            )
                        }
                    }
                }
                positions.forEachIndexed { idx, pos ->
                    val p = particles[idx]
                    drawCircle(
                        color = glowColor.copy(alpha = p.alpha),
                        radius = p.radius.dp.toPx(),
                        center = pos
                    )
                }
            }
        }
        content()
    }
}

@Composable
fun LiquidGlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 24.dp,
    accentBorder: Color? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val isLight = LocalIsLightMode.current
    val shape = RoundedCornerShape(cornerRadius)
    val topBorder = accentBorder?.copy(alpha = if (isLight) 0.65f else 0.48f)
        ?: if (isLight) Color.White.copy(alpha = 0.9f) else CyanEdge.copy(alpha = 0.26f)
    val bottomBorder = if (isLight) Color(0xFF94A3B8).copy(alpha = 0.25f) else Color.White.copy(alpha = 0.05f)
    val cardColors = if (isLight) {
        listOf(Color.White.copy(alpha = 0.85f), Color(0xFFF8FAFC).copy(alpha = 0.72f))
    } else {
        listOf(
            Color.White.copy(alpha = 0.09f),
            Color.White.copy(alpha = 0.04f),
            Color(0xFF0A1120).copy(alpha = 0.78f)
        )
    }

    val cardModifier = modifier
        .shadow(
            elevation = if (isLight) 8.dp else 16.dp,
            shape = shape,
            ambientColor = Color.Black.copy(alpha = if (isLight) 0.12f else 0.5f),
            spotColor = (accentBorder ?: NeonCyan).copy(alpha = 0.18f)
        )
        .clip(shape)
        .background(Brush.verticalGradient(colors = cardColors))
        .border(
            width = 1.dp,
            brush = Brush.verticalGradient(colors = listOf(topBorder, bottomBorder)),
            shape = shape
        )
        .let { m -> if (onClick != null) m.clickable { onClick() } else m }

    Column(modifier = cardModifier, content = content)
}

@Composable
fun LiquidConnectOrb(
    isConnected: Boolean,
    isConnecting: Boolean,
    reducedMotion: Boolean,
    hapticEnabled: Boolean,
    onClick: () -> Unit,
    centerContent: @Composable ColumnScope.() -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.93f else 1.0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "orbScale"
    )

    val ringColor by animateColorAsState(
        targetValue = when {
            isConnected -> ConnectedGreen
            isConnecting -> WarningAmber
            else -> NeonCyan
        },
        animationSpec = tween(450),
        label = "orbColor"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "orbSpin")
    val rotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isConnecting) 1200 else 4800, easing = LinearEasing)
        ),
        label = "rotation"
    )
    val counterRotation by infiniteTransition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isConnecting) 1800 else 7200, easing = LinearEasing)
        ),
        label = "counterRotation"
    )

    Box(
        modifier = Modifier
            .size(226.dp)
            .scale(scale)
            .clickable(
                interactionSource = interactionSource,
                indication = null
            ) {
                if (hapticEnabled) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onClick()
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(ringColor.copy(alpha = if (isConnected) 0.26f else 0.14f), Color.Transparent)
                ),
                radius = size.minDimension / 2f
            )
            if (!reducedMotion) {
                // Outer orbital gyro arc
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(Color.Transparent, ringColor.copy(alpha = 0.85f), Color.Transparent)
                    ),
                    startAngle = rotation,
                    sweepAngle = if (isConnected || isConnecting) 230f else 140f,
                    useCenter = false,
                    style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round)
                )
                // Inner counter-rotating ring
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(Color.Transparent, NeonBlue.copy(alpha = 0.55f), Color.Transparent)
                    ),
                    startAngle = counterRotation,
                    sweepAngle = 150f,
                    useCenter = false,
                    topLeft = Offset(10.dp.toPx(), 10.dp.toPx()),
                    size = androidx.compose.ui.geometry.Size(size.width - 20.dp.toPx(), size.height - 20.dp.toPx()),
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                )
            } else {
                drawCircle(
                    color = ringColor.copy(alpha = 0.3f),
                    radius = size.minDimension / 2f - 4.dp.toPx(),
                    style = Stroke(width = 2.dp.toPx())
                )
            }
        }

        Box(
            modifier = Modifier
                .size(182.dp)
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.16f),
                            ringColor.copy(alpha = 0.14f),
                            Color(0xFF060C18).copy(alpha = 0.94f)
                        )
                    )
                )
                .border(
                    width = 1.5.dp,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.38f),
                            ringColor.copy(alpha = 0.48f)
                        )
                    ),
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, content = centerContent)
        }
    }
}

@Composable
fun LiveSpeedSparkline(
    samples: List<Float>,
    lineColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        if (samples.size < 2) return@Canvas
        val maxVal = (samples.maxOrNull() ?: 1f).coerceAtLeast(10f)
        val stepX = size.width / (samples.size - 1).coerceAtLeast(1)
        val linePath = Path()
        val fillPath = Path()

        samples.forEachIndexed { idx, value ->
            val x = idx * stepX
            val norm = (value / maxVal).coerceIn(0f, 1f)
            val y = size.height - (norm * size.height * 0.85f) - (size.height * 0.08f)
            if (idx == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, size.height)
                fillPath.lineTo(x, y)
            } else {
                val prevX = (idx - 1) * stepX
                val prevNorm = (samples[idx - 1] / maxVal).coerceIn(0f, 1f)
                val prevY = size.height - (prevNorm * size.height * 0.85f) - (size.height * 0.08f)
                val midX = (prevX + x) / 2f
                linePath.cubicTo(midX, prevY, midX, y, x, y)
                fillPath.cubicTo(midX, prevY, midX, y, x, y)
            }
            if (idx == samples.lastIndex) {
                fillPath.lineTo(x, size.height)
                fillPath.close()
            }
        }

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(lineColor.copy(alpha = 0.30f), Color.Transparent)
            )
        )
        drawPath(
            path = linePath,
            color = lineColor,
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}

@Composable
fun SpeedArcGauge(
    mbps: Float,
    pingMs: Int,
    jitterMs: Int = 0,
    isTesting: Boolean,
    modifier: Modifier = Modifier
) {
    val animatedSweep by animateFloatAsState(
        targetValue = (mbps.coerceIn(0f, 100f) / 100f) * 240f,
        animationSpec = tween(durationMillis = 850, easing = FastOutSlowInEasing),
        label = "gaugeSweep"
    )
    val infiniteTransition = rememberInfiniteTransition(label = "testPulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "pulseAlpha"
    )

    Box(modifier = modifier.size(230.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeW = 14.dp.toPx()
            drawArc(
                color = Color.White.copy(alpha = 0.08f),
                startAngle = 150f,
                sweepAngle = 240f,
                useCenter = false,
                style = Stroke(width = strokeW, cap = StrokeCap.Round)
            )
            drawArc(
                brush = Brush.sweepGradient(
                    colors = listOf(NeonBlue, NeonCyan, ConnectedGreen)
                ),
                startAngle = 150f,
                sweepAngle = if (isTesting && animatedSweep < 30f) 60f else animatedSweep,
                useCenter = false,
                style = Stroke(width = strokeW, cap = StrokeCap.Round)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = if (mbps > 0.05f) "%.1f".format(mbps) else if (isTesting) "..." else "0.0",
                color = if (isTesting) NeonCyan.copy(alpha = pulseAlpha) else TextPrimary,
                fontSize = 42.sp,
                fontWeight = FontWeight.Bold
            )
            Text("Mbps", color = NeonCyan, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = when {
                    pingMs > 0 -> "Ping $pingMs ms • Jitter ${jitterMs}ms"
                    pingMs == -1 -> "Ping ERR"
                    else -> "Tap to test"
                },
                color = if (pingMs > 0) ConnectedGreen else TextSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
fun NetworkRadarCanvas(
    isConnected: Boolean,
    nodeCount: Int,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "radar")
    val sweep by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(4000, easing = LinearEasing)),
        label = "radarSweep"
    )
    val accent = if (isConnected) ConnectedGreen else NeonCyan
    Canvas(modifier = modifier) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val maxR = size.minDimension / 2f - 8.dp.toPx()
        listOf(0.35f, 0.65f, 1.0f).forEach { frac ->
            drawCircle(
                color = accent.copy(alpha = 0.16f),
                radius = maxR * frac,
                center = center,
                style = Stroke(width = 1.dp.toPx())
            )
        }
        drawArc(
            brush = Brush.sweepGradient(listOf(Color.Transparent, accent.copy(alpha = 0.35f))),
            startAngle = sweep,
            sweepAngle = 70f,
            useCenter = true,
            topLeft = Offset(center.x - maxR, center.y - maxR),
            size = androidx.compose.ui.geometry.Size(maxR * 2, maxR * 2)
        )
        // Plot user center & real config endpoint markers
        drawCircle(color = Color.White, radius = 4.dp.toPx(), center = center)
        val count = nodeCount.coerceIn(1, 6)
        for (i in 0 until count) {
            val angle = (i * (360f / count) + 35f) * (PI / 180.0)
            val r = maxR * (0.55f + (i % 2) * 0.25f)
            val pt = Offset(center.x + (cos(angle) * r).toFloat(), center.y + (sin(angle) * r).toFloat())
            drawLine(accent.copy(alpha = 0.45f), center, pt, strokeWidth = 1.5.dp.toPx())
            drawCircle(accent, radius = 4.5.dp.toPx(), center = pt)
        }
    }
}

data class NavTabItem(
    val id: String,
    val label: String,
    val icon: ImageVector
)

@Composable
fun FloatingLiquidNavBar(
    tabs: List<NavTabItem>,
    selectedId: String,
    hapticEnabled: Boolean,
    onSelect: (String) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val isLight = LocalIsLightMode.current
    val navBg = if (isLight) {
        listOf(Color.White.copy(alpha = 0.92f), Color(0xFFF1F5F9).copy(alpha = 0.95f))
    } else {
        listOf(Color(0xFF152036).copy(alpha = 0.88f), Color(0xFF0A101E).copy(alpha = 0.94f))
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(20.dp, RoundedCornerShape(30.dp), spotColor = NeonCyan.copy(alpha = 0.2f))
                .clip(RoundedCornerShape(30.dp))
                .background(Brush.verticalGradient(colors = navBg))
                .border(
                    1.dp,
                    Brush.verticalGradient(
                        colors = listOf(CyanEdge.copy(alpha = 0.32f), Color.White.copy(alpha = 0.06f))
                    ),
                    RoundedCornerShape(30.dp)
                )
                .padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEach { tab ->
                val selected = tab.id == selectedId
                val itemScale by animateFloatAsState(
                    targetValue = if (selected) 1.06f else 0.96f,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                    label = "tabScale"
                )
                val tint by animateColorAsState(
                    targetValue = if (selected) NeonCyan else TextSecondary,
                    label = "tabTint"
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .scale(itemScale)
                        .clip(RoundedCornerShape(22.dp))
                        .background(if (selected) NeonCyan.copy(alpha = 0.14f) else Color.Transparent)
                        .clickable {
                            if (hapticEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelect(tab.id)
                        }
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = tab.label,
                        tint = tint,
                        modifier = Modifier.size(21.dp)
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = tab.label,
                        color = tint,
                        fontSize = 10.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
