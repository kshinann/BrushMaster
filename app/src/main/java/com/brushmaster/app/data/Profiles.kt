package com.brushmaster.app.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

data class Profile(val id: String, val name: String, val avatar: String, val kids: Boolean)

/**
 * Several learners on one device (family or classroom tablet). Each profile has its own progress file;
 * "default" keeps the original file so existing progress is preserved.
 */
class Profiles(private val context: Context) {
    private val prefs = context.getSharedPreferences("brushmaster_profiles", Context.MODE_PRIVATE)
    var version by mutableIntStateOf(0)
        private set

    companion object {
        val AVATARS = listOf("🖌", "🐼", "🐉", "🐯", "🐰", "🦊", "🐱", "🐶", "🌸", "🌙", "⭐", "🏮")
        fun prefsName(id: String) = if (id == "default") "brushmaster" else "bm_profile_$id"
    }

    fun list(): List<Profile> {
        val arr = JSONArray(prefs.getString("list", null) ?: "[]")
        val out = (0 until arr.length()).mapNotNull { i ->
            arr.optJSONObject(i)?.let { Profile(it.optString("id"), it.optString("name"), it.optString("avatar", "🖌"), it.optBoolean("kids")) }
        }
        return out.ifEmpty { listOf(Profile("default", "Me", "🖌", false)) }
    }

    private fun save(list: List<Profile>) {
        val arr = JSONArray()
        list.forEach { p -> arr.put(JSONObject().put("id", p.id).put("name", p.name).put("avatar", p.avatar).put("kids", p.kids)) }
        prefs.edit().putString("list", arr.toString()).apply()
        version++
    }

    var activeId: String
        get() = prefs.getString("active", null)?.takeIf { id -> list().any { it.id == id } } ?: list().first().id
        set(v) { prefs.edit().putString("active", v).apply(); version++ }

    fun active(): Profile = list().first { it.id == activeId }

    fun add(name: String, avatar: String, kids: Boolean): Profile {
        val p = Profile("p" + System.currentTimeMillis().toString(36), name.trim().ifEmpty { "Learner" }, avatar, kids)
        save(list() + p)
        return p
    }

    fun update(p: Profile) = save(list().map { if (it.id == p.id) p else it })

    fun delete(id: String) {
        val rest = list().filter { it.id != id }
        if (rest.isEmpty()) return
        save(rest)
        if (id != "default") context.deleteSharedPreferences(prefsName(id))
        else context.getSharedPreferences("brushmaster", Context.MODE_PRIVATE).let { ProgressStore.clearProgress(it) }
        if (activeId == id) activeId = rest.first().id
    }

    // ---------- teacher mode ----------
    var teacherPin: String?
        get() = prefs.getString("pin", null)
        set(v) { prefs.edit().putString("pin", v).apply(); version++ }
}
