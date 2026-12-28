package com.brushmaster.app.engine

import kotlin.math.hypot
import kotlin.math.sin

/**
 * Turns sampled ink into a brush-like shape (pure geometry, shared by the live canvas and the share card).
 *  - Ribbon outline whose width follows pressure (and stylus tilt: a tilted brush lays more hair on the paper).
 *  - Ink pools (darker spots) where the brush slows down.
 *  - Dry-brush (飞白) streaks where the brush moves fast with little pressure.
 * All coordinates are in the normalized 0..1 canvas space.
 */
object BrushOutline {

    class Shape(
        val outline: List<Pt>,          // closed polygon: left side forward, right side back
        val startCap: Pair<Pt, Float>,  // centre + radius of the round start
        val endCap: Pair<Pt, Float>,
        val pools: List<Pair<Pt, Float>>,       // centre, strength 0..1
        val dryStreaks: List<DryStreak>,
    )

    class DryStreak(val a: Pt, val b: Pt, val width: Float, val strength: Float)

    /** Half-width of the brush in normalized units for a sample. [fullWidth] = diameter at full pressure. */
    fun halfWidth(s: InkSample, fullWidth: Float): Float {
        val tiltBoost = 1f + 0.5f * sin(s.tilt.coerceIn(0f, 1.4f))
        return fullWidth * PressureModel.widthFactor(s.pressure) * tiltBoost / 2f
    }

    fun build(samples: List<InkSample>, fullWidth: Float): Shape? {
        if (samples.size < 2) return null
        val n = samples.size
        // Lightly smoothed half-widths so the edge does not wobble with sensor noise.
        val raw = FloatArray(n) { halfWidth(samples[it], fullWidth) }
        // Smoothed half-widths (5-tap) so the edge stays clean instead of lumpy.
        val hw = FloatArray(n) { i ->
            val w = floatArrayOf(1f, 2f, 3f, 2f, 1f)
            var sum = 0f
            var ws = 0f
            for (k in -2..2) {
                val j = i + k
                if (j in 0 until n) { sum += raw[j] * w[k + 2]; ws += w[k + 2] }
            }
            // keep the very first/last widths so tapered tips stay sharp
            if (i == 0 || i == n - 1) raw[i] else sum / ws
        }
        val speed = FloatArray(n)
        for (i in 1 until n) {
            val dt = ((samples[i].tMillis - samples[i - 1].tMillis).coerceAtLeast(1L)) / 1000f
            speed[i] = samples[i].p.dist(samples[i - 1].p) / dt
        }
        if (n > 1) speed[0] = speed[1]

        val left = ArrayList<Pt>(n)
        val right = ArrayList<Pt>(n)
        for (i in 0 until n) {
            val prev = samples[maxOf(0, i - 1)].p
            val next = samples[minOf(n - 1, i + 1)].p
            var tx = next.x - prev.x
            var ty = next.y - prev.y
            val len = hypot(tx, ty)
            if (len < 1e-6f) { tx = 1f; ty = 0f } else { tx /= len; ty /= len }
            val nx = -ty
            val ny = tx
            val c = samples[i].p
            left.add(Pt(c.x + nx * hw[i], c.y + ny * hw[i]))
            right.add(Pt(c.x - nx * hw[i], c.y - ny * hw[i]))
        }
        val outline = left + right.asReversed()

        // Ink pools: slow, pressed points soak more ink into the paper.
        // (kept subtle and away from the stroke ends, so ends don't turn into round blobs)
        val pools = ArrayList<Pair<Pt, Float>>()
        for (i in 3 until n - 3 step 3) {
            val slow = Geometry.clamp01((0.25f - speed[i]) / 0.25f)
            val strength = 0.5f * slow * samples[i].pressure
            if (strength > 0.2f) pools.add(samples[i].p to strength)
        }

        // Dry brush: fast + light strokes leave paper showing through in thin streaks.
        val dry = ArrayList<DryStreak>()
        for (i in 1 until n) {
            val p = (samples[i].pressure + samples[i - 1].pressure) / 2f
            val d = Geometry.clamp01((speed[i] - 1.2f) / 1.4f) * Geometry.clamp01((0.6f - p) / 0.35f)
            if (d <= 0.05f) continue
            val a = samples[i - 1].p
            val b = samples[i].p
            val dx = b.x - a.x
            val dy = b.y - a.y
            val len = hypot(dx, dy).coerceAtLeast(1e-6f)
            val nx = -dy / len
            val ny = dx / len
            val h = hw[i]
            // deterministic "random" hair gaps per segment
            val offsets = floatArrayOf(-0.6f, -0.25f, 0.15f, 0.55f)
            for ((k, o) in offsets.withIndex()) {
                if (((i * 7 + k * 13) % 5) == 0) continue
                val off = o * h
                dry.add(
                    DryStreak(
                        Pt(a.x + nx * off, a.y + ny * off), Pt(b.x + nx * off, b.y + ny * off),
                        h * 0.16f, d
                    )
                )
            }
        }
        return Shape(outline, samples.first().p to hw.first(), samples.last().p to hw.last(), pools, dry)
    }
}
