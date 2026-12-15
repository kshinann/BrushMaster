package com.brushmaster.app.engine

/** Badges, streaks and the daily challenge — pure logic so it can be unit-tested. */
enum class Badge(val emoji: String, val title: String, val description: String) {
    FIRST_STROKE("🖌", "First Stroke", "Finish your first practice"),
    THREE_STAR("⭐", "Three-Star Brush", "Get 3 stars on any lesson"),
    GOAL_GETTER("🎯", "Goal Getter", "Reach your daily goal"),
    STREAK_3("🔥", "On Fire", "Practise 3 days in a row"),
    STREAK_7("📅", "Week of Ink", "Practise 7 days in a row"),
    STREAK_30("🏯", "Month of Mastery", "Practise 30 days in a row"),
    PRESSURE_MASTER("力", "Pressure Master", "Score 90+ for pressure control"),
    STROKE_SCHOLAR("一", "Stroke Scholar", "Earn a star on all 8 basic strokes"),
    MEMORY_MASTER("🧠", "Memory Master", "Get 3 stars in Memory mode"),
    YONG_MASTER("永", "Master of 永", "Get 3 stars on 永 (the eight principles)"),
    HSK_EXPLORER("📖", "HSK Explorer", "Earn a star on 20 HSK characters"),
    CENTURY("💯", "Century", "Complete 100 practices"),
}

data class MotivationStats(
    val attempts: Int,
    val maxStars: Int,
    val goalReachedOnce: Boolean,
    val bestStreak: Int,
    val bestPressureScore: Int,
    val basicStrokesStarred: Int,
    val memoryThreeStars: Boolean,
    val yongStars: Int,
    val hskStarred: Int,
)

object Motivation {
    const val DEFAULT_DAILY_GOAL = 5

    /** Consecutive practice days ending today (or yesterday, so the streak survives until today ends). */
    fun currentStreak(days: Map<Long, Int>, today: Long): Int {
        var d = if ((days[today] ?: 0) > 0) today else today - 1
        var n = 0
        while ((days[d] ?: 0) > 0) { n++; d-- }
        return n
    }

    fun bestStreak(days: Map<Long, Int>): Int {
        var best = 0
        var run = 0
        var prev = Long.MIN_VALUE
        for (d in days.filterValues { it > 0 }.keys.sorted()) {
            run = if (d == prev + 1) run + 1 else 1
            best = maxOf(best, run)
            prev = d
        }
        return best
    }

    /** Same challenge for everyone on a given day; changes daily. */
    fun dailyChallenge(lessonIds: List<String>, today: Long): String? {
        if (lessonIds.isEmpty()) return null
        val h = ((today * 2654435761L) ushr 7) and 0x7fffffff
        return lessonIds[(h % lessonIds.size).toInt()]
    }

    fun earned(s: MotivationStats): Set<Badge> = buildSet {
        if (s.attempts >= 1) add(Badge.FIRST_STROKE)
        if (s.maxStars >= 3) add(Badge.THREE_STAR)
        if (s.goalReachedOnce) add(Badge.GOAL_GETTER)
        if (s.bestStreak >= 3) add(Badge.STREAK_3)
        if (s.bestStreak >= 7) add(Badge.STREAK_7)
        if (s.bestStreak >= 30) add(Badge.STREAK_30)
        if (s.bestPressureScore >= 90) add(Badge.PRESSURE_MASTER)
        if (s.basicStrokesStarred >= 8) add(Badge.STROKE_SCHOLAR)
        if (s.memoryThreeStars) add(Badge.MEMORY_MASTER)
        if (s.yongStars >= 3) add(Badge.YONG_MASTER)
        if (s.hskStarred >= 20) add(Badge.HSK_EXPLORER)
        if (s.attempts >= 100) add(Badge.CENTURY)
    }
}
