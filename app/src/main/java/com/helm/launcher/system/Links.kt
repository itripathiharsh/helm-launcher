package com.helm.launcher.system

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.helm.launcher.map.Http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** Songs, albums and playlists that another app shares with Dashscape. Only Spotify hands out links that can be played from outside. */
object Links {
    private val SAFE = Regex("spotify:(track|playlist|album|artist):[A-Za-z0-9]{10,40}")
    private val WEB = Regex("""https?://open\.spotify\.com/(?:intl-[a-z-]+/)?(track|playlist|album|artist)/([A-Za-z0-9]{10,40})""")

    /** A link is opened later without a question, so nothing but a plain Spotify one gets through. */
    fun isSafe(uri: String) = SAFE.matches(uri)

    /** The Spotify address in a shared text, or null. */
    fun read(text: String): String? = WEB.find(text)?.let { "spotify:${it.groupValues[1]}:${it.groupValues[2]}" } ?: SAFE.find(text)?.value

    /** Name and cover from Spotify's public page about the link. Nothing but the link is sent. */
    suspend fun look(uri: String): Pair<String, Bitmap?>? = withContext(Dispatchers.IO) {
        val (_, kind, id) = uri.split(':')
        runCatching {
            val o = JSONObject(Http.get("https://open.spotify.com/oembed?url=" + Uri.encode("https://open.spotify.com/$kind/$id"))!!.decodeToString())
            val art = o.optString("thumbnail_url").takeIf { it.startsWith("https://") }?.let { u -> Http.get(u)?.let { BitmapFactory.decodeByteArray(it, 0, it.size) } }
            o.getString("title").trim().take(80) to art
        }.getOrNull()
    }
}
