package com.crease.app

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.widget.Toast
import androidx.core.content.FileProvider
import com.crease.app.engine.Innings
import com.crease.app.engine.MatchState
import com.crease.app.engine.dismissalText
import com.crease.app.engine.f1
import com.crease.app.engine.f2
import java.io.File
import java.io.FileOutputStream

fun shareScorecard(ctx: Context, vm: AppVm, s: MatchState, pdf: Boolean) {
    runCatching {
        val painter = CardPainter(vm, s)
        val h = painter.draw(null)
        val dir = File(ctx.cacheDir, "shared").apply { mkdirs() }
        val safe = s.setup.title.replace(Regex("[^A-Za-z0-9 _-]"), "").trim().ifEmpty { "scorecard" }.replace(" ", "_")
        val file: File
        val mime: String
        if (pdf) {
            file = File(dir, "$safe.pdf"); mime = "application/pdf"
            val doc = PdfDocument()
            // 1080px wide card on a 540pt page: half scale keeps text crisp and the page a sensible size
            val page = doc.startPage(PdfDocument.PageInfo.Builder(painter.width / 2, h / 2, 1).create())
            page.canvas.scale(0.5f, 0.5f)
            painter.draw(page.canvas)
            doc.finishPage(page)
            FileOutputStream(file).use { doc.writeTo(it) }
            doc.close()
        } else {
            file = File(dir, "$safe.png"); mime = "image/png"
            val bmp = Bitmap.createBitmap(painter.width, h, Bitmap.Config.ARGB_8888)
            painter.draw(Canvas(bmp))
            FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bmp.recycle()
        }
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", file)
        val text = buildString {
            append(s.setup.title).append('\n')
            for (t in 0..1) teamScores(s, t).takeIf { it.isNotEmpty() }?.let { append("${s.setup.teams[t].name} $it\n") }
            append(s.status())
        }
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, text)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        ctx.startActivity(Intent.createChooser(send, "Share scorecard"))
    }.onFailure { Toast.makeText(ctx, "Couldn't share: ${it.message}", Toast.LENGTH_LONG).show() }
}

/** Draws a full scorecard onto a canvas; with a null canvas it only measures. Returns the height used. */
class CardPainter(private val vm: AppVm, private val s: MatchState) {
    val width = 1080
    private val pad = 48f
    private val ink = 0xFF1B1D1A.toInt()
    private val muted = 0xFF6B6F66.toInt()
    private val line = 0xFFE2DED2.toInt()
    private val bg = 0xFFF6F3EA.toInt()
    private val card = 0xFFFFFFFF.toInt()
    private val accent: Int = (s.result?.winner?.takeIf { it >= 0 }?.let { s.setup.teams[it].color } ?: 0xFF0F5132).toInt()

    private fun tp(size: Float, color: Int = ink, bold: Boolean = false) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size; this.color = color; typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    }

    private var c: Canvas? = null
    private var y = 0f

    private fun text(t: String, x: Float, p: Paint, align: Paint.Align = Paint.Align.LEFT) {
        p.textAlign = align
        c?.drawText(t, x, y, p)
    }

    private fun wrapped(t: String, p: TextPaint, x: Float, w: Int): Float {
        val l = StaticLayout.Builder.obtain(t, 0, t.length, p, w).setAlignment(Layout.Alignment.ALIGN_NORMAL).build()
        c?.let { cv -> cv.save(); cv.translate(x, y); l.draw(cv); cv.restore() }
        return l.height.toFloat()
    }

    private fun ellipsize(t: String, p: Paint, max: Float): String {
        if (p.measureText(t) <= max) return t
        var e = t
        while (e.isNotEmpty() && p.measureText("$e…") > max) e = e.dropLast(1)
        return "$e…"
    }

    fun draw(canvas: Canvas?): Int {
        c = canvas; y = 0f
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        canvas?.drawColor(bg)

        // Header band
        val headH = 300f
        fill.color = accent
        canvas?.drawRect(0f, 0f, width.toFloat(), headH, fill)
        y = 76f; text("CREASE", pad, tp(26f, 0xCCFFFFFF.toInt(), true).apply { letterSpacing = 0.25f })
        y = 140f; text(ellipsize(s.setup.title, tp(52f, 0xFFFFFFFF.toInt(), true), width - pad * 2), pad, tp(52f, 0xFFFFFFFF.toInt(), true))
        val meta = listOf(s.setup.format, dateText(s.setup.createdAt), s.setup.venue).filter { it.isNotBlank() }.joinToString("  ·  ")
        y = 188f; text(meta, pad, tp(28f, 0xDDFFFFFF.toInt()))
        y = 254f; text(s.status(), pad, tp(34f, 0xFFFFFFFF.toInt(), true))
        y = headH + 28f

        // Team totals
        val boxTop = y
        roundCard(canvas, boxTop, boxTop + 174f, fill)
        y += 64f
        for (t in 0..1) {
            val team = s.setup.teams[t]
            fill.color = team.color.toInt()
            canvas?.drawCircle(pad + 34f, y - 12f, 26f, fill)
            y -= 5f
            text(team.short.take(3).uppercase(), pad + 34f, tp(20f, 0xFFFFFFFF.toInt(), true), Paint.Align.CENTER)
            y += 5f
            text(ellipsize(team.name, tp(36f, ink, true), 520f), pad + 80f, tp(36f, ink, true))
            text(teamScores(s, t), width - pad - 24f, tp(36f, ink, s.result?.winner == t), Paint.Align.RIGHT)
            y += 70f
        }
        y = boxTop + 174f
        y += 20f

        for (inn in s.innings) innings(inn, fill)

        potm(s)?.let { (pid, why) ->
            y += 24f
            text("PLAYER OF THE MATCH", pad, tp(24f, muted, true).apply { letterSpacing = 0.15f })
            y += 46f
            text("${vm.name(pid)}  ·  $why", pad, tp(34f, ink, true))
            y += 20f
        }
        y += 50f
        text("Scored with Crease", width / 2f, tp(24f, muted), Paint.Align.CENTER)
        y += 50f
        return y.toInt()
    }

    private fun roundCard(canvas: Canvas?, top: Float, bottom: Float, fill: Paint) {
        fill.color = card
        canvas?.drawRoundRect(RectF(pad / 2, top, width - pad / 2, bottom), 28f, 28f, fill)
    }

    private val colX = listOf(640f, 720f, 800f, 880f, 1000f)

    private fun innings(inn: Innings, fill: Paint) {
        val bpo = s.rules.ballsPerOver
        val team = s.setup.teams[inn.batting]
        y += 40f
        val title = team.name + if (s.rules.inningsPerSide > 1) " · ${ordinal(inn.number + 1)} innings" else " innings"
        text(ellipsize(title, tp(34f, ink, true), 640f), pad, tp(34f, ink, true))
        text("${s.scoreText(inn)} (${s.oversText(inn.balls)} ov)", width - pad, tp(34f, accent, true), Paint.Align.RIGHT)
        y += 20f

        // Batting card — measure first, then paint background, then content
        val start = y
        val body = { paint: Boolean ->
            val keep = c
            if (!paint) c = null
            y = start + 52f
            header(listOf("R", "B", "4s", "6s", "SR"), "Batter")
            for (b in inn.batters.values) {
                y += 50f
                text(ellipsize(vm.name(b.id), tp(30f, ink, true), 560f), pad + 16f, tp(30f, ink, true))
                cols(listOf("${b.runs}", "${b.balls}", "${b.fours}", "${b.sixes}", b.sr.f1()), boldFirst = true)
                y += 34f
                val live = inn.closed == null && (b.id == inn.striker || b.id == inn.nonStriker)
                text(ellipsize(if (live) "batting" else dismissalText(b) { vm.name(it) }, tp(24f, muted), 580f), pad + 16f, tp(24f, muted))
            }
            y += 56f
            val x = inn.extras
            text("Extras", pad + 16f, tp(28f, ink))
            text("${x.total}", colX[0], tp(28f, ink, true), Paint.Align.RIGHT)
            text("wd ${x.wides}, nb ${x.noBalls}, b ${x.byes}, lb ${x.legByes}" + if (x.penalty > 0) ", pen ${x.penalty}" else "", colX[1] - 30f, tp(24f, muted))
            y += 54f
            text("Total", pad + 16f, tp(32f, ink, true))
            text("${s.scoreText(inn)}  (${s.oversText(inn.balls)} ov, RR ${s.runRate(inn).f2()})", width - pad - 16f, tp(32f, ink, true), Paint.Align.RIGHT)
            val dnb = s.squad(inn.batting).filter { it !in inn.batters }
            if (dnb.isNotEmpty()) {
                y += 22f
                y += wrapped((if (inn.closed == null) "Yet to bat: " else "Did not bat: ") + dnb.joinToString(", ") { vm.name(it) }, tp(24f, muted), pad + 16f, (width - pad * 2 - 32).toInt())
                y -= 6f
            }
            if (inn.fow.isNotEmpty()) {
                y += 22f
                y += wrapped("FoW: " + inn.fow.joinToString(", ") { "${it.wkt}-${it.score} (${vm.short(it.batter)}, ${s.oversText(it.balls)})" }, tp(24f, muted), pad + 16f, (width - pad * 2 - 32).toInt())
                y -= 6f
            }
            y += 30f
            c = keep
        }
        body(false)
        roundCard(c, start, y, fill)
        body(true)

        // Bowling card
        y += 20f
        val bStart = y
        val bowl = { paint: Boolean ->
            val keep = c
            if (!paint) c = null
            y = bStart + 52f
            header(listOf("O", "M", "R", "W", "Econ"), "Bowler")
            for (w in inn.bowlers.values.filter { it.balls > 0 || it.runs > 0 }) {
                y += 52f
                text(ellipsize(vm.name(w.id), tp(30f, ink, true), 560f), pad + 16f, tp(30f, ink, true))
                cols(listOf(s.oversText(w.balls), "${w.maidens}", "${w.runs}", "${w.wkts}", (if (w.balls == 0) null else w.runs * bpo.toDouble() / w.balls).f2()), boldFirst = false)
            }
            y += 36f
            c = keep
        }
        bowl(false)
        roundCard(c, bStart, y, fill)
        bowl(true)
    }

    private fun header(cols: List<String>, first: String) {
        val p = tp(24f, muted, true)
        text(first, pad + 16f, p)
        cols.forEachIndexed { i, t -> text(t, colX[i], p, Paint.Align.RIGHT) }
        val lp = Paint().apply { color = line; strokeWidth = 2f }
        c?.drawLine(pad + 16f, y + 16f, width - pad - 16f, y + 16f, lp)
    }

    private fun cols(v: List<String>, boldFirst: Boolean) {
        v.forEachIndexed { i, t ->
            text(t, colX[i], tp(30f, if (i == v.lastIndex) muted else ink, boldFirst && i == 0 || (!boldFirst && i == 3)), Paint.Align.RIGHT)
        }
    }
}
