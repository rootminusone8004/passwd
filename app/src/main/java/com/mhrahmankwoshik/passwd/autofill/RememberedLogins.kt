package com.mhrahmankwoshik.passwd.autofill

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Remembers, per site or app, which entry was used and which of its fields went into which box.
 * Holds no secrets: only the entry name and box signature → field key (e.g. "html#id:login" →
 * "field:username"). Kept in app-private storage, which is never backed up.
 */
class RememberedLogins(context: Context) {

    data class Login(
        /** "web:github.com" or "app:com.twitter.android" (see [AutofillForm.targetKey]). */
        val target: String,
        val entry: String,
        /** Box signature → [FillOption.key]. */
        val mapping: Map<String, String>,
        val usedAt: Long
    )

    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun all(): List<Login> = load().sortedWith(compareBy<Login> { it.target }.thenByDescending { it.usedAt })

    /** The logins remembered for [target], most recently used first. */
    fun forTarget(target: String): List<Login> = load().filter { it.target == target }.sortedByDescending { it.usedAt }

    fun find(target: String, entry: String): Login? = load().firstOrNull { it.target == target && it.entry == entry }

    /**
     * Saves [mapping] for [entry] on [target], merged into what was remembered before, so the
     * email page and the password page of a two-step login add up.
     */
    fun remember(target: String, entry: String, mapping: Map<String, String>) {
        val logins = load().toMutableList()
        val old = logins.firstOrNull { it.target == target && it.entry == entry }
        logins.remove(old)
        logins += Login(target, entry, old?.mapping.orEmpty() + mapping, System.currentTimeMillis())
        save(logins)
    }

    /** Marks a remembered login as just used, so it's offered first next time. */
    fun touch(target: String, entry: String) {
        val logins = load().map { if (it.target == target && it.entry == entry) it.copy(usedAt = System.currentTimeMillis()) else it }
        save(logins)
    }

    fun forget(target: String, entry: String) = save(load().filterNot { it.target == target && it.entry == entry })

    fun clear() = prefs.edit().remove(KEY_LOGINS).apply()

    private fun load(): List<Login> {
        val json = prefs.getString(KEY_LOGINS, null) ?: return emptyList()
        return try {
            val array = JSONArray(json)
            (0 until array.length()).map { i ->
                val o = array.getJSONObject(i)
                val m = o.getJSONObject("mapping")
                Login(
                    target = o.getString("target"),
                    entry = o.getString("entry"),
                    mapping = m.keys().asSequence().associateWith { m.getString(it) },
                    usedAt = o.optLong("usedAt")
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun save(logins: List<Login>) {
        val array = JSONArray()
        logins.forEach { login ->
            array.put(
                JSONObject()
                    .put("target", login.target)
                    .put("entry", login.entry)
                    .put("mapping", JSONObject(login.mapping))
                    .put("usedAt", login.usedAt)
            )
        }
        prefs.edit().putString(KEY_LOGINS, array.toString()).apply()
    }

    companion object {
        private const val PREFS = "passwd_autofill_memory"
        private const val KEY_LOGINS = "logins"

        /** "web:github.com" → "github.com", "app:com.twitter.android" → "com.twitter.android" */
        fun describeTarget(target: String): String = target.substringAfter(':')
    }
}
