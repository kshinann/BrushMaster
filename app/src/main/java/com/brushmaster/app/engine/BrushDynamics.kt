package com.brushmaster.app.engine

import kotlin.math.pow

/**
 * Shapes the start and end of a finished stroke from HOW it was written, like a real brush:
 *  - Flicking off the paper at speed (撇, 提, hooks) → the tail tapers to a sharp point.
 *  - Stopping before lifting (收笔 press) → a full, rounded end.
 *  - Pausing at the start (起笔 press) → a pressed-in head; starting on the move → a thin entry.
 * This matters most for a finger or a rubber-tip (passive) stylus, which report no real pressure.
 * With a pressure stylus only the flick taper is added; its own pressure data is kept.
 */
object BrushDynamics {

    /** Pointer speed (canvas widths per second) over the first or last [windowMs] of the stroke. */
    fun speedNear(s: List<InkSample>, atEnd: Boolean, windowMs: Long = 60L): Float {
        if (s.size < 2) return 0f
        val pts = if (atEnd) {
            val tEnd = s.last().tMillis
            s.filter { it.tMillis >= tEnd - windowMs }.ifEmpty { s.takeLast(2) }
        } else {
            val t0 = s.first().tMillis
            s.filter { it.tMillis <= t0 + windowMs }.ifEmpty { s.take(2) }
        }
        val seg = if (pts.size >= 2) pts else if (atEnd) s.takeLast(2) else s.take(2)
        val d = Geometry.length(seg.map { it.p })
        val dt = ((seg.last().tMillis - seg.first().tMillis).coerceAtLeast(8L)) / 1000f
        return d / dt
    }

    fun shapeEnds(s: List<InkSample>, hasRealPressure: Boolean): List<InkSample> {
        if (s.size < 4) return s
        val pos = FloatArray(s.size)
        for (i in 1 until s.size) pos[i] = pos[i - 1] + s[i].p.dist(s[i - 1].p)
        val total = pos.last()
        if (total < 0.03f) return s // a dot: leave as written

        val exitSpeed = speedNear(s, atEnd = true)
        val entrySpeed = speedNear(s, atEnd = false)
        // Paused at the start: the first 120 ms covered almost no distance.
        val t0 = s.first().tMillis
        val dwellPts = s.filter { it.tMillis <= t0 + 120 }
        val dwelled = s.last().tMillis - t0 > 200 && Geometry.length(dwellPts.map { it.p }) < 0.012f

        val flick = exitSpeed > 0.8f
        val taperFrac = if (flick) (0.14f + 0.08f * ((exitSpeed - 0.8f) / 1.5f)).coerceIn(0.14f, 0.30f) else 0f
        val pressEnd = !hasRealPressure && exitSpeed < 0.25f
        val entryTaper = !dwelled && entrySpeed > 0.9f
        val pressStart = !hasRealPressure && dwelled

        // Without real pressure, a pause reads as "full pressure" and would leave a round blob.
        // Keep every point in proportion to the stroke's body (middle 60%), like a real brush.
        val body = s.indices.filter { pos[it] / total in 0.2f..0.8f }.map { s[it].pressure }.sorted()
        val cap = if (hasRealPressure || body.isEmpty()) 1f else (body[body.size / 2] * 1.2f + 0.05f).coerceAtMost(1f)

        return s.mapIndexed { i, smp ->
            val f = pos[i] / total // 0 at start, 1 at end
            var p = minOf(smp.pressure, cap)
            if (flick) {
                val start = 1f - taperFrac
                if (f > start) {
                    val k = ((1f - f) / taperFrac).coerceIn(0f, 1f) // 1 → 0 toward the tip
                    p *= 0.04f + 0.96f * k.pow(1.3f)
                }
            } else if (pressEnd && f > 0.92f) {
                p = (p + 0.12f).coerceAtMost(cap + 0.05f)
            }
            if (entryTaper && f < 0.08f) p *= 0.35f + 0.65f * (f / 0.08f)
            else if (pressStart && f < 0.08f) p = (p + 0.12f).coerceAtMost(cap + 0.05f)
            if (p == smp.pressure) smp else smp.copy(pressure = p.coerceIn(0f, 1f))
        }
    }
}
