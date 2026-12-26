package com.hypy.godseye

import android.content.Context
import org.json.JSONObject

object AliasStore {
    private const val PREFS = "godseye_aliases"
    private const val LEGACY_PREFS = "commitsync_viewer_aliases"

    fun load(context: Context): Map<String, String> {
        val map = readPrefs(context, PREFS)
        if (map.isNotEmpty()) return map
        val legacy = readPrefs(context, LEGACY_PREFS)
        if (legacy.isNotEmpty()) {
            save(context, legacy)
            return legacy
        }
        return emptyMap()
    }

    fun save(context: Context, aliases: Map<String, String>) {
        val o = JSONObject()
        aliases.forEach { (k, v) ->
            if (k.isNotBlank() && v.isNotBlank()) o.put(k, v)
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString("json", o.toString())
            .apply()
    }

    fun set(context: Context, deviceId: String, label: String, nickname: String? = null) {
        val cur = load(context).toMutableMap()
        cur[deviceId] = label
        if (!nickname.isNullOrBlank() && nickname != deviceId) cur[nickname] = label
        save(context, cur)
    }

    private fun readPrefs(context: Context, name: String): Map<String, String> {
        val raw = context.getSharedPreferences(name, Context.MODE_PRIVATE)
            .getString("json", "{}") ?: "{}"
        return runCatching {
            val o = JSONObject(raw)
            buildMap {
                for (k in o.keys()) {
                    val v = o.optString(k).trim()
                    if (v.isNotEmpty()) put(k, v)
                }
            }
        }.getOrDefault(emptyMap())
    }
}
