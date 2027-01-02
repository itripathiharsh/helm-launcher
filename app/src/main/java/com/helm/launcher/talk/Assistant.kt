package com.helm.launcher.talk

import android.content.Context
import com.helm.launcher.data.HelmConfig
import com.helm.launcher.data.Language
import com.helm.launcher.data.Words
import com.helm.launcher.map.Voice
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.TimeZone

/** The voice card on the screen. */
data class Talk(val listening: Boolean, val heard: String = "", val answer: Answer? = null)

/** One conversation at a time: listen, do it, answer, and listen again when Dashscape has asked something. */
class Assistant(context: Context, private val scope: CoroutineScope, private val butler: Butler, private val voice: Voice, private val mic: Mic = Mic(), private val config: () -> HelmConfig) {
    private val ear = Ear(context)
    private val _talk = MutableStateFlow<Talk?>(null)
    val talk: StateFlow<Talk?> = _talk.asStateFlow()
    private val _level = MutableStateFlow(0f)
    /** How loud the driver is, for the moving ring around the microphone. */
    val level: StateFlow<Float> = _level.asStateFlow()
    private var job: Job? = null
    /** The speech app may not listen, which only the driver can change. */
    var blocked: () -> Unit = {}

    /** While the card is up, "Hey Dashscape" leaves the microphone alone. */
    private fun put(t: Talk?) { mic.talking = t != null; _talk.value = t }

    /** False on units whose voice typing is a window of its own, or missing. */
    fun available() = ear.available()

    /** [question] stays on the card while its answer is waited for. */
    fun listen(place: Boolean = false, question: Answer? = null) {
        job?.cancel()
        voice.hush()
        _level.value = 0f
        put(Talk(true, answer = question))
        if (!mic.held) return hear(place)
        // Old units have one microphone for one app, so "Hey Dashscape" has to let go of it first.
        job = scope.launch { var n = 0; while (mic.held && n++ < 40) delay(25); hear(place) }
    }

    private fun hear(place: Boolean) {
        ear.hear(language(config().talkIn), { part -> _talk.value?.let { if (it.listening) _talk.value = it.copy(heard = part) } }, { _level.value = it }) { h ->
            _level.value = 0f
            when (h) {
                is Ear.Heard.Words -> act(h.said, place)
                Ear.Heard.Silence -> { butler.forget(); say("", Answer("I didn't hear anything")) }
                Ear.Heard.Offline -> say("", Answer("Voice needs the internet here", aloud = true))
                Ear.Heard.Refused -> { put(null); blocked() }
                Ear.Heard.Failed -> say("", Answer("The microphone didn't start. Another app may be using it. Try again in a moment."))
            }
        }
    }

    /** Also the way in for units whose voice typing is a window of its own. */
    fun act(said: List<String>, place: Boolean = false) {
        job?.cancel()
        put(Talk(false, said.firstOrNull().orEmpty()))
        job = scope.launch {
            // The music gets its turn back first, or "pause" would be undone as it returns.
            delay(250)
            show(said.firstOrNull().orEmpty(), butler.handle(said, place))
        }
    }

    fun enough() = ear.enough()

    fun close() { job?.cancel(); ear.cancel(); butler.forget(); voice.hush(); put(null) }

    fun pick(p: Pick) { job?.cancel(); voice.hush(); put(null); p.run() }

    private fun say(heard: String, a: Answer) { job?.cancel(); job = scope.launch { show(heard, a) } }

    private suspend fun show(heard: String, a: Answer) {
        if (a.lines.isEmpty()) { put(null); return }
        put(Talk(false, heard, a))
        if (a.aloud) voice.tell(a.shown, a.english)
        if (a.asks) { job = null; if (ear.available()) listen(a.asksPlace, a); return }
        delay(if (a.picks.isNotEmpty()) 9_000 else if (a.aloud) 2_500 else 2_800)
        butler.forget()
        put(null)
    }

    companion object {
        /** Indian English also catches Hindi words and Indian names, which American English mangles. */
        fun language(chosen: Language, hindi: Boolean = Words.hindi, zone: String = TimeZone.getDefault().id, locale: Locale = Locale.getDefault()): String = when {
            chosen == Language.Hindi || chosen == Language.Auto && hindi -> "hi-IN"
            zone == "Asia/Kolkata" || zone == "Asia/Calcutta" -> "en-IN"
            locale.language == "en" -> locale.toLanguageTag()
            else -> "en-US"
        }
    }
}
