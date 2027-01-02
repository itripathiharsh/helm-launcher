package com.helm.launcher.system

import com.helm.launcher.map.Net
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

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
        var lost = 0
        while (true) {
            val before = f.length()
            try { return once(f, url, bytes, onPart) }
            catch (e: Turned) { throw e }
            catch (e: IOException) {
                // A drop is normal in a car. Only when several tries in a row bring nothing at all is there no internet.
                lost = if (f.length() > before) 1 else lost + 1
                if (lost >= TRIES) throw e
                delay(pause * lost)
            }
        }
    }

    /** The server answered, but not with the file, so asking again is no use. */
    private class Turned(code: Int) : IOException("Answer $code")
    private const val TRIES = 6
    /** How long to wait after a drop, a little longer each time. */
    @Volatile internal var pause = 2_000L
    private val client by lazy { Net.client.newBuilder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS).build() }

    private suspend fun once(f: File, url: String, bytes: Long, onPart: (Float) -> Unit) {
        if (f.length() > bytes) f.delete()
        if (f.length() == bytes) return
        val ask = Request.Builder().url(url).header("Accept-Encoding", "identity").apply { if (f.length() > 0) header("Range", "bytes=${f.length()}-") }.build()
        client.newCall(ask).execute().use { c ->
            val more = when (c.code) { 206 -> true; 200 -> false; else -> throw Turned(c.code) }
            var got = if (more) f.length() else 0L
            var told = 0f
            c.body!!.byteStream().use { s ->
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
        }
    }

    fun sum(f: File): String {
        val d = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { s -> val b = ByteArray(64 * 1024); while (true) { val n = s.read(b); if (n < 0) break; d.update(b, 0, n) } }
        return d.digest().joinToString("") { "%02x".format(it) }
    }
}
