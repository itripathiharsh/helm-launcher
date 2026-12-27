package com.helm.launcher

import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Process
import android.service.notification.StatusBarNotification
import androidx.test.core.app.ApplicationProvider
import com.helm.launcher.data.Place
import com.helm.launcher.data.SpeedUnit
import com.helm.launcher.map.Guide
import com.helm.launcher.map.Ink
import com.helm.launcher.map.LabelKind
import com.helm.launcher.map.LatLng
import com.helm.launcher.map.Mercator
import com.helm.launcher.map.Route
import com.helm.launcher.map.Router
import com.helm.launcher.map.Search
import com.helm.launcher.map.TileSource
import com.helm.launcher.map.Turn
import com.helm.launcher.map.VectorTile
import com.helm.launcher.system.Comms
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.zip.GZIPInputStream

/** Real map data for central Delhi, saved in the project so tests never need the internet. */
object Delhi {
    val car = LatLng(28.6305, 77.2190)
    val gate = Place("India Gate", lat = 28.6129, lon = 77.2295)
    fun text(name: String) = javaClass.getResourceAsStream("/map/$name")!!.readBytes().decodeToString()
    fun tile(z: Int, x: Int, y: Int): ByteArray? = javaClass.getResourceAsStream("/map/$z-$x-$y.pbf.gz")?.let { GZIPInputStream(it).readBytes() }
    val tiles = TileSource { z, x, y -> tile(z, x, y) }
    val route: Route by lazy { Router.parse(text("route.json"), gate)!! }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MapTest {
    @Test fun mercatorGoesBothWays() {
        assertEquals(28.6305, Mercator.lat(Mercator.y(28.6305)), 1e-9)
        assertEquals(77.219, Mercator.lon(Mercator.x(77.219)), 1e-9)
    }

    @Test fun aRealTileHasRoadsAndNames() {
        val v = VectorTile.decode(Delhi.tile(14, 11706, 6831)!!, 14, 11706, 6831)
        assertTrue("inks ${v.paths.keys}", v.paths.keys.containsAll(listOf(Ink.Minor, Ink.Mid, Ink.Building)))
        assertTrue("labels ${v.labels.size}", v.labels.count { it.kind == LabelKind.Road } > 5)
        // Every name sits inside its own tile, or a whisker outside it.
        v.labels.forEach { assertTrue(it.text, it.x * 16384 in 11705.8..11707.2 && it.y * 16384 in 6830.8..6832.2) }
    }

    @Test fun brokenTilesNeverCrash() {
        val good = Delhi.tile(14, 11706, 6831)!!
        for (cut in listOf(0, 1, 7, 1000, good.size / 2)) runCatching { VectorTile.decode(good.copyOf(cut), 14, 11706, 6831) }.onFailure { assertTrue("$it", it is Exception) }
    }

    @Test fun decodesAPolyline() {
        val (lat, lon) = Router.polyline("_p~iF~ps|U_ulLnnqC_mqNvxq`@")
        assertEquals(listOf(3.85, 4.07, 4.3252), lat.map { it })
        assertEquals(listOf(-12.02, -12.095, -12.6453), lon.map { it })
    }

    @Test fun readsARealRoute() {
        val r = Delhi.route
        assertTrue("${r.meters}", r.meters in 2_000.0..6_000.0)
        assertEquals(Turn.Arrive, r.steps.last().turn)
        assertEquals(r.meters, r.steps.last().along, 1.0)
        assertTrue(r.steps.zipWithNext().all { (a, b) -> a.along <= b.along })
        assertTrue(r.steps.map { it.phrase }.toString(), r.steps.any { it.turn == Turn.Roundabout && "exit" in it.phrase })
        assertNull(Router.parse("""{"code":"NoRoute"}""", Delhi.gate))
    }

    @Test fun guidesTheWholeWay() {
        val r = Delhi.route
        val g = Guide(r)
        val said = ArrayList<String>()
        var m = 0.0
        var before = -1.0
        while (m < r.meters) {
            val p = r.pointAt(m)
            g.update(p.lat, p.lon, 10f, SpeedUnit.Kmh)?.let(said::add)
            assertTrue("went backwards at $m", g.progress.done >= before - 1)
            before = g.progress.done
            m += 10
        }
        val end = r.pointAt(r.meters - 1)
        g.update(end.lat, end.lon, 1f, SpeedUnit.Kmh)?.let(said::add)
        assertTrue(g.arrived)
        assertFalse(g.lost)
        assertEquals("You have arrived", said.last())
        assertEquals("nothing is said twice: $said", said.size, said.toSet().size)
        for (s in r.steps.dropLast(1)) assertTrue("${s.phrase} missing in $said", said.any { s.phrase in it || s.phrase.replaceFirstChar(Char::lowercase) in it })
    }

    @Test fun noticesAWrongTurnButNotAGlitch() {
        val g = Guide(Delhi.route)
        val p = Delhi.route.pointAt(500.0)
        g.update(p.lat, p.lon, 10f, SpeedUnit.Kmh)
        g.update(p.lat + 0.003, p.lon + 0.003, 10f, SpeedUnit.Kmh)
        assertFalse("one bad fix is not a wrong turn", g.lost)
        repeat(4) { g.update(p.lat + 0.004, p.lon + 0.004, 10f, SpeedUnit.Kmh) }
        assertTrue(g.lost)
    }

    @Test fun distancesSoundNatural() {
        assertEquals("300 metres", Guide.spoken(312.0, SpeedUnit.Kmh))
        assertEquals("1 kilometre", Guide.spoken(1010.0, SpeedUnit.Kmh))
        assertEquals("1.2 kilometres", Guide.spoken(1210.0, SpeedUnit.Kmh))
        assertEquals("half a mile", Guide.spoken(800.0, SpeedUnit.Mph))
        assertEquals("1 mile", Guide.spoken(1609.0, SpeedUnit.Mph))
        assertEquals("310" to "m", Guide.shown(312.0, SpeedUnit.Kmh))
        assertEquals("km", Guide.shown(996.0, SpeedUnit.Kmh).second)
    }

    @Test fun findsPlaces() {
        val found = Search.parse(Delhi.text("search.json"), Delhi.car)
        assertTrue("$found", found.isNotEmpty() && found.all { it.place.isSet && it.meters != null })
        assertTrue(Search.parse(Delhi.text("fuel.json"), Delhi.car).size > 2)
    }
}

/** Calls and messages the way real apps post them. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [27, 35])
class CommsTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val comms = Comms(context)
    private fun intent(id: Int) = PendingIntent.getActivity(context, id, Intent("test$id"), PendingIntent.FLAG_IMMUTABLE)
    private fun action(title: String, id: Int, reply: Boolean = false) = Notification.Action.Builder(null, title, intent(id)).apply { if (reply) addRemoteInput(RemoteInput.Builder("text").build()) }.build()

    private fun post(pkg: String, id: Int, ongoing: Boolean = false, f: Notification.Builder.() -> Unit): StatusBarNotification {
        val n = Notification.Builder(context, "c").setSmallIcon(android.R.drawable.ic_menu_call).setOngoing(ongoing).apply(f).build()
        @Suppress("DEPRECATION")
        return StatusBarNotification(pkg, pkg, id, null, 1, 1, 0, n, Process.myUserHandle(), 5L)
    }

    @Test fun aCallRingsConnectsAndEnds() {
        val ringing = post("dialer", 1, true) { setCategory(Notification.CATEGORY_CALL).setContentTitle("Asha").setContentText("Incoming call").addAction(action("Decline", 1)).addAction(action("Answer", 2)) }
        comms.posted(ringing)
        val c = comms.call.value!!
        assertTrue(c.ringing); assertEquals("Asha", c.name); assertEquals(intent(2), c.answer); assertEquals(intent(1), c.end)
        comms.posted(post("dialer", 1, true) { setCategory(Notification.CATEGORY_CALL).setContentTitle("Asha").addAction(action("Hang up", 3)) })
        assertFalse(comms.call.value!!.ringing)
        assertEquals(intent(3), comms.call.value!!.end)
        comms.removed(ringing)
        assertNull(comms.call.value)
    }

    @Test fun missedCallsAreNotCalls() {
        comms.posted(post("dialer", 2) { setCategory(Notification.CATEGORY_CALL).setContentTitle("Missed call") })
        assertNull(comms.call.value)
    }

    @Test fun missedCallsSayWhatTheyAre() {
        // What Google's phone app posts: a chat-style notification from the caller.
        comms.posted(post("dialer", 3) { setCategory("missed_call").setStyle(Notification.MessagingStyle("Me").addMessage("Missed call", 5L, "555-0100")).setContentTitle("555-0100") })
        assertNull(comms.call.value)
        assertEquals("Missed call", comms.messages.value.single().app)
    }

    @Test fun messagesShowTheLatestAndCanBeAnswered() {
        fun chat(text: String) = post("chat", 7) { setCategory(Notification.CATEGORY_MESSAGE).setContentTitle("Ravi").setContentText(text).addAction(action("Mark as read", 8)).addAction(action("Reply", 9, true)) }
        comms.posted(chat("Where are you?")); comms.posted(chat("Call me"))
        val m = comms.messages.value.single()
        assertEquals("Call me", m.text); assertNotNull(m.reply); assertEquals("Reply", m.reply!!.title)
        assertTrue(comms.reply(m, "On my way"))
        comms.posted(post("mailer", 9) { setContentTitle("50% off").setContentText("Today only") })
        assertEquals("ordinary notifications stay out", 1, comms.messages.value.size)
        comms.forget(m.key)
        assertTrue(comms.messages.value.isEmpty())
    }
}
