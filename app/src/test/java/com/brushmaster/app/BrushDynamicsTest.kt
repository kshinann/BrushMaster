package com.brushmaster.app

import com.brushmaster.app.engine.BrushDynamics
import com.brushmaster.app.engine.InkSample
import com.brushmaster.app.engine.Pt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BrushDynamicsTest {
    /** A stroke along x; [exitStepMs] is the time between the last points (small = fast flick). */
    private fun stroke(exitStepMs: Long, pause: Boolean = false, p: Float = 0.6f): List<InkSample> {
        val out = ArrayList<InkSample>()
        var t = 0L
        if (pause) repeat(12) { out.add(InkSample(Pt(0.2f, 0.5f), 1f, t)); t += 12 }
        for (k in 0..40) {
            t += if (k > 32) exitStepMs else 25L
            out.add(InkSample(Pt(0.2f + k * 0.015f, 0.5f), p, t))
        }
        return out
    }

    @Test fun flickMakesSharpTail() {
        val s = BrushDynamics.shapeEnds(stroke(exitStepMs = 4), hasRealPressure = false)
        assertTrue("tip ${s.last().pressure}", s.last().pressure < 0.1f)
        assertTrue(s[s.size / 2].pressure > 0.5f)
    }

    @Test fun slowStopKeepsFullEnd() {
        val s = BrushDynamics.shapeEnds(stroke(exitStepMs = 120), hasRealPressure = false)
        assertTrue("end ${s.last().pressure}", s.last().pressure >= 0.6f)
    }

    @Test fun pauseAtStartDoesNotMakeABlob() {
        val s = BrushDynamics.shapeEnds(stroke(exitStepMs = 120, pause = true), hasRealPressure = false)
        // the paused points (raw pressure 1.0) are capped near the body pressure instead of full width
        assertTrue("start ${s.first().pressure}", s.first().pressure < 0.95f)
        assertTrue(s.first().pressure > s[s.size / 2].pressure) // still a pressed-in start (起笔)
    }

    @Test fun realStylusPressureIsKeptExceptFlick() {
        val raw = stroke(exitStepMs = 120)
        val s = BrushDynamics.shapeEnds(raw, hasRealPressure = true)
        assertEquals(raw.map { it.pressure }, s.map { it.pressure })
    }
}
