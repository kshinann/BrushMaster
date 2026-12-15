package com.brushmaster.app.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.content.FileProvider
import com.brushmaster.app.data.Lesson
import com.brushmaster.app.engine.AttemptResult
import com.brushmaster.app.engine.BrushOutline
import com.brushmaster.app.engine.InkSample
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Renders the learner's character onto a rice-paper card with a red seal, score and date,
 * saves it as a PNG and opens the Android share sheet (WhatsApp, Gallery, Drive…). Fully offline.
 */
object ShareCard {
    private const val W = 1080
    private const val H = 1440
    private const val INK = 0xFF1B1A18.toInt()
    private const val SEAL = 0xFFB23A2B.toInt()
    private const val PAPER = 0xFFF5EFE3.toInt()
    private const val MUTED = 0xFF7A7265.toInt()
    private const val GOLD = 0xFFC9962B.toInt()

    fun render(lesson: Lesson, strokes: List<List<InkSample>>, result: AttemptResult?): Bitmap {
        val bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(PAPER)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)

        // paper fibres
        p.color = 0x22A08C64
        p.strokeWidth = 2f
        val fib = PaperFibres(seed = lesson.id.hashCode(), count = 500)
        for ((a, b) in fib.lines) c.drawLine(a.x * W, a.y * H, b.x * W, b.y * H, p)

        // writing square with 米字格 grid
        val left = 120f
        val top = 160f
        val side = 840f
        p.style = Paint.Style.FILL
        p.color = 0xFFFBF7EE.toInt()
        c.drawRect(left, top, left + side, top + side, p)
        p.style = Paint.Style.STROKE
        p.color = SEAL
        p.strokeWidth = 6f
        c.drawRect(left, top, left + side, top + side, p)
        p.color = 0x55B23A2B
        p.strokeWidth = 3f
        p.pathEffect = DashPathEffect(floatArrayOf(18f, 14f), 0f)
        c.drawLine(left + side / 2, top, left + side / 2, top + side, p)
        c.drawLine(left, top + side / 2, left + side, top + side / 2, p)
        c.drawLine(left, top, left + side, top + side, p)
        c.drawLine(left + side, top, left, top + side, p)
        p.pathEffect = null

        drawStrokes(c, strokes, left, top, side, 0xFFFBF7EE.toInt())
        p.style = Paint.Style.FILL

        // title
        p.color = INK
        p.typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        p.textSize = 64f
        p.textAlign = Paint.Align.LEFT
        c.drawText("${lesson.glyph}  ${lesson.pinyin}", left, 110f, p)
        p.typeface = Typeface.DEFAULT
        p.textSize = 36f
        p.color = MUTED
        p.textAlign = Paint.Align.RIGHT
        c.drawText(lesson.meaning, left + side, 110f, p)

        // score + stars + date
        val y0 = top + side + 110f
        p.textAlign = Paint.Align.LEFT
        if (result != null) {
            p.color = INK
            p.typeface = Typeface.DEFAULT_BOLD
            p.textSize = 96f
            c.drawText("${result.total}", left, y0, p)
            p.textSize = 72f
            for (i in 0 until 3) {
                p.color = if (i < result.stars) GOLD else 0xFFE0D6C2.toInt()
                c.drawText("★", left + 190f + i * 76f, y0 - 4f, p)
            }
            p.typeface = Typeface.DEFAULT
            p.textSize = 32f
            p.color = MUTED
            c.drawText("Shape ${result.shape} · Pressure ${result.pressure} · Order ${result.order} · Flow ${result.flow}", left, y0 + 60f, p)
        }
        p.textSize = 32f
        p.color = MUTED
        c.drawText(SimpleDateFormat("d MMMM yyyy", Locale.getDefault()).format(Date()) + "  ·  BrushMaster 书法", left, y0 + 120f, p)

        // red seal 印章
        val seal = RectF(left + side - 150f, top + side + 30f, left + side, top + side + 180f)
        p.color = SEAL
        c.drawRoundRect(seal, 14f, 14f, p)
        p.color = PAPER
        p.typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        p.textSize = 64f
        p.textAlign = Paint.Align.CENTER
        c.drawText("书", seal.centerX(), seal.centerY() - 6f, p)
        p.textSize = 34f
        c.drawText("法", seal.centerX(), seal.centerY() + 52f, p)
        return bmp
    }

    fun share(context: Context, lesson: Lesson, strokes: List<List<InkSample>>, result: AttemptResult?) {
        shareBitmap(context, render(lesson, strokes, result), lesson.id,
            "My calligraphy: ${lesson.glyph} (${lesson.pinyin}) — practised with BrushMaster")
    }

    private fun drawStrokes(c: Canvas, strokes: List<List<InkSample>>, left: Float, top: Float, side: Float, paperColor: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.style = Paint.Style.FILL
        val fullWidth = 0.075f
        for (s in strokes) {
            val shape = BrushOutline.build(s, fullWidth) ?: continue
            val path = Path()
            shape.outline.forEachIndexed { i, pt ->
                val x = left + pt.x * side
                val y = top + pt.y * side
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            p.color = INK
            c.drawPath(path, p)
            c.drawCircle(left + shape.startCap.first.x * side, top + shape.startCap.first.y * side, shape.startCap.second * side, p)
            c.drawCircle(left + shape.endCap.first.x * side, top + shape.endCap.first.y * side, shape.endCap.second * side, p)
            for ((pt, st) in shape.pools) {
                p.color = android.graphics.Color.argb((90 * st).toInt(), 0, 0, 0)
                c.drawCircle(left + pt.x * side, top + pt.y * side, fullWidth * side * 0.28f, p)
            }
            p.style = Paint.Style.STROKE
            p.strokeCap = Paint.Cap.ROUND
            for (d in shape.dryStreaks) {
                p.color = (paperColor and 0x00FFFFFF) or ((230 * d.strength).toInt() shl 24)
                p.strokeWidth = (d.width * side).coerceAtLeast(2f)
                c.drawLine(left + d.a.x * side, top + d.a.y * side, left + d.b.x * side, top + d.b.y * side, p)
            }
            p.style = Paint.Style.FILL
        }
    }

    /** Several characters on one card: a word, an idiom, or a free-writing sheet (red paper for couplets). */
    fun renderGrid(cells: List<List<List<InkSample>>>, cols: Int, title: String, subtitle: String, red: Boolean): Bitmap {
        val n = cells.size.coerceAtLeast(1)
        val c0 = cols.coerceIn(1, n)
        val rows = (n + c0 - 1) / c0
        val margin = 80f
        val gap = 24f
        val side = minOf((W - 2 * margin - gap * (c0 - 1)) / c0, 1500f / rows)
        val gridW = side * c0 + gap * (c0 - 1)
        val height = (220 + rows * side + gap * (rows - 1) + 240).toInt()
        val bmp = Bitmap.createBitmap(W, height, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(PAPER)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = INK
        p.typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        p.textSize = 64f
        c.drawText(title, margin, 130f, p)
        val left0 = (W - gridW) / 2f
        val paperColor = if (red) 0xFFC0392B.toInt() else 0xFFFBF7EE.toInt()
        cells.forEachIndexed { i, strokes ->
            val left = left0 + (i % c0) * (side + gap)
            val top = 180f + (i / c0) * (side + gap)
            p.style = Paint.Style.FILL
            p.color = paperColor
            c.drawRect(left, top, left + side, top + side, p)
            p.style = Paint.Style.STROKE
            p.strokeWidth = 5f
            p.color = if (red) 0xFFE8B04A.toInt() else SEAL
            c.drawRect(left, top, left + side, top + side, p)
            drawStrokes(c, strokes, left, top, side, paperColor)
        }
        val y = 180f + rows * side + (rows - 1) * gap + 90f
        p.style = Paint.Style.FILL
        p.typeface = Typeface.DEFAULT
        p.textSize = 34f
        p.color = MUTED
        c.drawText(subtitle, margin, y, p)
        c.drawText(SimpleDateFormat("d MMMM yyyy", Locale.getDefault()).format(Date()) + "  ·  BrushMaster 书法", margin, y + 54f, p)
        val seal = RectF(W - margin - 130f, y - 70f, W - margin, y + 60f)
        p.color = SEAL
        c.drawRoundRect(seal, 12f, 12f, p)
        p.color = PAPER
        p.typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        p.textSize = 56f
        p.textAlign = Paint.Align.CENTER
        c.drawText("书", seal.centerX(), seal.centerY() - 4f, p)
        p.textSize = 30f
        c.drawText("法", seal.centerX(), seal.centerY() + 44f, p)
        return bmp
    }

    fun shareGrid(context: Context, cells: List<List<List<InkSample>>>, cols: Int, title: String, subtitle: String, red: Boolean) {
        shareBitmap(context, renderGrid(cells, cols, title, subtitle, red), "grid", "My calligraphy: $title — written with BrushMaster")
    }

    private fun shareBitmap(context: Context, bmp: Bitmap, name: String, text: String) {
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() } // keep only the latest card
        val file = File(dir, "brushmaster_${name}_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, text)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, "Share your calligraphy").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
