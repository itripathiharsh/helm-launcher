package com.helm.launcher.system

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import android.util.LruCache
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream

/** A song the driver has listened to. [uri] is the player's own link to it, when the player shares one. */
@Immutable
@Serializable
data class Song(val pkg: String, val title: String, val artist: String = "", val uri: String? = null, val plays: Int = 0, val lastAt: Long = 0L) {
    /** By name, because one song often has several ids: single, album, film soundtrack. */
    val key: String get() = "$pkg|${title.lowercase()}|${artist.lowercase()}"

    /** The name alone, without the film or album some labels add to it. */
    val shortTitle: String get() = title.replace(TAIL, "").ifBlank { title }
}

private val TAIL = Regex("""\s*[-(\[]\s*\(?From\s.*""", RegexOption.IGNORE_CASE)

/** Decides when a song counts as listened to: half a minute really heard, so skipping past one doesn't count. */
class PlayClock {
    private var key: String? = null
    private var heard = 0L
    private var since = 0L
    private var position = 0L
    private var need = NEED
    private var counted = false

    /** True exactly once per listen. All times in milliseconds. */
    fun update(key: String?, playing: Boolean, position: Long, duration: Long, now: Long): Boolean {
        val run = if (since > 0) now - since else 0L
        // Back at the start after most of the song has gone by: it is on repeat, and that is another listen.
        val again = counted && position < 5_000 && this.position + run > maxOf(duration / 2, NEED)
        if (key != this.key || again) { this.key = key; heard = 0; counted = false } else heard += run
        since = if (playing && key != null) now else 0L
        this.position = position
        need = if (duration > 0) minOf(NEED, duration / 2) else NEED
        if (counted || key == null || heard < need) return false
        counted = true
        return true
    }

    /** How long until the song on now would count, or null when it is paused or already counted. */
    fun wait(): Long? = if (since > 0 && !counted) (need - heard).coerceAtLeast(0) else null

    private companion object { const val NEED = 30_000L }
}

/** The songs played most in this car. Kept on the unit only, and never sent anywhere. */
class Plays(context: Context, private val scope: CoroutineScope) {
    private val file = File(context.filesDir, "plays.json")
    private val covers = File(context.filesDir, "covers")
    private val json = Json { ignoreUnknownKeys = true }
    private val list = ListSerializer(Song.serializer())
    private val writing = Mutex()
    private val shown = LruCache<String, ImageBitmap>(TOP * 2)

    private val _songs = MutableStateFlow(runCatching { json.decodeFromString(list, file.readText()) }.getOrDefault(emptyList()))
    /** Most played first. */
    val songs: StateFlow<List<Song>> = _songs.asStateFlow()

    fun count(song: Song, art: ImageBitmap?, at: Long = System.currentTimeMillis()) {
        _songs.value = add(_songs.value, song, at)
        save()
        if (art != null) scope.launch(Dispatchers.IO) {
            runCatching {
                covers.mkdirs()
                val f = coverOf(song)
                if (!f.exists()) FileOutputStream(f).use { art.asAndroidBitmap().fitWithin(240).compress(Bitmap.CompressFormat.JPEG, 85, it) }
            }
        }
    }

    fun forget(song: Song) {
        _songs.value = _songs.value.filter { it.key != song.key }
        shown.remove(song.key)
        save()
    }

    /** From a backup: takes the place of the list on this unit. */
    fun replace(songs: List<Song>) {
        _songs.value = songs.sortedWith(order).take(KEEP)
        save()
    }

    suspend fun cover(song: Song): ImageBitmap? = shown.get(song.key) ?: withContext(Dispatchers.IO) {
        runCatching { BitmapFactory.decodeFile(coverOf(song).path)?.asImageBitmap() }.getOrNull()
    }?.also { shown.put(song.key, it) }

    private fun coverOf(song: Song) = File(covers, java.util.UUID.nameUUIDFromBytes(song.key.toByteArray()).toString() + ".jpg")

    private fun save() {
        scope.launch(Dispatchers.IO) {
            writing.withLock {
                runCatching {
                    // Read inside the lock, so a slow save never puts an older list over a newer one.
                    val now = _songs.value
                    val next = File("${file.path}.new")
                    FileOutputStream(next).use { it.write(json.encodeToString(list, now).toByteArray()); it.fd.sync() }
                    if (!next.renameTo(file)) { file.delete(); next.renameTo(file) }
                    val keep = now.mapTo(HashSet()) { coverOf(it).name }
                    covers.listFiles()?.forEach { if (it.name !in keep) it.delete() }
                }.onFailure { Log.w("Helm", "Could not save the played songs", it) }
            }
        }
    }

    companion object {
        /** How many are offered. */
        const val TOP = 20
        private const val KEEP = 200

        fun add(all: List<Song>, song: Song, at: Long): List<Song> {
            val old = all.firstOrNull { it.key == song.key }
            val new = song.copy(uri = song.uri ?: old?.uri, plays = (old?.plays ?: 0) + 1, lastAt = at)
            return (all.filter { it.key != song.key } + new).sortedWith(order).take(KEEP)
        }

        private val order = compareByDescending(Song::plays).thenByDescending(Song::lastAt)
    }
}
