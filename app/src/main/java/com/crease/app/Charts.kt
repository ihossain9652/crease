package com.crease.app

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.crease.app.engine.Innings
import com.crease.app.engine.MatchState
import com.crease.app.engine.Shot
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private val Grass = Color(0xFF2E7D4F)
private val GrassDark = Color(0xFF256B42)
private val PitchColor = Color(0xFFD8C38E)

fun shotColor(runs: Int): Color = when (runs) { 4 -> Color(0xFF5DA9FF); 6 -> Color(0xFFFFD166); else -> Color.White.copy(alpha = 0.85f) }

/** Draws the ground with the batter at the centre and the bowler's end at the top. */
private fun DrawScope.field(lhb: Boolean) {
    val c = center
    val r = min(size.width, size.height) / 2f
    drawCircle(Grass, r, c)
    drawCircle(GrassDark, r * 0.52f, c)
    drawCircle(Color.White.copy(alpha = 0.25f), r * 0.52f, c, style = Stroke(1.5f))
    drawCircle(Color.White.copy(alpha = 0.6f), r - 1.5f, c, style = Stroke(3f))
    val pw = r * 0.07f; val ph = r * 0.36f
    drawRect(PitchColor, Offset(c.x - pw / 2, c.y - ph), Size(pw, ph + r * 0.04f))
    drawIntoCanvas { cv ->
        val p = Paint().apply {
            color = Color.White.copy(alpha = 0.75f).toArgb(); textSize = r * 0.09f; isAntiAlias = true
            typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER
        }
        val offRight = !lhb
        cv.nativeCanvas.drawText(if (offRight) "LEG" else "OFF", c.x - r * 0.72f, c.y + r * 0.04f, p)
        cv.nativeCanvas.drawText(if (offRight) "OFF" else "LEG", c.x + r * 0.72f, c.y + r * 0.04f, p)
        p.textSize = r * 0.07f
        cv.nativeCanvas.drawText("BOWLER", c.x, c.y - ph - r * 0.1f, p)
    }
}

private fun DrawScope.shotEnd(s: Shot): Offset {
    val r = min(size.width, size.height) / 2f
    val rad = Math.toRadians(s.ang.toDouble())
    val d = (if (s.runs >= 4) max(s.dist, 0.97f) else s.dist) * r
    return Offset(center.x + (sin(rad) * d).toFloat(), center.y - (cos(rad) * d).toFloat())
}

@Composable
fun WagonWheel(shots: List<Shot>, modifier: Modifier = Modifier, lhb: Boolean = false) {
    Column(modifier) {
        Canvas(Modifier.fillMaxWidth().aspectRatio(1f)) {
            field(lhb)
            for (s in shots.sortedBy { it.runs }) {
                drawLine(shotColor(s.runs), center, shotEnd(s), strokeWidth = if (s.runs >= 4) 4f else 2.5f, cap = StrokeCap.Round)
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            Legend(Color(0xFF9AA39C), "1–3s", shots.count { it.runs in 1..3 })
            Legend(Color(0xFF5DA9FF), "4s", shots.count { it.runs == 4 })
            Legend(Color(0xFFFFD166), "6s", shots.count { it.runs == 6 })
            Legend(Color(0xFFCCCCCC), "Runs", shots.sumOf { it.runs })
        }
    }
}

@Composable
fun Legend(c: Color, label: String, n: Int) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(c))
        Spacer(Modifier.width(6.dp))
        Text("$label  $n", style = MaterialTheme.typography.labelMedium.merge(Num))
    }
}

@Composable
fun ShotDialog(lhb: Boolean, runs: Int, onSkip: () -> Unit, onPick: (Float, Float) -> Unit) {
    AlertDialog(
        onDismissRequest = onSkip,
        title = { Text(if (runs == 1) "Where did the single go?" else "Where did the $runs go?") },
        text = {
            Column {
                Text("Tap the field", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                Canvas(
                    Modifier.fillMaxWidth().aspectRatio(1f).pointerInput(Unit) {
                        detectTapGestures { p ->
                            val cx = size.width / 2f; val cy = size.height / 2f
                            val r = min(size.width, size.height) / 2f
                            val dx = p.x - cx; val dy = p.y - cy
                            var a = Math.toDegrees(atan2(dx.toDouble(), (-dy).toDouble())).toFloat()
                            if (a < 0) a += 360f
                            onPick(a, (hypot(dx, dy) / r).coerceIn(0.15f, 1f))
                        }
                    },
                ) { field(lhb) }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onSkip) { Text("Skip") } },
    )
}

// ---------------------------------------------------------------- over-by-over charts

private fun DrawScope.axisText(text: String, x: Float, y: Float, color: Color, size: Float, align: Paint.Align = Paint.Align.CENTER) {
    drawIntoCanvas {
        it.nativeCanvas.drawText(text, x, y, Paint().apply {
            this.color = color.toArgb(); textSize = size; isAntiAlias = true; textAlign = align
        })
    }
}

/** Axis top that splits into 4 whole-number ticks. */
private fun niceMax(v: Int): Int {
    val steps = listOf(1, 2, 5, 10, 20, 25, 50, 100, 200, 250, 500, 1000)
    for (st in steps) if (v <= st * 4) return st * 4
    return v
}

/** Runs per over for each innings, side by side, with wickets marked. */
@Composable
fun Manhattan(s: MatchState, inns: List<Innings>, modifier: Modifier = Modifier) {
    val grid = MaterialTheme.colorScheme.outlineVariant
    val label = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(modifier.fillMaxWidth().height(220.dp)) {
        val n = inns.maxOfOrNull { it.overs.size } ?: 0
        if (n == 0) return@Canvas
        val top = inns.flatMap { it.overs }.maxOfOrNull { it.runs } ?: 0
        val ymax = niceMax(max(top, 6)).toFloat()
        val left = 34f; val bottom = size.height - 28f; val h = bottom - 12f
        val w = size.width - left
        val tick = (h / 4)
        for (i in 0..4) {
            val y = bottom - tick * i
            drawLine(grid, Offset(left, y), Offset(size.width, y), 1f)
            axisText("${(ymax / 4 * i).toInt()}", left - 6f, y + 8f, label, 22f, Paint.Align.RIGHT)
        }
        val slot = w / n
        val bw = (slot * 0.8f) / inns.size
        inns.forEachIndexed { k, inn ->
            val col = Color(s.setup.teams[inn.batting].color)
            inn.overs.forEach { o ->
                val x = left + o.index * slot + slot * 0.1f + k * bw
                val bh = o.runs / ymax * h
                drawRect(col, Offset(x, bottom - bh), Size(max(bw - 1f, 1f), bh))
                repeat(o.wkts) { w2 -> drawCircle(Color(0xFFD62828), min(bw / 2, 7f), Offset(x + bw / 2, bottom - bh - 8f - w2 * 14f)) }
            }
        }
        val every = when { n <= 10 -> 1; n <= 25 -> 5; n <= 60 -> 10; else -> 20 }
        for (o in 1..n) if (o % every == 0 || o == 1) axisText("$o", left + (o - 1) * slot + slot / 2, size.height - 4f, label, 22f)
    }
}

/** Cumulative runs after each over. */
@Composable
fun Worm(s: MatchState, inns: List<Innings>, modifier: Modifier = Modifier, rate: Boolean = false) {
    val grid = MaterialTheme.colorScheme.outlineVariant
    val label = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(modifier.fillMaxWidth().height(220.dp)) {
        val n = inns.maxOfOrNull { it.overs.size } ?: 0
        if (n == 0) return@Canvas
        fun value(inn: Innings, i: Int): Float {
            val runs = inn.overs[i].scoreAtEnd.toFloat()
            return if (rate) {
                val balls = inn.overs.take(i + 1).sumOf { it.legal }.coerceAtLeast(1)
                runs * s.rules.ballsPerOver / balls
            } else runs
        }
        val top = inns.flatMap { inn -> inn.overs.indices.map { value(inn, it) } }.maxOrNull() ?: 1f
        val ymax = if (rate) (kotlin.math.ceil(top / 2.0) * 2).toFloat().coerceAtLeast(2f) else niceMax(top.toInt().coerceAtLeast(10)).toFloat()
        val left = 40f; val bottom = size.height - 28f; val h = bottom - 12f
        val w = size.width - left - 8f
        for (i in 0..4) {
            val y = bottom - h / 4 * i
            drawLine(grid, Offset(left, y), Offset(size.width, y), 1f)
            val v = ymax / 4 * i
            axisText(if (rate) String.format("%.1f", v) else "${v.toInt()}", left - 6f, y + 8f, label, 22f, Paint.Align.RIGHT)
        }
        val dx = w / n
        inns.forEach { inn ->
            val col = Color(s.setup.teams[inn.batting].color)
            val path = Path()
            path.moveTo(left, bottom - (if (rate) 0f else 0f))
            inn.overs.indices.forEach { i ->
                val x = left + dx * (i + 1)
                val y = bottom - value(inn, i) / ymax * h
                if (i == 0 && rate) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, col, style = Stroke(5f, cap = StrokeCap.Round))
            if (!rate) inn.overs.forEachIndexed { i, o ->
                if (o.wkts > 0) {
                    val x = left + dx * (i + 1); val y = bottom - value(inn, i) / ymax * h
                    drawCircle(Color.White, 9f, Offset(x, y)); drawCircle(Color(0xFFD62828), 7f, Offset(x, y))
                }
            }
        }
        val every = when { n <= 10 -> 1; n <= 25 -> 5; n <= 60 -> 10; else -> 20 }
        for (o in 1..n) if (o % every == 0) axisText("$o", left + dx * o, size.height - 4f, label, 22f)
    }
}

@Composable
fun ChartLegend(s: MatchState, inns: List<Innings>) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        inns.forEach { inn ->
            val t = s.setup.teams[inn.batting]
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(Color(t.color)))
                Spacer(Modifier.width(6.dp))
                Text(t.short + if (s.rules.inningsPerSide > 1) " ${ordinal(inn.number + 1)}" else "", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}
