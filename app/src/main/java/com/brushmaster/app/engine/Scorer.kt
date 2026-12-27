package com.brushmaster.app.engine

import com.brushmaster.app.data.Lesson
import com.brushmaster.app.data.Level
import com.brushmaster.app.data.ModelStroke
import com.brushmaster.app.data.StrokeType
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.roundToInt

/** Practice modes, from easiest to hardest. */
enum class PracticeMode(val label: String, val zh: String, val description: String, val starCuts: Triple<Int, Int, Int>) {
    TRACE("Trace", "描红", "Write over the faded model with stroke hints.", Triple(70, 82, 93)),
    COPY("Copy", "临摹", "Model shown beside the grid — copy it freehand.", Triple(66, 79, 91)),
    MEMORY("Memory", "默写", "Study the model for 4 seconds, then write from memory.", Triple(60, 75, 88)),
}

data class StrokeScore(
    val index: Int,
    val type: StrokeType,
    val missing: Boolean,
    val shape: Int,
    val pressure: Int,
    val order: Int,
    val flow: Int,
    val total: Int,
    val userPressure: List<Float>,     // resampled user pressure curve
    val expectedPressure: List<Float>, // ideal curve
    val feedback: List<String>,
)

data class AttemptResult(
    val lessonId: String,
    val mode: PracticeMode,
    val strokes: List<StrokeScore>,
    val extraStrokes: Int,
    val total: Int,
    val stars: Int,
    val shape: Int,
    val pressure: Int,
    val order: Int,
    val flow: Int,
    val avgPressureBias: Float, // + too heavy overall, - too light overall
    /** Mean stylus tilt in radians (0 = upright). 0 when the device reports no tilt. */
    val avgTilt: Float = 0f,
) {
    /** Brush-technique hint: a strongly tilted pen means side-tip (侧锋) writing instead of centre-tip (中锋). */
    val tiltAdvice: String?
        get() = if (avgTilt > 0.75f) "Hold the brush more upright — centre-tip (中锋) gives round, strong strokes." else null
}

object Scorer {
    private const val N = 32
    private const val PN = 24

    private val taperedEnds = setOf(StrokeType.PIE, StrokeType.TI, StrokeType.NA, StrokeType.SHUGOU, StrokeType.HENGZHEGOU, StrokeType.HENGPIE)

    /**
     * @param lenient kids mode: star thresholds are 10 points easier.
     * @param strictness tolerance multiplier from Settings: 1.35 relaxed, 1.0 standard, 0.8 strict.
     */
    fun score(
        lesson: Lesson, level: Level, user: List<List<InkSample>>, mode: PracticeMode,
        lenient: Boolean = false, strictness: Float = 1f,
    ): AttemptResult {
        val models = lesson.strokes
        val results = models.mapIndexed { i, m ->
            val u = user.getOrNull(i)
            if (u == null || u.size < 2) missing(i, m) else scoreStroke(i, m, u, models, level, strictness)
        }
        val extra = (user.size - models.size).coerceAtLeast(0)
        fun avg(sel: (StrokeScore) -> Int) = results.map(sel).average().roundToInt()
        // The weakest stroke pulls the character down: one careless stroke spoils the character.
        val raw = 0.7 * results.map { it.total }.average() + 0.3 * (results.minOfOrNull { it.total } ?: 0)
        val total = (raw - extra * 5).roundToInt().coerceIn(0, 100)
        val cuts = mode.starCuts
        val ease = if (lenient) 10 else 0
        val stars = when {
            total >= cuts.third - ease -> 3
            total >= cuts.second - ease -> 2
            total >= cuts.first - ease -> 1
            else -> 0
        }
        val tilts = user.flatten().map { it.tilt }.filter { it > 0f }
        val avgTilt = if (tilts.size < 10) 0f else tilts.average().toFloat()
        val present = results.filter { !it.missing }
        val bias = if (present.isEmpty()) 0f else present.map { s ->
            s.userPressure.zip(s.expectedPressure).map { (a, b) -> a - b }.average().toFloat()
        }.average().toFloat()
        return AttemptResult(
            lesson.id, mode, results, extra, total, stars,
            avg { it.shape }, avg { it.pressure }, avg { it.order }, avg { it.flow }, bias, avgTilt
        )
    }

    private fun missing(i: Int, m: ModelStroke) = StrokeScore(
        i, m.type, true, 0, 0, 0, 0, 0,
        emptyList(), List(PN) { m.expectedPressure(it / (PN - 1f)) },
        listOf("Stroke ${i + 1} (${m.type.zh}) is missing.")
    )

    private fun turning(pts: List<Pt>): Float {
        var s = 0f
        for (i in 2 until pts.size) {
            val a1 = atan2(pts[i - 1].y - pts[i - 2].y, pts[i - 1].x - pts[i - 2].x)
            val a2 = atan2(pts[i].y - pts[i - 1].y, pts[i].x - pts[i - 1].x)
            var d = a2 - a1
            while (d > Math.PI) d -= (2 * Math.PI).toFloat()
            while (d < -Math.PI) d += (2 * Math.PI).toFloat()
            s += abs(d)
        }
        return s
    }

    private fun wrap(a: Float): Float {
        var d = a
        while (d > Math.PI) d -= (2 * Math.PI).toFloat()
        while (d < -Math.PI) d += (2 * Math.PI).toFloat()
        return d
    }

    /** Mean direction error (radians) between two equally resampled polylines — position-independent form. */
    private fun directionError(a: List<Pt>, b: List<Pt>): Float {
        val n = minOf(a.size, b.size)
        if (n < 3) return 0f
        var sum = 0f
        var w = 0f
        for (i in 1 until n) {
            val da = atan2(a[i].y - a[i - 1].y, a[i].x - a[i - 1].x)
            val db = atan2(b[i].y - b[i - 1].y, b[i].x - b[i - 1].x)
            sum += abs(wrap(da - db)); w += 1f
        }
        return sum / w
    }

    private fun pearson(a: List<Float>, b: List<Float>): Float? {
        val ma = a.average().toFloat()
        val mb = b.average().toFloat()
        var cov = 0f; var va = 0f; var vb = 0f
        for (i in a.indices) {
            val x = a[i] - ma; val y = b[i] - mb
            cov += x * y; va += x * x; vb += y * y
        }
        if (va < 1e-6f || vb < 1e-6f) return null
        return cov / kotlin.math.sqrt(va * vb)
    }

    private fun std(v: List<Float>): Float {
        val m = v.average().toFloat()
        return kotlin.math.sqrt(v.map { (it - m) * (it - m) }.average().toFloat())
    }

    /** Moving-average smoothing so sensor/hand tremor doesn't count as a wrong shape. */
    private fun smooth(p: List<Pt>, w: Int = 2): List<Pt> = p.indices.map { i ->
        val a = maxOf(0, i - w); val b = minOf(p.lastIndex, i + w)
        var x = 0f; var y = 0f
        for (k in a..b) { x += p[k].x; y += p[k].y }
        Pt(x / (b - a + 1), y / (b - a + 1))
    }

    fun scoreStroke(i: Int, m: ModelStroke, u: List<InkSample>, all: List<ModelStroke>, level: Level, strictness: Float = 1f): StrokeScore {
        val upts = u.map { it.p }
        val us = Geometry.resample(smooth(upts), 16)
        val ur = Geometry.resample(upts, N)
        val mr = Geometry.resample(m.path, N)
        val d = Geometry.meanDistance(ur, mr)
        val dRev = Geometry.meanDistance(ur, mr.reversed())
        // Stricter than the level's raw tolerance; Settings can relax or tighten further.
        val tol = level.shapeTolerance * 0.65f * strictness
        val reversed = dRev < d * 0.7f && dRev < tol * 1.6f
        val target = if (reversed) mr.reversed() else mr

        // Shape = position + form (curves, turns, hooks) + proportion (length).
        val posScore = Geometry.clamp01(1f - (minOf(d, dRev) - 0.008f) / tol)
        val formScore = Geometry.clamp01(1f - (directionError(us, Geometry.resample(target, 16)) - 0.08f) / (0.5f * strictness))
        val lr = Geometry.length(smooth(upts)) / Geometry.length(m.path).coerceAtLeast(1e-4f)
        val propScore = Geometry.clamp01(1f - (abs(1f - lr) - 0.05f) / (0.35f * strictness))
        val shape = 100f * (0.45f * posScore + 0.35f * formScore + 0.20f * propScore)

        // Order: does this stroke look more like a different model stroke?
        val dists = all.map { Geometry.meanDistance(ur, Geometry.resample(it.path, N)) }
        val best = dists.indices.minByOrNull { dists[it] } ?: i
        val outOfOrder = best != i && dists[i] > dists[best] * 1.25f && dists[best] < tol * 1.6f
        var order = 100f
        if (outOfOrder) order -= 60f
        if (reversed) order -= 50f
        order = order.coerceAtLeast(0f)
        val orderMult = when {
            outOfOrder && reversed -> 0.5f
            reversed -> 0.6f
            outOfOrder -> 0.7f
            else -> 1f
        }

        // Pressure: closeness to the ideal profile AND following its rhythm (press – glide – press / taper).
        val up = Geometry.resampleValues(upts, u.map { it.pressure }, PN)
        val upAligned = if (reversed) up.reversed() else up
        val ep = List(PN) { m.expectedPressure(it / (PN - 1f)) }
        val mae = upAligned.zip(ep).map { (a, b) -> abs(a - b) }.average().toFloat()
        val maeScore = Geometry.clamp01(1f - mae / (level.pressureTolerance * 0.7f * strictness))
        val flatPressure = std(upAligned) < 0.04f && std(ep) > 0.05f
        val rhythm = if (std(ep) <= 0.05f) 1f else Geometry.clamp01(((pearson(upAligned, ep) ?: 0f) + 0.1f) / 0.9f)
        val pressure = 100f * (0.6f * maeScore + 0.4f * rhythm) * (if (flatPressure) 0.5f else 1f)

        // Flow: no shaky zig-zags, no hesitant stop-start.
        val excessTurn = (turning(Geometry.resample(smooth(upts), N)) - turning(mr)).coerceAtLeast(0f)
        val smoothScore = 1f - Geometry.clamp01(excessTurn / (1.8f * strictness))
        val flow = 100f * smoothScore

        val total = (0.45f * shape + 0.40f * pressure + 0.15f * flow) * orderMult

        // Human feedback
        val name = "Stroke ${i + 1} (${m.type.zh} ${m.type.en.lowercase()})"
        val fb = mutableListOf<String>()
        if (reversed) fb += "$name was written in the wrong direction."
        if (outOfOrder) fb += "$name is out of order — it matches stroke ${best + 1} better."
        if (posScore < 0.6f && !reversed) fb += "$name is off the model's position — slow down and follow the guide."
        if (formScore < 0.6f) fb += "$name: the shape of the stroke is off — follow its curves, turns and hooks, not a straight line."
        if (propScore < 0.6f) fb += if (lr < 1f) "$name is too short." else "$name is too long."
        if (flatPressure) fb += "$name: your pressure stayed the same all the way — press, glide and lift like a real brush."
        fun bias(from: Int, to: Int) = (from until to).map { upAligned[it] - ep[it] }.average().toFloat()
        val third = PN / 3
        val bStart = bias(0, third)
        val bMid = bias(third, 2 * third)
        val bEnd = bias(2 * third, PN)
        if (bStart < -0.15f) fb += "$name: press down more firmly at the start (起笔)."
        else if (bStart > 0.2f) fb += "$name: enter more lightly at the start."
        if (bMid > 0.18f) fb += "$name: ease off through the middle (行笔) — too heavy."
        else if (bMid < -0.18f) fb += "$name: the middle is too thin — keep more weight on the brush."
        if (bEnd > 0.15f && m.type in taperedEnds) fb += "$name: lift the brush gradually at the tail so it tapers (收笔)."
        else if (bEnd < -0.15f && m.type !in taperedEnds) fb += "$name: press to close the end of the stroke (收笔)."
        if (flow < 55f) fb += "$name: aim for one smooth, confident movement."

        return StrokeScore(
            i, m.type, false,
            shape.roundToInt(), pressure.roundToInt(), order.roundToInt(), flow.roundToInt(),
            total.roundToInt().coerceIn(0, 100), upAligned, ep, fb
        )
    }
}
