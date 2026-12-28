package com.helm.launcher.system

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** Something the driver can be told in plain words. */
class Trouble(val text: String) : Exception(text)

/**
 * One download at a time, however fast Stop and Download are pressed. A stopped one can hang on the network for a while:
 * the next waits for it, because two must never write the same file, and it can't change [state] any more.
 */
class OneAtATime<T>(private val scope: CoroutineScope, private val state: MutableStateFlow<T>) {
    private val files = Mutex()
    private var job: Job? = null
    private var turn = 0
    private var running = false

    /** [work] can say how far it is, and gives what to show at the end. */
    @Synchronized fun start(first: T, work: suspend (tell: (T) -> Unit) -> T) {
        if (running) return
        running = true
        val mine = ++turn
        state.value = first
        job = scope.launch(Dispatchers.IO) { files.withLock { val end = work { tell(mine, it) }; tell(mine, end, true) } }
    }

    @Synchronized private fun tell(mine: Int, now: T, end: Boolean = false) {
        if (mine != turn) return
        if (end) running = false
        state.value = now
    }

    @Synchronized fun stop(now: T) {
        turn++
        running = false
        job?.cancel()
        state.value = now
    }

    /** Something else with the same files, never in the middle of a download. */
    fun between(work: () -> Unit) { scope.launch(Dispatchers.IO) { files.withLock { work() } } }
}

/** Large files over a car's shaky connection. */
object Fetch {
    /** Fills [f] up to exactly [bytes]. What is there already from an earlier try stays, and only the rest is asked for. Call it off the main thread. */
    suspend fun into(f: File, url: String, bytes: Long, onPart: (Float) -> Unit) {
        if (f.length() > bytes) f.delete()
        if (f.length() == bytes) return
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 15_000
            c.readTimeout = 20_000
            c.setRequestProperty("Accept-Encoding", "identity")
            if (f.length() > 0) c.setRequestProperty("Range", "bytes=${f.length()}-")
            val more = when (c.responseCode) { 206 -> true; 200 -> false; else -> throw IOException("Answer ${c.responseCode}") }
            var got = if (more) f.length() else 0L
            var told = 0f
            c.inputStream.use { s ->
                FileOutputStream(f, more).use { out ->
                    val b = ByteArray(64 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val n = s.read(b)
                        // Reading can take a while, and Stop may have been pressed meanwhile.
                        currentCoroutineContext().ensureActive()
                        if (n < 0) break
                        got += n
                        if (got > bytes) break
                        out.write(b, 0, n)
                        val part = got.toFloat() / bytes
                        if (part - told >= 0.01f) { told = part; onPart(part) }
                    }
                }
            }
            if (got < bytes) throw IOException("Cut short")
        } finally { c.disconnect() }
    }

    fun sum(f: File): String {
        val d = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { s -> val b = ByteArray(64 * 1024); while (true) { val n = s.read(b); if (n < 0) break; d.update(b, 0, n) } }
        return d.digest().joinToString("") { "%02x".format(it) }
    }
}
