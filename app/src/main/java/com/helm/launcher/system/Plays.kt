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
data class Song(val pkg: String, val title: String, val artist: String = "", val uri: String? = null, val plays: Int = 0, val lastAt: Long = 0L,
    /** Kept in front by the driver, however often it is played. */
    val pinned: Boolean = false, val driver: Int = 0) {
    /** By name, because one song often has several ids: single, album, film soundtrack. */
    val key: String get() = "$pkg|${title.lowercase()}|${artist.lowercase()}"

    /** The name alone, without the film or album some labels add to it. */
    val shortTitle: String get() = title.replace(TAIL, "").ifBlank { title }

    /** A playlist or album: many songs behind one button. */
    val isList: Boolean get() = uri != null && !uri.startsWith("spotify:track:")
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
class Plays(context: Context, private val scope: CoroutineScope, private var driver: Int = 0) {
    private val file = File(context.filesDir, "plays.json")
    private val covers = File(context.filesDir, "covers")
    private val json = Json { ignoreUnknownKeys = true }
    private val list = ListSerializer(Song.serializer())
    private val writing = Mutex()
    private val shown = LruCache<String, ImageBitmap>(TOP * 2)

    /** Of every driver, so changing seats needs no second file. */
    @Volatile private var all: List<Song> = runCatching { json.decodeFromString(list, file.readText()) }.getOrDefault(emptyList())
    private val _songs = MutableStateFlow(all.filter { it.driver == driver })
    /** Pinned ones first, then the most played. Only those of the driver at the wheel. */
    val songs: StateFlow<List<Song>> = _songs.asStateFlow()

    /** For the backup. */
    val everyone: List<Song> get() = all

    private val lastFile = File(context.filesDir, "last.json")
    private fun lastCover(driver: Int) = File(lastFile.parentFile, "last-$driver.jpg")
    /** What each driver heard last, so it can be offered again after the car was off. */
    @Volatile private var lasts: List<Song> = runCatching { json.decodeFromString(list, lastFile.readText()) }.getOrDefault(emptyList())

    /** The song this driver heard last. Before anything was noted here, the list of played songs knows it. */
    val last: Song? get() = lasts.firstOrNull { it.driver == driver } ?: _songs.value.filter { it.plays > 0 && !it.isList }.maxByOrNull(Song::lastAt)

    /** Noted as soon as a song is on: a car is often switched off long before the song ends. */
    fun remember(song: Song, art: ImageBitmap?) {
        val mine = song.copy(driver = driver)
        val same = lasts.firstOrNull { it.driver == driver }?.key == mine.key
        if (same && art == null) return
        if (!same) lasts = lasts.filter { it.driver != driver } + mine
        val picture = lastCover(driver)
        scope.launch(Dispatchers.IO) {
            writing.withLock {
                runCatching {
                    if (!same) { picture.delete(); swap(lastFile, json.encodeToString(list, lasts).toByteArray()) }
                    if (art != null) FileOutputStream(picture).use { art.asAndroidBitmap().compress(Bitmap.CompressFormat.JPEG, 88, it) }
                }.onFailure { Log.w("Dashscape", "Could not note the last song", it) }
            }
        }
    }

    /** The cover in full size when it is still the last song's, or the small one from the list. */
    suspend fun lastArt(song: Song): Bitmap? = withContext(Dispatchers.IO) {
        val big = if (lasts.any { it.driver == driver && it.key == song.key }) lastCover(driver) else null
        runCatching { big?.takeIf(File::exists)?.let { BitmapFactory.decodeFile(it.path) } ?: BitmapFactory.decodeFile(coverOf(song).path) }.getOrNull()
    }

    private fun swap(to: File, bytes: ByteArray) {
        val next = File("${to.path}.new")
        FileOutputStream(next).use { it.write(bytes); it.fd.sync() }
        if (!next.renameTo(to)) { to.delete(); next.renameTo(to) }
    }

    fun use(driver: Int) { if (driver != this.driver) { this.driver = driver; show(all) } }

    private fun show(next: List<Song>) { all = next; _songs.value = next.filter { it.driver == driver } }

    /** Changes this driver's list and leaves the others' alone. */
    private fun mine(next: List<Song>) { show(all.filter { it.driver != driver } + next); save() }

    fun count(song: Song, art: ImageBitmap?, at: Long = System.currentTimeMillis()) {
        mine(add(_songs.value, song.copy(driver = driver), at))
        if (art != null) keepCover(song) { art.asAndroidBitmap() }
    }

    fun pin(song: Song, on: Boolean, art: Bitmap? = null) {
        val next = (_songs.value.firstOrNull { it.key == song.key } ?: song.copy(driver = driver, lastAt = System.currentTimeMillis())).copy(pinned = on)
        // Unpinned and never played, it has no reason to stay.
        mine((_songs.value.filter { it.key != song.key } + listOfNotNull(next.takeIf { on || it.plays > 0 })).sortedWith(order))
        if (art != null) keepCover(song) { art }
    }

    private fun keepCover(song: Song, art: () -> Bitmap) = scope.launch(Dispatchers.IO) {
        runCatching {
            covers.mkdirs()
            val f = coverOf(song)
            if (!f.exists()) FileOutputStream(f).use { art().fitWithin(240).compress(Bitmap.CompressFormat.JPEG, 85, it) }
        }
    }

    fun forget(song: Song) {
        shown.remove(song.key)
        mine(_songs.value.filter { it.key != song.key })
    }

    /** Takes a driver's songs out and closes the gap in the numbering. */
    fun removeDriver(gone: Int) {
        show(all.filter { it.driver != gone }.map { if (it.driver > gone) it.copy(driver = it.driver - 1) else it })
        // The covers are named after the seat, so with the seats renumbered these start afresh.
        lasts = emptyList()
        scope.launch(Dispatchers.IO) { writing.withLock { lastFile.delete(); lastFile.parentFile?.listFiles { f -> f.name.startsWith("last-") }?.forEach(File::delete) } }
        save()
    }

    /** From a backup: takes the place of the list on this unit. */
    fun replace(songs: List<Song>) {
        show(songs.groupBy { it.driver }.values.flatMap { it.sortedWith(order).take(KEEP) })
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
                    val now = all
                    swap(file, json.encodeToString(list, now).toByteArray())
                    val keep = now.mapTo(HashSet()) { coverOf(it).name }
                    covers.listFiles()?.forEach { if (it.name !in keep) it.delete() }
                }.onFailure { Log.w("Dashscape", "Could not save the played songs", it) }
            }
        }
    }

    companion object {
        /** How many are offered. */
        const val TOP = 20
        private const val KEEP = 200

        fun add(all: List<Song>, song: Song, at: Long): List<Song> {
            // A song pinned from its link has no singer yet, so it is known by that link.
            val old = all.firstOrNull { it.key == song.key } ?: song.uri?.let { u -> all.firstOrNull { it.uri == u } }
            val new = song.copy(pinned = old?.pinned == true, uri = song.uri ?: old?.uri, plays = (old?.plays ?: 0) + 1, lastAt = at)
            return (all.filter { it.key != song.key && it.key != old?.key } + new).sortedWith(order).take(KEEP)
        }

        private val order = compareByDescending(Song::pinned).thenByDescending(Song::plays).thenByDescending(Song::lastAt)
    }
}
