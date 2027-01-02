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
import com.helm.launcher.BuildConfig
import com.helm.launcher.MainActivity
import com.helm.launcher.R
import com.helm.launcher.data.Words
import com.helm.launcher.graph
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.KeywordSpotter
import com.k2fsa.sherpa.onnx.KeywordSpotterConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineRecognizer
import com.k2fsa.sherpa.onnx.OnlineRecognizerConfig
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.io.File
import kotlin.concurrent.thread

/** Who may use the microphone right now. "Hey Dashscape" always steps aside for everything else. */
class Mic {
    /** Dashscape's voice card is open, so the driver is already being heard. */
    @Volatile var talking = false
    @Volatile private var restUntil = 0L
    /** "Hey Dashscape" holds the microphone at this moment. */
    @Volatile var held = false
    /** The driver is trying the new name: it is only counted here, and nothing opens. */
    @Volatile var trying = false
    val tries = MutableStateFlow(0)
    /** While the driver teaches the name: what the engine wrote down for each call so far. Null when nothing is being taught. */
    val lesson = MutableStateFlow<List<List<String>>?>(null)
    /** A call was heard and is being worked on. */
    val thinking = MutableStateFlow(false)

    /** For voice typing in a window of its own, which doesn't say when it is done. */
    fun rest(ms: Long) { restUntil = SystemClock.elapsedRealtime() + ms }
    fun free() = !talking && SystemClock.elapsedRealtime() > restUntil
}

/** Finds "Hey Dashscape" in sound, on the unit itself. No recording is kept or sent. */
class WakeWord(files: File) {
    private val parts by lazy { File(files, "tokens.txt").readLines().map { it.substringBeforeLast(' ') }.filterNot { it.startsWith("<") } }
    /** The driver's own name for Dashscape, next to "Hey Dashscape". */
    var name = ""
        private set
    var taught = emptyList<String>()
        private set
    private var call = CALL
    private val model = OnlineModelConfig(transducer = OnlineTransducerModelConfig("$files/encoder.onnx", "$files/decoder.onnx", "$files/joiner.onnx"), tokens = "$files/tokens.txt", numThreads = 1, modelType = "zipformer2")
    private val spotter = KeywordSpotter(KeywordSpotterConfig(
        FeatureConfig(RATE, 80, 0f),
        model,
        // How much it leans towards the words, and how sure it must be. These two are for the old "Hey Helm"; CALL brings its own.
        8, "$files/keywords.txt", 2f, 0.15f, 1,
    ))
    private var stream = spotter.createStream(call)

    /** What was called: [OWN], or the name Dashscape came with. Null when nothing was. */
    fun heard(sound: FloatArray): String? {
        stream.acceptWaveform(sound, RATE)
        while (spotter.isReady(stream)) {
            spotter.decode(stream)
            val word = spotter.getResult(stream).keyword
            if (word.isNotEmpty()) { spotter.reset(stream); return word }
        }
        return null
    }

    fun forget() { stream.release(); stream = spotter.createStream(call) }
    /** "Hey Dashscape" goes on working, so a name that is hard to hear never locks anyone out. */
    fun answerTo(own: String, said: List<String> = emptyList()) {
        name = own
        taught = said
        val before = stream
        call = listOfNotNull(CALL, CallName.lines(own, parts, said)).joinToString("/")
        stream = runCatching { spotter.createStream(call) }.getOrElse { call = CALL; spotter.createStream(call) }
        before.release()
    }
    fun close() { stream.release(); spotter.release(); pen?.release() }

    /** The same engine writing down all it hears, for the driver's own way of saying the name. Only there once a name is taught. */
    private var pen: OnlineRecognizer? = null

    /** What the engine writes down for one [call]. The call itself isn't kept. */
    fun write(call: ShortArray, lift: Float = 1f, shift: Int = 0): String {
        val p = pen ?: OnlineRecognizer(OnlineRecognizerConfig(FeatureConfig(RATE, 80, 0f), model)).also { pen = it }
        val gain = lift * Loudness.VOICE / Takes.level(call)
        val s = p.createStream()
        try {
            s.acceptWaveform(FloatArray(shift + call.size + RATE / 2) { i -> call.getOrNull(i - shift)?.let { (it / 32768f * gain).coerceIn(-1f, 1f) } ?: 0f }, RATE)
            while (p.isReady(s)) p.decode(s)
            return p.getResult(s).tokens.joinToString(" ") { if (it.startsWith(" ")) "▁" + it.drop(1) else it }
        } finally { s.release() }
    }

    /** One [call] listened to in a few ways, so a little more or less voice later makes no difference. */
    fun learn(call: ShortArray): List<String> = listOf(0.4f to 0, 1f to 0, 1f to 320, 2.5f to 160).map { (lift, shift) -> write(call, lift, shift) }.filter { it.isNotBlank() }.distinct()

    /** Whether one short [call] is the name, the way it was taught. */
    @JvmOverloads fun isName(call: ShortArray, music: Boolean = false): Boolean {
        if (taught.isEmpty()) return false
        for ((lift, shift) in if (music) MORE else ONCE) {
            val said = write(call, lift, shift)
            if (CallName.same(said, taught) || music && CallName.near(said, name)) return true
            // Each more try takes as long as the call itself, so only for what sounds a little like the name.
            if (!CallName.maybe(said, name)) return false
        }
        Log.i("Dashscape", "Almost the name")
        return false
    }

    companion object {
        const val RATE = 16_000
        const val OWN = "OWN"
        private val ONCE = listOf(1f to 0)
        /** A little louder or later, and the engine often gets what it missed. */
        private val MORE = listOf(1f to 0, 0.4f to 160, 2f to 320)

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
        // Not in the background: Android gives those very little of a busy unit, and the call gets lost in the queue.
        Process.setThreadPriority(EAR)
        // Getting the engine ready takes a core for two seconds. The opening and the first look at the cockpit come first.
        while (alive && graph.welcome.on.value) Thread.sleep(300)
        Thread.sleep(1_500)
        if (!alive) return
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
            graph.store.config.value.let { if (it.wakeName != word.name || it.wakeTaught != word.taught) word.answerTo(it.wakeName, it.wakeTaught) }
            val heard = runCatching { listen(word) }.onFailure { Log.w("Dashscape", "Hey Dashscape lost the microphone", it) }.getOrNull()
            graph.mic.held = false
            word.forget()
            if (heard != null && alive) answer(heard) else Thread.sleep(300)
        }
        word.close()
    }

    /** Nobody else needs the microphone: no voice card, no call in any app. */
    private fun quiet(): Boolean = graph.mic.free() && graph.comms.call.value == null && (getSystemService(AUDIO_SERVICE) as AudioManager).mode == AudioManager.MODE_NORMAL

    /** Kept from one time to the next: the way of the music through the cabin stays about the same. */
    private val cabin = Echo()

    @SuppressLint("MissingPermission")
    private fun listen(word: WakeWord): String? {
        val chunk = WakeWord.RATE / 10
        fun open(channels: Int): AudioRecord {
            val mask = if (channels == 2) AudioFormat.CHANNEL_IN_STEREO else AudioFormat.CHANNEL_IN_MONO
            val size = maxOf(AudioRecord.getMinBufferSize(WakeWord.RATE, mask, AudioFormat.ENCODING_PCM_16BIT), chunk * 30 * channels)
            return AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, WakeWord.RATE, mask, AudioFormat.ENCODING_PCM_16BIT, size)
        }
        // Two channels, because one of them may be a copy of the music. See [Echo].
        val both = runCatching { open(2) }.getOrNull()?.let { if (it.state == AudioRecord.STATE_INITIALIZED) it else { it.release(); null } }
        val r = both ?: open(1)
        // Takes the car's own music out of the sound, on units that can.
        var echo: AcousticEchoCanceler? = null
        try {
            if (r.state != AudioRecord.STATE_INITIALIZED) { Thread.sleep(3_000); return null }
            if (both == null && AcousticEchoCanceler.isAvailable()) echo = runCatching { AcousticEchoCanceler.create(r.audioSessionId)?.also { it.enabled = true } }.getOrNull()
            graph.mic.held = true
            r.startRecording()
            val wide = ShortArray(if (both != null) chunk * 2 else 0)
            var raw = ShortArray(chunk)
            val audio = getSystemService(AUDIO_SERVICE) as AudioManager
            val prefs = getSharedPreferences("wake", MODE_PRIVATE)
            var copyAt = prefs.getInt("copy", Copy.NONE)
            val copy = Copy(copyAt)
            val cabin = cabin
            var playing = audio.isMusicActive
            var count = 0
            val loudness = Loudness()
            val takes = Takes()
            val gate = Gate()
            var since = 0L
            var read = 0L
            while (alive) {
                var n = if (both == null) r.read(raw, 0, chunk) else r.read(wide, 0, wide.size)
                if (n <= 0) { Thread.sleep(500); return null }
                if (since == 0L) since = SystemClock.elapsedRealtime() else read += if (both == null) n else n / 2
                if (both != null) {
                    if (count % 5 == 0) playing = audio.isMusicActive
                    val at = copy.find(wide, n, playing)
                    if (at != copyAt) { copyAt = at; prefs.edit { putInt("copy", at) }; Log.i("Dashscape", "Copy of the music: $at") }
                    raw = if (at != Copy.NONE && playing) cabin.clean(wide, n, at) else if (at != Copy.NONE) ShortArray(n / 2) { wide[2 * it + 1 - at] } else ShortArray(n / 2) { ((wide[2 * it] + wide[2 * it + 1]) / 2).toShort() }
                    n /= 2
                }
                if (!graph.mic.free() || ++count % 5 == 0 && !quiet() || graph.store.config.value.let { it.wakeName != word.name || it.wakeTaught != word.taught }) return null
                val call = if (word.taught.isNotEmpty() || graph.mic.lesson.value != null) takes.hear(raw, n, playing) else null
                if (graph.mic.lesson.value != null) { if (call != null) { learn(word, call); return null }; continue }
                for (sound in gate.pass(raw, n, loudness.even(raw, n), playing)) word.heard(sound)?.let { return it }
                if (gate.shut) word.forget()
                gate.share()?.let {
                    val at = SystemClock.elapsedRealtime()
                    Log.i("Dashscape", "Listened to $it% of the last minute, ${at - since - read * 1000 / WakeWord.RATE} ms lost")
                    since = at; read = 0
                }
                // A second ear for a name said on its own: it takes a second, but knows the driver better.
                if (call != null && word.isName(call, playing)) return WakeWord.OWN
            }
            return null
        } finally {
            runCatching { echo?.release() }
            runCatching { r.stop() }
            r.release()
        }
    }

    private fun learn(word: WakeWord, call: ShortArray) {
        graph.mic.thinking.value = true
        Process.setThreadPriority(Process.THREAD_PRIORITY_DEFAULT)
        val said = try { word.learn(call) } finally { Process.setThreadPriority(EAR); graph.mic.thinking.value = false }
        val before = graph.mic.lesson.value ?: return
        if (CallName.taught(listOf(said, said)).isEmpty()) return
        val all = before + listOf(said)
        if (all.size < CallName.LESSONS) { graph.mic.lesson.compareAndSet(before, all); return }
        val keep = CallName.taught(all)
        if (keep.isEmpty()) { graph.mic.lesson.value = emptyList(); return }
        if (graph.mic.lesson.compareAndSet(before, null)) graph.scope.launch { graph.store.update { it.copy(wakeTaught = keep) } }
    }

    private fun answer(heard: String) {
        if (graph.mic.trying) { if (heard == WakeWord.OWN || word().isEmpty()) graph.mic.tries.value++; return }
        // Long enough for Dashscape to come up and open its own microphone. If it can't, the word works again after that.
        graph.mic.rest(4_000)
        runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 60).let { it.startTone(ToneGenerator.TONE_PROP_ACK, 160); Thread.sleep(220); it.release() } }
        MainActivity.front(this, talk = true)
    }

    private fun word() = graph.store.config.value.wakeName

    companion object {
        private const val CHANNEL = "wake"
        private const val EAR = Process.THREAD_PRIORITY_LESS_FAVORABLE

        fun sync(context: Context) {
            if (BuildConfig.PLAY) return
            val on = context.graph.store.config.value.wake && context.graph.wakePack.state.value.ready && context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
            val i = Intent(context, WakeService::class.java)
            if (on) runCatching { ContextCompat.startForegroundService(context, i) } else context.stopService(i)
        }
    }
}
