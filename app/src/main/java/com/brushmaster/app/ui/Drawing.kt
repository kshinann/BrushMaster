package com.brushmaster.app.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import com.brushmaster.app.data.ModelStroke
import com.brushmaster.app.engine.BrushOutline
import com.brushmaster.app.engine.Geometry
import com.brushmaster.app.engine.InkSample
import com.brushmaster.app.engine.PressureModel
import com.brushmaster.app.engine.Pt
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

object Palette {
    val Paper = Color(0xFFF5EFE3)
    val PaperDark = Color(0xFFE9DFCB)
    val Ink = Color(0xFF1B1A18)
    val Seal = Color(0xFFB23A2B)
    val Gold = Color(0xFFC9962B)
    val Grid = Color(0x55B23A2B)
    val Guide = Color(0x33B23A2B)
    // Pressure-feedback colours; switched to the Okabe–Ito colour-blind-safe set when enabled.
    var TooLight = Color(0xFF2F6FB5); private set
    var TooHeavy = Color(0xFFD0402B); private set
    var Good = Color(0xFF3C8D5A); private set

    fun applyColourBlind(on: Boolean) {
        TooLight = if (on) Color(0xFF0072B2) else Color(0xFF2F6FB5)
        TooHeavy = if (on) Color(0xFFE69F00) else Color(0xFFD0402B)
        Good = if (on) Color(0xFF009E73) else Color(0xFF3C8D5A)
    }
    val Muted = Color(0xFF7A7265)
    val InkPool = Color(0xFF000000)
    val CanvasPaper = Color(0xFFFBF7EE)
    val Fibre = Color(0x22A08C64)
}

/** Brush diameter in px at full pressure, relative to the canvas size. */
fun brushWidth(canvasPx: Float) = canvasPx * 0.075f

/** Traditional 米字格 practice grid: border, centre cross and diagonals. */
fun DrawScope.drawRiceGrid() {
    val w = size.width
    val dash = PathEffect.dashPathEffect(floatArrayOf(14f, 12f))
    drawRect(Palette.Seal.copy(alpha = 0.7f), style = androidx.compose.ui.graphics.drawscope.Stroke(width = 4f))
    drawLine(Palette.Grid, Offset(w / 2, 0f), Offset(w / 2, w), 2f, pathEffect = dash)
    drawLine(Palette.Grid, Offset(0f, w / 2), Offset(w, w / 2), 2f, pathEffect = dash)
    drawLine(Palette.Grid, Offset(0f, 0f), Offset(w, w), 1.5f, pathEffect = dash)
    drawLine(Palette.Grid, Offset(w, 0f), Offset(0f, w), 1.5f, pathEffect = dash)
}

private fun Pt.toOffset(px: Float) = Offset(x * px, y * px)

/** Draws a model stroke with widths following its ideal pressure profile. [upTo] 0..1 draws partially. */
fun DrawScope.drawModelStroke(m: ModelStroke, color: Color, upTo: Float = 1f) {
    val px = size.width
    val pts = Geometry.resample(m.path, 70)
    val last = ((pts.size - 1) * upTo.coerceIn(0f, 1f)).toInt()
    val bw = brushWidth(px)
    for (i in 1..last) {
        val t = i / (pts.size - 1f)
        val w = bw * PressureModel.widthFactor(m.expectedPressure(t))
        drawLine(color, pts[i - 1].toOffset(px), pts[i].toOffset(px), w, StrokeCap.Round)
    }
}

/**
 * Draws the user's ink as a real brush mark: a pressure-shaped ribbon, darker pools where the brush slowed,
 * and dry-brush (飞白) streaks on fast light movements.
 * If [expected] is given, colours each segment by pressure accuracy instead:
 * blue = too light, red = too heavy, ink = on target.
 */
fun DrawScope.drawInk(samples: List<InkSample>, expected: ((Float) -> Float)? = null, paper: Color = Palette.CanvasPaper) {
    if (samples.isEmpty()) return
    val px = size.width
    val bw = brushWidth(px)
    if (samples.size == 1) {
        drawCircle(Palette.Ink, bw * PressureModel.widthFactor(samples[0].pressure) / 2, samples[0].p.toOffset(px))
        return
    }
    if (expected != null) {
        drawPressureMap(samples, expected)
        return
    }
    val shape = BrushOutline.build(samples, bw / px) ?: return
    val path = Path()
    shape.outline.forEachIndexed { i, p -> if (i == 0) path.moveTo(p.x * px, p.y * px) else path.lineTo(p.x * px, p.y * px) }
    path.close()
    drawPath(path, Palette.Ink)
    drawCircle(Palette.Ink, shape.startCap.second * px, shape.startCap.first.toOffset(px))
    drawCircle(Palette.Ink, shape.endCap.second * px, shape.endCap.first.toOffset(px))
    for ((c, strength) in shape.pools) {
        drawCircle(Palette.InkPool.copy(alpha = 0.35f * strength), bw * 0.28f, c.toOffset(px))
    }
    for (d in shape.dryStreaks) {
        drawLine(paper.copy(alpha = 0.9f * d.strength), d.a.toOffset(px), d.b.toOffset(px),
            (d.width * px).coerceAtLeast(1.5f), StrokeCap.Round)
    }
}

private fun DrawScope.drawPressureMap(samples: List<InkSample>, expected: (Float) -> Float) {
    val px = size.width
    val bw = brushWidth(px)
    val total = Geometry.length(samples.map { it.p }).coerceAtLeast(1e-6f)
    var acc = 0f
    for (i in 1 until samples.size) {
        val a = samples[i - 1]
        val b = samples[i]
        acc += a.p.dist(b.p)
        val pr = (a.pressure + b.pressure) / 2f
        val diff = pr - expected(acc / total)
        val color = when {
            diff > 0.12f -> lerp(Palette.Ink, Palette.TooHeavy, ((diff - 0.12f) / 0.2f).coerceIn(0.35f, 1f))
            diff < -0.12f -> lerp(Palette.Ink, Palette.TooLight, ((-diff - 0.12f) / 0.2f).coerceIn(0.35f, 1f))
            else -> Palette.Ink
        }
        drawLine(color, a.p.toOffset(px), b.p.toOffset(px), bw * PressureModel.widthFactor(pr), StrokeCap.Round)
    }
}

/** Faint paper fibres, generated once per canvas (deterministic) for a rice-paper feel. */
class PaperFibres(seed: Int = 7, count: Int = 260) {
    val lines: List<Pair<Pt, Pt>> = run {
        val r = java.util.Random(seed.toLong())
        List(count) {
            val x = r.nextFloat()
            val y = r.nextFloat()
            val len = 0.008f + r.nextFloat() * 0.03f
            val ang = r.nextFloat() * Math.PI.toFloat()
            Pt(x, y) to Pt(x + cos(ang) * len, y + sin(ang) * len)
        }
    }
}

fun DrawScope.drawPaper(fibres: PaperFibres) {
    val px = size.width
    for ((a, b) in fibres.lines) drawLine(Palette.Fibre, a.toOffset(px), b.toOffset(px), 1.2f, StrokeCap.Round)
}

/** Numbered start dot + direction arrow showing where and which way the next stroke goes. */
fun DrawScope.drawStrokeHint(m: ModelStroke, number: Int) {
    val px = size.width
    val a = m.path[0].toOffset(px)
    val b = m.path[1].toOffset(px)
    val ang = atan2(b.y - a.y, b.x - a.x)
    val len = px * 0.09f
    val tip = Offset(a.x + cos(ang) * len, a.y + sin(ang) * len)
    drawLine(Palette.Seal, a, tip, 5f, StrokeCap.Round)
    val head = px * 0.025f
    for (s in listOf(2.6f, -2.6f)) {
        drawLine(Palette.Seal, tip, Offset(tip.x + cos(ang + s) * head, tip.y + sin(ang + s) * head), 5f, StrokeCap.Round)
    }
    val r = px * 0.032f
    drawCircle(Palette.Seal, r, a)
    val paint = android.graphics.Paint().apply {
        color = android.graphics.Color.WHITE
        textSize = r * 1.3f
        textAlign = android.graphics.Paint.Align.CENTER
        isAntiAlias = true
        isFakeBoldText = true
    }
    drawContext.canvas.nativeCanvas.drawText(number.toString(), a.x, a.y + r * 0.45f, paint)
}
