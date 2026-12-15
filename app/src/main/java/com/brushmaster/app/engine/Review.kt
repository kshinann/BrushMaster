package com.brushmaster.app.engine

/**
 * Spaced repetition: characters you write well come back less often, weak ones come back soon.
 * Interval grows with each consecutive good attempt (score ≥ 80): 1, 3, 7, 14, 30 days.
 * A weak last attempt (< 60) makes the character due again the next day.
 */
object Review {
    private val ladder = longArrayOf(1, 3, 7, 14, 30)
    private const val DAY = 24L * 60 * 60 * 1000

    data class Item(val lessonId: String, val lastScore: Int, val dueAt: Long, val goodRun: Int)

    fun schedule(history: List<Pair<String, Pair<Int, Long>>>): List<Item> {
        // history: lessonId -> (score, time)
        return history.groupBy({ it.first }, { it.second }).map { (id, attempts) ->
            val sorted = attempts.sortedBy { it.second }
            var run = 0
            for ((score, _) in sorted) run = if (score >= 80) run + 1 else 0
            val (lastScore, lastTime) = sorted.last()
            val days = when {
                lastScore < 60 -> 1L
                run == 0 -> 1L
                else -> ladder[(run - 1).coerceAtMost(ladder.size - 1)]
            }
            Item(id, lastScore, lastTime + days * DAY, run)
        }
    }

    fun due(history: List<Pair<String, Pair<Int, Long>>>, now: Long): List<Item> =
        schedule(history).filter { it.dueAt <= now }.sortedBy { it.lastScore }
}
