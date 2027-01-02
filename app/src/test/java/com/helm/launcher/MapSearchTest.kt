package com.helm.launcher

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTextInput
import com.github.takahirom.roborazzi.captureRoboImage
import com.helm.launcher.data.FormFactor
import com.helm.launcher.data.Space
import com.helm.launcher.data.Words
import com.helm.launcher.map.Book
import com.helm.launcher.map.Http
import com.helm.launcher.map.Names
import com.helm.launcher.map.Net
import com.helm.launcher.map.Mercator
import com.helm.launcher.map.Navigator
import com.helm.launcher.map.Route
import com.helm.launcher.map.Search
import com.helm.launcher.map.Track
import com.helm.launcher.map.Trail
import com.helm.launcher.map.Trouble
import com.helm.launcher.system.DriveState
import com.helm.launcher.system.NextTurn
import com.helm.launcher.theme.Themes
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.SocketException
import java.net.UnknownHostException
import javax.net.ssl.SSLHandshakeException

/** The room a 1024 x 600 unit has left above its keyboard: what is typed and what is found must both be in it. */
class MapSearchShots : Shots() {
    @Test @Config(qualifiers = "w1024dp-h279dp-land-mdpi") fun aboveTheKeyboard() = listOf("viridian", "obsidian", "porcelain").mapNotNull { id -> Themes.all.firstOrNull { it.id == id } }.forEach { t ->
        val k = FakeCockpit()
        cabin("typing-${t.id}", t, Space.Map, FormFactor.Landscape, k) { it.desk.open() }
        val field = rule.onNode(hasSetTextAction())
        field.assertIsDisplayed()
        field.performTextInput("india gate")
        rule.mainClock.advanceTimeBy(1000)
        val first = Search.parse(Delhi.text("search.json"), Delhi.car).first().place.name
        rule.waitUntil(5000) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); rule.onAllNodesWithText(Words.name(first)).fetchSemanticsNodes().isNotEmpty() }
        rule.onAllNodesWithText(Words.name(first)).onFirst().assertIsDisplayed()
        field.assertIsDisplayed()
        rule.onRoot().captureRoboImage("build/shots/typed-${t.id}.png")
    }

    /** Google Maps gives the turns; the line under the car is Dashscape's own. */
    @Test @Config(qualifiers = "w1024dp-h600dp-land-mdpi") fun aLineWhileAnotherAppGuides() = listOf("viridian", "porcelain").mapNotNull { id -> Themes.all.firstOrNull { it.id == id } }.forEach { t ->
        cabin("track-${t.id}", t, Space.Map, FormFactor.Landscape, object : FakeCockpit(turn = NextTurn("maps", "0 m", "Head southwest", "36 min · 30 km · 15:05 ETA", null)) {
            override val track = Track(Delhi.route, 0.0)
        })
    }

    @Test @Config(qualifiers = "w1024dp-h600dp-land-mdpi") fun withoutTheKeyboard() = cabin("search-open", Themes.byId("obsidian"), Space.Map, FormFactor.Landscape) { it.desk.open() }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [27])
class RouteTroubleTest {
    private val asked = java.util.concurrent.atomic.AtomicInteger()
    private val ports = java.util.Collections.synchronizedList(mutableListOf<Int>())
    private val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0).apply {
        createContext("/ok") { x -> ports += x.remoteAddress.port; x.sendResponseHeaders(200, 2); x.responseBody.write("hi".toByteArray()); x.close() }
        createContext("/no") { x -> ports += x.remoteAddress.port; x.sendResponseHeaders(400, -1); x.close() }
        createContext("/stuck") { x -> if (asked.incrementAndGet() == 1) Thread.sleep(6000); runCatching { x.sendResponseHeaders(200, 2); x.responseBody.write("hi".toByteArray()) }; x.close() }
        executor = java.util.concurrent.Executors.newCachedThreadPool()
        start()
    }
    private val base = "http://127.0.0.1:${server.address.port}"
    @After fun stop() = server.stop(0)

    @Test fun theReasonIsKept() {
        Http.ask("$base/ok").let { assertEquals("hi", it.body!!.decodeToString()); assertNull(it.trouble) }
        Http.ask("$base/no").let { assertNull(it.body); assertEquals(Trouble.Refused, it.trouble) }
        assertEquals(Trouble.Refused, Http.ask("$base/ok", 1).trouble)
        server.stop(0)
        assertEquals(Trouble.Offline, Http.ask("$base/ok").trouble)
    }

    /** A new connection costs seconds on a weak hotspot, so one has to serve every request. */
    @Test fun theConnectionIsKept() {
        repeat(3) { Http.ask("$base/ok") }; Http.ask("$base/no"); Http.ask("$base/ok")
        assertEquals(1, ports.toSet().size)
    }

    /** One stuck request must not hold up the answer. */
    @Test fun aStuckRequestIsAskedAgainBesideIt() = kotlinx.coroutines.runBlocking {
        val from = System.nanoTime()
        assertEquals("hi", Net.soon("$base/stuck", 300).body!!.decodeToString())
        assertTrue("took ${(System.nanoTime() - from) / 1_000_000} ms", System.nanoTime() - from < 3_000_000_000L)
        assertEquals(2, asked.get())
        assertEquals("a real answer is not asked for again", Trouble.Refused, Net.soon("$base/no", 300).trouble)
    }

    @Test fun aKnownAddressNeedsNoLookup() {
        val book = object : Book { val lines = HashMap<String, String>(); override fun read(host: String) = lines[host]; override fun write(host: String, line: String?) { if (line == null) lines.remove(host) else lines[host] = line } }
        var now = 1_000_000L; var up = true; var lookups = 0
        val names = Names({ book }, { now }, { it() }) { lookups++; if (up) listOf(InetAddress.getByName("10.1.2.3")) else throw UnknownHostException(it) }
        assertEquals("10.1.2.3", names.lookup("map.test").single().hostAddress); assertEquals(1, lookups)
        up = false
        assertEquals("map.test", names.lookup("map.test").single().hostName); assertEquals(1, lookups)
        now += 2 * 3_600_000L
        assertEquals("10.1.2.3", names.lookup("map.test").single().hostAddress); assertEquals("looked up again on the side", 2, lookups)
        now += 8 * 24 * 3_600_000L
        assertTrue("too old", runCatching { names.lookup("map.test") }.exceptionOrNull() is UnknownHostException)
        up = true; names.lookup("map.test"); assertTrue(names.knows("map.test")); names.forget("map.test"); assertTrue(!names.knows("map.test"))
    }

    @Test fun theirDistanceIsRead() {
        assertEquals(30_000.0, Trail.metersIn("36 min · 30 km · 15:05 ETA")!!, 0.1)
        assertEquals(7_400.0, Trail.metersIn("18\u00A0min · 7.4\u00A0km · 14:47 ETA")!!, 0.1)
        assertEquals(1_805_000.0, Trail.metersIn("1 d 6 h · 1,805 km")!!, 0.1)
        assertEquals(350.0, Trail.metersIn("1 min · 350 m · 14:10")!!, 0.1)
        assertEquals(3218.688, Trail.metersIn("5 min · 2,0 mi")!!, 0.1)
        assertEquals(30_000.0, Trail.metersIn("36 मिनट · 30 किमी · 15:05")!!, 0.1)
        assertNull(Trail.metersIn("36 min")); assertNull(Trail.metersIn(""))
    }

    @Test fun theLineSetsOffTheirWay() {
        assertEquals(225f, Trail.compass("Head southwest")); assertEquals(0f, Trail.compass("Head north on MG Road")); assertEquals(315f, Trail.compass("Head northwest toward South City"))
        assertEquals(225f, Trail.compass("दक्षिण-पश्चिम की ओर बढ़ें"))
        for (w in listOf("Turn left onto North Avenue", "Head toward West Road", "Continue straight", "")) assertNull(w, Trail.compass(w))
        val r = Delhi.route; val h = r.pointAt(0.0).heading
        assertTrue(Trail.leaves(r, h)); assertTrue(!Trail.leaves(r, (h + 180) % 360))
    }

    /** A way made of legs: metres to the east and to the north. */
    private fun way(vararg legs: Pair<Int, Int>): Route {
        var e = 0; var n = 0
        val pts = listOf(0 to 0) + legs.flatMap { (de, dn) -> val from = e to n; e += de; n += dn; (1..10).map { from.first + de * it / 10 to from.second + dn * it / 10 } }
        return Route(com.helm.launcher.data.Place("x"), DoubleArray(pts.size) { Mercator.x(80.9 + pts[it].first / 99_300.0) }, DoubleArray(pts.size) { Mercator.y(26.8 + pts[it].second / 111_200.0) }, emptyList(), 60.0)
    }

    @Test fun theLineAgreesWithTheirTurns() {
        val left = way(0 to 200, -600 to 0)
        assertTrue(Trail.agrees(left, 0.0, "200 m", "Turn left")); assertTrue(Trail.agrees(left, 100.0, "90 m", "Turn left onto MG Road")); assertTrue(Trail.agrees(left, 0.0, "200 मी", "बाएं मुड़ें"))
        assertTrue("other side", !Trail.agrees(left, 0.0, "200 m", "Turn right"))
        assertTrue("no corner there", !Trail.agrees(left, 0.0, "600 m", "Turn left"))
        for (w in listOf("Continue straight", "Keep left", "Head north")) assertTrue(w, Trail.agrees(left, 0.0, "200 m", w))
        // What came back on the car's own screen: southwest, then round the block, while Google said left.
        val round = way(-60 to -70, -40 to 30, 90 to 90, 600 to 500)
        assertTrue(!Trail.agrees(round, 0.0, "90 m", "Turn left")); assertTrue(Trail.loops(round)); assertTrue(!Trail.loops(left)); assertTrue(!Trail.loops(Delhi.route))
    }

    @Test fun theLineHasToFitTheirDistance() {
        val r = Delhi.route
        assertEquals(r, Trail.closest(listOf(r), null)); assertEquals(r, Trail.closest(listOf(r), r.meters * 1.05))
        assertNull(Trail.closest(listOf(r), r.meters * 2 + 2000)); assertNull(Trail.closest(emptyList(), 100.0))
    }

    @Test fun theLineComesWithTheTripAndGoesWithIt() {
        val turn = MutableStateFlow<NextTurn?>(null)
        val drive = MutableStateFlow(DriveState(true, 0f, null, null, Delhi.car.lat, Delhi.car.lon))
        val trail = Trail(CoroutineScope(Dispatchers.Unconfined), drive, turn, { null }) { false }
        turn.value = NextTurn("maps", "0 m", "Head southwest", "36 min · 30 km", null)
        assertNull("a trip started in the other app has no known end", trail.track.value)
    }

    @Test fun onlyAHandshakeTurnedDownMeansTooOld() {
        assertEquals(Trouble.TooOld, Http.reason(SSLHandshakeException("sslv3 alert handshake failure")))
        assertEquals(Trouble.Offline, Http.reason(SSLHandshakeException("Connection closed by peer")))
        assertEquals(Trouble.Offline, Http.reason(SSLHandshakeException("lost").apply { initCause(SocketException("reset")) }))
        assertEquals(Trouble.Offline, Http.reason(UnknownHostException("x")))
    }

    @Test fun theInternetIsOnlyBlamedWhenItIsTheInternet() {
        assertTrue("internet" in Navigator.why(Trouble.Offline))
        assertTrue("internet" !in Navigator.why(Trouble.TooOld)); assertTrue("internet" !in Navigator.why(Trouble.Refused))
    }
}
