package com.helm.launcher.system

import android.app.ActivityManager
import android.app.Notification
import android.app.PendingIntent
import android.app.SearchManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.browse.MediaBrowser
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.MediaStore
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.view.KeyEvent
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.core.graphics.scale
import com.helm.launcher.BuildConfig
import com.helm.launcher.Curtain
import com.helm.launcher.Handover
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.collectLatest
import androidx.core.content.edit
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Immutable
data class NowPlaying(
    val connected: Boolean = false,
    val pkg: String? = null,
    val title: String = "",
    val artist: String = "",
    val art: ImageBitmap? = null,
    val playing: Boolean = false,
    val durationMs: Long = 0L,
    val positionMs: Long = 0L,
    /** [SystemClock.elapsedRealtime] when [positionMs] was measured. */
    val positionAt: Long = 0L,
    val rate: Float = 1f,
    /** The strongest colour in the album art, so the player can be lit by it. */
    val tint: Color? = null,
    /** A tiny, already blurred copy of the art; stretched over the screen it becomes soft light. */
    val glow: ImageBitmap? = null,
    val queue: List<Track> = emptyList(),
    /** Extra buttons the player offers, such as like or shuffle. */
    val extras: List<Extra> = emptyList(),
    /** Every app that has something to play, the one in charge first. */
    val sources: List<String> = emptyList(),
    /** Nothing is on yet: this is the song from the last drive, ready to go on. */
    val resting: Boolean = false,
) {
    @Immutable data class Track(val id: Long, val title: String, val artist: String, val current: Boolean)
    @Immutable data class Extra(val id: String, val label: String, val icon: ImageBitmap?)

    fun position(now: Long): Long = (if (playing) positionMs + ((now - positionAt) * rate).toLong() else positionMs).coerceIn(0L, durationMs.coerceAtLeast(0L))

    val hasTrack: Boolean get() = title.isNotBlank() || artist.isNotBlank()
    fun progress(now: Long): Float {
        if (durationMs <= 0L) return 0f
        val p = if (playing) positionMs + ((now - positionAt) * rate).toLong() else positionMs
        return (p.toFloat() / durationMs).coerceIn(0f, 1f)
    }
}

/** Some players report where they are several times a second. As long as that is where the song would be anyway, nothing is new. */
internal const val DRIFT = 1_200L

/** This song as it was already shown [before], if only its place in the song was measured again. */
internal fun NowPlaying.steady(before: NowPlaying): NowPlaying {
    if (pkg != before.pkg || title != before.title || artist != before.artist || playing != before.playing || rate != before.rate || durationMs != before.durationMs) return this
    if (kotlin.math.abs(position(positionAt) - before.position(positionAt)) > DRIFT) return this
    return copy(positionMs = before.positionMs, positionAt = before.positionAt)
}

/** Whether a player that said [last] is simply playing on. */
internal fun PlaybackState.goesOn(last: PlaybackState?): Boolean {
    if (last == null || state != PlaybackState.STATE_PLAYING || last.state != state || playbackSpeed != last.playbackSpeed || activeQueueItemId != last.activeQueueItemId) return false
    if (lastPositionUpdateTime <= 0 || last.lastPositionUpdateTime <= 0) return false
    val due = last.position + ((lastPositionUpdateTime - last.lastPositionUpdateTime) * playbackSpeed).toLong()
    fun PlaybackState.buttons() = customActions.map { Triple(it.action, it.name?.toString(), it.icon) }
    return kotlin.math.abs(position - due) <= DRIFT && buttons() == last.buttons()
}

/** The same for two copies of one cover: a player's cover arrives as a new picture each time it is asked for. */
internal fun Bitmap.look(): Any = runCatching {
    var sum = 17
    for (y in 0 until 12) for (x in 0 until 12) sum = sum * 31 + getPixel((x * 2 + 1) * width / 24, (y * 2 + 1) * height / 24)
    Triple(width, height, sum)
}.getOrElse { generationId }

/** Follows whichever app is really playing, instead of a fixed list of supported players. */
class MediaRepo(private val context: Context, private val scope: CoroutineScope, private val plays: Plays, private val away: () -> Boolean = { false }, private val goBack: () -> Unit = {}, private val chosen: () -> String?) {
    /** How far the last song had got, for when the player has forgotten it. */
    private val spot = context.getSharedPreferences("spot", Context.MODE_PRIVATE)

    private fun note() {
        val n = _now.value
        val song = active?.takeIf { !n.resting }?.let(::songOn) ?: return
        spot.edit { putString("song", song.key); putLong("at", n.position(SystemClock.elapsedRealtime())) }
    }

    /** The player was asked for the song and began it anew: on to where the driver left it. */
    private fun goOn(song: Song) {
        val at = spot.getLong("at", 0L)
        if (spot.getString("song", null) == song.key && isOn(song) && at > 10_000 && at < _now.value.durationMs - 10_000) active?.transportControls?.seekTo(at)
    }

    private val sessions = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val component = ComponentName(context, HelmListener::class.java)
    private val main = Handler(Looper.getMainLooper())

    private val _now = MutableStateFlow(NowPlaying())
    val now: StateFlow<NowPlaying> = _now.asStateFlow()

    private var controllers: List<MediaController> = emptyList()
    private var active: MediaController? = null
    private var artJob: Job? = null
    private var artKey: Any? = null
    private var listening = false

    /** What the player on screen last said that was shown. */
    private var told: PlaybackState? = null

    private inner class Ear(private val of: MediaController) : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) {
            if (state != null && _now.value.playing && !_now.value.resting && of.sessionToken == active?.sessionToken && state.goesOn(told)) return
            choose()
        }
        override fun onMetadataChanged(metadata: MediaMetadata?) = choose()
        override fun onQueueChanged(queue: MutableList<android.media.session.MediaSession.QueueItem>?) = choose()
        override fun onSessionDestroyed() = refresh()
    }
    private var ears = emptyList<Pair<MediaController, Ear>>()
    private val sessionsChanged = MediaSessionManager.OnActiveSessionsChangedListener { attach(it.orEmpty()) }

    fun hasAccess(): Boolean =
        Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners").orEmpty()
            .split(':').any { ComponentName.unflattenFromString(it)?.packageName == context.packageName }

    fun refresh() {
        if (!hasAccess()) {
            artJob?.cancel(); artKey = null
            // The light Dashscape can never get it, so it doesn't ask.
            _now.value = NowPlaying(connected = BuildConfig.LIGHT)
            return
        }
        runCatching {
            if (!listening) {
                sessions.addOnActiveSessionsChangedListener(sessionsChanged, component, main)
                listening = true
            }
            attach(sessions.getActiveSessions(component))
            wake()
        }.onFailure { listening = false }
    }

    private var browser: MediaBrowser? = null
    /** The app [browser] is starting. The browser itself only tells its name once connected, and throws before that. */
    private var waking: String? = null
    private var woken: MediaController? = null
    private var wokenAt = 0L

    /**
     * Starting the music app from cold is most of the wait for the first song. So the one that was used last is started
     * quietly in the background, before anyone asks for a song. It plays nothing by itself.
     */
    private fun wake() {
        val pkg = plays.last?.pkg ?: return
        val now = SystemClock.elapsedRealtime()
        if (_now.value.playing || controllers.any { it.packageName == pkg } || wokenAt != 0L && now - wokenAt < 300_000 || (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).isLowRamDevice) return
        wokenAt = now
        scope.launch {
            delay(1_500) // Dashscape's own screen comes first
            val service = runCatching { context.packageManager.queryIntentServices(Intent("android.media.browse.MediaBrowserService").setPackage(pkg), 0).firstOrNull()?.serviceInfo }.getOrNull() ?: return@launch
            rest()
            runCatching {
                waking = pkg
                browser = MediaBrowser(context, ComponentName(service.packageName, service.name), object : MediaBrowser.ConnectionCallback() {
                    // Many players turn Dashscape away here. By then they are running, which is what this is for.
                    override fun onConnected() { woken = runCatching { MediaController(context, browser!!.sessionToken) }.getOrNull() }
                    override fun onConnectionFailed() = rest()
                    override fun onConnectionSuspended() { woken = null }
                }, null).also { it.connect() }
            }
        }
    }

    private fun rest() { runCatching { browser?.disconnect() }; browser = null; waking = null; woken = null }

    private fun sessionOf(pkg: String) = controllers.firstOrNull { it.packageName == pkg } ?: woken?.takeIf { it.packageName == pkg }

    private fun attach(list: List<MediaController>) {
        ears.forEach { (c, ear) -> c.unregisterCallback(ear) }
        controllers = list
        ears = list.map { it to Ear(it) }.onEach { (c, ear) -> c.registerCallback(ear, main) }
        if (list.any { it.packageName == waking }) rest()
        choose()
    }

    private fun choose() {
        // The system lists sessions most-recent first, so ties go to what was used last.
        val next = controllers.firstOrNull { it.playbackState.isPlaying() }
            ?: active?.let { a -> controllers.firstOrNull { it.sessionToken == a.sessionToken } }
            ?: controllers.firstOrNull { it.metadata != null }
            ?: controllers.firstOrNull()
        active = next
        publish(next)
    }

    /** Hands control to another player the driver picked, pausing the one that was on. */
    fun use(pkg: String): Boolean {
        val next = controllers.firstOrNull { it.packageName == pkg } ?: return false
        if (next.sessionToken != active?.sessionToken && active?.playbackState.isPlaying()) active?.transportControls?.pause()
        active = next
        next.transportControls.play()
        publish(next)
        return true
    }

    fun playItem(id: Long) { active?.transportControls?.skipToQueueItem(id) }

    fun extra(id: String) {
        val c = active ?: return
        val a = c.playbackState?.customActions?.firstOrNull { it.action == id } ?: return
        c.transportControls.sendCustomAction(a, a.extras)
    }

    private val extraIcons = HashMap<String, ImageBitmap?>()

    private fun extrasOf(c: MediaController) = c.playbackState?.customActions.orEmpty().take(4).map { a ->
        val icon = extraIcons.getOrPut("${c.packageName}/${a.icon}") {
            runCatching {
                val res = context.packageManager.getResourcesForApplication(c.packageName)
                androidx.core.content.res.ResourcesCompat.getDrawable(res, a.icon, null)?.toBitmap(96, 96)?.asImageBitmap()
            }.getOrNull()
        }
        NowPlaying.Extra(a.action, a.name?.toString().orEmpty(), icon)
    }

    /** Nothing on: the last song waits in the player, so one tap on play is enough after starting the car. */
    private fun offerLast() {
        listen(null)
        val song = plays.last
        if (song == null) {
            artJob?.cancel(); artKey = null
            _now.value = NowPlaying(connected = true)
            return
        }
        val sources = (listOf(song.pkg) + controllers.map { it.packageName }).distinct()
        if (artKey == song) { _now.value = _now.value.copy(sources = sources); return }
        artKey = song
        artJob?.cancel()
        _now.value = NowPlaying(connected = true, pkg = song.pkg, title = song.title, artist = song.artist, sources = sources, resting = true)
        artJob = scope.launch { plays.lastArt(song)?.let { dress(it, song) } }
    }

    /** Puts a cover, its colour and its glow on the player, unless another song has come on meanwhile. */
    private suspend fun dress(bitmap: Bitmap, key: Any) {
        val done = withContext(Dispatchers.Default) { runCatching { val a = bitmap.fitWithin(640); Triple(a.asImageBitmap(), ArtLight.tint(a), ArtLight.glow(a).asImageBitmap()) }.getOrNull() } ?: return
        if (artKey == key) _now.value = _now.value.copy(art = done.first, tint = done.second, glow = done.third)
    }

    private fun publish(c: MediaController?) {
        val m = c?.metadata
        val s = c?.playbackState
        val title = m?.text(MediaMetadata.METADATA_KEY_DISPLAY_TITLE, MediaMetadata.METADATA_KEY_TITLE).orEmpty()
        val artist = m?.text(MediaMetadata.METADATA_KEY_ARTIST, MediaMetadata.METADATA_KEY_ALBUM_ARTIST, MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE, MediaMetadata.METADATA_KEY_ALBUM).orEmpty()
        // Bluetooth and radio on a head unit are often listed all the time with nothing to show.
        if (c == null || title.isEmpty() && artist.isEmpty() && !s.isPlaying()) return offerLast()
        val bitmap = m?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: m?.getBitmap(MediaMetadata.METADATA_KEY_ART) ?: m?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        val key = listOf(c.packageName, title, artist, bitmap?.look())
        told = s
        val sameArt = key == artKey
        // Players often send the same cover twice. The one on screen stays until the new copy is ready, or it would blink.
        val keep = sameArt || _now.value.let { it.pkg == c.packageName && it.title == title && it.artist == artist }
        _now.value = NowPlaying(
            connected = true,
            pkg = c.packageName,
            title = title,
            artist = artist,
            art = if (keep) _now.value.art else null,
            tint = if (keep) _now.value.tint else null,
            glow = if (keep) _now.value.glow else null,
            queue = upNext(c),
            extras = extrasOf(c),
            sources = (listOf(c.packageName) + controllers.map { it.packageName }).distinct(),
            playing = s.isPlaying(),
            durationMs = m?.getLong(MediaMetadata.METADATA_KEY_DURATION)?.coerceAtLeast(0L) ?: 0L,
            positionMs = s?.position?.coerceAtLeast(0L) ?: 0L,
            positionAt = s?.lastPositionUpdateTime?.takeIf { it > 0 } ?: SystemClock.elapsedRealtime(),
            rate = s?.playbackSpeed?.takeIf { it > 0f } ?: 1f,
        ).steady(_now.value)
        listen(c)
        if (sameArt) return
        artKey = key
        artJob?.cancel()
        if (bitmap == null) return
        artJob = scope.launch {
            dress(bitmap, key)
            if (artKey == key && _now.value.playing) songOn(c)?.let { plays.remember(it, _now.value.art) }
        }
    }

    init {
        scope.launch {
            _now.map { it.playing && !it.resting }.distinctUntilChanged().collectLatest { on ->
                if (!on) return@collectLatest note()
                while (true) { delay(15_000); note() }
            }
        }
    }

    private val clock = PlayClock()
    private val recount = Runnable { listen(active) }

    /** Keeps count of what is really listened to, whichever screen or app is in front. */
    private fun listen(c: MediaController?) {
        main.removeCallbacks(recount)
        val song = c?.let(::songOn)
        val n = _now.value
        val at = SystemClock.elapsedRealtime()
        if (song != null && n.playing) plays.remember(song, null)
        if (clock.update(song?.key, n.playing, n.position(at), n.durationMs, at) && song != null) plays.count(song, n.art)
        clock.wait()?.let { main.postDelayed(recount, it + 200) }
    }

    /** The song on now, or null for adverts, podcasts, videos and anything else that isn't music. */
    private fun songOn(c: MediaController): Song? {
        if (c.packageName !in AppsRepo.music && chosen()?.startsWith(c.packageName) != true) return null
        val m = c.metadata ?: return null
        val n = _now.value
        val id = m.getString(MediaMetadata.METADATA_KEY_MEDIA_ID).orEmpty()
        val spotify = c.packageName == SPOTIFY
        if (n.title.isBlank() || m.getLong("android.media.metadata.ADVERTISEMENT") != 0L) return null
        if (spotify && !id.startsWith("spotify:track:")) return null
        if (n.durationMs != 0L && n.durationMs !in 45_000L..1_200_000L) return null
        return Song(c.packageName, n.title, n.artist, id.takeIf { spotify })
    }

    private var starting: Job? = null
    private val _coming = MutableStateFlow<Song?>(null)
    /** The song that was asked for and isn't on yet. */
    val coming: StateFlow<Song?> = _coming.asStateFlow()
    private val _opening = MutableStateFlow(false)
    /** The player's own screen is being opened behind the curtain, so Dashscape can't be used for a moment. */
    val opening: StateFlow<Boolean> = _opening.asStateFlow()

    /**
     * Starts one particular song. Players ignore that request from other apps unless it comes through their own screen, so
     * where there is no quieter way the player is opened, and Dashscape returns to the front as soon as the song is on.
     */
    fun start(song: Song, curtain: Curtain?, onFail: () -> Unit) {
        if (!_now.value.resting && isOn(song) && use(song.pkg)) { starting?.cancel(); active?.transportControls?.seekTo(0); return }
        begin(song, 0, curtain, onFail) { bring(song, curtain) }
    }

    /** Goes on with the last song. The player is asked quietly first and only opened when that brings nothing. */
    private fun resume(song: Song, curtain: Curtain?, onFail: () -> Unit) {
        if (starting?.isActive == true) return
        begin(song, 350, curtain, onFail) {
            val session = sessionOf(song.pkg)
            if (session != null) session.transportControls.play() else press(KeyEvent.KEYCODE_MEDIA_PLAY)
            wakesUp(song.pkg) || bring(song, curtain).also { if (it) goOn(song) }
        }
    }

    /** Runs one request at a time and says so on the screen, from [quiet] milliseconds on until the music can be heard. */
    private fun begin(song: Song, quiet: Long, curtain: Curtain?, onFail: () -> Unit, how: suspend () -> Boolean) {
        val before = starting
        starting = scope.launch {
            before?.cancelAndJoin()
            val card = launch { delay(quiet); _coming.value = song }
            try {
                val on = how()
                curtain?.open()
                _opening.value = false
                if (on) heard() else onFail()
            } finally {
                card.cancel()
                withContext(NonCancellable) { curtain?.open() }
                _opening.value = false; _coming.value = null
            }
        }
    }

    /** A player on a slow connection shows the song a while before there is any sound. */
    private suspend fun heard() {
        val from = SystemClock.elapsedRealtime()
        while (active?.playbackState?.state == PlaybackState.STATE_BUFFERING && SystemClock.elapsedRealtime() - from < 6_000) delay(100)
    }

    /** True once anything plays. A player that shows a sign of life gets longer than one that doesn't react. */
    private suspend fun wakesUp(pkg: String): Boolean {
        val from = SystemClock.elapsedRealtime()
        // Started a while ago, so it would have answered by now.
        val ready = wokenAt != 0L && from - wokenAt > 6_000
        while (!_now.value.playing) {
            val now = SystemClock.elapsedRealtime()
            val patience = when { controllers.any { it.packageName == pkg } -> 5_000; ready -> 3_500; else -> 5_000 }
            if (now - from > patience) return false
            delay(100)
        }
        return true
    }

    private suspend fun bring(song: Song, curtain: Curtain?): Boolean {
        if (active?.packageName != song.pkg && active?.playbackState.isPlaying()) active?.transportControls?.pause()
        val words = "${song.title} ${song.artist}".trim()
        val session = sessionOf(song.pkg)
        if (song.uri == null && session != null && (session.playbackState?.actions ?: 0L) and PlaybackState.ACTION_PLAY_FROM_SEARCH != 0L) {
            val was = session.playbackState?.state to session.metadata?.description?.title
            session.transportControls.playFromSearch(words, null)
            // Some say they can search and then do nothing. Those don't get the full time.
            if (comesOn(song, 3_500) { session.playbackState?.state to session.metadata?.description?.title != was }) return true
        }
        // Spotify opens a playlist without playing it unless it is told to.
        val ask = if (song.uri != null) Intent(Intent.ACTION_VIEW, Uri.parse(if (song.isList) "${song.uri}:play" else song.uri))
        else Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/audio")
            .putExtra(MediaStore.EXTRA_MEDIA_TITLE, song.title).putExtra(MediaStore.EXTRA_MEDIA_ARTIST, song.artist).putExtra(SearchManager.QUERY, words)
        _coming.value = song; _opening.value = true
        val elsewhere = away()
        // Spotify often answers a search with a list and plays nothing, so the driver gets to see that list.
        val search = song.uri == null && song.artist.isEmpty()
        val covered = !search && curtain?.close() == true
        if (!Handover.to(context, ask.setPackage(song.pkg))) return false
        // Uncovered, Dashscape may only return by itself within ten seconds. Behind the curtain a player that is slow to wake gets longer.
        val on = comesOn(song, if (covered) 12_000 else 8_500)
        if (search && !on) return false
        // Asked from inside another app, Dashscape doesn't push itself in front.
        if (elsewhere) { if (on) goBack(); return on }
        runCatching { context.startActivity(Intent(context, com.helm.launcher.MainActivity::class.java).setAction(com.helm.launcher.MainActivity.RETURN).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_NO_ANIMATION)) }
        return on
    }

    private fun isOn(song: Song) = _now.value.let { it.pkg == song.pkg && it.title.equals(song.title, true) && it.artist.equals(song.artist, true) }

    /** Waits for [song]. Gives up early when the player has shown no [sign] of having understood. */
    private suspend fun comesOn(song: Song, limit: Long, sign: () -> Boolean = { true }): Boolean {
        val before = _now.value.title
        var quiet = !_now.value.playing
        val from = SystemClock.elapsedRealtime()
        // Without notification access all that can be told is whether there is music at all.
        val loud = audio.isMusicActive
        while (SystemClock.elapsedRealtime() - from < limit) {
            delay(100)
            val gone = SystemClock.elapsedRealtime() - from
            if (gone > 1_500 && !sign()) return false
            if (!_now.value.connected || BuildConfig.LIGHT) { if (audio.isMusicActive && (!loud || gone > 2_500)) return true else continue }
            val n = _now.value
            if (n.pkg != song.pkg || !n.playing) { quiet = true; continue }
            // A search may bring up another recording of the same song; anything new that plays is an answer.
            // A playlist may also start with the very song that was on, after a short silence.
            if (isOn(song) || ((n.title != before || song.isList && quiet) && SystemClock.elapsedRealtime() - from > 2_500)) return true
        }
        return false
    }

    /** From the song that is on now; earlier ones are history. */
    private fun upNext(c: MediaController): List<NowPlaying.Track> {
        val q = runCatching { c.queue }.getOrNull().orEmpty()
        val on = c.playbackState?.activeQueueItemId ?: -1L
        val from = q.indexOfFirst { it.queueId == on }.coerceAtLeast(0)
        return q.drop(from).take(20).map { NowPlaying.Track(it.queueId, it.description.title?.toString().orEmpty(), it.description.subtitle?.toString().orEmpty(), it.queueId == on) }.filter { it.title.isNotBlank() }
    }

    /** Unlike [playPause], these say what is wanted, so they still work while the driver's voice has made the music wait. */
    fun play(curtain: Curtain? = null, onFail: (Song) -> Unit = {}) {
        val last = waiting()
        if (last != null) resume(last, curtain) { onFail(last) } else command(KeyEvent.KEYCODE_MEDIA_PLAY) { play() }
    }
    fun pause() = command(KeyEvent.KEYCODE_MEDIA_PAUSE) { pause() }

    /** The song on now, ready to be pinned. */
    fun current(): Song? = waiting() ?: active?.let(::songOn)

    private fun waiting() = if (_now.value.resting) plays.last else null

    /** A song, singer or album Dashscape doesn't know, looked up by the music app itself. */
    fun search(words: String, pkg: String, curtain: Curtain?, onFail: () -> Unit) = start(Song(pkg, words, ""), curtain, onFail)

    fun playPause(curtain: Curtain? = null, onFail: (Song) -> Unit = {}) =
        if (_now.value.resting) play(curtain, onFail) else command(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) { if (active?.playbackState.isPlaying()) pause() else play() }
    fun next() = command(KeyEvent.KEYCODE_MEDIA_NEXT) { skipToNext() }
    fun previous() = command(KeyEvent.KEYCODE_MEDIA_PREVIOUS) { skipToPrevious() }

    fun seekTo(fraction: Float) {
        val d = _now.value.durationMs
        if (d > 0) active?.transportControls?.seekTo((d * fraction.coerceIn(0f, 1f)).toLong())
    }

    /** Players without a media session (common in vendor ROMs) still react to the hardware key. */
    private fun command(key: Int, onSession: MediaController.TransportControls.() -> Unit) {
        val c = active.takeIf { !_now.value.resting }
        if (c != null) c.transportControls.onSession() else press(key)
    }

    private fun press(key: Int) {
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, key))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, key))
    }

    fun openPlayer(fallback: String?): Boolean {
        val last = waiting()?.pkg
        val c = if (last != null) controllers.firstOrNull { it.packageName == last } else active
        if (c?.sessionActivity != null && runCatching { c.sessionActivity!!.send() }.isSuccess) return true
        val pkg = c?.packageName ?: last ?: fallback ?: return false
        val intent = context.packageManager.getLaunchIntentForPackage(pkg)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) ?: return false
        return runCatching { context.startActivity(intent) }.isSuccess
    }
}

private const val SPOTIFY = "com.spotify.music"

private fun PlaybackState?.isPlaying() = this != null && (state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING)

private fun MediaMetadata.text(vararg keys: String) = keys.firstNotNullOfOrNull { getText(it)?.toString()?.trim()?.takeIf(String::isNotEmpty) }

fun Bitmap.fitWithin(max: Int): Bitmap {
    val source = if (Build.VERSION.SDK_INT >= 26 && config == Bitmap.Config.HARDWARE) copy(Bitmap.Config.ARGB_8888, false) else this
    val k = max.toFloat() / maxOf(source.width, source.height)
    // Always hand back our own copy: the player may recycle its bitmap at any time.
    return if (k >= 1f) source.copy(Bitmap.Config.ARGB_8888, false)
    else source.scale((source.width * k).toInt().coerceAtLeast(1), (source.height * k).toInt().coerceAtLeast(1))
}

/** Reads light and colour out of album art without any library. */
object ArtLight {
    fun tint(b: Bitmap): Color? {
        val s = b.scale(24, 24)
        val px = IntArray(24 * 24)
        s.getPixels(px, 0, 24, 0, 0, 24, 24)
        val hsv = FloatArray(3)
        val weight = FloatArray(24)
        val sum = Array(24) { FloatArray(3) }
        for (p in px) {
            android.graphics.Color.colorToHSV(p, hsv)
            val k = hsv[1] * hsv[1] * hsv[2]
            if (k < 0.06f) continue
            val i = (hsv[0] / 15f).toInt().coerceIn(0, 23)
            weight[i] += k
            sum[i][0] += hsv[0] * k; sum[i][1] += hsv[1] * k; sum[i][2] += hsv[2] * k
        }
        val i = weight.indices.maxBy { weight[it] }
        if (weight[i] < 4f) return null
        return Color(android.graphics.Color.HSVToColor(floatArrayOf(sum[i][0] / weight[i], (sum[i][1] / weight[i]).coerceIn(0.35f, 0.80f), 0.85f)))
    }

    fun glow(b: Bitmap): Bitmap {
        val n = 40
        val small = b.scale(n, n)
        var px = IntArray(n * n)
        small.getPixels(px, 0, n, 0, 0, n, n)
        repeat(3) { px = blur(blur(px, n, true), n, false) }
        return Bitmap.createBitmap(px, n, n, Bitmap.Config.ARGB_8888)
    }

    private fun blur(p: IntArray, n: Int, across: Boolean): IntArray {
        val out = IntArray(p.size)
        val r = 4
        for (y in 0 until n) for (x in 0 until n) {
            var a = 0; var b = 0; var c = 0
            for (d in -r..r) {
                val v = if (across) p[y * n + (x + d).coerceIn(0, n - 1)] else p[(y + d).coerceIn(0, n - 1) * n + x]
                a += (v shr 16) and 255; b += (v shr 8) and 255; c += v and 255
            }
            val k = r * 2 + 1
            out[y * n + x] = (255 shl 24) or ((a / k) shl 16) or ((b / k) shl 8) or (c / k)
        }
        return out
    }
}

@Immutable
data class NextTurn(
    val pkg: String, val headline: String, val detail: String, val summary: String, val icon: ImageBitmap?,
    /** True for a cut-out arrow that can take the theme's colour. A solid picture has to be shown as it is. */
    val tintable: Boolean = true,
    /** The app's own button that ends the trip. */
    val stop: PendingIntent? = null,
)

/** Reads the turn-by-turn notification that navigation apps already post, so any of them can fill the card. */
object NextTurnReader {
    val navApps = linkedSetOf(
        "com.google.android.apps.maps", "com.waze", "com.mmi.maps", "app.organicmaps", "net.osmand", "net.osmand.plus",
        "com.sygic.aura", "com.here.app.maps", "ru.yandex.yandexnavi", "ru.yandex.yandexmaps", "com.generalmagic.magicearth",
        "com.tomtom.gplay.navapp", "com.google.android.apps.mapslite", "com.huawei.maps.app",
    )

    fun read(context: Context, sbn: StatusBarNotification): NextTurn? {
        val n = sbn.notification ?: return null
        val isNav = sbn.packageName in navApps || n.category == Notification.CATEGORY_NAVIGATION
        if (!isNav || !sbn.isOngoing) return null
        fun s(key: String) = n.extras.getCharSequence(key)?.toString()?.trim().orEmpty()
        val title = s(Notification.EXTRA_TITLE)
        val text = s(Notification.EXTRA_BIG_TEXT).ifEmpty { s(Notification.EXTRA_TEXT) }
        // "Maps is running" style notices have no distance or time, so they carry no digits.
        if (title.isEmpty() || (title + text + s(Notification.EXTRA_SUB_TEXT)).none(Char::isDigit)) return null
        val icon = runCatching {
            n.getLargeIcon()?.loadDrawable(context)?.let { d ->
                d.toBitmap(d.intrinsicWidth.coerceIn(1, 192), d.intrinsicHeight.coerceIn(1, 192))
            }
        }.getOrNull()
        val stop = n.actions.orEmpty().firstOrNull { ENDS.containsMatchIn(it.title?.toString()?.lowercase().orEmpty()) }?.actionIntent
        return NextTurn(sbn.packageName, title, text, s(Notification.EXTRA_SUB_TEXT), icon?.asImageBitmap(), icon == null || icon.isCutOut(), stop)
    }

    private val ENDS = Regex("exit|stop|end|quit|close|cancel|बाहर|रोकें|बंद|समाप्त")

    private fun Bitmap.isCutOut() = listOf(0 to 0, width - 1 to 0, 0 to height - 1, width - 1 to height - 1).all { (x, y) -> getPixel(x, y) ushr 24 < 64 }
}

class HelmListener : NotificationListenerService() {
    override fun onListenerConnected() {
        graph.media.refresh()
        runCatching { activeNotifications?.forEach(::onNotificationPosted) }
    }

    override fun onListenerDisconnected() { graph.nextTurn.value = null; graph.comms.clear() }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        NextTurnReader.read(this, sbn)?.let { graph.nextTurn.value = it }
        graph.comms.posted(sbn)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        if (graph.nextTurn.value?.pkg == sbn.packageName) graph.nextTurn.value = null
        graph.comms.removed(sbn)
    }

    private val graph get() = (application as com.helm.launcher.HelmApp).graph
}
