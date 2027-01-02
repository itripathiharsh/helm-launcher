package com.helm.launcher.map

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.helm.launcher.data.HelmConfig
import com.helm.launcher.data.Place
import com.helm.launcher.data.Words
import com.helm.launcher.system.DriveState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import java.util.Locale

sealed interface Trek {
    data object Idle : Trek
    data class Finding(val dest: Place) : Trek
    /** Route on the map, waiting for Start. */
    data class Ready(val route: Route, val options: List<Route> = listOf(route)) : Trek
    data class Going(val route: Route, val progress: Progress, val rerouting: Boolean = false) : Trek
    data class Arrived(val dest: Place) : Trek
    data class Failed(val dest: Place, val why: String) : Trek
}

val Trek.route: Route? get() = when (this) { is Trek.Ready -> route; is Trek.Going -> route; else -> null }

/** Turn-by-turn guidance that lives outside the screen, so it carries on while another app is in front. */
class Navigator(private val scope: CoroutineScope, private val drive: StateFlow<DriveState>, private val config: StateFlow<HelmConfig>, private val voice: Voice) {
    private val _trek = MutableStateFlow<Trek>(Trek.Idle)
    val trek: StateFlow<Trek> = _trek.asStateFlow()
    private var guide: Guide? = null
    private var job: Job? = null
    private var lastAsk = 0L
    private var wait = 12_000L
    private var asked: Place? = null
    private var stops: List<Place> = emptyList()
    /** Said aloud by the driver: the trip starts as soon as the way is found, without another tap. */
    private var atOnce = false
    private val inHindi get() = Words.hindi && voice.knowsHindi

    init { scope.launch { drive.collect(::moved) } }

    /** The same trip again, after something about it changed. */
    fun again() { asked?.let { plan(it, stops, atOnce) } }

    /** On the way already, the trip simply goes on through the new stop. */
    fun addStop(place: Place) { asked?.let { plan(it, (stops + place).takeLast(MAX_STOPS), _trek.value is Trek.Going) } }

    fun clearStops() { asked?.let { plan(it) } }

    fun pick(route: Route) { (_trek.value as? Trek.Ready)?.let { if (route in it.options) _trek.value = it.copy(route = route) } }

    fun plan(place: Place, via: List<Place> = emptyList(), start: Boolean = false) {
        job?.cancel()
        voice.hush()
        atOnce = start
        asked = place
        stops = via
        guide = null
        _trek.value = Trek.Finding(place)
        job = scope.launch {
            val d = drive.value
            if (d.lat == null || d.lon == null) return@launch fail(place, "Dashscape can't tell where you are yet. Go near a window or outside, then try again.")
            val here = LatLng(d.lat, d.lon)
            suspend fun onMap(p: Place) = if (p.lat != null && p.lon != null) p else Search.find(p.query, here)?.firstOrNull()?.place?.let { p.copy(lat = it.lat, lon = it.lon) }
            val to = onMap(place) ?: return@launch fail(place, "Couldn't find that address. Check it, or your internet.")
            val by = via.map { onMap(it) ?: return@launch fail(place, "Couldn't find that address. Check it, or your internet.") }
            val ways = Router.find(here, d.headingDeg.takeIf { (d.speedMps ?: 0f) > 2f }, to, by, config.value.avoidTolls)
            val routes = ways.routes
            if (routes.isEmpty()) return@launch fail(place, why(ways.trouble))
            _trek.value = Trek.Ready(routes.first(), routes)
            if (start) { atOnce = false; go() }
        }
    }

    private fun fail(place: Place, why: String) { _trek.value = Trek.Failed(place, why) }

    fun go() {
        val r = _trek.value.route ?: return
        val g = Guide(r) { inHindi }
        guide = g
        _trek.value = Trek.Going(r, g.progress)
        fun first(hindi: Boolean) = g.progress.next?.takeIf { it.turn != Turn.Arrive }?.let { Guide.ahead(it, g.progress.toNext, config.value.speedUnit, hindi) }.orEmpty()
        val english = "Let's go. ${first(false)}"
        // Whether the unit has a Hindi voice is only known once it starts, so it gets both.
        speak(if (Words.hindi) "चलिए। ${first(true)}" else english, english)
        moved(drive.value)
    }

    fun stop() {
        job?.cancel()
        guide = null
        voice.hush()
        _trek.value = Trek.Idle
    }

    private fun speak(text: String, english: String = text) { if (config.value.voice) voice.say(text, english) }

    private fun moved(d: DriveState) {
        val g = guide ?: return
        val now = _trek.value as? Trek.Going ?: return
        val mps = d.speedMps ?: return
        if (d.lat == null || d.lon == null) return
        val words = g.update(d.lat, d.lon, mps, config.value.speedUnit)
        if (words != null) speak(words)
        if (g.arrived) { guide = null; _trek.value = Trek.Arrived(g.route.dest); return }
        _trek.value = now.copy(progress = g.progress)
        // A car parked away from the road is not lost, and a server that is down is not asked every few seconds.
        if (!g.lost) wait = 12_000L
        else if (mps > 2f && job?.isActive != true && System.currentTimeMillis() - lastAsk > wait) reroute(g, d)
    }

    private fun reroute(old: Guide, d: DriveState) {
        lastAsk = System.currentTimeMillis()
        (_trek.value as? Trek.Going)?.let { _trek.value = it.copy(rerouting = true) }
        job = scope.launch {
            val r = Router.find(LatLng(d.lat!!, d.lon!!), d.headingDeg.takeIf { (d.speedMps ?: 0f) > 2f }, old.route.dest, old.route.vias.filter { it.along > old.progress.done }.map { it.place }, config.value.avoidTolls).routes.firstOrNull()
            val going = _trek.value as? Trek.Going ?: return@launch
            // No internet: keep the old line on the map and try again later.
            if (r == null) { wait = (wait * 2).coerceAtMost(180_000L); _trek.value = going.copy(rerouting = false); return@launch }
            wait = 12_000L
            val g = Guide(r) { inHindi }
            guide = g
            _trek.value = Trek.Going(r, g.progress)
        }
    }

    internal companion object {
        private const val MAX_STOPS = 3

        fun why(t: Trouble?) = when (t) {
            Trouble.TooOld -> "This unit's Android is too old for the route service. Update Google Play services, or use another app."
            Trouble.Refused -> "No way there by road was found. Try a place close to it."
            else -> "No route right now. Check your internet connection."
        }
    }
}

/** Speaks over the music by asking it to go quieter for a moment. Uses whichever voice the unit has. */
class Voice(private val context: Context) {
    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val sound = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
    private var engine: TextToSpeech? = null
    private var ready = false
    private var waiting: Pair<String, String>? = null
    private var speaking: Locale? = null
    /** Assumed until the unit's voice says otherwise. */
    var knowsHindi = true
        private set
    private var focus: AudioFocusRequest? = null
    private var after: (() -> Unit)? = null

    /** Says it, and returns once it has been said or can't be. */
    suspend fun tell(text: String, english: String = text) {
        withTimeoutOrNull(2_500L + maxOf(text.length, english.length) * 90L) {
            suspendCancellableCoroutine { c -> say(text, english); after = { if (c.isActive) c.resume(Unit) } }
        }
        after = null
    }

    /** [english] is said instead when [text] is Hindi and the unit has no Hindi voice. */
    fun say(text: String, english: String = text) {
        after = null
        val e = engine
        if (e == null) {
            waiting = text to english
            engine = runCatching { TextToSpeech(context) { status -> started(status) } }.getOrNull()
        } else if (!ready) waiting = text to english else speak(e, text, english)
    }

    fun hush() { waiting = null; runCatching { engine?.stop() }; release() }

    private fun started(status: Int) {
        val e = engine
        if (status != TextToSpeech.SUCCESS || e == null) { engine = null; waiting = null; after?.invoke(); return }
        runCatching {
            knowsHindi = e.isLanguageAvailable(Words.HINDI) >= TextToSpeech.LANG_AVAILABLE
            e.setAudioAttributes(sound)
            e.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) = Unit
                override fun onDone(id: String?) { release(); after?.invoke() }
                @Deprecated("Deprecated in Java") override fun onError(id: String?) { release(); after?.invoke() }
            })
        }
        ready = true
        waiting?.let { (text, english) -> speak(e, text, english) }
        waiting = null
    }

    private fun speak(e: TextToSpeech, wanted: String, english: String) {
        val text = if (knowsHindi || !Words.inHindi(wanted)) wanted else english
        // A voice in another language would mangle the words, so it follows what is being said.
        val want = if (Words.inHindi(text)) Words.HINDI else if (Locale.getDefault().language == "en") Locale.getDefault() else Locale.UK
        if (want != speaking) runCatching { if (e.setLanguage(want) < TextToSpeech.LANG_AVAILABLE) e.setLanguage(Locale.ENGLISH); speaking = want }
        if (Build.VERSION.SDK_INT >= 26) {
            val f = focus ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK).setAudioAttributes(sound).build().also { focus = it }
            audio.requestAudioFocus(f)
        } else @Suppress("DEPRECATION") audio.requestAudioFocus(null, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        runCatching { e.speak(text, TextToSpeech.QUEUE_FLUSH, Bundle(), "helm") }
    }

    private fun release() {
        if (Build.VERSION.SDK_INT >= 26) focus?.let { audio.abandonAudioFocusRequest(it) }
        else @Suppress("DEPRECATION") audio.abandonAudioFocus(null)
    }
}
