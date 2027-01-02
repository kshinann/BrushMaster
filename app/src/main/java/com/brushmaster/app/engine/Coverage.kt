package com.brushmaster.app.engine

import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt

/** Script styles. 楷书 is scored stroke by stroke; the others by how well your ink covers the model's shape. */
enum class ScriptStyle(val zh: String, val en: String, val font: String?, val flag: Char, val about: String) {
    KAI("楷书", "Regular", null, 'k',
        "Regular script: every stroke separate and clear. Scored stroke by stroke for shape, pressure, order and flow."),
    XING("行书", "Running", "fonts/xing.ttf", 'x',
        "Running script: regular script written faster, strokes linked and corners softened. Trace the model in one flowing movement."),
    CAO("草书", "Cursive", "fonts/cao.ttf", 'c',
        "Cursive script: whole characters compressed into a few sweeping movements. Follow the flow rather than separate strokes."),
    LI("隶书", "Clerical", "fonts/li.ttf", 'l',
        "Clerical script (Han dynasty): wide, flat characters with a 'silkworm head' entry and a 'goose tail' flare on long strokes."),
    ZHUAN("小篆", "Small seal", "fonts/zhuan.otf", 'z',
        "Small seal script (Qin dynasty): even lines of the same width, rounded turns and tall, symmetrical shapes. Keep the pressure steady."),
}

/**
 * Scores free tracing of a model glyph by coverage (the script styles have no stroke-order data).
 * Both the model and the ink are rasterised to an N×N grid.
 *  - coverage  = share of the model's shape that your ink reaches (within a small tolerance)
 *  - precision = share of your ink that stays on the model (within the same tolerance)
 */
object Coverage {
    const val N = 64

    data class Result(val score: Int, val stars: Int, val coverage: Int, val precision: Int) {
        val tip: String
            get() = when {
                coverage < 60 && precision >= 75 -> "Fill more of the character — parts of the model are still empty."
                precision < 60 && coverage >= 70 -> "Stay on the model — some ink went outside its shape."
                coverage < 60 -> "Follow the faded model more closely and cover each part of it."
                score >= 85 -> "Beautiful — your ink follows the model closely."
                else -> "Good — slow down on the thin and curved parts to match the shape."
            }
    }

    /** Rasterise ink strokes (normalized 0..1 coordinates) with their brush widths. */
    fun inkMask(strokes: List<List<InkSample>>, fullWidth: Float = 0.075f): BooleanArray {
        val m = BooleanArray(N * N)
        val cell = 1f / N
        for (s in strokes) {
            if (s.isEmpty()) continue
            val pts = if (s.size == 1) listOf(s[0], s[0]) else s
            for (i in 1 until pts.size) {
                val a = pts[i - 1]
                val b = pts[i]
                val hw = maxOf(BrushOutline.halfWidth(a, fullWidth), BrushOutline.halfWidth(b, fullWidth), cell * 0.6f)
                val x0 = ((minOf(a.p.x, b.p.x) - hw) * N).toInt().coerceIn(0, N - 1)
                val x1 = ((maxOf(a.p.x, b.p.x) + hw) * N).toInt().coerceIn(0, N - 1)
                val y0 = ((minOf(a.p.y, b.p.y) - hw) * N).toInt().coerceIn(0, N - 1)
                val y1 = ((maxOf(a.p.y, b.p.y) + hw) * N).toInt().coerceIn(0, N - 1)
                for (y in y0..y1) for (x in x0..x1) {
                    val c = Pt((x + 0.5f) * cell, (y + 0.5f) * cell)
                    if (distToSegment(c, a.p, b.p) <= hw) m[y * N + x] = true
                }
            }
        }
        return m
    }

    private fun distToSegment(p: Pt, a: Pt, b: Pt): Float {
        val dx = b.x - a.x
        val dy = b.y - a.y
        val len2 = dx * dx + dy * dy
        val t = if (len2 > 0f) (((p.x - a.x) * dx + (p.y - a.y) * dy) / len2).coerceIn(0f, 1f) else 0f
        return hypot(p.x - (a.x + dx * t), p.y - (a.y + dy * t))
    }

    fun dilate(m: BooleanArray, r: Int): BooleanArray {
        val out = BooleanArray(N * N)
        for (y in 0 until N) for (x in 0 until N) {
            if (!m[y * N + x]) continue
            for (dy in -r..r) for (dx in -r..r) {
                if (dx * dx + dy * dy > r * r) continue
                val xx = x + dx
                val yy = y + dy
                if (xx in 0 until N && yy in 0 until N) out[yy * N + xx] = true
            }
        }
        return out
    }

    /** @param strictness 1.35 relaxed, 1.0 standard, 0.8 strict (changes the tolerance ring). */
    fun score(glyph: BooleanArray, ink: BooleanArray, strictness: Float = 1f, lenient: Boolean = false): Result {
        val g = glyph.count { it }
        val k = ink.count { it }
        if (g == 0 || k == 0) return Result(0, 0, 0, 0)
        val r = (2f * strictness).roundToInt().coerceIn(1, 4)
        val inkD = dilate(ink, r)
        val glyphD = dilate(glyph, r)
        var hitG = 0
        var hitK = 0
        for (i in 0 until N * N) {
            if (glyph[i] && inkD[i]) hitG++
            if (ink[i] && glyphD[i]) hitK++
        }
        val coverage = hitG.toFloat() / g
        val precision = hitK.toFloat() / k
        val f = if (coverage + precision == 0f) 0f else 2 * coverage * precision / (coverage + precision)
        val score = (100f * f.pow(1.3f)).roundToInt().coerceIn(0, 100)
        val ease = if (lenient) 10 else 0
        val stars = when {
            score >= 85 - ease -> 3
            score >= 70 - ease -> 2
            score >= 55 - ease -> 1
            else -> 0
        }
        return Result(score, stars, (coverage * 100).roundToInt(), (precision * 100).roundToInt())
    }
}
