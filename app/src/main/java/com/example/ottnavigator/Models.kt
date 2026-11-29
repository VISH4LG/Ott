package com.example.ottnavigator

data class Playlist(val name: String, val url: String)

data class Channel(
    val id: String,
    val name: String,
    val url: String,
    val logo: String?,
    val group: String
)

object M3uParser {
    private val attr = Regex("""([\w-]+)="([^"]*)"""")

    fun parse(text: String): List<Channel> {
        val out = ArrayList<Channel>()
        var name: String? = null
        var logo: String? = null
        var group = "Uncategorized"
        var extGrp: String? = null

        for (raw in text.lineSequence()) {
            val line = raw.trim()
            when {
                line.startsWith("#EXTINF") -> {
                    val attrs = attr.findAll(line).associate { it.groupValues[1].lowercase() to it.groupValues[2] }
                    logo = attrs["tvg-logo"]?.ifBlank { null }
                    group = attrs["group-title"]?.ifBlank { null } ?: extGrp ?: "Uncategorized"
                    val title = line.substringAfterLast(",", "").trim()
                    name = title.ifBlank { attrs["tvg-name"] ?: "Unknown" }
                }
                line.startsWith("#EXTGRP:") -> extGrp = line.removePrefix("#EXTGRP:").trim().ifBlank { null }
                line.isNotEmpty() && !line.startsWith("#") -> {
                    val n = name
                    if (n != null) {
                        out += Channel(line, n, line, logo, group)
                    }
                    name = null; logo = null; group = "Uncategorized"
                }
            }
        }
        return out
    }
}
