package com.helm.launcher.sound

import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.util.Log
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable

/** Everything about the sound that is kept. */
@Serializable
data class SoundConfig(
    val on: Boolean = false, val feel: Feel = Feel.Natural, val taste: Map<Taste, Int> = emptyMap(), val car: CarSpeakers = CarSpeakers(), val mine: List<MySound> = emptyList(),
) {
    val curve: Curve get() = Tuning.curve(feel, taste, car)

    /** Keeps the sound of now under [name]. The same name again replaces it. */
    fun keep(name: String): SoundConfig = copy(mine = (mine.filter { it.name != name } + MySound(name, feel, taste)).takeLast(MOST))
    fun use(s: MySound): SoundConfig = copy(on = true, feel = s.feel, taste = s.taste)
    fun drop(s: MySound): SoundConfig = copy(mine = mine - s)
    fun uses(s: MySound) = feel == s.feel && taste == s.taste

    companion object { const val MOST = 6 }
}

@Serializable
data class MySound(val name: String, val feel: Feel, val taste: Map<Taste, Int> = emptyMap())

/** What is true just now, as Android answers it. */
sealed interface SoundState {
    /** The original sound. A curve on the screen is only a preview. */
    data object Off : SoundState
    /** Being put in place, not checked yet. */
    data object Working : SoundState
    /** Read back from Android and found in place. */
    data class On(val bands: Int, val limiter: Boolean) : SoundState
    /** Another equalizer app is in charge. */
    data object Taken : SoundState
    /** This unit doesn't let any app do it. */
    data object Refused : SoundState
}

/** Brings the chosen sound to the unit and keeps it there. All of it happens away from the screen, so nothing can stutter. */
class SoundDna(
    private val scope: CoroutineScope, wish: Flow<SoundConfig>, private val open: () -> SoundBox? = SoundBoxes::open, private val work: CoroutineDispatcher = Dispatchers.IO,
) {
    private val _state = MutableStateFlow<SoundState>(SoundState.Off)
    val state: StateFlow<SoundState> = _state.asStateFlow()

    private var box: SoundBox? = null
    private var gains = FloatArray(Tuning.HZ.size)
    private var headroom = 0f
    private val news = Channel<SoundConfig?>(Channel.CONFLATED)
    @Volatile private var latest = SoundConfig()

    init {
        scope.launch { wish.distinctUntilChanged { a, b -> a.on == b.on && a.feel == b.feel && a.taste == b.taste && a.car == b.car }.collect { latest = it; news.trySend(it) } }
        scope.launch(work) {
            while (true) {
                // While it is on, a look now and then: Android's sound service can restart and forget everything.
                val c = if (box != null) withTimeoutOrNull(LOOK) { news.receive(); true } else { news.receive(); true }
                if (c == null && _state.value is SoundState.On && stands()) continue
                runCatching { bring(latest) }.onFailure { Log.w(TAG, "Sound: $it"); lose(); _state.value = SoundState.Refused }
            }
        }
    }

    /** Lets [c] be heard at once, without keeping it: for a finger that is still moving. What is kept comes in as a wish. */
    fun hear(c: SoundConfig) { latest = c; news.trySend(c) }

    /** Looks again, for example when Dashscape comes back to the screen. */
    fun check() { if (latest.on) news.trySend(latest) }

    private fun stands() = runCatching { box?.let { it.mine && it.holds(gains, headroom) } == true }.getOrDefault(false)
    private fun lose() { runCatching { box?.close() }; box = null; gains = FloatArray(gains.size); headroom = 0f }

    private suspend fun bring(c: SoundConfig) {
        if (!c.on) {
            runCatching { box?.let { glide(it, FloatArray(gains.size), 0f) } }
            lose(); _state.value = SoundState.Off
            return
        }
        // One that no longer answers is thrown away, and a new one is asked for.
        if (box != null && !stands()) lose()
        val b = box ?: run {
            _state.value = SoundState.Working
            val n = open() ?: run { _state.value = SoundState.Refused; return }
            box = n
            if (!n.mine) { lose(); _state.value = SoundState.Taken; return }
            if (!n.on(true)) { lose(); _state.value = SoundState.Refused; return }
            n
        }
        val to = c.curve
        glide(b, to.gains, to.headroom)
        _state.value = when {
            b.mine && b.holds(gains, headroom) -> SoundState.On(b.bands, b.limiter)
            !b.mine -> { lose(); SoundState.Taken }
            else -> { lose(); SoundState.Refused }
        }
    }

    /** In small steps, because a jump in loudness frightens at the wheel. */
    private suspend fun glide(b: SoundBox, to: FloatArray, down: Float) {
        val from = gains.copyOf(); val was = headroom
        if (from.contentEquals(to) && was == down) return
        for (s in 1..STEPS) {
            val p = s / STEPS.toFloat()
            gains = FloatArray(to.size) { if (s == STEPS) to[it] else from[it] + (to[it] - from[it]) * p }
            headroom = if (s == STEPS) down else was + (down - was) * p
            b.put(gains, headroom)
            if (s < STEPS) delay(STEP)
        }
    }

    private companion object { const val STEPS = 6; const val STEP = 40L; const val LOOK = 60_000L; const val TAG = "HelmSound" }
}

/** What the unit itself can tell. Speakers, amplifier and subwoofer are not among it. */
class UnitFacts(val name: String, val android: String, val chip: String, /** The maker's own sound screen. */ val ownScreen: Boolean) {
    companion object {
        fun read(ownScreen: Boolean) = UnitFacts(Build.MODEL.orEmpty(), Build.VERSION.RELEASE.orEmpty(), Build.HARDWARE.orEmpty(), ownScreen)

        /** Whether sound is going through Android this moment. Radio and some Bluetooth music go straight to the speakers, past every app. */
        fun playing(context: Context) = runCatching { (context.getSystemService(Context.AUDIO_SERVICE) as AudioManager).isMusicActive }.getOrDefault(false)
    }
}
