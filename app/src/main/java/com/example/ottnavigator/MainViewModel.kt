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
                val parsed = withContext(Dispatchers.IO) { loadChannels(p, refresh) }
                if (active == p) channels = parsed
            } catch (e: Exception) {
                error = e.message ?: "Failed to load playlist"
                channels = emptyList()
            } finally {
                loading = false
            }
        }
    }

    private fun loadChannels(p: Playlist, refresh: Boolean): List<Channel> {
        val cache = File(getApplication<Application>().cacheDir, cacheName(p))
        if (!refresh && cache.exists()) {
            val cached = M3uParser.parse(cache.readText())
            if (cached.isNotEmpty()) return cached
        }
        val req = Request.Builder()
            .url(p.url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "*/*")
            .build()
        return try {
            client.newCall(req).execute().use { r ->
                if (!r.isSuccessful) throw IllegalStateException("HTTP ${r.code}")
                val body = r.body?.string().orEmpty()
                val parsed = M3uParser.parse(body)
                if (parsed.isEmpty()) {
                    val snippet = body.trim().take(200).ifEmpty { "(empty response)" }
                    throw IllegalStateException("No channels found. Server returned:\n$snippet")
                }
                cache.writeText(body)
                parsed
            }
        } catch (e: Exception) {
            val fallback = if (cache.exists()) M3uParser.parse(cache.readText()) else emptyList()
            if (fallback.isNotEmpty()) fallback else throw e
        }
    }
}