package com.brushmaster.app.engine

/** Compact text encoding of strokes for saving portfolio pieces ("x,y,p,t" points; strokes split by ';'). */
object InkCodec {
    fun encode(strokes: List<List<InkSample>>, maxPoints: Int = 90): String = strokes.joinToString(";") { s ->
        val step = maxOf(1, (s.size + maxPoints - 1) / maxPoints)
        val pts = s.filterIndexed { i, _ -> i % step == 0 || i == s.lastIndex }
        val t0 = s.firstOrNull()?.tMillis ?: 0L
        pts.joinToString(" ") {
            "%.4f,%.4f,%.3f,%d,%.2f".format(java.util.Locale.US, it.p.x, it.p.y, it.pressure, it.tMillis - t0, it.tilt)
        }
    }

    fun decode(text: String): List<List<InkSample>> {
        if (text.isBlank()) return emptyList()
        var offset = 0L
        return text.split(';').map { s ->
            val pts = s.trim().split(' ').filter { it.isNotBlank() }.mapNotNull { tok ->
                val v = tok.split(',')
                if (v.size < 4) null else InkSample(
                    Pt(v[0].toFloat(), v[1].toFloat()), v[2].toFloat(), offset + v[3].toLong(), v.getOrNull(4)?.toFloatOrNull() ?: 0f
                )
            }
            // strokes are spaced 400 ms apart for replay
            offset = (pts.lastOrNull()?.tMillis ?: offset) + 400L
            pts
        }.filter { it.size >= 2 }
    }
}
