package com.helm.launcher.system

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaPlayer
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import androidx.core.content.edit
import com.helm.launcher.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Decides when the opening is shown: every time the key is turned on. Many units never really switch off, they sleep. So every sleep
 * counts like a start, however short, and so does a screen that went dark. Coming back from another app doesn't.
 */
class Welcome(private val context: Context, private val scope: CoroutineScope) {
    private val prefs = context.getSharedPreferences("welcome", Context.MODE_PRIVATE)
    private val _on = MutableStateFlow(false)
    val on: StateFlow<Boolean> = _on.asStateFlow()
    /** When the key was last turned on, as far as Dashscape saw, in the time since the unit started. */
    var keyOn = -1L
        private set

    /** The screen went dark: the key is off, or soon will be. Kept, because many units close every app before they sleep. */
    fun dark() { if (_on.value) end(); prefs.edit(commit = true) { putBoolean("dark", true) } }

    /** Dashscape comes to the front. [may] is false when it was called for something else, or the car is already moving. */
    fun arrive(may: Boolean) {
        // Some units bring the home screen up once more while they go to sleep. Nobody would see it.
        if ((context.getSystemService(Context.POWER_SERVICE) as PowerManager).isInteractive.not()) return
        val fresh = prefs.getBoolean("dark", false) || due(boot(), prefs.getInt("boot", -2), slept(), prefs.getLong("slept", 0))
        if (fresh) keyOn = SystemClock.elapsedRealtime()
        if (fresh && may) play() else note()
    }

    /** Left in the middle of it, it is still owed. */
    fun leave() { if (_on.value) end() else if (!prefs.getBoolean("dark", false)) note() }
    fun play() {
        if (_on.value) return
        door.wanted = true
        since = SystemClock.elapsedRealtime()
        tune = scope.async(Dispatchers.IO) { load() }
        _on.value = true
    }
    fun over() { if (_on.value) { end(); note() } }

    /** Loaded while the cockpit is still being built. Whoever takes it has to let it go. */
    private var tune: Deferred<MediaPlayer?>? = null
    suspend fun take(): MediaPlayer? = tune?.await().also { tune = null }

    private var since = 0L
    private val door = Door(audio())
    private fun audio() = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    /** Whether the music would be heard now. Once it is false for too long, the opening goes on without waiting. */
    fun heard(): Boolean {
        val now = SystemClock.elapsedRealtime()
        val slow = prefs.getInt("door", 0)
        val open = door.open(now)
        // This unit is known to shut its sound once more while it wakes up.
        val early = slow > 0 && keyOn >= 0 && now - keyOn < SETTLE && since - keyOn < 1_000
        if (open && !early) { if (now - since > 1_000 && slow != 1) prefs.edit { putInt("door", 1) }; return true }
        if (now - since < if (slow < 0) SHORT else LONG) return false
        if (!open && slow == 0) prefs.edit { putInt("door", -1) }
        return true
    }
    /** The music itself plays now, so the silence before it can go. */
    fun started() = door.close()

    private fun end() {
        door.close()
        _on.value = false
        // Over before anyone took it.
        tune?.let { t -> scope.launch { runCatching { t.await()?.release() } } }
        tune = null
    }

    /** Null when a song is already playing: nobody wants that one talked over. */
    private fun load(): MediaPlayer? {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        if (audio.isMusicActive) return null
        door.knock()
        val how = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
        return runCatching { MediaPlayer.create(context, R.raw.welcome, how, audio.generateAudioSessionId()) }.onFailure { Log.i("Dashscape", "Welcome: ${it.javaClass.simpleName}") }.getOrNull()
    }

    private fun note() = prefs.edit { putInt("boot", boot()); putLong("slept", slept()); putBoolean("dark", false) }
    private fun boot() = runCatching { Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT) }.getOrDefault(-1)
    /** How long the unit has slept since it was started. */
    private fun slept() = SystemClock.elapsedRealtime() - SystemClock.uptimeMillis()

    companion object {
        private const val SLEEP = 2_000L
        private const val SETTLE = 3_000L
        private const val LONG = 6_500L
        private const val SHORT = 900L
        fun due(boot: Int, lastBoot: Int, slept: Long, sleptThen: Long) = boot != lastBoot || slept - sleptThen >= SLEEP
    }
}

/**
 * Many units shut their sound while nothing plays, and for some seconds after the key is turned: the volume for music stands at zero until
 * they notice that something plays. Silence is enough for that, so the music itself is heard from its first note.
 */
private class Door(private val audio: AudioManager) {
    private var silence: AudioTrack? = null
    private var openAt = 0L

    @Volatile var wanted = false

    @Synchronized fun knock() {
        if (silence != null || !wanted) return
        openAt = 0
        silence = runCatching {
            val n = 22_050
            AudioTrack(
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build(),
                AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(44_100).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build(),
                n * 2, AudioTrack.MODE_STATIC, AudioManager.AUDIO_SESSION_ID_GENERATE,
            ).apply { write(ShortArray(n), 0, n); setLoopPoints(0, n, -1); play() }
        }.getOrNull()
    }

    /** Open for a moment already, not only between two settings. */
    fun open(now: Long): Boolean {
        if (runCatching { audio.getStreamVolume(AudioManager.STREAM_MUSIC) }.getOrDefault(1) == 0) { openAt = 0; return false }
        if (openAt == 0L) openAt = now
        return now - openAt >= 150
    }

    @Synchronized fun close() { wanted = false; silence?.let { runCatching { it.stop() }; it.release() }; silence = null }
}
