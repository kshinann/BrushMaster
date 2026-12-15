package com.brushmaster.app

import com.brushmaster.app.data.Curriculum
import com.brushmaster.app.engine.Badge
import com.brushmaster.app.engine.BrushOutline
import com.brushmaster.app.engine.InkSample
import com.brushmaster.app.engine.Motivation
import com.brushmaster.app.engine.MotivationStats
import com.brushmaster.app.engine.Pt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MotivationTest {
    @Test fun streakCountsBackFromTodayOrYesterday() {
        val days = mapOf(100L to 2, 101L to 1, 102L to 4)
        assertEquals(3, Motivation.currentStreak(days, 102))
        assertEquals(3, Motivation.currentStreak(days, 103)) // not practised yet today: streak still alive
        assertEquals(0, Motivation.currentStreak(days, 104))
        assertEquals(3, Motivation.bestStreak(days + (110L to 1)))
    }

    @Test fun dailyChallengeIsStableAndVaries() {
        val ids = Curriculum.levels.flatMap { l -> l.lessons.map { it.id } }
        val a = Motivation.dailyChallenge(ids, 20000)
        assertEquals(a, Motivation.dailyChallenge(ids, 20000))
        val week = (20000L until 20007L).map { Motivation.dailyChallenge(ids, it) }.toSet()
        assertTrue(week.size >= 4)
    }

    @Test fun badgesUnlock() {
        val none = MotivationStats(0, 0, false, 0, 0, 0, false, 0, 0)
        assertTrue(Motivation.earned(none).isEmpty())
        val some = none.copy(attempts = 3, maxStars = 3, bestStreak = 7, bestPressureScore = 91)
        val e = Motivation.earned(some)
        assertTrue(Badge.STREAK_7 in e && Badge.STREAK_3 in e && Badge.PRESSURE_MASTER in e)
        assertTrue(Badge.STREAK_30 !in e)
    }

    @Test fun curriculumHasSixLevelsAndHskPack() {
        assertEquals(6, Curriculum.levels.size)
        assertEquals(63, Curriculum.levels.sumOf { it.lessons.size })
        Curriculum.levels.forEachIndexed { i, l -> assertEquals(i + 1, l.number) }
        assertEquals(Curriculum.levels.flatMap { l -> l.lessons.map { it.id } }.toSet().size, 63)
    }

    @Test fun brushOutlineIsClosedAndDryOnFastLightStroke() {
        val s = (0 until 30).map { InkSample(Pt(0.1f + it * 0.025f, 0.5f), 0.2f, it * 5L) }
        val shape = BrushOutline.build(s, 0.075f)
        assertNotNull(shape)
        assertEquals(60, shape!!.outline.size)
        assertTrue(shape.dryStreaks.isNotEmpty())
        val slowHeavy = (0 until 30).map { InkSample(Pt(0.1f + it * 0.005f, 0.5f), 0.9f, it * 40L) }
        val shape2 = BrushOutline.build(slowHeavy, 0.075f)!!
        assertTrue(shape2.dryStreaks.isEmpty())
        assertTrue(shape2.pools.isNotEmpty())
    }
}
