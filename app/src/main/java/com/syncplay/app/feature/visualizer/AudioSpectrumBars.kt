package com.syncplay.app.feature.visualizer

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlin.math.sin

@Composable
fun AudioSpectrumBars(
    isPlaying: Boolean,
    positionMs: Long,
    modifier: Modifier = Modifier.fillMaxWidth().height(80.dp),
    barCount: Int = 32
) {
    val barAmplitudes = remember(barCount) {
        List(barCount) { Animatable(0.1f) }
    }

    LaunchedEffect(isPlaying, positionMs) {
        if (isPlaying) {
            val timeFactor = positionMs / 150.0
            barAmplitudes.forEachIndexed { i, anim ->
                val targetHeight = (sin(timeFactor + (i * 0.4)) * 0.45f + 0.5f).toFloat().coerceIn(0.15f, 0.95f)
                anim.animateTo(
                    targetValue = targetHeight,
                    animationSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing)
                )
            }
        } else {
            barAmplitudes.forEach { anim ->
                anim.animateTo(0.08f, animationSpec = tween(durationMillis = 300))
            }
        }
    }

    Canvas(modifier = modifier) {
        val width = size.width
        val height = size.height
        val totalSpacing = width * 0.2f
        val barWidth = (width - totalSpacing) / barCount
        val spacing = totalSpacing / (barCount + 1)

        for (i in 0 until barCount) {
            val barHeight = height * barAmplitudes[i].value
            val x = spacing + i * (barWidth + spacing)
            val y = height - barHeight

            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFFA855F7),
                        Color(0xFF6366F1),
                        Color(0xFF10B981)
                    )
                ),
                topLeft = Offset(x, y),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
            )
        }
    }
}
