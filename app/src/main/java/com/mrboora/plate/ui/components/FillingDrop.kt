package com.mrboora.plate.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import com.mrboora.plate.ui.theme.Plate
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

/** Overshoots a touch, like water settling. */
private val POUR = CubicBezierEasing(0.3f, 1.3f, 0.4f, 1f)

/** One glass of water (board PageMotion): it fills from the bottom with a small wave, and empties the same way. */
@Composable
fun FillingDrop(full: Boolean, modifier: Modifier = Modifier) {
    val c = Plate.colors
    val still = reduceMotion()
    val level = remember { Animatable(if (full) 1f else 0f) }
    val wave = remember { Animatable(1f) }
    val pop = remember { Animatable(1f) }
    var was by remember { mutableStateOf(full) }
    LaunchedEffect(full) {
        if (was == full) return@LaunchedEffect
        was = full
        val to = if (full) 1f else 0f
        if (still) { level.snapTo(to); return@LaunchedEffect }
        launch { level.animateTo(to, tween(500, easing = POUR)) }
        if (full) {
            launch { wave.snapTo(0f); wave.animateTo(1f, tween(1600, easing = LinearEasing)) }
            launch { pop.snapTo(0f); pop.animateTo(1f, tween(450)) }
        }
    }
    Canvas(modifier) {
        // The board's drop is 28 × 40 with its tip at the top.
        val u = minOf(size.width / 28f, size.height / 40f)
        val lift = sin(pop.value * PI.toFloat())
        withTransform({
            translate((size.width - 28 * u) / 2, (size.height - 40 * u) / 2 - 5 * u * lift)
            scale(u * (1 + 0.1f * lift), u * (1 + 0.06f * lift), Offset.Zero)
        }) {
            val drop = Path().apply { moveTo(14f, 1f); cubicTo(14f, 1f, 1f, 17f, 1f, 26f); cubicTo(1f, 33.2f, 6.8f, 39f, 14f, 39f); cubicTo(21.2f, 39f, 27f, 33.2f, 27f, 26f); cubicTo(27f, 17f, 14f, 1f, 14f, 1f); close() }
            clipPath(drop) {
                drawRect(c.track, size = Size(28f, 40f))
                if (level.value > 0.01f) {
                    val top = 40f * (1 - level.value)
                    val swing = if (wave.value < 1f) 3f * (1 - wave.value) else 0f
                    val water = Path().apply {
                        moveTo(0f, top)
                        for (x in 0..28 step 2) lineTo(x.toFloat(), top + swing * sin((x / 28f + wave.value * 2) * 2 * PI.toFloat()))
                        lineTo(28f, 40f); lineTo(0f, 40f); close()
                    }
                    drawPath(water, Brush.verticalGradient(listOf(lerp(c.water, Color.White, 0.42f), c.water, lerp(c.water, Color.Black, 0.18f)), startY = top.coerceAtLeast(0f), endY = 40f))
                }
            }
            if (full) drawArc(Color.White, 100f, 70f, false, Offset(5f, 20f), Size(16f, 15f), alpha = level.value.coerceIn(0f, 1f), style = Stroke(2.6f, cap = StrokeCap.Round))
        }
    }
}
