package com.helm.launcher.system

import android.content.ContentProviderClient
import android.content.Context
import android.os.Bundle
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** How far Dashscape can see into CarReadout. */
enum class Sister { /** Not installed. */ None, /** Installed, but from before it could share. */ Old, /** New enough, but it shares only with a released Dashscape, and this is a test version. */ Refused, /** Shares, but was never connected to a car. */ NoAdapter, Ready }

/**
 * Brings the car's values over from CarReadout, which stays in the background. While Dashscape holds on to it, Android keeps
 * it running, and CarReadout connects to the adapter that was chosen there.
 */
class ReadoutLink(private val context: Context, scope: CoroutineScope, installed: StateFlow<List<com.helm.launcher.system.AppInfo>>, awake: StateFlow<Boolean>) {
    private val _sister = MutableStateFlow(Sister.None)
    val sister: StateFlow<Sister> = _sister.asStateFlow()
    private val _health = MutableStateFlow(Health())
    val health: StateFlow<Health> = _health.asStateFlow()

    /** Raised to try the adapter again at once. */
    private val again = MutableStateFlow(0)
    fun retry() { again.value++ }

    init {
        scope.launch {
            val there = installed.map { l -> l.any { it.pkg == Readout.PKG } }.distinctUntilChanged()
            combine(there, awake, again) { a, b, n -> Triple(a, b, n) }.collectLatest { (here, on, _) ->
                if (!here) { _sister.value = Sister.None; _health.value = Health(); return@collectLatest }
                if (!on) { _health.value = Health(); return@collectLatest }
                withContext(Dispatchers.IO) { follow() }
            }
        }
    }

    private suspend fun follow() {
        var client: ContentProviderClient? = null
        val tries = Tries()
        try {
            while (true) {
                if (client == null) client = runCatching { context.contentResolver.acquireUnstableContentProviderClient(AUTHORITY) }.getOrNull()
                var refused = false
                val said = client?.let { c -> runCatching { c.call("read", null, null) }.onFailure { refused = it is SecurityException; Log.i("Dashscape", "CarReadout: ${it.javaClass.simpleName}") }.getOrNull() }
                if (said == null) {
                    // Updated or stopped just now, or a version that can't share.
                    client?.close(); client = null
                    _sister.value = if (refused) Sister.Refused else Sister.Old; _health.value = Health()
                    delay(if (refused) 300_000 else 20_000); continue
                }
                val h = read(said)
                _sister.value = if (said.getBoolean("hasAdapter") || h.link == LinkState.On) Sister.Ready else Sister.NoAdapter
                _health.value = h
                if (_sister.value == Sister.Ready && tries.due(h.link, System.currentTimeMillis())) runCatching { client.call("connect", null, null) }
                delay(if (h.link == LinkState.On) 700 else 2_500)
            }
        } finally { client?.close() }
    }

    /** When to ask for the car: at once, then less and less often. Someone who disconnected in CarReadout meant it. */
    internal class Tries {
        private var next = 0L
        private var wait = 15_000L
        private var met = false
        fun due(link: LinkState, now: Long): Boolean {
            if (link == LinkState.On) { met = true; next = now + 15_000; wait = 15_000 }
            if (link == LinkState.On || link == LinkState.Looking || now < next || met && link == LinkState.Off) return false
            next = now + wait; wait = (wait * 2).coerceAtMost(300_000)
            return true
        }
    }

    companion object {
        const val AUTHORITY = Readout.PKG + ".live"

        internal fun read(b: Bundle): Health {
            val link = when (b.getString("state")) { "on" -> LinkState.On; "connecting" -> LinkState.Looking; "failed" -> LinkState.NoAnswer; else -> LinkState.Off }
            if (link != LinkState.On) return Health(link, from = Teller.Readout)
            fun num(k: String): Double? = if (b.containsKey(k)) b.getDouble(k).takeIf { it.isFinite() } else null
            val rpm = num("rpm")?.toInt()
            val words = b.getStringArrayList("codeWords").orEmpty()
            val codes = b.getStringArrayList("codes")
            return Health(
                link, (rpm ?: 0) > 300, num("coolant")?.toInt(), num("volts")?.toFloat(), num("fuel")?.toInt()?.coerceIn(0, 100), num("litresPerHour")?.toFloat(), num("kmPerLitre")?.toFloat(), num("litres") ?: 0.0,
                b.getBoolean("engineLight"), codes, rpm, num("kmh")?.toInt(), num("load")?.toInt()?.coerceIn(0, 100), if (b.containsKey("redline")) b.getInt("redline") else null,
                if (b.containsKey("score")) b.getInt("score") else null, b.getString("car"), b.getBoolean("demo"), codes.orEmpty().mapIndexedNotNull { i, c -> words.getOrNull(i)?.takeIf { it.isNotBlank() }?.let { c to it } }.toMap(), Teller.Readout,
            )
        }
    }
}
