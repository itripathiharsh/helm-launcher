package com.helm.launcher.system

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import com.helm.launcher.data.Adapter
import com.helm.launcher.data.HelmConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

enum class LinkState { Off, Looking, NoAnswer, On }

/** Who the values come from. */
enum class Teller { Own, Readout }

/** What the car says about itself. Null is something this car or adapter doesn't tell. */
data class Health(
    val link: LinkState = LinkState.Off, val running: Boolean = false, val coolant: Int? = null, val volts: Float? = null, val fuelPercent: Int? = null,
    val litresPerHour: Float? = null, val kmPerLitre: Float? = null, val litres: Double = 0.0, val warning: Boolean = false, val codes: List<String>? = null,
    val rpm: Int? = null, val kmh: Int? = null, val load: Int? = null, val redline: Int? = null, val score: Int? = null, val car: String? = null,
    /** CarReadout's pretend car. Shown as such, and never warned about. */
    val demo: Boolean = false, val words: Map<String, String> = emptyMap(), val from: Teller = Teller.Own,
)

/** Reads the car's own computer through a Bluetooth adapter in its diagnostics socket. It only ever asks; it never changes anything in the car. */
class CarLink(private val context: Context, private val scope: CoroutineScope, private val config: StateFlow<HelmConfig>, awake: StateFlow<Boolean>, sister: StateFlow<Sister> = MutableStateFlow(Sister.None)) {
    private val _health = MutableStateFlow(Health())
    val health: StateFlow<Health> = _health.asStateFlow()

    /** An adapter talks to one app at a time, so Dashscape lets go of it while CarReadout is open. */
    val lent = MutableStateFlow(false)

    init {
        scope.launch {
            combine(config.map { it.adapter }.distinctUntilChanged(), awake, lent, sister) { a, on, away, s -> a.takeIf { on && !away && s != Sister.Ready } }.distinctUntilChanged().collectLatest { a ->
                if (a == null) { _health.value = Health(); return@collectLatest }
                var wait = 5_000L
                while (true) {
                    _health.value = Health(if (_health.value.link == LinkState.NoAnswer) LinkState.NoAnswer else LinkState.Looking)
                    val talked = withContext(Dispatchers.IO) { runCatching { visit(a) }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it; Log.i("Dashscape", "Car adapter: ${it.javaClass.simpleName}") }.getOrDefault(false) }
                    _health.value = Health(LinkState.NoAnswer)
                    wait = if (talked) 5_000L else (wait * 2).coerceAtMost(60_000L)
                    delay(wait)
                }
            }
        }
    }

    fun allowed() = Build.VERSION.SDK_INT < 31 || context.checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    /** Everything paired with this unit in Android's Bluetooth settings. */
    @SuppressLint("MissingPermission")
    fun paired(): List<Adapter> = if (!allowed()) emptyList() else runCatching { bluetooth()?.bondedDevices.orEmpty().map { Adapter(it.name ?: it.address, it.address) } }.getOrDefault(emptyList())
        // The likely ones first. They are nearly always called something like this.
        .sortedWith(compareBy({ !LIKELY.containsMatchIn(it.name) }, { it.name.lowercase() }))

    private fun bluetooth() = context.getSystemService(BluetoothManager::class.java)?.adapter

    /** Returns once the connection is lost. True when the adapter answered at all. */
    @SuppressLint("MissingPermission")
    private suspend fun visit(a: Adapter): Boolean {
        if (!allowed()) return false
        val b = bluetooth()?.takeIf { it.isEnabled } ?: return false
        val socket = open(b.getRemoteDevice(a.address)) ?: return false
        try { return listen(Elm(socket.inputStream, socket.outputStream)) } finally { runCatching { socket.close() } }
    }

    @SuppressLint("MissingPermission")
    private fun open(d: BluetoothDevice): BluetoothSocket? {
        for (make in listOf<(UUID) -> BluetoothSocket>(d::createRfcommSocketToServiceRecord, d::createInsecureRfcommSocketToServiceRecord)) {
            val s = runCatching { make(SERIAL) }.getOrNull() ?: continue
            if (runCatching { s.connect() }.isSuccess) return s
            runCatching { s.close() }
        }
        return null
    }

    internal suspend fun listen(elm: Elm, now: () -> Long = System::currentTimeMillis, rounds: Int = Int.MAX_VALUE, pause: Long = 900): Boolean {
        elm.ask("ATZ", 5_000) ?: return false
        for (c in listOf("ATE0", "ATL0", "ATS0", "ATH0", "ATSP0")) elm.ask(c) ?: return false
        var known = emptySet<Int>()
        var can = true
        var diesel = false
        val fuel = FuelCount()
        var silent = 0
        var round = 0
        var health = Health(LinkState.On)
        while (currentCoroutineContext().isActive && round < rounds) {
            if (known.isEmpty() && round % 10 == 0) {
                // The first question also makes the adapter find out how this car talks, which takes a while.
                known = Obd.known(elm.ask("0100", 12_000), 0)
                if (0x20 in known) known = known + Obd.known(elm.ask("0120"), 0x20)
                if (0x40 in known) known = known + Obd.known(elm.ask("0140"), 0x40)
                can = elm.ask("ATDPN")?.trim()?.removePrefix("A")?.firstOrNull()?.digitToIntOrNull(16)?.let { it >= 6 } ?: true
                if (0x51 in known) diesel = Obd.data(elm.ask("0151"), 0x51)?.firstOrNull() == 4
            }
            suspend fun get(pid: Int): IntArray? = if (pid !in known) null else elm.ask("01%02X".format(pid)).also { if (it == null) silent++ else silent = 0 }.let { Obd.data(it, pid) }
            val rpm = Obd.rpm(get(0x0C))
            val kmh = Obd.kmh(get(0x0D))
            val burnt = Obd.litresPerHour(get(0x5E)) ?: if (diesel) null else Obd.air(get(0x10))?.let(Obd::petrolFromAir)
            fuel.add(burnt, kmh, now())
            health = health.copy(rpm = rpm, kmh = kmh, running = (rpm ?: 0) > 300, litresPerHour = burnt, kmPerLitre = fuel.kmPerLitre, litres = fuel.litres)
            if (round % 10 == 0) {
                val volts = elm.ask("ATRV") ?: return true
                health = health.copy(volts = Obd.volts(volts), coolant = Obd.celsius(get(0x05)), fuelPercent = Obd.percent(get(0x2F)))
                // The car went to sleep: start over once it wakes up.
                if (rpm == null && known.isNotEmpty() && round > 0) known = emptySet()
            }
            if (known.isNotEmpty() && round % 300 == 0) {
                val light = Obd.light(get(0x01))
                health = health.copy(warning = light?.first == true, codes = Obd.codes(elm.ask("03", 6_000), can))
            }
            if (silent > 5) return true
            _health.value = health
            round++
            delay(pause)
        }
        return true
    }

    private companion object {
        val SERIAL: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
        val LIKELY = Regex("obd|elm|vgate|v-?link|car|scan", RegexOption.IGNORE_CASE)
    }
}
