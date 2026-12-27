package com.helm.launcher.map

import com.helm.launcher.system.metersBetween
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.cos

/** [total] is 0 unless an area is being saved now. [missed] counts what the last download couldn't get. */
data class Offline(val bytes: Long = 0, val done: Int = 0, val total: Int = 0, val missed: Int = 0) {
    val running get() = total > 0
}

/** Saves the streets around a place, so they are there without internet. Android never clears these by itself. */
class OfflineMap(private val scope: CoroutineScope, private val tiles: OnlineTiles) {
    private val _state = MutableStateFlow(Offline())
    val state: StateFlow<Offline> = _state.asStateFlow()
    private var job: Job? = null

    init { scope.launch(Dispatchers.IO) { val b = tiles.savedBytes(); _state.update { it.copy(bytes = b) } } }

    fun save(lat: Double, lon: Double, km: Int) {
        if (_state.value.running) return
        val all = around(lat, lon, km)
        _state.update { it.copy(done = 0, total = all.size, missed = 0) }
        job = scope.launch(Dispatchers.IO) {
            val next = AtomicInteger()
            val missed = AtomicInteger()
            try {
                // Three at a time: quick enough, and kind to a free server.
                coroutineScope {
                    repeat(3) {
                        launch {
                            while (true) {
                                // No internet at all: stop instead of trying every single tile.
                                val k = all.getOrNull(next.getAndIncrement())?.takeIf { missed.get() < 25 } ?: break
                                val ok = tiles.keep(k.z, k.x, k.y)
                                if (!ok) missed.incrementAndGet()
                                _state.update { it.copy(done = it.done + 1) }
                            }
                        }
                    }
                }
            } finally {
                val b = tiles.savedBytes()
                _state.update { Offline(bytes = b, missed = missed.get()) }
            }
        }
    }

    fun cancel() { job?.cancel() }

    fun delete() {
        if (_state.value.running) return
        scope.launch(Dispatchers.IO) { tiles.dropSaved(); _state.value = Offline(bytes = tiles.savedBytes()) }
    }

    companion object {
        /** Every tile that touches a circle of [km] around the place, nearest and coarsest first. */
        fun around(lat: Double, lon: Double, km: Int): List<TileKey> {
            val dLat = km / 111.32
            val dLon = km / (111.32 * cos(Math.toRadians(lat)).coerceAtLeast(0.05))
            return (4..TileKey.DATA_ZOOM).flatMap { z ->
                val n = 1 shl z
                fun col(l: Double) = (Mercator.x(l) * n).toInt()
                fun row(l: Double) = (Mercator.y(l) * n).toInt().coerceIn(0, n - 1)
                val here = col(lon) to row(lat)
                (row(lat + dLat)..row(lat - dLat)).flatMap { y -> (col(lon - dLon)..col(lon + dLon)).map { x -> x to y } }
                    .filter { (x, y) ->
                        // The nearest point of the tile, so the corners outside the circle are left out.
                        val px = Mercator.lon((Mercator.x(lon)).coerceIn(x.toDouble() / n, (x + 1.0) / n))
                        val py = Mercator.lat((Mercator.y(lat)).coerceIn(y.toDouble() / n, (y + 1.0) / n))
                        metersBetween(lat, lon, py, px) <= km * 1000.0
                    }
                    .sortedBy { (x, y) -> (x - here.first) * (x - here.first) + (y - here.second) * (y - here.second) }
                    .map { (x, y) -> TileKey(z, x.mod(n), y) }
            }.distinct()
        }
    }
}
