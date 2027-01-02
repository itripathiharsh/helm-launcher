package com.helm.launcher.map

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.selects.onTimeout
import kotlinx.coroutines.selects.select
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Dispatcher
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

/** Where the addresses of servers are kept between drives. */
internal interface Book { fun read(host: String): String?; fun write(host: String, line: String?) }

internal class PrefsBook(context: Context) : Book {
    private val prefs = context.getSharedPreferences("servers", Context.MODE_PRIVATE)
    override fun read(host: String): String? = prefs.getString(host, null)
    override fun write(host: String, line: String?) = prefs.edit().apply { if (line == null) remove(host) else putString(host, line) }.apply()
}

/**
 * Looking up a server's address is a single small packet each way. On a head unit's weak Wi-Fi it often gets lost, and Android then waits
 * five seconds before it asks again. So the last good address is kept and used at once, and looked up again on the side.
 * A wrong address can't do harm: the server still has to prove its name on the secure connection.
 */
internal class Names(private val book: () -> Book?, private val clock: () -> Long = System::currentTimeMillis, private val aside: (() -> Unit) -> Unit = { Thread(it).start() }, private val ask: (String) -> List<InetAddress> = Dns.SYSTEM::lookup) : Dns {
    private val checked = ConcurrentHashMap<String, Long>()

    override fun lookup(hostname: String): List<InetAddress> {
        val kept = kept(hostname) ?: return fresh(hostname)
        val last = checked[hostname]
        if (last == null || clock() - last > HOUR) {
            checked[hostname] = clock()
            aside { try { fresh(hostname) } catch (_: IOException) { checked.remove(hostname) } }
        }
        return kept
    }

    fun knows(host: String) = kept(host) != null

    /** Nothing answered there, so the next request looks it up again. */
    fun forget(host: String) { checked.remove(host); book()?.write(host, null) }

    private fun fresh(host: String): List<InetAddress> = ask(host).also { found ->
        if (found.isEmpty()) throw UnknownHostException(host)
        checked[host] = clock()
        book()?.write(host, "${clock()} " + found.joinToString(" ") { it.hostAddress.orEmpty().substringBefore('%') })
    }

    private fun kept(host: String): List<InetAddress>? {
        val parts = book()?.read(host)?.split(' ') ?: return null
        val at = parts[0].toLongOrNull() ?: return null
        // The clock of a head unit can jump, so an address from the future is not trusted either.
        if (clock() - at !in 0..WEEK) return null
        // Written as numbers, so nothing is looked up here.
        return parts.drop(1).filter { it.isNotEmpty() }.map { InetAddress.getByAddress(host, InetAddress.getByName(it).address) }.ifEmpty { null }
    }

    private companion object { const val HOUR = 3_600_000L; const val WEEK = 7 * 24 * HOUR }
}

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
internal object Net {
    val names = Names({ Secure.context?.let(::PrefsBook) })

    val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS).readTimeout(12, TimeUnit.SECONDS)
            // One request per connection: when a packet is lost, only the request it belonged to has to wait.
            .protocols(listOf(Protocol.HTTP_1_1))
            .dispatcher(Dispatcher().apply { maxRequestsPerHost = 8 })
            .dns(names)
            .apply { Secure.sockets?.let { s -> sslSocketFactory(s, Secure.trust) } }
            .build()
    }

    fun request(url: String): Request? = runCatching { Request.Builder().url(url).header("User-Agent", "Dashscape-launcher/2.13 (Android)").build() }.getOrNull()

    /** Like [Http.ask], but it stops at once when it is no longer needed. */
    private suspend fun once(url: String): Reply {
        val call = client.newCall(request(url) ?: return Reply(null, Trouble.Refused))
        return suspendCancellableCoroutine { c ->
            c.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) { val r = Http.failed(call.request().url.host, e, call.isCanceled()); if (c.isActive) c.resume(r) }
                override fun onResponse(call: Call, response: Response) { val r = Http.read(response, 8_000_000); if (c.isActive) c.resume(r) }
            })
        }
    }

    /**
     * On a bad connection one request may hang for many seconds while the next one goes straight through. So when nothing has come after
     * a moment, the same is asked again beside it, three times at most, and the first answer counts.
     */
    suspend fun soon(url: String, patience: Long = 2_000): Reply = coroutineScope {
        val answers = Channel<Reply>(TRIES)
        var asked = 0
        var back = 0
        var last = Reply(null, Trouble.Offline)
        val jobs = mutableListOf<kotlinx.coroutines.Job>()
        fun more() { asked++; jobs += launch { answers.send(once(url)) } }
        more()
        while (back < asked) {
            val r = if (asked < TRIES) select<Reply?> { answers.onReceive { it }; onTimeout(patience * asked) { null } } else answers.receive()
            if (r == null) { more(); continue }
            back++
            last = r
            if (r.trouble != Trouble.Offline) break
            // Lost for certain, so there is no point in waiting; a short pause lets the connection come back.
            if (asked < TRIES) { delay(300); more() }
        }
        jobs.forEach { it.cancel() }
        last
    }

    /** Finds the addresses of the map's servers before anyone needs them. */
    suspend fun learn(hosts: List<String>) {
        client
        repeat(20) {
            for (h in hosts) if (!names.knows(h)) try { names.lookup(h) } catch (e: CancellationException) { throw e } catch (_: Exception) { }
            if (hosts.all(names::knows)) return
            delay(15_000)
        }
    }

    private const val TRIES = 3
}
