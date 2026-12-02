package com.obak.ai.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

@Composable
fun ParticleOrb(
    modifier: Modifier = Modifier,
    particleCount: Int = 900
) {
    val transition = rememberInfiniteTransition(label = "orb")
    val rotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 24000, easing = LinearEasing)
        ),
        label = "rotation"
    )

    val particles = remember(particleCount) {
        val random = Random(42)
        List(particleCount) {
            Triple(
                sqrt(random.nextFloat()),
                random.nextFloat() * 2f * PI.toFloat(),
                random.nextFloat()
            )
        }
    }

    Canvas(modifier = modifier) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = size.minDimension / 2f * 0.9f

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0x40A78BFA), Color.Transparent),
                center = center,
                radius = radius
            ),
            radius = radius,
            center = center
        )

        particles.forEach { (distance, angle, shade) ->
            val a = angle + rotation * (PI.toFloat() / 180f)
            val r = distance * radius
            val position = Offset(center.x + cos(a) * r, center.y + sin(a) * r)
            drawCircle(
                color = Color(0xFF7C3AED).copy(alpha = 0.3f + 0.6f * shade),
                radius = 1.5f + 2f * shade,
                center = position
            )
        }
    }
}