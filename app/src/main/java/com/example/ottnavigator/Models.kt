package com.example.ottnavigator

const val USER_AGENT = "OTT Navigator/1.7.0.2 (Linux;Android 10; nbwey2) ExoPlayerLib/2.15.1"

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
    private val urlLine = Regex("""^[A-Za-z][A-Za-z0-9+.\-]*://\S+.*""")

    fun parse(text: String): List<Channel> {
        val out = ArrayList<Channel>()
        var name: String? = null
        var logo: String? = null
        var group = "Uncategorized"
        var extGrp: String? = null

        for (raw in text.lineSequence()) {
            val line = raw.trim().trimStart('\uFEFF')
            when {
                line.startsWith("#EXTINF") -> {
                    val attrs = attr.findAll(line).associate { it.groupValues[1].lowercase() to it.groupValues[2] }
                    logo = attrs["tvg-logo"]?.ifBlank { null }
                    group = attrs["group-title"]?.ifBlank { null } ?: extGrp ?: "Uncategorized"
                    val title = line.substringAfterLast(",", "").trim()
                    name = title.ifBlank { attrs["tvg-name"] ?: "Unknown" }
                }
                line.startsWith("#EXTGRP:") -> extGrp = line.removePrefix("#EXTGRP:").trim().ifBlank { null }
                line.isNotEmpty() && !line.startsWith("#") && urlLine.matches(line) -> {
                    val n = name ?: line.substringBefore('?').trimEnd('/').substringAfterLast('/').ifBlank { line }
                    out += Channel(line, n, line, logo, group)
                    name = null; logo = null; group = "Uncategorized"
                }
            }
        }
        return out
    }
}