package com.example.ottnavigator

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

const val FAVORITES = "★ Favorites"

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val store = Store(app)
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    var playlists by mutableStateOf(store.playlists()); private set
    var active by mutableStateOf<Playlist?>(null); private set
    var channels by mutableStateOf<List<Channel>>(emptyList()); private set
    var loading by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null); private set
    var favorites by mutableStateOf(store.favorites()); private set

    var query by mutableStateOf("")
    var group by mutableStateOf<String?>(null) // null = All, FAVORITES = favorites

    init {
        val a = playlists.firstOrNull { it.url == store.activeUrl } ?: playlists.firstOrNull()
        if (a != null) select(a)
    }

    fun filtered(): List<Channel> {
        val q = query.trim()
        return channels.filter { c ->
            val g = when (group) {
                null -> true
                FAVORITES -> c.id in favorites
                else -> c.group == group
            }
            g && (q.isEmpty() || c.name.contains(q, ignoreCase = true))
        }
    }

    fun select(p: Playlist) {
        active = p
        store.activeUrl = p.url
        group = null
        load(p, refresh = false)
    }

    fun refresh() { active?.let { load(it, refresh = true) } }

    fun addPlaylist(name: String, url: String) {
        val u = url.trim()
        if (u.isEmpty()) return
        val p = Playlist(name.trim().ifEmpty { "Playlist ${playlists.size + 1}" }, u)
        playlists = playlists + p
        store.savePlaylists(playlists)
        select(p)
    }

    fun deletePlaylist(p: Playlist) {
        playlists = playlists - p
        store.savePlaylists(playlists)
        File(getApplication<Application>().cacheDir, cacheName(p)).delete()
        if (active == p) {
            active = null
            channels = emptyList()
            playlists.firstOrNull()?.let { select(it) }
        }
    }

    fun toggleFavorite(id: String) {
        favorites = if (id in favorites) favorites - id else favorites + id
        store.saveFavorites(favorites)
    }

    private fun cacheName(p: Playlist) = "pl_${p.url.hashCode()}.m3u"

    private fun load(p: Playlist, refresh: Boolean) {
        viewModelScope.launch {
            loading = true
            error = null
            try {
                val text = withContext(Dispatchers.IO) { fetch(p, refresh) }
                val parsed = withContext(Dispatchers.Default) { M3uParser.parse(text) }
                if (active == p) {
                    channels = parsed
                    if (parsed.isEmpty()) error = "No channels found in this playlist"
                }
            } catch (e: Exception) {
                error = e.message ?: "Failed to load playlist"
                channels = emptyList()
            } finally {
                loading = false
            }
        }
    }

    private fun fetch(p: Playlist, refresh: Boolean): String {
        val cache = File(getApplication<Application>().cacheDir, cacheName(p))
        if (!refresh && cache.exists()) return cache.readText()
        try {
            val req = Request.Builder().url(p.url).header("User-Agent", "Mozilla/5.0").build()
            client.newCall(req).execute().use { r ->
                if (!r.isSuccessful) error("HTTP ${r.code}")
                val body = r.body?.string() ?: error("Empty response")
                cache.writeText(body)
                return body
            }
        } catch (e: Exception) {
            if (cache.exists()) return cache.readText() // offline fallback
            throw e
        }
    }
}
