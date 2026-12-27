package com.helm.launcher.system

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.view.KeyEvent
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.core.graphics.scale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
) {
    val hasTrack: Boolean get() = title.isNotBlank() || artist.isNotBlank()
    fun progress(now: Long): Float {
        if (durationMs <= 0L) return 0f
        val p = if (playing) positionMs + ((now - positionAt) * rate).toLong() else positionMs
        return (p.toFloat() / durationMs).coerceIn(0f, 1f)
    }
}

/** Follows whichever app is really playing, instead of a fixed list of supported players. */
class MediaRepo(private val context: Context, private val scope: CoroutineScope) {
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

    private val callback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) = choose()
        override fun onMetadataChanged(metadata: MediaMetadata?) = choose()
        override fun onSessionDestroyed() = refresh()
    }
    private val sessionsChanged = MediaSessionManager.OnActiveSessionsChangedListener { attach(it.orEmpty()) }

    fun hasAccess(): Boolean =
        Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners").orEmpty()
            .split(':').any { ComponentName.unflattenFromString(it)?.packageName == context.packageName }

    fun refresh() {
        if (!hasAccess()) {
            _now.value = NowPlaying()
            return
        }
        runCatching {
            if (!listening) {
                sessions.addOnActiveSessionsChangedListener(sessionsChanged, component, main)
                listening = true
            }
            attach(sessions.getActiveSessions(component))
        }.onFailure { listening = false }
    }

    private fun attach(list: List<MediaController>) {
        controllers.forEach { it.unregisterCallback(callback) }
        controllers = list
        list.forEach { it.registerCallback(callback, main) }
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

    private fun publish(c: MediaController?) {
        if (c == null) {
            artJob?.cancel(); artKey = null
            _now.value = NowPlaying(connected = true)
            return
        }
        val m = c.metadata
        val s = c.playbackState
        val title = m?.text(MediaMetadata.METADATA_KEY_DISPLAY_TITLE, MediaMetadata.METADATA_KEY_TITLE).orEmpty()
        val artist = m?.text(MediaMetadata.METADATA_KEY_ARTIST, MediaMetadata.METADATA_KEY_ALBUM_ARTIST, MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE, MediaMetadata.METADATA_KEY_ALBUM).orEmpty()
        val bitmap = m?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: m?.getBitmap(MediaMetadata.METADATA_KEY_ART) ?: m?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        val key = listOf(c.packageName, title, artist, bitmap?.generationId)
        val sameArt = key == artKey
        _now.value = NowPlaying(
            connected = true,
            pkg = c.packageName,
            title = title,
            artist = artist,
            art = if (sameArt) _now.value.art else null,
            playing = s.isPlaying(),
            durationMs = m?.getLong(MediaMetadata.METADATA_KEY_DURATION)?.coerceAtLeast(0L) ?: 0L,
            positionMs = s?.position?.coerceAtLeast(0L) ?: 0L,
            positionAt = s?.lastPositionUpdateTime?.takeIf { it > 0 } ?: SystemClock.elapsedRealtime(),
            rate = s?.playbackSpeed?.takeIf { it > 0f } ?: 1f,
        )
        if (sameArt) return
        artKey = key
        artJob?.cancel()
        if (bitmap == null) return
        artJob = scope.launch {
            val art = withContext(Dispatchers.Default) { runCatching { bitmap.fitWithin(480).asImageBitmap() }.getOrNull() }
            if (artKey == key) _now.value = _now.value.copy(art = art)
        }
    }

    fun playPause() = command(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) { if (active?.playbackState.isPlaying()) pause() else play() }
    fun next() = command(KeyEvent.KEYCODE_MEDIA_NEXT) { skipToNext() }
    fun previous() = command(KeyEvent.KEYCODE_MEDIA_PREVIOUS) { skipToPrevious() }

    fun seekTo(fraction: Float) {
        val d = _now.value.durationMs
        if (d > 0) active?.transportControls?.seekTo((d * fraction.coerceIn(0f, 1f)).toLong())
    }

    /** Players without a media session (common in vendor ROMs) still react to the hardware key. */
    private fun command(key: Int, onSession: MediaController.TransportControls.() -> Unit) {
        val c = active
        if (c != null) {
            c.transportControls.onSession()
        } else {
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, key))
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, key))
        }
    }

    fun openPlayer(fallback: String?): Boolean {
        val c = active
        if (c?.sessionActivity != null && runCatching { c.sessionActivity!!.send() }.isSuccess) return true
        val pkg = c?.packageName ?: fallback ?: return false
        val intent = context.packageManager.getLaunchIntentForPackage(pkg)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) ?: return false
        return runCatching { context.startActivity(intent) }.isSuccess
    }
}

private fun PlaybackState?.isPlaying() = this != null && (state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING)

private fun MediaMetadata.text(vararg keys: String) = keys.firstNotNullOfOrNull { getText(it)?.toString()?.trim()?.takeIf(String::isNotEmpty) }

fun Bitmap.fitWithin(max: Int): Bitmap {
    val source = if (Build.VERSION.SDK_INT >= 26 && config == Bitmap.Config.HARDWARE) copy(Bitmap.Config.ARGB_8888, false) else this
    val k = max.toFloat() / maxOf(source.width, source.height)
    // Always hand back our own copy: the player may recycle its bitmap at any time.
    return if (k >= 1f) source.copy(Bitmap.Config.ARGB_8888, false)
    else source.scale((source.width * k).toInt().coerceAtLeast(1), (source.height * k).toInt().coerceAtLeast(1))
}

@Immutable
data class NextTurn(
    val pkg: String, val headline: String, val detail: String, val summary: String, val icon: ImageBitmap?,
    /** True for a cut-out arrow that can take the theme's colour. A solid picture has to be shown as it is. */
    val tintable: Boolean = true,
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
        return NextTurn(sbn.packageName, title, text, s(Notification.EXTRA_SUB_TEXT), icon?.asImageBitmap(), icon == null || icon.isCutOut())
    }

    private fun Bitmap.isCutOut() = listOf(0 to 0, width - 1 to 0, 0 to height - 1, width - 1 to height - 1).all { (x, y) -> getPixel(x, y) ushr 24 < 64 }
}

class HelmListener : NotificationListenerService() {
    override fun onListenerConnected() {
        graph.media.refresh()
        runCatching { activeNotifications?.forEach(::onNotificationPosted) }
    }

    override fun onListenerDisconnected() { graph.nextTurn.value = null }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val turn = NextTurnReader.read(this, sbn) ?: return
        graph.nextTurn.value = turn
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        if (graph.nextTurn.value?.pkg == sbn.packageName) graph.nextTurn.value = null
    }

    private val graph get() = (application as com.helm.launcher.HelmApp).graph
}
