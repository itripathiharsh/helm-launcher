package com.helm.launcher

import com.helm.launcher.data.Adapter
import com.helm.launcher.data.DriverSlot
import com.helm.launcher.data.HelmConfig
import com.helm.launcher.data.Language
import com.helm.launcher.data.Paper
import com.helm.launcher.data.PaperKind
import com.helm.launcher.data.Person
import com.helm.launcher.data.Tag
import com.helm.launcher.system.Health
import com.helm.launcher.system.LinkState
import com.helm.launcher.system.Road
import com.helm.launcher.data.Place
import com.helm.launcher.data.Space
import com.helm.launcher.data.ThemeMode
import com.helm.launcher.data.Words
import com.helm.launcher.map.Found
import com.helm.launcher.map.Trek
import com.helm.launcher.system.AppInfo
import com.helm.launcher.system.Message
import com.helm.launcher.system.Song
import com.helm.launcher.talk.Assistant
import com.helm.launcher.talk.Answer
import com.helm.launcher.talk.Butler
import com.helm.launcher.ui.SettingsPage
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

/** What happens in the car after a sentence is understood. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ButlerTest {
    @After fun english() = Words.use(Language.English)

    private class Car(c: HelmConfig = base, journey: Trek = Trek.Idle) : FakeCockpit(c, journey = journey) {
        val did = ArrayList<String>()
        override val songs = { listOf(Song("p", "Sindoor Se", "Arijit Singh", plays = 9), Song("p", "Mirch Masala", "Band", plays = 3)) }
        override fun playSong(song: Song) { did += "play ${song.title}" }
        override fun playWords(words: String, pkg: String?): Boolean { did += "find song $words" + (pkg?.let { " in $it" } ?: ""); return true }
        override fun goNow(place: Place) { did += "go ${place.name}" }
        override suspend fun search(text: String): List<Found>? = when (text) { "nowhere" -> emptyList(); "offline" -> null; else -> listOf(Found(Place("Hazratganj", lat = 1.0, lon = 1.0), "Lucknow", 1.0), Found(Place("Hazratganj Market", lat = 1.0, lon = 2.0), "Lucknow", 2.0)) }
        override fun ring(number: String) { did += "ring $number" }
        override fun sos() { did += "sos" }
        override fun reply(m: Message, text: String) { did += "reply ${m.from}: $text" }
        override fun write(person: Person, text: String) { did += "write ${person.name}: $text" }
        override fun shareArrival() { did += "share arrival" }
        override fun pauseMusic() { did += "pause" }
        override fun mediaNext() { did += "next" }
        override fun setVolume(f: Float) { did += "volume $f" }
        override fun setThemeMode(mode: ThemeMode) { did += "look $mode" }
        override fun show(space: Space) { did += "show $space" }
        override fun openSettings(page: SettingsPage?) { did += "settings $page" }
        override fun useDriver(i: Int) { did += "driver $i" }
        override fun launch(app: AppInfo) { did += "open ${app.label}" }
        override fun stopTrek() { did += "stop" }
        override fun addStop(place: Place) { did += "stop at ${place.name}" }
        override fun nearby(what: String) { did += "near $what" }
        var limit = Road(); var car = Health()
        override val road = { limit }
        override val health = { car }
        val butler = Butler(this)
        fun say(vararg s: String, place: Boolean = false): Answer = runBlocking { butler.handle(s.toList(), place) }
    }

    @Test fun `the music app that was named or is in use gets the song`() {
        val saavn = AppInfo("j", "com.jio.media.jiobeats", "JioSaavn"); val spotify = AppInfo("s", "com.spotify.music", "Spotify"); val maps = AppInfo("m", "com.google.android.apps.maps", "Maps")
        class Unit2(val using: String?) : Car2() {
            override val musicApps get() = listOf(spotify, saavn)
            override val allApps get() = listOf(maps, spotify, saavn)
            override val playerInUse get() = using
        }
        fun of(using: String?, vararg s: String) = Unit2(using).also { u -> runBlocking { Butler(u).handle(s.toList()) } }.did
        for (s in listOf("open JioSaavn", "open jio savan", "jio saavn", "play jio saavn", "geo sawan kholo", "जियो सावन खोलो", "jio saavn chalao")) assertEquals(s, listOf("open JioSaavn"), of(null, s))
        assertEquals(listOf("open JioSaavn"), of(null, "open geo seven one", "open jio saavn"))
        for (s in listOf("play Kesariya on JioSaavn", "play kesariya in jio savan", "jio saavn pe kesariya chalao", "open jio saavn and play kesariya")) assertEquals(s, listOf("find song kesariya in com.jio.media.jiobeats"), of("com.spotify.music", s).map { it.lowercase() })
        assertEquals(listOf("find song Kesariya in com.spotify.music"), of("com.jio.media.jiobeats", "play Kesariya on Spotify"))
        // A song Spotify knows isn't fetched from there while the driver is in JioSaavn.
        assertEquals(listOf("play Tum Hi Ho"), of("com.spotify.music", "play tum hi ho"))
        assertEquals(listOf("find song tum hi ho"), of("com.jio.media.jiobeats", "play tum hi ho"))
        assertEquals(listOf("find song Dil Se in com.spotify.music"), of(null, "play Dil Se on Spotify"))
        assertEquals(listOf("find song Dil Se"), of(null, "play Dil Se"))
    }

    private open class Car2 : FakeCockpit(base) {
        val did = ArrayList<String>()
        override val songs = { listOf(Song("com.spotify.music", "Tum Hi Ho", "Arijit Singh", plays = 9)) }
        override fun playSong(song: Song) { did += "play ${song.title}" }
        override fun playWords(words: String, pkg: String?): Boolean { did += "find song $words" + (pkg?.let { " in $it" } ?: ""); return true }
        override fun launch(app: AppInfo) { did += "open ${app.label}" }
    }

    private companion object {
        val base = HelmConfig(places = listOf(Place("Home", "x"), Place("Work"), Place("Nani's house", "y")), people = listOf(Person("Mum", "98765 43210"), Person("Ravi Mehta", "+91 90000 00000")))
    }

    private fun did(said: String, want: String, car: Car = Car()) { car.say(said); assertEquals(said, want, car.did.joinToString()) }

    @Test fun songs() {
        did("play sindur se", "play Sindoor Se"); did("सिंदूर से चलाओ", "play Sindoor Se"); did("mirch masala bajao", "play Mirch Masala"); did("play my favourites", "play Sindoor Se")
        did("play Arijit Singh", "find song Arijit Singh"); did("gana band karo", "pause"); did("next song and volume 40", "next, volume 0.4")
    }

    @Test fun places() {
        did("take me home", "go Home"); did("घर ले चलो", "go Home"); did("nani's house chalo", "go Nani's house"); did("navigate to hazratganj", "go Hazratganj"); did("petrol pump near me", "near amenity:fuel")
        val car = Car()
        assertEquals("Hazratganj Market, Lucknow", car.say("go to hazratganj").picks.single().title)
        assertTrue(car.say("take me to work").picks.single().title == "Add it"); assertEquals(1, car.did.size)
        assertTrue("find" in car.say("go to nowhere").english); assertTrue("internet" in car.say("go to offline").english)
        // Another navigation app searches better than Dashscape, so it gets the words.
        did("navigate to lulu mall", "go Lulu mall", Car(base.copy(navApp = "x")))
        // From the search bar, a bare name is enough.
        val bar = Car(); bar.say("hazratganj", place = true); assertEquals("go Hazratganj", bar.did.joinToString())
        did("stop navigation", "stop", Car(journey = FakeCockpit.going(900.0))); did("add a stop at home", "stop at Home", Car(journey = FakeCockpit.going(900.0)))
    }

    @Test fun people() {
        did("mummy ko call karo", "ring 98765 43210"); did("call ravi", "ring +91 90000 00000"); did("call 112", "sos"); did("help me", "sos")
        val car = Car(); assertTrue("Karan" in car.say("call Karan").english); assertTrue(car.did.isEmpty())
        Car(journey = FakeCockpit.going(900.0)).run { say("tell mum when I will reach"); assertTrue(did.toString(), did.single().startsWith("write Mum: I should ")) }
    }

    /** Nothing is ever sent to anybody before the driver has said yes. */
    @Test fun repliesWaitForAYes() {
        val car = Car()
        val a = car.say("reply I'm on my way")
        assertTrue(a.asks); assertEquals("Send \"I'm on my way\" to Ravi Mehta?", a.english); assertTrue(car.did.isEmpty())
        car.say("yes"); assertEquals("reply Ravi Mehta: I'm on my way", car.did.single())
        car.say("yes"); assertEquals(1, car.did.size)
        car.say("tell Ravi that I'm late"); car.say("no"); car.say("yes"); assertEquals(1, car.did.size)
        car.say("tell Ravi that I'm late"); car.say("next song"); car.say("yes"); assertEquals(listOf("reply Ravi Mehta: I'm on my way", "next"), car.did)
        car.did.clear(); car.say("tell Mum that dinner is ready"); assertEquals("write Mum: dinner is ready", car.did.single())
    }

    @Test fun theRest() {
        did("night mode", "look Night"); did("show my trips", "settings Car"); did("open the map", "show Map")
        did("Ravi is driving", "driver 1", Car(base.copy(drivers = listOf(DriverSlot("Asha"), DriverSlot("Ravi")))))
        val car = Car()
        assertTrue(car.say("what song is this").english.contains("Midnight Highway")); assertTrue(car.say("what time is it").aloud)
        assertEquals(2, car.say("the quick brown fox").picks.size); assertTrue(car.did.isEmpty())
        // The second guess of the recogniser makes sense where the first doesn't.
        car.say("neck song", "next song"); assertEquals("next", car.did.single())
    }

    @Test fun carAndPapers() {
        did("go back to helm", "show ${base.openOn}")
        val soon = java.util.Calendar.getInstance().apply { add(java.util.Calendar.DAY_OF_YEAR, 12) }.let { it.get(java.util.Calendar.YEAR) * 10_000 + (it.get(java.util.Calendar.MONTH) + 1) * 100 + it.get(java.util.Calendar.DAY_OF_MONTH) }
        val c = Car(base.copy(papers = listOf(Paper(PaperKind.Puc, soon), Paper(PaperKind.Insurance, soon + 10_000)), tag = Tag(415.0, 1L)))
        assertEquals("PUC certificate runs out in 12 days", c.say("when do my papers expire").english); assertEquals("PUC certificate runs out in 12 days", c.say("puc kab tak hai").english)
        assertEquals("Add it", c.say("when does my licence expire").picks.single().title); assertTrue("415" in c.say("fastag balance").english); assertTrue("first" in Car().say("fastag balance").english)
        assertEquals("The limit of this road isn't on the map", c.say("speed limit").english); c.limit = Road(50f); assertEquals("The limit here is 50 km/h", c.say("speed limit").english)
        assertEquals("Connect a car reader in My car first", c.say("is my car okay").english)
        val r = Car(base.copy(adapter = Adapter("OBDII", "00:11"))); assertEquals("The car reader doesn't answer", r.say("is my car okay").english)
        r.car = Health(LinkState.On, true, coolant = 88, volts = 14.1f, codes = emptyList()); assertTrue(r.say("is my car okay").english.startsWith("No problems found"))
        r.car = r.car.copy(codes = listOf("P0301")); assertEquals("P0301: Cylinder 1 misfires", r.say("is my car okay").english)
        assertTrue(r.did.isEmpty())
    }

    @Test fun everyHintWorks() {
        fun lost(all: List<String>) = all.filter { h -> com.helm.launcher.talk.Orders.all(h).any { it is com.helm.launcher.talk.Order.Unknown } }
        Words.use(Language.Hindi); val hindi = Butler.HINTS.map(Words::tr); Words.use(Language.English)
        assertEquals(emptyList<String>(), lost(Butler.HINTS + hindi))
    }

    @Test fun listensInTheRightLanguage() {
        assertEquals("hi-IN", Assistant.language(Language.Auto, true)); assertEquals("en-IN", Assistant.language(Language.English, true, "Asia/Kolkata")); assertEquals("en-GB", Assistant.language(Language.Auto, false, "Europe/London", Locale.UK))
    }
}
