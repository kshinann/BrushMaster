package com.brushmaster.app

import com.brushmaster.app.data.Curriculum
import com.brushmaster.app.engine.Geometry
import com.brushmaster.app.engine.InkSample
import com.brushmaster.app.engine.PracticeMode
import com.brushmaster.app.engine.Pt
import com.brushmaster.app.engine.Scorer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScorerTest {

    /** Build a "perfect" user stroke straight from the model path and ideal pressure. */
    private fun ideal(lessonId: String, jitter: Float = 0f, pressureOffset: Float = 0f, reverse: Boolean = false): List<List<InkSample>> {
        val lesson = Curriculum.lessonById(lessonId)!!
        return lesson.strokes.map { m ->
            val pts = Geometry.resample(m.path, 60)
            val samples = pts.mapIndexed { k, p ->
                val t = k / 59f
                val j = if (k % 2 == 0) jitter else -jitter
                InkSample(Pt(p.x + j, p.y - j), (m.expectedPressure(t) + pressureOffset).coerceIn(0f, 1f), k * 10L)
            }
            if (reverse) samples.reversed() else samples
        }
    }

    private fun run(id: String, strokes: List<List<InkSample>>) =
        Scorer.score(Curriculum.lessonById(id)!!, Curriculum.levelOf(id)!!, strokes, PracticeMode.TRACE)

    @Test fun perfectScoresHigh() {
        TestLib.ensure()
        for (level in Curriculum.levels) for (lesson in level.lessons) {
            val r = run(lesson.id, ideal(lesson.id))
            assertTrue("${lesson.id} total=${r.total}", r.total >= 95)
            assertEquals(3, r.stars)
        }
    }

    @Test fun pressureTooHeavyIsPenalised() {
        val r = run("c_da", ideal("c_da", pressureOffset = 0.3f))
        assertTrue("pressure=${r.pressure}", r.pressure <= 45)
        assertTrue(r.avgPressureBias > 0.2f)
    }

    @Test fun reversedDirectionDetected() {
        val r = run("s_heng", ideal("s_heng", reverse = true))
        assertTrue("order=${r.order}", r.order <= 50)
        assertTrue(r.strokes[0].feedback.any { it.contains("wrong direction") })
    }

    @Test fun wrongOrderDetected() {
        val s = ideal("c_shi")
        val r = run("c_shi", listOf(s[1], s[0]))
        assertTrue("order=${r.order}", r.order < 60)
    }

    @Test fun missingStrokeScoresZero() {
        val s = ideal("c_san")
        val r = run("c_san", s.take(2))
        assertTrue(r.strokes[2].missing)
        assertTrue(r.total < 70)
    }

    @Test fun shakyStrokeLosesFlow() {
        val r = run("s_shu", ideal("s_shu", jitter = 0.02f))
        assertTrue("flow=${r.flow}", r.flow < 80)
    }

    @Test fun randomScribbleScoresLow() {
        val scribble = List(40) { k -> InkSample(Pt(0.1f + (k % 5) * 0.03f, 0.9f - k * 0.002f), 0.5f, k * 10L) }
        val r = run("c_yi", listOf(scribble))
        assertTrue("total=${r.total}", r.total < 50)
    }

    @Test fun cornerPressurePeakFollowsRealCorner() {
        val ri = Curriculum.lessonById("c_ri")!!.strokes[1] // 横折 with short horizontal leg
        val cum = Geometry.length(ri.path.take(2)) / Geometry.length(ri.path)
        assertTrue(ri.expectedPressure(cum) > 0.85f)
    }

    /** "Simple strokes also score high": a careless straight line with even pressure must not earn stars. */
    @Test fun carelessStraightEvenStrokesEarnNoStars() {
        TestLib.ensure()
        for (level in Curriculum.levels) for (lesson in level.lessons) {
            val strokes = lesson.strokes.map { m ->
                List(40) { k ->
                    val t = k / 39f
                    InkSample(m.path.first() + (m.path.last() - m.path.first()) * t, 0.5f, k * 12L)
                }
            }
            val r = Scorer.score(lesson, level, strokes, PracticeMode.TRACE)
            assertEquals("${lesson.id} total=${r.total}", 0, r.stars)
        }
    }

    @Test fun flatPressureGetsFeedback() {
        val l = Curriculum.lessonById("s_heng")!!
        val s = listOf(Geometry.resample(l.strokes[0].path, 40).mapIndexed { k, p -> InkSample(p, 0.5f, k * 12L) })
        val r = run("s_heng", s)
        assertTrue(r.strokes[0].feedback.any { it.contains("pressure stayed the same") })
    }

    @Test fun strictnessSettingChangesScore() {
        val lesson = Curriculum.lessonById("c_da")!!
        val level = Curriculum.levelOf("c_da")!!
        val s = ideal("c_da", jitter = 0.015f, pressureOffset = 0.12f)
        val relaxed = Scorer.score(lesson, level, s, PracticeMode.TRACE, strictness = 1.35f).total
        val standard = Scorer.score(lesson, level, s, PracticeMode.TRACE).total
        val strict = Scorer.score(lesson, level, s, PracticeMode.TRACE, strictness = 0.8f).total
        assertTrue("$relaxed $standard $strict", relaxed > standard && standard > strict)
    }
}
