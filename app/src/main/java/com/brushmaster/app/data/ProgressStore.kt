package com.brushmaster.app.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.brushmaster.app.engine.AttemptResult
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

/** Saves best scores, attempt history and settings in SharedPreferences. */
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

    fun record(r: AttemptResult) {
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
        e.apply()
        changed()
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
        val keep = listOf("input_mode", "sensitivity", "hints", "cal")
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
