package com.brushmaster.app.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.brushmaster.app.engine.AttemptResult
import com.brushmaster.app.engine.Badge
import com.brushmaster.app.engine.Motivation
import com.brushmaster.app.engine.MotivationStats
import com.brushmaster.app.engine.Calibration
import com.brushmaster.app.engine.InputMode
import com.brushmaster.app.engine.PracticeMode
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.ceil

data class Attempt(
    val lessonId: String,
    val mode: PracticeMode,
    val total: Int,
    val stars: Int,
    val shape: Int,
    val pressure: Int,
    val order: Int,
    val flow: Int,
    val time: Long,
)

/** What changed after recording an attempt — shown on the result panel. */
data class RecordOutcome(
    val newBadges: List<Badge>,
    val challengeCompleted: Boolean,
    val todayCount: Int,
    val dailyGoal: Int,
    val goalJustReached: Boolean,
)

/** Saves best scores, attempt history, daily practice counts and settings in SharedPreferences. */
class ProgressStore(context: Context) {
    private val prefs = context.getSharedPreferences("brushmaster", Context.MODE_PRIVATE)

    /** Bumped on every change so Compose screens re-read data. */
    var version by mutableIntStateOf(0)
        private set

    private fun changed() { version++ }

    // ---------- scores ----------
    fun bestStars(lessonId: String): Int = prefs.getInt("stars_$lessonId", 0)
    fun bestScore(lessonId: String): Int = prefs.getInt("score_$lessonId", -1)
    fun bestStars(lessonId: String, mode: PracticeMode): Int = prefs.getInt("stars_${lessonId}_${mode.name}", 0)

    fun levelStars(level: Level): Int = level.lessons.sumOf { bestStars(it.id) }

    fun starsToUnlock(level: Level): Int {
        val prev = Curriculum.levels.getOrNull(level.number - 2) ?: return 0
        return ceil(prev.maxStars * 0.5).toInt()
    }

    fun isUnlocked(level: Level): Boolean {
        if (prefs.getBoolean("unlock_all", false)) return true
        val prev = Curriculum.levels.getOrNull(level.number - 2) ?: return true
        return levelStars(prev) >= starsToUnlock(level)
    }

    // ---------- daily goal, streak, challenge, badges ----------
    fun today(): Long = java.time.LocalDate.now().toEpochDay()

    fun days(): Map<Long, Int> {
        val o = JSONObject(prefs.getString("days", null) ?: "{}")
        return o.keys().asSequence().associate { it.toLong() to o.optInt(it) }
    }

    var dailyGoal: Int
        get() = prefs.getInt("daily_goal", Motivation.DEFAULT_DAILY_GOAL)
        set(v) { prefs.edit().putInt("daily_goal", v).apply(); changed() }

    fun todayCount(): Int = days()[today()] ?: 0
    fun streak(): Int = Motivation.currentStreak(days(), today())
    fun bestStreak(): Int = Motivation.bestStreak(days())

    fun dailyChallengeId(): String? = Motivation.dailyChallenge(
        Curriculum.levels.filter { isUnlocked(it) }.flatMap { l -> l.lessons.map { it.id } }, today()
    )
    fun challengeDoneToday(): Boolean = prefs.getBoolean("challenge_${today()}", false)

    fun stats(): MotivationStats {
        val a = attempts()
        val all = Curriculum.levels.flatMap { it.lessons }
        return MotivationStats(
            attempts = a.size,
            maxStars = all.maxOfOrNull { bestStars(it.id) } ?: 0,
            goalReachedOnce = prefs.getBoolean("goal_hit", false),
            bestStreak = bestStreak(),
            bestPressureScore = a.maxOfOrNull { it.pressure } ?: 0,
            basicStrokesStarred = Curriculum.levels[0].lessons.count { bestStars(it.id) > 0 },
            memoryThreeStars = a.any { it.mode == PracticeMode.MEMORY && it.stars >= 3 },
            yongStars = bestStars("c_yong"),
            hskStarred = all.count { it.id.startsWith("h_") && bestStars(it.id) > 0 },
        )
    }

    fun earnedBadges(): Set<Badge> = Motivation.earned(stats())

    fun record(r: AttemptResult): RecordOutcome {
        val badgesBefore = earnedBadges()
        val day = today()
        val isChallenge = r.lessonId == dailyChallengeId() && r.stars >= 1 && !challengeDoneToday()
        val e = prefs.edit()
        if (r.stars > bestStars(r.lessonId)) e.putInt("stars_${r.lessonId}", r.stars)
        if (r.total > bestScore(r.lessonId)) e.putInt("score_${r.lessonId}", r.total)
        if (r.stars > bestStars(r.lessonId, r.mode)) e.putInt("stars_${r.lessonId}_${r.mode.name}", r.stars)
        val arr = JSONArray(prefs.getString("attempts", null) ?: "[]")
        arr.put(JSONObject().apply {
            put("l", r.lessonId); put("m", r.mode.name); put("t", r.total); put("s", r.stars)
            put("sh", r.shape); put("p", r.pressure); put("o", r.order); put("f", r.flow)
            put("ts", System.currentTimeMillis())
        })
        // keep the latest 500 attempts
        val trimmed = if (arr.length() > 500) JSONArray().also { n ->
            for (i in arr.length() - 500 until arr.length()) n.put(arr.get(i))
        } else arr
        e.putString("attempts", trimmed.toString())
        // daily count (the daily challenge counts double, once per day)
        val daysObj = JSONObject(prefs.getString("days", null) ?: "{}")
        val before = daysObj.optInt(day.toString(), 0)
        val after = before + if (isChallenge) 2 else 1
        daysObj.put(day.toString(), after)
        e.putString("days", daysObj.toString())
        if (isChallenge) e.putBoolean("challenge_$day", true)
        val goal = dailyGoal
        val justReached = before < goal && after >= goal
        if (after >= goal) e.putBoolean("goal_hit", true)
        e.apply()
        changed()
        val newBadges = (earnedBadges() - badgesBefore).toList()
        return RecordOutcome(newBadges, isChallenge, after, goal, justReached)
    }

    fun attempts(): List<Attempt> {
        val arr = JSONArray(prefs.getString("attempts", null) ?: "[]")
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            Attempt(
                o.optString("l"),
                runCatching { PracticeMode.valueOf(o.optString("m")) }.getOrDefault(PracticeMode.TRACE),
                o.optInt("t"), o.optInt("s"), o.optInt("sh"), o.optInt("p"), o.optInt("o"), o.optInt("f"),
                o.optLong("ts")
            )
        }
    }

    fun resetProgress() {
        val keep = listOf("input_mode", "sensitivity", "hints", "cal", "daily_goal", "unlock_all")
        val e = prefs.edit()
        prefs.all.keys.filter { k -> keep.none { k.startsWith(it) } }.forEach { e.remove(it) }
        e.apply()
        changed()
    }

    // ---------- settings ----------
    var inputMode: InputMode
        get() = runCatching { InputMode.valueOf(prefs.getString("input_mode", "AUTO")!!) }.getOrDefault(InputMode.AUTO)
        set(v) { prefs.edit().putString("input_mode", v.name).apply(); changed() }

    var sensitivity: Float
        get() = prefs.getFloat("sensitivity", 1f)
        set(v) { prefs.edit().putFloat("sensitivity", v).apply(); changed() }

    var showHints: Boolean
        get() = prefs.getBoolean("hints", true)
        set(v) { prefs.edit().putBoolean("hints", v).apply(); changed() }

    var unlockAll: Boolean
        get() = prefs.getBoolean("unlock_all", false)
        set(v) { prefs.edit().putBoolean("unlock_all", v).apply(); changed() }

    var calibration: Calibration
        get() = Calibration(
            stylusMin = prefs.getFloat("cal_smin", 0.02f),
            stylusMax = prefs.getFloat("cal_smax", 1f),
            fingerPressMin = prefs.getFloat("cal_fpmin", Float.NaN),
            fingerPressMax = prefs.getFloat("cal_fpmax", Float.NaN),
            fingerSizeMin = prefs.getFloat("cal_fsmin", Float.NaN),
            fingerSizeMax = prefs.getFloat("cal_fsmax", Float.NaN),
        )
        set(c) {
            prefs.edit()
                .putFloat("cal_smin", c.stylusMin).putFloat("cal_smax", c.stylusMax)
                .putFloat("cal_fpmin", c.fingerPressMin).putFloat("cal_fpmax", c.fingerPressMax)
                .putFloat("cal_fsmin", c.fingerSizeMin).putFloat("cal_fsmax", c.fingerSizeMax)
                .apply()
            changed()
        }
}
