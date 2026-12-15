package com.brushmaster.app.engine

import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** A point in normalized canvas space (0..1 on both axes, y grows downward). */
data class Pt(val x: Float, val y: Float) {
    operator fun minus(o: Pt) = Pt(x - o.x, y - o.y)
    operator fun plus(o: Pt) = Pt(x + o.x, y + o.y)
    operator fun times(s: Float) = Pt(x * s, y * s)
    fun dist(o: Pt): Float = hypot(x - o.x, y - o.y)
}

/** One sampled point of the user's stroke: position, pressure 0..1 and timestamp. */
data class InkSample(val p: Pt, val pressure: Float, val tMillis: Long, val tilt: Float = 0f)

object Geometry {

    fun length(pts: List<Pt>): Float {
        var l = 0f
        for (i in 1 until pts.size) l += pts[i].dist(pts[i - 1])
        return l
    }

    /** Resample a polyline into [n] points equally spaced along its arc length. */
    fun resample(pts: List<Pt>, n: Int): List<Pt> {
        if (pts.isEmpty()) return emptyList()
        if (pts.size == 1) return List(n) { pts[0] }
        val total = length(pts)
        if (total <= 1e-6f) return List(n) { pts[0] }
        val step = total / (n - 1)
        val src = pts.toMutableList()
        val out = ArrayList<Pt>(n)
        out.add(src[0])
        var acc = 0f
        var i = 1
        while (i < src.size) {
            val a = src[i - 1]
            val b = src[i]
            val d = a.dist(b)
            if (d > 0f && acc + d >= step) {
                val t = (step - acc) / d
                val q = a + (b - a) * t
                out.add(q)
                src.add(i, q) // q becomes the start of the next segment
                acc = 0f
            } else {
                acc += d
            }
            i++
        }
        while (out.size < n) out.add(pts.last())
        return if (out.size > n) out.subList(0, n) else out
    }

    /** Resample a list of scalar values (aligned with [pts]) by arc length into [n] values. */
    fun resampleValues(pts: List<Pt>, values: List<Float>, n: Int): List<Float> {
        if (pts.isEmpty() || values.isEmpty()) return List(n) { 0f }
        if (pts.size == 1) return List(n) { values[0] }
        val cum = FloatArray(pts.size)
        for (i in 1 until pts.size) cum[i] = cum[i - 1] + pts[i].dist(pts[i - 1])
        val total = cum.last()
        if (total <= 1e-6f) return List(n) { values.average().toFloat() }
        val out = ArrayList<Float>(n)
        var j = 1
        for (k in 0 until n) {
            val d = total * k / (n - 1)
            while (j < pts.size - 1 && cum[j] < d) j++
            val d0 = cum[j - 1]
            val d1 = cum[j]
            val t = if (d1 - d0 > 1e-6f) ((d - d0) / (d1 - d0)).coerceIn(0f, 1f) else 0f
            out.add(values[j - 1] + (values[j] - values[j - 1]) * t)
        }
        return out
    }

    /** Mean point-to-point distance between two equally sampled polylines. */
    fun meanDistance(a: List<Pt>, b: List<Pt>): Float {
        val n = min(a.size, b.size)
        if (n == 0) return 1f
        var s = 0f
        for (i in 0 until n) s += a[i].dist(b[i])
        return s / n
    }

    /**
     * Fraction (0..1) along polyline [poly] of the point closest to [p].
     * Used to know "where in the stroke" the brush currently is, for live pressure targets.
     */
    fun progressAlong(poly: List<Pt>, p: Pt): Float {
        if (poly.size < 2) return 0f
        val total = length(poly).coerceAtLeast(1e-6f)
        var best = Float.MAX_VALUE
        var bestD = 0f
        var acc = 0f
        for (i in 1 until poly.size) {
            val a = poly[i - 1]
            val b = poly[i]
            val ab = b - a
            val len2 = ab.x * ab.x + ab.y * ab.y
            val t = if (len2 > 0f) (((p.x - a.x) * ab.x + (p.y - a.y) * ab.y) / len2).coerceIn(0f, 1f) else 0f
            val proj = a + ab * t
            val d = proj.dist(p)
            val seg = a.dist(b)
            if (d < best) {
                best = d
                bestD = acc + seg * t
            }
            acc += seg
        }
        return (bestD / total).coerceIn(0f, 1f)
    }

    fun clamp01(v: Float) = max(0f, min(1f, v))
}
