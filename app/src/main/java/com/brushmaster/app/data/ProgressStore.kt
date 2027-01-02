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
class ProgressStore(
    context: Context,
    val profileId: String = "default",
    val kidsMode: Boolean = false,
    val profileName: String = "Me",
) {
    /** This learner's progress. */
    private val prefs = context.getSharedPreferences(Profiles.prefsName(profileId), Context.MODE_PRIVATE)
    /** Device-wide settings (input, calibration, accessibility) shared by all learners. */
    private val global = context.getSharedPreferences("brushmaster", Context.MODE_PRIVATE)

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
        // About one star per lesson on average (a third of all stars) opens the next level.
        return ceil(prev.maxStars / 3.0).toInt()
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
            hskStarred = all.count { (it.id.startsWith("h_") || it.id.startsWith("g_")) && bestStars(it.id) > 0 },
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
        clearProgress(prefs)
        changed()
    }

    companion object {
        private val DEVICE_KEYS = listOf("input_mode", "sensitivity", "hints", "cal", "daily_goal", "unlock_all", "a11y_")

        /** Removes progress but keeps device settings (the default profile shares its file with them). */
        fun clearProgress(p: android.content.SharedPreferences) {
            val e = p.edit()
            p.all.keys.filter { k -> DEVICE_KEYS.none { k.startsWith(it) } }.forEach { e.remove(it) }
            e.apply()
        }

        val STICKERS = listOf("🐼", "🐉", "🐯", "🦁", "🐰", "🦊", "🐨", "🐸", "🐧", "🦄", "🐳", "🦋",
            "🌸", "🍑", "🏮", "🎋", "🧧", "🥟", "🍵", "🌈", "🚀", "🎨", "🏆", "👑")
    }

    // ---------- portfolio (first and best attempt per lesson) ----------
    fun savePortfolio(lessonId: String, strokes: List<List<com.brushmaster.app.engine.InkSample>>, score: Int) {
        val enc = com.brushmaster.app.engine.InkCodec.encode(strokes)
        val now = System.currentTimeMillis()
        val e = prefs.edit()
        if (!prefs.contains("pf_first_$lessonId")) e.putString("pf_first_$lessonId", "$score|$now|$enc")
        val best = prefs.getString("pf_best_$lessonId", null)?.substringBefore('|')?.toIntOrNull() ?: -1
        if (score >= best) e.putString("pf_best_$lessonId", "$score|$now|$enc")
        e.apply()
        changed()
    }

    data class PortfolioPiece(val lessonId: String, val score: Int, val time: Long, val strokes: List<List<com.brushmaster.app.engine.InkSample>>)

    private fun piece(key: String, lessonId: String): PortfolioPiece? {
        val v = prefs.getString(key, null) ?: return null
        val parts = v.split('|', limit = 3)
        if (parts.size < 3) return null
        return PortfolioPiece(lessonId, parts[0].toIntOrNull() ?: 0, parts[1].toLongOrNull() ?: 0L,
            com.brushmaster.app.engine.InkCodec.decode(parts[2]))
    }

    fun portfolioBest(lessonId: String) = piece("pf_best_$lessonId", lessonId)
    fun portfolioFirst(lessonId: String) = piece("pf_first_$lessonId", lessonId)
    fun portfolioIds(): List<String> = prefs.all.keys.filter { it.startsWith("pf_best_") }.map { it.removePrefix("pf_best_") }
        .sortedByDescending { portfolioBest(it)?.time ?: 0L }

    // ---------- script styles (行书, 草书, 隶书, 小篆): best score per character and style ----------
    fun bestStyleStars(lessonId: String, style: com.brushmaster.app.engine.ScriptStyle): Int =
        prefs.getInt("style_${style.name}_$lessonId", 0)

    fun bestStyleScore(lessonId: String, style: com.brushmaster.app.engine.ScriptStyle): Int =
        prefs.getInt("stylescore_${style.name}_$lessonId", -1)

    /** Records a style practice; it counts toward the daily goal like any practice. */
    fun recordStyle(lessonId: String, style: com.brushmaster.app.engine.ScriptStyle, score: Int, stars: Int) {
        val e = prefs.edit()
        if (stars > bestStyleStars(lessonId, style)) e.putInt("style_${style.name}_$lessonId", stars)
        if (score > bestStyleScore(lessonId, style)) e.putInt("stylescore_${style.name}_$lessonId", score)
        val day = today()
        val daysObj = JSONObject(prefs.getString("days", null) ?: "{}")
        daysObj.put(day.toString(), daysObj.optInt(day.toString(), 0) + 1)
        e.putString("days", daysObj.toString())
        if (daysObj.optInt(day.toString()) >= dailyGoal) e.putBoolean("goal_hit", true)
        e.apply()
        changed()
    }

    // ---------- review (spaced repetition) ----------
    fun reviewDue(): List<com.brushmaster.app.engine.Review.Item> =
        com.brushmaster.app.engine.Review.due(attempts().map { it.lessonId to (it.total to it.time) }, System.currentTimeMillis())

    // ---------- homework assigned by the teacher ----------
    data class Homework(val lessonId: String, val assignedAt: Long, val done: Boolean)

    fun homework(): List<Homework> {
        val arr = JSONArray(prefs.getString("homework", null) ?: "[]")
        val a = attempts()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optString("l")
            val at = o.optLong("at")
            Homework(id, at, a.any { it.lessonId == id && it.time >= at && it.stars >= 1 })
        }
    }

    fun assignHomework(ids: List<String>) {
        val now = System.currentTimeMillis()
        val keep = homework().filter { it.lessonId !in ids && !it.done }
        val arr = JSONArray()
        keep.forEach { arr.put(JSONObject().put("l", it.lessonId).put("at", it.assignedAt)) }
        ids.forEach { arr.put(JSONObject().put("l", it).put("at", now)) }
        prefs.edit().putString("homework", arr.toString()).apply()
        changed()
    }

    fun clearHomework() { prefs.edit().remove("homework").apply(); changed() }

    // ---------- kids stickers ----------
    fun stickers(): List<String> = (prefs.getString("stickers", null) ?: "").split(' ').filter { it.isNotBlank() }

    /** Awards a new sticker for a 3-star result in kids mode; returns it, or null. */
    fun awardSticker(stars: Int): String? {
        if (!kidsMode || stars < 3) return null
        val have = stickers()
        val next = STICKERS.firstOrNull { it !in have } ?: return null
        prefs.edit().putString("stickers", (have + next).joinToString(" ")).apply()
        changed()
        return next
    }

    // ---------- accessibility (device-wide) ----------
    var leftHanded: Boolean
        get() = global.getBoolean("a11y_left", false)
        set(v) { global.edit().putBoolean("a11y_left", v).apply(); changed() }
    var largeText: Boolean
        get() = global.getBoolean("a11y_large", false)
        set(v) { global.edit().putBoolean("a11y_large", v).apply(); changed() }
    var colourBlind: Boolean
        get() = global.getBoolean("a11y_cb", false)
        set(v) { global.edit().putBoolean("a11y_cb", v).apply(); changed() }

    // ---------- settings ----------
    var inputMode: InputMode
        get() = runCatching { InputMode.valueOf(global.getString("input_mode", "AUTO")!!) }.getOrDefault(InputMode.AUTO)
        set(v) { global.edit().putString("input_mode", v.name).apply(); changed() }

    var sensitivity: Float
        get() = global.getFloat("sensitivity", 1f)
        set(v) { global.edit().putFloat("sensitivity", v).apply(); changed() }

    var showHints: Boolean
        get() = global.getBoolean("hints", true)
        set(v) { global.edit().putBoolean("hints", v).apply(); changed() }

    /** Judging strictness for this learner: 1.35 relaxed, 1.0 standard, 0.8 strict (multiplies tolerances). */
    var strictness: Float
        get() = prefs.getFloat("strictness", 1f)
        set(v) { prefs.edit().putFloat("strictness", v).apply(); changed() }

    var unlockAll: Boolean
        get() = prefs.getBoolean("unlock_all", false)
        set(v) { prefs.edit().putBoolean("unlock_all", v).apply(); changed() }

    var calibration: Calibration
        get() = Calibration(
            stylusMin = global.getFloat("cal_smin", 0.02f),
            stylusMax = global.getFloat("cal_smax", 1f),
            fingerPressMin = global.getFloat("cal_fpmin", Float.NaN),
            fingerPressMax = global.getFloat("cal_fpmax", Float.NaN),
            fingerSizeMin = global.getFloat("cal_fsmin", Float.NaN),
            fingerSizeMax = global.getFloat("cal_fsmax", Float.NaN),
        )
        set(c) {
            global.edit()
                .putFloat("cal_smin", c.stylusMin).putFloat("cal_smax", c.stylusMax)
                .putFloat("cal_fpmin", c.fingerPressMin).putFloat("cal_fpmax", c.fingerPressMax)
                .putFloat("cal_fsmin", c.fingerSizeMin).putFloat("cal_fsmax", c.fingerSizeMax)
                .apply()
            changed()
        }
}
