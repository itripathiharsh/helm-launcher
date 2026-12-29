package com.helm.launcher.system

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Handler
import android.os.HandlerThread
import androidx.core.content.edit
import com.helm.launcher.MainActivity
import com.helm.launcher.data.CarBook
import com.helm.launcher.data.ConfigStore
import com.helm.launcher.data.HelmConfig
import com.helm.launcher.data.Papers
import com.helm.launcher.data.Words
import com.helm.launcher.map.Voice
import com.helm.launcher.ui.toDisplaySpeed
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import kotlin.math.sqrt

enum class NoticeKind { Break, Paper, Tag, Engine, Hot, Battery }

/** Something the driver should know, with at most one useful thing to do about it. */
data class Notice(val kind: NoticeKind, val title: String, val detail: String)

/** The limit that counts now: the driver's own or the road's, whichever is lower. In the driver's unit, 0 when there is none. */
fun HelmConfig.limitNow(road: Road): Int = listOfNotNull(speedAlert.takeIf { it > 0 }, posted(road)).minOrNull() ?: 0
fun HelmConfig.posted(road: Road): Int? = road.limitKmh?.takeIf { roadLimits }?.let { (it / 3.6f * speedUnit.perMps).roundToInt() }

/** Looks after the driver during a drive, whichever app is in front. */
class CoPilot(
    private val context: Context, private val scope: CoroutineScope, private val drive: DriveRepo, private val store: ConfigStore,
    private val voice: Voice, private val controls: Controls, private val comms: Comms, private val roads: Roads, health: StateFlow<Health>,
) {
    private val prefs = context.getSharedPreferences("copilot", Context.MODE_PRIVATE)
    private val config get() = store.config.value
    private val _notice = MutableStateFlow<Notice?>(null)
    val notice: StateFlow<Notice?> = _notice.asStateFlow()

    private val _crash = MutableStateFlow(false)
    /** Something that looked like a crash, until the driver says it wasn't or help is on the screen. */
    val crash: StateFlow<Boolean> = _crash.asStateFlow()

    private val breaks = BreakWatch(prefs.getLong("since", 0L), prefs.getLong("moved", 0L))
    private val louder = SpeedVolume(prefs.getInt("added", 0))
    private var saved = 0L
    private var slowSince = 0L
    private var armed = true
    private var toldCam: Cam? = null

    fun dismiss() { _notice.value = null }

    private fun moved(d: DriveState, now: Long) {
        roads.moved(d, now)
        val mps = d.speedMps ?: return
        val c = config
        if (now - saved > 30_000) { saved = now; prefs.edit { putLong("since", breaks.since); putLong("moved", breaks.movedAt); putInt("added", louder.added) } }
        breaks.fix(mps, now, c.breakAfter)?.let { min ->
            val time = if (min >= 60) if (min % 60 == 0) "${min / 60} h" else "${min / 60} h ${min % 60} min" else "$min min"
            tell(Notice(NoticeKind.Break, "Time for a break?", "You have been driving for $time"), aloud = true)
        }
        if (mps < 1f) { if (slowSince == 0L) slowSince = now } else slowSince = 0L
        // A red light is no reason to turn the music down.
        if (slowSince == 0L || now - slowSince > 20_000) volume(mps * 3.6f)
        chime(c, mps)
        camera(c)
        if (crashes?.speed(mps, now) == true) crashed()
    }

    private fun volume(kmh: Float) {
        if (config.speedVolume == 0 && louder.added == 0) return
        if (comms.call.value != null) return
        val by = louder.step(kmh, config.speedVolume, controls.volumeStep(), controls.volumeSteps)
        if (by != 0) { controls.setVolumeStep(controls.volumeStep() + by); prefs.edit { putInt("added", louder.added) } }
    }

    /** One beep on the way past the limit, then quiet until the car has clearly slowed again. */
    private fun chime(c: HelmConfig, mps: Float) {
        val limit = c.limitNow(roads.road.value)
        if (limit <= 0) return
        val v = c.toDisplaySpeed(mps)
        if (v < limit - 3) armed = true
        else if (v > limit + 0.5f && armed) { armed = false; if (c.speedAlertSound) beep(ToneGenerator.TONE_PROP_BEEP2) }
    }

    private fun camera(c: HelmConfig) {
        val cam = roads.camera
        val m = roads.road.value.cameraM
        if (cam == null || m == null || cam === toldCam) return
        toldCam = cam
        val (v, u) = com.helm.launcher.map.Guide.shown(m.toDouble(), c.speedUnit)
        if (c.voice) { val t = "Speed camera in $v $u"; voice.say(Words.tr(t), t) } else beep(ToneGenerator.TONE_PROP_BEEP2)
    }

    private fun beep(tone: Int) {
        scope.launch { runCatching { val g = ToneGenerator(AudioManager.STREAM_MUSIC, 70); try { g.startTone(tone, 250); delay(300) } finally { g.release() } } }
    }

    private fun tell(n: Notice, aloud: Boolean) {
        _notice.value = n
        if (aloud && config.voice) voice.say(Words.tr(n.title) + " " + Words.tr(n.detail), n.title + " " + n.detail)
    }

    // --- Papers ---

    /** Called while parked with Dashscape on the screen, which is when something can be done about it. */
    fun remind(now: Long) {
        if (_notice.value != null) return
        val c = config
        val due = c.papers.map { it to Papers.daysLeft(it.until, now) }.sortedBy { it.second }.firstOrNull { (p, days) -> Papers.stage(days) > prefs.getInt("${p.kind.name}-${p.until}", 0) }
        if (due != null) {
            prefs.edit { putInt("${due.first.kind.name}-${due.first.until}", Papers.stage(due.second)) }
            _notice.value = Notice(NoticeKind.Paper, Papers.say(due.first, now), "Once it is renewed, change the date in Settings, My car")
            return
        }
        val tag = c.tag?.takeIf { it.isLow && prefs.getLong("tag", 0L) != it.at } ?: return
        prefs.edit { putLong("tag", tag.at) }
        _notice.value = Notice(NoticeKind.Tag, "FASTag is low", "${CarBook.currency()}${tag.balance.roundToInt()} left. Recharge it before the next toll.")
    }

    // --- The car's own computer ---

    private var hot = false
    private var weakSince = 0L

    private fun car(h: Health) {
        if (h.link != LinkState.On || h.demo) { weakSince = 0L; return }
        val temp = h.coolant
        if (temp != null) {
            if (temp >= 113 && !hot) { hot = true; tell(Notice(NoticeKind.Hot, "The engine is too hot", "Stop as soon as it is safe and let it cool down. $temp °C"), aloud = true) }
            else if (temp < 104) hot = false
        }
        val volts = h.volts
        val now = System.currentTimeMillis()
        if (h.running && volts != null && volts < 12f) { if (weakSince == 0L) weakSince = now } else weakSince = 0L
        if (weakSince != 0L && now - weakSince > 60_000 && now - prefs.getLong("weak", 0L) > CarBook.DAY) {
            prefs.edit { putLong("weak", now) }
            tell(Notice(NoticeKind.Battery, "The battery isn't charging", "Only ${"%.1f".format(volts)} V with the engine on. Have it looked at soon."), aloud = false)
        }
        val codes = h.codes ?: return
        val old = prefs.getStringSet("codes", emptySet()).orEmpty()
        if (codes.toSet() == old) return
        prefs.edit { putStringSet("codes", codes.toSet()) }
        val new = codes.firstOrNull { it !in old } ?: return
        tell(Notice(NoticeKind.Engine, "The car reports a problem", "$new: ${Words.tr(Obd.meaning(new))}"), aloud = false)
    }

    // --- Crash ---

    private val sensors = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val shake: Sensor? = sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    /** False on units without a motion sensor, or with one that can't feel a hard knock. */
    val canFeel: Boolean get() = shake != null && shake.maximumRange >= 19f
    private var crashes: CrashWatch? = null
    private var thread: HandlerThread? = null

    private val feeler = object : SensorEventListener {
        @SuppressLint("NewApi")
        override fun onSensorChanged(e: SensorEvent) {
            val (x, y, z) = e.values
            crashes?.knock(sqrt(x * x + y * y + z * z) - SensorManager.GRAVITY_EARTH, System.currentTimeMillis())
        }
        override fun onAccuracyChanged(s: Sensor?, a: Int) = Unit
    }

    private fun feel(on: Boolean) {
        if (!on || !canFeel) { sensors.unregisterListener(feeler); thread?.quitSafely(); thread = null; crashes = null; return }
        if (thread != null) return
        // Four times gravity, or as much as the sensor in this unit can feel.
        crashes = CrashWatch(minOf(39f, shake!!.maximumRange * 0.85f - SensorManager.GRAVITY_EARTH * 0.5f))
        thread = HandlerThread("feel").also { it.start(); sensors.registerListener(feeler, shake, SensorManager.SENSOR_DELAY_GAME, Handler(it.looper)) }
    }

    private fun crashed() {
        _crash.value = true
        MainActivity.front(context)
        val t = "Are you all right? If you are, tap I'm fine."
        voice.say(Words.tr(t), t)
    }

    /** Shows what would happen, without waiting for a real one. */
    fun tryCrash() = crashed()
    fun crashOver() { _crash.value = false; voice.hush() }

    // Last, because these start at once and need everything above.
    init {
        scope.launch { drive.state.collect { moved(it, System.currentTimeMillis()) } }
        // GPS falls silent when the car is parked indoors. The music must not stay loud because of it.
        scope.launch { drive.state.map { it.speedMps == null }.distinctUntilChanged().collectLatest { if (it) { delay(60_000); volume(0f) } } }
        scope.launch { health.collect(::car) }
        scope.launch { combine(store.config.map { it.crashWatch }.distinctUntilChanged(), drive.awake) { on, awake -> on && awake }.distinctUntilChanged().collect(::feel) }
        // Banks write when a toll was paid. The message is only looked at when a FASTag was set up here.
        scope.launch {
            comms.messages.collect { l ->
                val tag = config.tag ?: return@collect
                val m = l.firstOrNull { it.at > tag.at && Papers.balanceIn(it.text) != null } ?: return@collect
                store.update { c -> c.copy(tag = c.tag?.copy(balance = Papers.balanceIn(m.text)!!, at = m.at)) }
            }
        }
    }
}
