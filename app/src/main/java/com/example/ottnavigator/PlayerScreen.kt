package com.example.ottnavigator

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class Store(ctx: Context) {
    private val p = ctx.getSharedPreferences("ott", Context.MODE_PRIVATE)

    fun playlists(): List<Playlist> {
        val arr = JSONArray(p.getString("playlists", "[]") ?: "[]")
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Playlist(o.getString("name"), o.getString("url"))
        }
    }

    fun savePlaylists(list: List<Playlist>) {
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("name", it.name).put("url", it.url)) }
        p.edit().putString("playlists", arr.toString()).apply()
    }

    var activeUrl: String?
        get() = p.getString("active", null)
        set(v) { p.edit().putString("active", v).apply() }

    fun favorites(): Set<String> = (p.getStringSet("favs", emptySet()) ?: emptySet()).toSet()

    fun saveFavorites(s: Set<String>) {
        p.edit().putStringSet("favs", s).apply()
    }
}
