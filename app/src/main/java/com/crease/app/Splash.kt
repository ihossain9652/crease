package com.crease.app

import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin

private val SplashGreen = Color(0xFF0F5132)
private val Stump = Color(0xFFF6F3EA)
private val Bail = Color(0xFFE9C46A)
private val BallRed = Color(0xFFD62828)

const val SPLASH_MS = 2300f

// ---- easing helpers, all on 0..1
private fun seg(t: Float, start: Float, dur: Float) = ((t - start) / dur).coerceIn(0f, 1f)
private fun easeOutCubic(x: Float) = 1f - (1f - x) * (1f - x) * (1f - x)
private fun easeInOut(x: Float) = if (x < 0.5f) 4f * x * x * x else 1f - ((-2f * x + 2f).let { it * it * it }) / 2f
/** Damped spring settling at 1, with a visible overshoot. */
private fun springy(x: Float, freq: Float = 11f, damp: Float = 5.5f) = if (x >= 1f) 1f else 1f - exp(-damp * x) * cos(freq * x)
private fun backOut(x: Float) = 1f + 2.70158f * (x - 1f).let { it * it * it } + 1.70158f * (x - 1f).let { it * it }
private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

/**
 * Launch animation: icon → deconstruct → reassemble → lockup.
 *  1. starts on the exact frame Android's own splash shows (the launcher icon on pitch green)
 *  2. the stumps fan out, the bails pop off spinning and the ball loops round the wicket
 *  3. everything clatters back, the logo shrinks and slides left
 *  4. the crease line draws out under the name and each letter pops up as it passes
 *  5. the green fades to reveal the home screen behind, then the lockup goes
 * Tap to skip. [frameMs] freezes the animation at that moment (for screenshots).
 */
@Composable
fun SplashScreen(frameMs: Float? = null, onDone: () -> Unit) {
    val clock = remember { Animatable(frameMs ?: 0f) }
    LaunchedEffect(Unit) {
        if (frameMs != null) return@LaunchedEffect
        clock.animateTo(SPLASH_MS, tween(SPLASH_MS.toInt(), easing = LinearEasing))
        onDone()
    }
    val word = "Crease"
    val paint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            typeface = if (Build.VERSION.SDK_INT >= 28) Typeface.create(Typeface.DEFAULT, 900, false) else Typeface.DEFAULT_BOLD
        }
    }

    Canvas(
        Modifier.fillMaxSize().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onDone() },
    ) {
        val t = clock.value
        val c = center

        // --- timeline (ms)
        val burst = easeOutCubic(seg(t, 160f, 380f))            // pieces fly out
        val rejoin = springy(seg(t, 560f, 520f))                // ...and clatter back
        val pop = burst * (1f - rejoin)                         // 0 → 1 → 0, with a little overshoot
        val orbit = easeInOut(seg(t, 160f, 700f))               // ball loops the wicket
        val move = springy(seg(t, 900f, 650f), freq = 9f, damp = 6.5f)
        val write = seg(t, 1120f, 560f)
        val bgFade = easeInOut(seg(t, 1780f, 380f))
        val lockFade = easeInOut(seg(t, 1980f, 320f))

        // --- geometry in the launcher icon's 108-unit viewport.
        // Android 12+ draws a splash icon without a background plate at 288dp, so start at that size.
        val u0 = 288.dp.toPx() / 108f
        val u1 = 112.dp.toPx() / 108f
        val u = lerp(u0, u1, move)
        val gx = 60.5f; val gy = 57f                            // visual centre of the stumps + ball
        val glyphW = 45f                                        // spans 38..83 units
        paint.textSize = 40.sp.toPx()
        paint.letterSpacing = -0.02f
        val textW = paint.measureText(word)
        val gap = 12.dp.toPx()
        val lockW = glyphW * u1 + gap + textW
        val start = Offset(c.x + (gx - 54f) * u0, c.y + (gy - 54f) * u0)
        val end = Offset(c.x - lockW / 2f + glyphW * u1 / 2f, c.y)
        val a = Offset(lerp(start.x, end.x, move), lerp(start.y, end.y, move))
        fun p(x: Float, y: Float) = Offset(a.x + (x - gx) * u, a.y + (y - gy) * u)

        drawRect(SplashGreen.copy(alpha = 1f - bgFade))

        val lockAlpha = 1f - lockFade
        val lockScale = 1f + 0.06f * lockFade
        withTransform({ scale(lockScale, lockScale, pivot = c) }) {
            // crease line: the icon's faint line, extending under the name as it's written
            val lineL = p(26f, 76f).x
            val iconR = p(82f, 76f).x
            val textL = a.x + glyphW * u1 / 2f + gap
            val lineR = lerp(iconR, textL + textW, write)
            drawRect(Color.White.copy(alpha = (0.2f + 0.15f * write) * lockAlpha), Offset(lineL, p(0f, 76f).y), Size(lineR - lineL, 2.5f * u))

            // stumps fan out around their base
            listOf(39f, 51.25f, 63.5f).forEachIndexed { i, x ->
                val base = p(x + 2.75f, 76f)
                rotate(degrees = (i - 1) * 14f * pop, pivot = base) {
                    drawRoundRect(Stump.copy(alpha = lockAlpha), p(x, 38f), Size(5.5f * u, 38f * u), CornerRadius(1.2f * u))
                }
            }

            // bails pop off spinning, then drop back on
            for ((i, bx) in listOf(38f, 54.5f).withIndex()) {
                val dir = if (i == 0) -1f else 1f
                val o = p(bx + 7.75f + dir * 10f * pop, 35f - 22f * pop)
                rotate(degrees = dir * 220f * pop, pivot = o) {
                    drawRoundRect(Bail.copy(alpha = lockAlpha), Offset(o.x - 7.75f * u, o.y - 1.5f * u), Size(15.5f * u, 3f * u), CornerRadius(1f * u))
                }
            }

            // ball loops round the wicket with a comet trail, finishing where it sits in the logo
            val ocx = 54f; val ocy = 57f
            val r0 = hypot(74f - ocx, 64f - ocy)
            val ang0 = atan2(64f - ocy, 74f - ocx)
            fun ballAt(k: Float): Offset {
                val ang = ang0 - 2f * PI.toFloat() * k
                val r = r0 + 16f * sin(PI.toFloat() * k)
                return p(ocx + r * cos(ang), ocy + r * sin(ang))
            }
            if (orbit in 0.001f..0.999f) {
                for (k in 1..9) {
                    val tt = orbit - k * 0.022f
                    if (tt <= 0f) break
                    drawCircle(BallRed.copy(alpha = 0.32f * (1f - k / 10f) * lockAlpha), 9f * u * (1f - k * 0.07f), ballAt(tt))
                }
            }
            val bc = ballAt(orbit)
            drawCircle(BallRed.copy(alpha = lockAlpha), 9f * u, bc)
            rotate(degrees = -720f * orbit, pivot = bc) {
                for (side in listOf(-1f, 1f)) {
                    val path = Path().apply {
                        moveTo(bc.x + side * 5.5f * u, bc.y - 6.5f * u)
                        quadraticTo(bc.x, bc.y, bc.x + side * 5.5f * u, bc.y + 6.5f * u)
                    }
                    drawPath(path, Stump.copy(alpha = lockAlpha), style = Stroke(1.2f * u, cap = StrokeCap.Round))
                }
            }
            // ripple when everything clicks back together
            val ring = seg(t, 760f, 520f)
            if (ring > 0f && ring < 1f) {
                drawCircle(
                    Color.White.copy(alpha = 0.28f * (1f - ring) * lockAlpha), (34f + 40f * easeOutCubic(ring)) * u, p(56f, 56f),
                    style = Stroke(2.dp.toPx() * (1f - ring) + 0.5f),
                )
            }

            // name: each letter pops up as the crease line reaches it
            if (write > 0f) letters(word, paint, textL, c.y + paint.textSize * 0.36f, lerp(iconR, textL + textW + paint.textSize, write), lockAlpha)
        }
    }
}

private fun DrawScope.letters(word: String, paint: Paint, x0: Float, baseline: Float, reach: Float, alpha: Float) {
    drawIntoCanvas { cv ->
        var x = x0
        for (ch in word) {
            val s = ch.toString()
            val w = paint.measureText(s)
            val k = ((reach - x) / (w * 1.6f)).coerceIn(0f, 1f)
            if (k > 0f) {
                val e = backOut(k)
                paint.alpha = (255 * k * alpha).toInt()
                cv.nativeCanvas.save()
                cv.nativeCanvas.translate(0f, (1f - e) * paint.textSize * 0.45f)
                cv.nativeCanvas.drawText(s, x, baseline, paint)
                cv.nativeCanvas.restore()
            }
            x += w
        }
        paint.alpha = 255
    }
}
