package com.sfj3861.gddualapp

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer

@Composable
fun PulsoHeart(beatCount: Int, modifier: Modifier = Modifier) {
    val pulse = remember { Animatable(1f) }
    LaunchedEffect(beatCount) {
        if (beatCount > 0) {
            pulse.snapTo(1f)
            pulse.animateTo(1.5f, spring(dampingRatio = 0.42f, stiffness = 900f))
            pulse.animateTo(1f, spring(dampingRatio = 0.48f, stiffness = 520f))
        }
    }

    Canvas(modifier.graphicsLayer {
        scaleX = pulse.value
        scaleY = pulse.value
    }) {
        val w = size.minDimension * 0.64f
        val h = w * 0.9f
        val x = (size.width - w) / 2f
        val y = (size.height - h) / 2f
        val heart = Path().apply {
            moveTo(x + w * 0.5f, y + h * 0.9f)
            cubicTo(x + w * 0.38f, y + h * 0.76f, x + w * 0.02f, y + h * 0.48f, x + w * 0.05f, y + h * 0.27f)
            cubicTo(x + w * 0.08f, y + h * 0.02f, x + w * 0.39f, y - h * 0.02f, x + w * 0.5f, y + h * 0.2f)
            cubicTo(x + w * 0.61f, y - h * 0.02f, x + w * 0.92f, y + h * 0.02f, x + w * 0.95f, y + h * 0.27f)
            cubicTo(x + w * 0.98f, y + h * 0.48f, x + w * 0.62f, y + h * 0.76f, x + w * 0.5f, y + h * 0.9f)
            close()
        }
        drawCircle(
            brush = Brush.radialGradient(
                listOf(Color(0x66FF244F), Color(0x00FF244F)),
                center = Offset(size.width / 2f, size.height / 2f),
                radius = w * 0.78f
            ),
            radius = w * 0.78f,
            center = Offset(size.width / 2f, size.height / 2f)
        )
        drawPath(heart, Color(0x99090018), alpha = 0.8f)
        drawPath(
            heart,
            Brush.linearGradient(
                listOf(Color(0xFFFF7188), Color(0xFFE50935), Color(0xFF8F001F)),
                start = Offset(x, y),
                end = Offset(x + w, y + h)
            )
        )
        drawOval(
            brush = Brush.radialGradient(
                listOf(Color(0xCCFFFFFF), Color(0x55FFFFFF), Color(0x00FFFFFF))
            ),
            topLeft = Offset(x + w * 0.18f, y + h * 0.12f),
            size = androidx.compose.ui.geometry.Size(w * 0.38f, h * 0.22f)
        )
        drawPath(heart, Color(0x66FFFFFF), style = Stroke(width = w * 0.012f))
    }
}
