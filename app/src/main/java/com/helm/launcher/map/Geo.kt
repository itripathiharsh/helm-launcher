package com.helm.launcher.map

import android.content.Context
import android.os.Build
import android.util.Log
import com.google.android.gms.security.ProviderInstaller
import okhttp3.Response
import java.io.EOFException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.security.KeyStore
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sinh
import kotlin.math.tan

data class LatLng(val lat: Double, val lon: Double)

/** Web Mercator with the whole world as a 0..1 square, which is how map tiles are cut. */
object Mercator {
    fun x(lon: Double) = (lon + 180.0) / 360.0
    fun y(lat: Double): Double {
        val r = Math.toRadians(lat.coerceIn(-85.05, 85.05))
        return (1.0 - ln(tan(r) + 1.0 / cos(r)) / PI) / 2.0
    }
    fun lon(x: Double) = x * 360.0 - 180.0
    fun lat(y: Double) = Math.toDegrees(atan(sinh(PI * (1.0 - 2.0 * y))))
}

/** Why nothing came back. */
enum class Trouble {
    /** Nothing got through: no internet, or too little of it. */
    Offline,
    /** The internet is there, but this Android is too old for the server's secure connection. */
    TooOld,
    /** The server answered, but not with what was asked for. */
    Refused,
}

/** [body] is null exactly when [trouble] says why. */
internal class Reply(val body: ByteArray?, val trouble: Trouble? = null)

internal object Http {
    /** Blocking; call it off the main thread. Null means "not available right now", whatever the reason. */
    fun get(url: String, limit: Int = 8_000_000): ByteArray? = ask(url, limit).body

    /** The same, with the reason. */
    fun ask(url: String, limit: Int = 8_000_000): Reply {
        val request = Net.request(url) ?: return Reply(null, Trouble.Refused)
        return try { read(Net.client.newCall(request).execute(), limit) } catch (e: Exception) { failed(request.url.host, e, false) }
    }

    fun read(response: Response, limit: Int): Reply = try {
        response.use { r ->
            // Read to its end, a connection serves the next request too. Making a new one takes several seconds on a weak hotspot.
            val body = r.body?.bytes()
            if (r.code != 200) { Log.i("Dashscape", "Request failed: ${r.code}"); Reply(null, Trouble.Refused) }
            else if (body != null && body.size <= limit) Reply(body) else Reply(null, Trouble.Refused)
        }
    } catch (e: Exception) { failed(response.request.url.host, e, false) }

    fun failed(host: String, e: Exception, dropped: Boolean): Reply {
        if (!dropped) {
            Log.i("Dashscape", "Request failed: ${e.javaClass.simpleName} $host")
            if (e is ConnectException || e is NoRouteToHostException) Net.names.forget(host)
        }
        return Reply(null, reason(e))
    }

    /** A handshake that is cut off half way is a bad connection; one that is turned down is not. */
    fun reason(e: Exception) = if (e is SSLHandshakeException && generateSequence<Throwable>(e) { it.cause }.take(8).none { it is EOFException || it is SocketException || it is SocketTimeoutException || it.message?.contains("closed", true) == true }) Trouble.TooOld else Trouble.Offline
}

/**
 * Android 9 and older speak TLS 1.2 at most, and some map servers take only 1.3. Google Play services carries a newer engine for
 * exactly this. Without Play services, null: the connection is then made the way Android itself does it.
 */
internal object Secure {
    @Volatile var context: Context? = null

    /** The phone's own list of who may vouch for a server, unchanged. */
    val trust: X509TrustManager by lazy {
        TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply { init(null as KeyStore?) }.trustManagers.filterIsInstance<X509TrustManager>().first()
    }

    val sockets: SSLSocketFactory? by lazy {
        if (Build.VERSION.SDK_INT >= 29) return@lazy null
        try {
            ProviderInstaller.installIfNeeded(context ?: return@lazy null)
            // Asked for "TLS", an older Play services stops at 1.2, although it has 1.3 inside.
            val engine = runCatching { SSLContext.getInstance("TLSv1.3") }.getOrElse { SSLContext.getInstance("TLS") }
            engine.apply { init(null, arrayOf(trust), null) }.socketFactory
        } catch (e: Exception) {
            Log.i("Dashscape", "Request failed: ${"no newer TLS, " + e.javaClass.simpleName}")
            null
        }
    }
}
