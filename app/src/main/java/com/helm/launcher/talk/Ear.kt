package com.helm.launcher.talk

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognitionService
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

/** Listens with the unit's own speech service, inside Dashscape's screen, and makes the music wait meanwhile. */
class Ear(private val context: Context) {
    sealed interface Heard {
        /** The likeliest reading first. */
        class Words(val said: List<String>) : Heard
        data object Silence : Heard
        data object Offline : Heard
        data object Failed : Heard
        /** The speech app itself may not use the microphone. */
        data object Refused : Heard
    }

    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val main = Handler(Looper.getMainLooper())
    private var recogniser: SpeechRecognizer? = null
    private var done: ((Heard) -> Unit)? = null
    private var focus: AudioFocusRequest? = null
    private val giveUp = Runnable { finish(Heard.Silence) }

    /** Null leaves the choice to Android. Some units never made one, although a speech app is there: then the first one is taken. */
    private fun service(): ComponentName? {
        val chosen = runCatching { Settings.Secure.getString(context.contentResolver, "voice_recognition_service") }.getOrNull()
        if (!chosen.isNullOrBlank()) return null
        return context.packageManager.queryIntentServices(Intent(RecognitionService.SERVICE_INTERFACE), 0).firstOrNull()?.serviceInfo?.let { ComponentName(it.packageName, it.name) }
    }

    fun available() = SpeechRecognizer.isRecognitionAvailable(context)

    fun hear(language: String, onPart: (String) -> Unit, onLevel: (Float) -> Unit, onDone: (Heard) -> Unit) = begin(language, onPart, onLevel, onDone, 0)

    private fun begin(language: String, onPart: (String) -> Unit, onLevel: (Float) -> Unit, onDone: (Heard) -> Unit, tries: Int) {
        cancel()
        done = onDone
        val r = runCatching { SpeechRecognizer.createSpeechRecognizer(context, service()) }.getOrNull() ?: return finish(Heard.Failed)
        recogniser = r
        quiet()
        var part = ""
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) = Unit
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rms: Float) = onLevel(((rms + 2f) / 12f).coerceIn(0f, 1f))
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = onLevel(0f)
            override fun onEvent(type: Int, params: Bundle?) = Unit
            override fun onPartialResults(b: Bundle?) { words(b).firstOrNull()?.let { part = it; onPart(it) } }
            override fun onResults(b: Bundle?) = words(b).ifEmpty { listOf(part) }.filter { it.isNotBlank() }.let { finish(if (it.isEmpty()) Heard.Silence else Heard.Words(it)) }
            override fun onError(error: Int) {
                // Still letting go of the last session: that passes in a moment.
                if (tries < 2 && part.isEmpty() && (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY || error == SpeechRecognizer.ERROR_CLIENT)) {
                    release()
                    main.postDelayed({ if (done === onDone) begin(language, onPart, onLevel, onDone, tries + 1) }, 350)
                    return
                }
                finish(when {
                    part.isNotBlank() -> Heard.Words(listOf(part))
                    error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> Heard.Silence
                    error == SpeechRecognizer.ERROR_NETWORK || error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT || error == SpeechRecognizer.ERROR_SERVER -> Heard.Offline
                    error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> Heard.Refused
                    else -> Heard.Failed
                })
            }
        })
        val ask = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
        if (runCatching { r.startListening(ask) }.isFailure) return finish(Heard.Failed)
        main.postDelayed(giveUp, 15_000)
    }

    /** The driver tapped to say "that was all". */
    fun enough() { runCatching { recogniser?.stopListening() } }

    fun cancel() { done = null; release(); loud() }

    private fun words(b: Bundle?) = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()

    private fun finish(h: Heard) {
        val tell = done ?: return
        done = null
        release(); loud()
        tell(h)
    }

    private fun release() {
        main.removeCallbacks(giveUp)
        val r = recogniser ?: return
        recogniser = null
        runCatching { r.setRecognitionListener(null) }
        runCatching { r.cancel() }
        // Destroying it from inside its own callback upsets some speech services.
        main.post { runCatching { r.destroy() } }
    }

    private fun quiet() {
        if (Build.VERSION.SDK_INT >= 26) {
            val f = focus ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()).build().also { focus = it }
            audio.requestAudioFocus(f)
        } else @Suppress("DEPRECATION") audio.requestAudioFocus(null, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
    }

    private fun loud() {
        if (Build.VERSION.SDK_INT >= 26) focus?.let { audio.abandonAudioFocusRequest(it) } else @Suppress("DEPRECATION") audio.abandonAudioFocus(null)
    }
}
