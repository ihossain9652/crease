package com.crease.app

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val SplashGreen = Color(0xFF0F5132)
private val Stump = Color(0xFFF6F3EA)
private val Bail = Color(0xFFE9C46A)
private val BallRed = Color(0xFFD62828)

/**
 * Launch animation built from the app icon: the crease is drawn, the stumps spring up,
 * the bails drop on, and the ball swings in and settles where it sits in the logo.
 * Tap anywhere to skip. [still] renders the final frame (used for screenshots).
 */
@Composable
fun SplashScreen(still: Boolean = false, onDone: () -> Unit) {
    val crease = remember { Animatable(if (still) 1f else 0f) }
    val stumps = remember { List(3) { Animatable(if (still) 1f else 0f) } }
    val bails = remember { Animatable(if (still) 1f else 0f) }
    val ball = remember { Animatable(if (still) 1f else 0f) }
    val ring = remember { Animatable(if (still) 1f else 0f) }
    val word = remember { Animatable(if (still) 1f else 0f) }
    val tag = remember { Animatable(if (still) 1f else 0f) }

    LaunchedEffect(Unit) {
        if (still) return@LaunchedEffect
        launch { crease.animateTo(1f, tween(320, easing = FastOutSlowInEasing)) }
        stumps.forEachIndexed { i, a ->
            launch {
                delay(120L + i * 90L)
                a.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 320f))
            }
        }
        launch {
            delay(520)
            bails.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = 420f))
        }
        launch {
            delay(700)
            ball.animateTo(1f, tween(620, easing = LinearOutSlowInEasing))
            ring.animateTo(1f, tween(520, easing = FastOutSlowInEasing))
        }
        launch {
            delay(1150)
            word.animateTo(1f, spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessLow))
        }
        launch {
            delay(1400)
            tag.animateTo(1f, tween(380))
        }
        delay(2250)
        onDone()
    }

    Box(
        Modifier.fillMaxSize().background(SplashGreen)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onDone() },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Canvas(Modifier.size(190.dp)) {
                val u = size.minDimension / 108f
                fun o(x: Float, y: Float) = Offset(x * u, y * u)

                // crease line grows out from the middle
                val half = 28f * crease.value
                drawRect(Color.White.copy(alpha = 0.2f), o(54f - half, 76f), Size(half * 2 * u, 2.5f * u))

                // stumps rise from the crease with a springy overshoot
                listOf(39f, 51.25f, 63.5f).forEachIndexed { i, x ->
                    val h = 38f * stumps[i].value.coerceAtLeast(0f)
                    drawRoundRect(Stump, o(x, 76f - h), Size(5.5f * u, h * u), CornerRadius(1.2f * u))
                }

                // bails drop on and bounce
                val b = bails.value
                if (b > 0f) {
                    val dy = (1f - b) * -26f
                    val a = b.coerceIn(0f, 1f)
                    drawRoundRect(Bail.copy(alpha = a), o(38f, 33.5f + dy), Size(15.5f * u, 3f * u), CornerRadius(1f * u))
                    drawRoundRect(Bail.copy(alpha = a), o(54.5f, 33.5f + dy), Size(15.5f * u, 3f * u), CornerRadius(1f * u))
                }

                // ball swings in on a curve, spinning, and settles in its logo spot
                val t = ball.value
                if (t > 0f) {
                    val sx = -40f; val sy = 98f; val cx = 18f; val cy = 22f; val ex = 74f; val ey = 64f
                    val mt = 1 - t
                    val x = mt * mt * sx + 2 * mt * t * cx + t * t * ex
                    val y = mt * mt * sy + 2 * mt * t * cy + t * t * ey
                    // faint trail
                    for (k in 1..4) {
                        val tt = (t - k * 0.06f).coerceAtLeast(0f)
                        val m2 = 1 - tt
                        val tx = m2 * m2 * sx + 2 * m2 * tt * cx + tt * tt * ex
                        val ty = m2 * m2 * sy + 2 * m2 * tt * cy + tt * tt * ey
                        drawCircle(BallRed.copy(alpha = 0.18f * (1f - t) * (5 - k) / 4f), 9f * u * (1f - k * 0.12f), o(tx, ty))
                    }
                    val c = o(x, y)
                    drawCircle(BallRed, 9f * u, c)
                    rotate(degrees = (1f - t) * -540f, pivot = c) {
                        drawArc(
                            Stump, startAngle = 135f, sweepAngle = 90f, useCenter = false,
                            topLeft = Offset(c.x - 3f * u - 11f * u, c.y - 11f * u), size = Size(22f * u, 22f * u),
                            style = Stroke(1.3f * u, cap = StrokeCap.Round),
                        )
                        drawArc(
                            Stump, startAngle = -45f, sweepAngle = 90f, useCenter = false,
                            topLeft = Offset(c.x + 3f * u - 11f * u, c.y - 11f * u), size = Size(22f * u, 22f * u),
                            style = Stroke(1.3f * u, cap = StrokeCap.Round),
                        )
                    }
                    // landing ripple
                    val r = ring.value
                    if (r > 0f && r < 1f) {
                        drawCircle(Color.White.copy(alpha = 0.35f * (1f - r)), (9f + 22f * r) * u, c, style = Stroke(2f * u * (1f - r) + 0.5f))
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            Text(
                "Crease",
                color = Color.White, fontSize = 46.sp, fontWeight = FontWeight.Black, letterSpacing = (-1).sp,
                modifier = Modifier.graphicsLayer {
                    alpha = word.value.coerceIn(0f, 1f)
                    translationY = (1f - word.value) * 40.dp.toPx()
                },
            )
            Text(
                "Every ball counts",
                color = Color.White.copy(alpha = 0.7f), fontSize = 15.sp, letterSpacing = 2.sp,
                modifier = Modifier.graphicsLayer { alpha = tag.value },
            )
        }
    }
}
