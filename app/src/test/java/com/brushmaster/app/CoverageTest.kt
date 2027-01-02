package com.brushmaster.app

import com.brushmaster.app.data.CharacterLibrary
import com.brushmaster.app.engine.Coverage
import com.brushmaster.app.engine.InkSample
import com.brushmaster.app.engine.Pt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverageTest {
    private val N = Coverage.N

    /** A "glyph": a thick plus sign, like the strokes of 十 in a bold font. */
    private fun plus(): BooleanArray = BooleanArray(N * N) { i ->
        val x = i % N; val y = i / N
        (y in 29..34 && x in 8..55) || (x in 29..34 && y in 8..55)
    }

    private fun line(x0: Float, y0: Float, x1: Float, y1: Float, p: Float = 0.6f) =
        List(30) { k -> val t = k / 29f; InkSample(Pt(x0 + (x1 - x0) * t, y0 + (y1 - y0) * t), p, k * 15L) }

    @Test fun tracingTheShapeScoresHigh() {
        val ink = Coverage.inkMask(listOf(line(0.14f, 0.5f, 0.86f, 0.5f), line(0.5f, 0.14f, 0.5f, 0.86f)))
        val r = Coverage.score(plus(), ink)
        assertTrue("$r", r.score >= 85 && r.stars == 3)
    }

    @Test fun halfTracedGetsLowerScore() {
        val ink = Coverage.inkMask(listOf(line(0.14f, 0.5f, 0.86f, 0.5f)))
        val r = Coverage.score(plus(), ink)
        assertTrue("$r", r.coverage in 40..65 && r.score < 70)
    }

    @Test fun scribbleOutsideScoresZeroStars() {
        val ink = Coverage.inkMask(listOf(line(0.05f, 0.05f, 0.3f, 0.2f), line(0.7f, 0.8f, 0.95f, 0.95f)))
        val r = Coverage.score(plus(), ink)
        assertEquals(0, r.stars)
        assertTrue(r.precision < 30)
    }

    @Test fun emptyInkIsZero() {
        assertEquals(0, Coverage.score(plus(), BooleanArray(N * N)).score)
    }

    @Test fun stylesAndStoriesLoad() {
        TestLib.ensure()
        assertTrue(CharacterLibrary.styles('永').containsAll("xclz"))
        assertEquals('書', CharacterLibrary.sealFormOf('书'))
        val info = CharacterLibrary.info('休')!!
        assertEquals(listOf("亻", "木"), info.parts.map { it.first })
        assertTrue(info.sentence.isNotBlank() && info.translation.isNotBlank())
        assertEquals(1000, CharacterLibrary.wordGroups().sumOf { it.words.size })
        assertTrue(com.brushmaster.app.data.Curriculum.levels.all { it.lesson.isNotBlank() })
        assertTrue(CharacterLibrary.examples('学').size in 4..5)
    }

    private fun String.containsAll(s: String) = s.all { it in this }
}
