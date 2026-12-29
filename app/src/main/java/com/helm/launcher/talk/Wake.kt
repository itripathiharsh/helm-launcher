package com.helm.launcher.talk

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.ToneGenerator
import android.media.audiofx.AcousticEchoCanceler
import android.os.Build
import android.os.IBinder
import android.os.Process
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import com.helm.launcher.MainActivity
import com.helm.launcher.R
import com.helm.launcher.data.Words
import com.helm.launcher.graph
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.KeywordSpotter
import com.k2fsa.sherpa.onnx.KeywordSpotterConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig
import java.io.File
import kotlin.concurrent.thread

/** Who may use the microphone right now. "Hey Dashscape" always steps aside for everything else. */
class Mic {
    /** Dashscape's voice card is open, so the driver is already being heard. */
    @Volatile var talking = false
    @Volatile private var restUntil = 0L
    /** "Hey Dashscape" holds the microphone at this moment. */
    @Volatile var held = false

    /** For voice typing in a window of its own, which doesn't say when it is done. */
    fun rest(ms: Long) { restUntil = SystemClock.elapsedRealtime() + ms }
    fun free() = !talking && SystemClock.elapsedRealtime() > restUntil
}

/** Finds "Hey Dashscape" in sound, on the unit itself. No recording is kept or sent. */
class WakeWord(files: File) {
    private val spotter = KeywordSpotter(KeywordSpotterConfig(
        FeatureConfig(RATE, 80, 0f),
        OnlineModelConfig(transducer = OnlineTransducerModelConfig("$files/encoder.onnx", "$files/decoder.onnx", "$files/joiner.onnx"), tokens = "$files/tokens.txt", numThreads = 1, modelType = "zipformer2"),
        // How much it leans towards the words, and how sure it must be. These two are for the old "Hey Helm"; CALL brings its own.
        4, "$files/keywords.txt", 2f, 0.15f, 1,
    ))
    private var stream = spotter.createStream(CALL)

    fun heard(sound: FloatArray): Boolean {
        stream.acceptWaveform(sound, RATE)
        while (spotter.isReady(stream)) {
            spotter.decode(stream)
            if (spotter.getResult(stream).keyword.isNotEmpty()) { spotter.reset(stream); return true }
        }
        return false
    }

    fun forget() { stream.release(); stream = spotter.createStream(CALL) }
    fun close() { stream.release(); spotter.release() }

    companion object {
        const val RATE = 16_000

        /**
         * "Hey Dashscape" in the parts the model knows, spelled the ways it really hears the name: dash-kip, dash-cape, dash-gape, dus-kip.
         * The numbers are the lean towards the words and how sure it must be. Tried with 48 recordings in 6 voices (35 heard) and
         * 23 minutes of other speech (no false call). The download itself only holds the old "Hey Helm", which still works.
         */
        val CALL = listOf("▁DA SH K I P", "▁DA S K I P", "▁DA SH K A PE", "▁DA S K A PE", "▁DA SH KE E P", "▁DA SH ▁CA PE", "▁DA SH ▁GA PE", "▁DU S K I P", "▁DE S K I P")
            .joinToString("/") { "▁HE Y $it :4 #0.1 @HEY_DASHSCAPE" }
    }
}

/** Waits for "Hey Dashscape" in every app. Only runs when the driver switched it on, and Android shows its microphone sign all that time. */
class WakeService : Service() {
    @Volatile private var alive = false
    private var worker: Thread? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (Build.VERSION.SDK_INT >= 26) getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(CHANNEL, Words.tr("Hey Dashscape"), NotificationManager.IMPORTANCE_LOW))
        val note = NotificationCompat.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_stat_helm).setContentTitle(Words.tr("Say \"Hey Dashscape\"")).setContentIntent(MainActivity.opener(this)).setOngoing(true).setSilent(true).build()
        val ok = runCatching { ServiceCompat.startForeground(this, 2, note, if (Build.VERSION.SDK_INT >= 30) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else 0) }.isSuccess
        if (!ok) stopSelf() else if (worker == null) { alive = true; worker = thread(name = "wake") { run() } }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        alive = false
        worker = null
        super.onDestroy()
    }

    private fun run() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
        // A crash inside the engine can't be caught, and a launcher must never crash at every start. Three starts
        // in a row that didn't get past this point are enough to leave it off.
        val prefs = getSharedPreferences("wake", MODE_PRIVATE)
        val tries = prefs.getInt("tries", 0)
        prefs.edit(commit = true) { putInt("tries", if (tries >= 3) 0 else tries + 1) }
        val word = if (tries >= 3) null else runCatching { WakeWord(graph.wakePack.open()).also { it.heard(FloatArray(WakeWord.RATE)); it.forget() } }.onFailure { Log.w("Dashscape", "Hey Dashscape could not start", it) }.getOrNull()
        prefs.edit { putInt("tries", 0) }
        if (word == null) return android.os.Handler(mainLooper).post { graph.store.update { it.copy(wake = false) }; graph.apps.toast("Hey Dashscape doesn't work on this unit") }.let { stopSelf() }
        while (alive) {
            if (!quiet()) { Thread.sleep(150); continue }
            val heard = runCatching { listen(word) }.onFailure { Log.w("Dashscape", "Hey Dashscape lost the microphone", it) }.getOrDefault(false)
            graph.mic.held = false
            word.forget()
            if (heard && alive) answer() else Thread.sleep(300)
        }
        word.close()
    }

    /** Nobody else needs the microphone: no voice card, no call in any app. */
    private fun quiet(): Boolean = graph.mic.free() && graph.comms.call.value == null && (getSystemService(AUDIO_SERVICE) as AudioManager).mode == AudioManager.MODE_NORMAL

    @SuppressLint("MissingPermission")
    private fun listen(word: WakeWord): Boolean {
        val chunk = WakeWord.RATE / 10
        val size = maxOf(AudioRecord.getMinBufferSize(WakeWord.RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT), chunk * 8)
        val r = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, WakeWord.RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, size)
        // Takes the car's own music out of the sound, on units that can.
        var echo: AcousticEchoCanceler? = null
        try {
            if (r.state != AudioRecord.STATE_INITIALIZED) { Thread.sleep(3_000); return false }
            if (AcousticEchoCanceler.isAvailable()) echo = runCatching { AcousticEchoCanceler.create(r.audioSessionId)?.also { it.enabled = true } }.getOrNull()
            graph.mic.held = true
            r.startRecording()
            val raw = ShortArray(chunk)
            var count = 0
            while (alive) {
                val n = r.read(raw, 0, chunk)
                if (n <= 0) { Thread.sleep(500); return false }
                if (!graph.mic.free() || ++count % 5 == 0 && !quiet()) return false
                if (word.heard(FloatArray(n) { raw[it] / 32768f })) return true
            }
            return false
        } finally {
            runCatching { echo?.release() }
            runCatching { r.stop() }
            r.release()
        }
    }

    private fun answer() {
        // Long enough for Dashscape to come up and open its own microphone. If it can't, the word works again after that.
        graph.mic.rest(4_000)
        runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 60).let { it.startTone(ToneGenerator.TONE_PROP_ACK, 160); Thread.sleep(220); it.release() } }
        MainActivity.front(this, talk = true)
    }

    companion object {
        private const val CHANNEL = "wake"

        fun sync(context: Context) {
            val on = context.graph.store.config.value.wake && context.graph.wakePack.state.value.ready && context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
            val i = Intent(context, WakeService::class.java)
            if (on) runCatching { ContextCompat.startForegroundService(context, i) } else context.stopService(i)
        }
    }
}
