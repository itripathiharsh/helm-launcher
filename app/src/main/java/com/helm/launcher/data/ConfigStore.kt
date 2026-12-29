package com.helm.launcher.data

import android.content.Context
import android.util.Log
import com.helm.launcher.system.Links
import com.helm.launcher.system.Song
import com.helm.launcher.theme.Themes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/**
 * Holds the user's setup. Losing it after a reboot is one of the most common complaints about car
 * launchers, so every write is atomic and the previous good file is kept as a second copy.
 */
class ConfigStore(context: Context, scope: CoroutineScope) {
    private val file = File(context.filesDir, "helm.json")
    private val spare = File(context.filesDir, "helm.previous.json")

    private val state = MutableStateFlow(load())
    val config: StateFlow<HelmConfig> = state.asStateFlow()

    private val undoStack = ArrayDeque<Map<FormFactor, List<Page>>>()
    private val undoDepth = MutableStateFlow(0)
    val canUndo: StateFlow<Int> = undoDepth.asStateFlow()

    init {
        @OptIn(FlowPreview::class)
        state.drop(1).debounce(400).onEach { flush() }.launchIn(CoroutineScope(scope.coroutineContext + Dispatchers.IO))
    }

    fun update(change: (HelmConfig) -> HelmConfig) = state.update(change)

    fun pages(form: FormFactor): List<Page> = state.value.pagesFor(form)

    /** Layout edits go through here so each one can be undone. */
    fun updatePages(form: FormFactor, change: (List<Page>) -> List<Page>) {
        val before = state.value
        val current = before.pagesFor(form)
        val next = change(current)
        if (next == current) return
        undoStack.addLast(before.layouts)
        if (undoStack.size > 30) undoStack.removeFirst()
        undoDepth.value = undoStack.size
        state.update { it.copy(layouts = it.layouts + (form to next)) }
    }

    fun undo() {
        val last = undoStack.removeLastOrNull() ?: return
        undoDepth.value = undoStack.size
        state.update { it.copy(layouts = last) }
    }

    fun clearUndo() {
        undoStack.clear()
        undoDepth.value = 0
    }

    /** Writes immediately; called when the launcher leaves the screen, as ignition-off gives no warning. */
    @Synchronized
    fun flush() {
        // Read inside the lock: a slow background save must never put an older setup over a newer one.
        val bytes = json.encodeToString(HelmConfig.serializer(), state.value).toByteArray()
        runCatching {
            val old = if (file.exists()) file.readBytes() else null
            if (old != null && old.contentEquals(bytes)) return
            if (old != null && decode(String(old)) != null) spare.replaceWith(old)
            file.replaceWith(bytes)
        }.onFailure { Log.w("Dashscape", "Could not save settings", it) }
    }

    /** One file with everything. Older versions of Dashscape skip the songs and still read the rest. */
    fun export(songs: List<Song> = emptyList(), trips: List<Drive> = emptyList()): String = backup(state.value, songs, trips)

    fun import(text: String): Boolean {
        val parsed = decode(text) ?: return false
        clearUndo()
        state.value = parsed
        return true
    }

    private fun load(): HelmConfig =
        sequenceOf(file, file.next, spare).firstNotNullOfOrNull { f -> runCatching { decode(f.readText()) }.getOrNull() } ?: HelmConfig()

    private val File.next get() = File("$path.new")

    /** Written beside the old file, forced onto the storage chip, then swapped in: a power cut leaves one good file or the other. */
    private fun File.replaceWith(bytes: ByteArray) {
        FileOutputStream(next).use { it.write(bytes); it.fd.sync() }
        if (next.renameTo(this)) return
        // A few file systems refuse to rename over an existing file.
        delete()
        if (!next.renameTo(this)) throw IOException("Could not replace $name")
    }

    companion object {
        private val json = Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
            encodeDefaults = true
            prettyPrint = true
        }

        private const val SONGS = "songs"
        private val songList = ListSerializer(Song.serializer())
        private const val TRIPS = "trips"
        private val tripList = ListSerializer(Drive.serializer())

        fun backup(config: HelmConfig, songs: List<Song>, trips: List<Drive> = emptyList()): String {
            val all = json.encodeToJsonElement(HelmConfig.serializer(), config).jsonObject +
                (SONGS to json.encodeToJsonElement(songList, songs)) + (TRIPS to json.encodeToJsonElement(tripList, trips))
            return json.encodeToString(JsonObject.serializer(), JsonObject(all))
        }

        /** Null when the file has no list of songs, as in backups made before 2.1. */
        fun songsIn(text: String): List<Song>? = runCatching {
            json.parseToJsonElement(text).jsonObject[SONGS]?.let { json.decodeFromJsonElement(songList, it) }
                ?.filter { it.pkg.isNotBlank() && it.title.isNotBlank() }
                // The link is opened later, so a file from someone else must not be able to put anything but a song link there.
                ?.map { s -> s.copy(plays = s.plays.coerceIn(1, 100_000), uri = s.uri?.takeIf(Links::isSafe)) }
        }.getOrNull()

        /** Null when the file has no trips, as in backups made before 2.2. */
        fun tripsIn(text: String): List<Drive>? = runCatching {
            json.parseToJsonElement(text).jsonObject[TRIPS]?.let { json.decodeFromJsonElement(tripList, it) }?.filter { it.end >= it.start && it.meters >= 0 }
        }.getOrNull()

        fun decode(text: String): HelmConfig? =
            runCatching { json.decodeFromString(HelmConfig.serializer(), text) }.getOrNull()?.let { c ->
                c.copy(
                    version = 2,
                    nightTheme = Themes.current(c.nightTheme),
                    dayTheme = Themes.current(c.dayTheme),
                    uiScale = c.uiScale.coerceIn(0.6f, 1.6f),
                    speedVolume = c.speedVolume.coerceIn(0, 3),
                    breakAfter = if (c.breakAfter <= 0) 0 else c.breakAfter.coerceIn(30, 360),
                    driver = if (c.driver in c.drivers.indices) c.driver else 0,
                    layouts = c.layouts.mapValues { (form, pages) -> pages.map { GridEngine.sanitise(it, form) }.ifEmpty { listOf(Page()) } },
                    tweaks = c.tweaks.copy(
                        cornerScale = c.tweaks.cornerScale.coerceIn(0f, 2f),
                        textScale = c.tweaks.textScale.coerceIn(0.6f, 1.4f),
                        iconScale = c.tweaks.iconScale.coerceIn(0.6f, 1.4f),
                        tileOpacity = c.tweaks.tileOpacity.coerceIn(0.3f, 1f),
                        wallpaperDim = c.tweaks.wallpaperDim.coerceIn(0f, 0.9f),
                    ),
                )
            }
    }
}

fun HelmConfig.pagesFor(form: FormFactor): List<Page> =
    layouts[form]?.takeIf { it.isNotEmpty() } ?: LayoutPreset.Cockpit.pages(form, driverSide)
