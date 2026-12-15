package com.brushmaster.app

import com.brushmaster.app.data.CharacterLibrary
import com.brushmaster.app.data.Curriculum
import com.brushmaster.app.engine.Geometry
import com.brushmaster.app.engine.InkSample
import com.brushmaster.app.engine.PracticeMode
import com.brushmaster.app.engine.Review
import com.brushmaster.app.engine.Scorer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LibraryReviewTest {
    private fun asset(name: String): File =
        listOf(File("src/main/assets/$name"), File("app/src/main/assets/$name")).first { it.exists() }

    private fun load() {
        if (!CharacterLibrary.isLoaded) CharacterLibrary.load(asset("chars.bin").readBytes(), asset("dict.tsv").readText())
    }

    @Test fun libraryLoadsAndBuildsLessons() {
        load()
        assertTrue(CharacterLibrary.size > 9000)
        val l = CharacterLibrary.lessonById(CharacterLibrary.idFor('福'))
        assertNotNull(l)
        assertEquals(13, l!!.strokes.size)
        assertEquals("fú", CharacterLibrary.pinyin('福'))
        assertEquals(listOf('书', '法'), CharacterLibrary.findAll("书法 abc 书"))
        // free-practice ids resolve through the curriculum too
        assertNotNull(Curriculum.lessonById("x_" + '龙'.code.toString(16)))
        assertEquals(CharacterLibrary.freeLevel, Curriculum.levelOf("x_9f99"))
    }

    @Test fun perfectWritingScoresHighOnLibraryCharacters() {
        load()
        for (c in "福龙爱国春福寿学飞") {
            val lesson = CharacterLibrary.lessonById(CharacterLibrary.idFor(c))!!
            val strokes = lesson.strokes.map { m ->
                Geometry.resample(m.path, 50).mapIndexed { k, p -> InkSample(p, m.expectedPressure(k / 49f), k * 10L) }
            }
            val r = Scorer.score(lesson, CharacterLibrary.freeLevel, strokes, PracticeMode.TRACE)
            assertTrue("$c ${r.total}", r.total >= 95)
        }
    }

    @Test fun spacedRepetition() {
        val day = 24L * 3600 * 1000
        val h = listOf(
            "a" to (90 to 0L), "a" to (92 to day),     // two good → due 3 days after last
            "b" to (40 to 0L),                          // weak → due next day
        )
        val s = Review.schedule(h).associateBy { it.lessonId }
        assertEquals(day + 3 * day, s["a"]!!.dueAt)
        assertEquals(day, s["b"]!!.dueAt)
        assertEquals(listOf("b"), Review.due(h, 2 * day).map { it.lessonId })
        assertEquals(listOf("b", "a"), Review.due(h, 10 * day).map { it.lessonId })
    }
}

class InkCodecTest {
    @Test fun roundTrip() {
        val s = listOf(
            (0 until 200).map { com.brushmaster.app.engine.InkSample(com.brushmaster.app.engine.Pt(it / 200f, 0.5f), 0.4f, 1000L + it * 8, 0.3f) },
            (0 until 5).map { com.brushmaster.app.engine.InkSample(com.brushmaster.app.engine.Pt(0.5f, it / 5f), 0.8f, 5000L + it * 8) },
        )
        val back = com.brushmaster.app.engine.InkCodec.decode(com.brushmaster.app.engine.InkCodec.encode(s))
        assertEquals(2, back.size)
        assertTrue(back[0].size in 60..91)
        assertEquals(0.4f, back[0][0].pressure, 0.001f)
        assertEquals(0.3f, back[0][0].tilt, 0.01f)
        assertTrue(back[1].first().tMillis > back[0].last().tMillis)
    }
}
