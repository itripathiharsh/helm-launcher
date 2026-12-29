package com.helm.launcher

import com.helm.launcher.data.CarBook
import com.helm.launcher.data.ConfigStore
import com.helm.launcher.data.Drive
import com.helm.launcher.data.DriverSlot
import com.helm.launcher.data.Fill
import com.helm.launcher.data.HelmConfig
import com.helm.launcher.data.Odo
import com.helm.launcher.data.Person
import com.helm.launcher.data.Place
import com.helm.launcher.data.Service
import com.helm.launcher.data.Language
import com.helm.launcher.data.Words
import com.helm.launcher.system.Comms
import com.helm.launcher.system.DriveWatch
import com.helm.launcher.system.Links
import com.helm.launcher.system.NextTurn
import com.helm.launcher.system.Reach
import com.helm.launcher.system.Plays
import com.helm.launcher.system.Song
import com.helm.launcher.system.metersBetween
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Trips, parking, fuel, drivers and the messages Dashscape prepares. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CarTest {
    @After fun english() = Words.use(Language.English)

    /** A car going north from Lucknow, one fix a second. */
    private class Car(val watch: DriveWatch = DriveWatch()) {
        var now = 1_800_000_000_000L
        var lat = 26.85
        val lon = 80.95
        val done = ArrayList<Drive>()
        fun go(seconds: Int, mps: Float) = repeat(seconds) { now += 1000; lat += mps / 111_195.0; watch.fix(mps, lat, lon, now)?.let(done::add) }
    }

    @Test fun aDriveIsMeasuredAndEndsWhereTheCarStands() {
        val car = Car()
        car.go(60, 0f); assertNull(car.watch.open)
        car.go(600, 15f)
        val stop = car.lat
        car.go(5 * 60, 0f)
        val d = car.done.single()
        assertEquals(9000.0, d.meters, 60.0); assertEquals(15f, d.maxMps); assertEquals(stop, d.toLat, 0.0001)
        assertEquals(600_000.0, d.movingMs.toDouble(), 45_000.0)
        assertNull(car.watch.open)
    }

    @Test fun aRedLightDoesNotEndIt() {
        val car = Car()
        car.go(120, 12f); car.go(150, 0f); car.go(120, 12f)
        assertTrue(car.done.isEmpty()); assertNotNull(car.watch.open)
    }

    @Test fun walkingAwayDoesNotMoveTheParkedCar() {
        val car = Car()
        car.go(300, 14f)
        val parked = car.lat
        car.go(400, 1.4f)
        assertTrue(metersBetween(parked, 80.95, car.done.single().toLat, 80.95) < 60)
    }

    @Test fun aLostSignalEndsItAtTheLastKnownPlace() {
        val car = Car()
        car.go(300, 14f)
        val last = car.lat
        assertNull(car.watch.check(car.now + 60_000))
        val d = car.watch.check(car.now + DriveWatch.OVER + 1)!!
        assertEquals(last, d.toLat, 1e-6)
    }

    @Test fun aPowerCutLosesNothing() {
        val car = Car()
        car.go(300, 14f)
        // Started again the next morning from what was on the disk.
        val woken = DriveWatch(car.watch.open)
        val d = woken.fix(0f, car.lat, car.lon, car.now + 10 * 3_600_000L)!!
        assertEquals(4200.0, d.meters, 60.0); assertTrue(d.end <= car.now)
    }

    @Test fun jitterAndParkingShufflesAreNoDrives() {
        val car = Car()
        car.go(2, 9f); car.go(5, 0f); assertNull(car.watch.open)
        car.go(20, 5f); car.go(300, 0f); assertTrue(car.done.isEmpty())
    }

    @Test fun aClockThatJumpsBackIsSurvived() {
        val car = Car()
        car.go(100, 10f); car.now -= 86_400_000; car.go(100, 10f); car.go(300, 0f)
        val d = car.done.single()
        assertEquals(2000.0, d.meters, 40.0); assertTrue(d.end > d.start)
    }

    @Test fun aShortStopIsStillTheSameDrive() {
        fun d(start: Long, end: Long, from: Double, to: Double) = Drive(start, end, 5000.0, end - start, 20f, from, 80.0, to, 80.0)
        val a = d(0, 1_000_000, 26.0, 26.1)
        assertEquals(1, DriveWatch.join(listOf(a), d(1_300_000, 2_000_000, 26.1, 26.2)).size)
        assertEquals(10_000.0, DriveWatch.join(listOf(a), d(1_300_000, 2_000_000, 26.1, 26.2)).single().meters, 0.1)
        assertEquals(2, DriveWatch.join(listOf(a), d(5_000_000, 6_000_000, 26.1, 26.2)).size)
        assertEquals(2, DriveWatch.join(listOf(a), d(1_300_000, 2_000_000, 26.3, 26.4)).size)
    }

    private fun trip(at: Long, km: Double) = Drive(at - 1000, at, km * 1000, 1000, 10f, 0.0, 0.0, 0.0, 0.0)

    @Test fun mileageFromTankToTank() {
        val byOdo = listOf(Fill(1, 1000.0, 10.0, 5000), Fill(2, 2000.0, 20.0, 5300), Fill(3, 500.0, 5.0, null, full = false), Fill(4, 1500.0, 15.0, 5700))
        val m = CarBook.mileage(byOdo, emptyList())
        assertEquals(listOf(20.0, 15.0), m.map { it.kmPerLitre }); assertEquals(5.0, m[0].costPerKm, 0.001)
        // Without a counter, Dashscape's own distance is used.
        assertEquals(16.0, CarBook.mileage(listOf(Fill(1, 0.0, 30.0), Fill(100, 0.0, 10.0)), listOf(trip(50, 100.0), trip(90, 60.0), trip(200, 99.0))).single().kmPerLitre, 0.001)
        // Nonsense is left out rather than shown.
        assertTrue(CarBook.mileage(listOf(Fill(1, 0.0, 30.0, 5000), Fill(2, 0.0, 10.0, 4000)), emptyList()).isEmpty())
        assertTrue(CarBook.mileage(listOf(Fill(1, 1000.0, 0.0), Fill(2, 1000.0, 0.0)), listOf(trip(2, 300.0))).isEmpty())
    }

    @Test fun serviceIsDueByDistanceOrDate() {
        val trips = listOf(trip(500, 100.0), trip(2000, 250.4))
        assertEquals(10_250, CarBook.odometer(Odo(10_000, 1000), trips))
        val s = Service(5000, 6, lastAt = 1000, lastKm = 8000)
        val d = CarBook.due(s, 12_600)!!
        assertEquals(400, d.km); assertTrue(d.soon(1000)); assertFalse(CarBook.due(s, 9000)!!.soon(1000))
        assertTrue(CarBook.due(s, 9000)!!.soon(200 * CarBook.DAY)); assertNull(CarBook.due(Service(), 100))
        assertEquals("₹", CarBook.currency("Asia/Kolkata", java.util.Locale.US)); assertEquals("$", CarBook.currency("America/New_York", java.util.Locale.US))
    }

    @Test fun driversKeepTheirOwnThings() {
        val home = Place("Home", "Hazratganj")
        val one = HelmConfig(nightTheme = "apex", places = listOf(home), people = listOf(Person("Mum", "1")), drivers = listOf(DriverSlot("Asha"), DriverSlot("Ravi")), odo = Odo(5, 1))
        val two = one.handTo(1)
        assertEquals("apex", two.nightTheme); assertTrue(two.places.isEmpty() && two.people.isEmpty()); assertEquals(5, two.odo!!.km)
        val changed = two.copy(nightTheme = "dune", places = listOf(Place("Home", "Gomti Nagar")))
        val back = changed.handTo(0)
        assertEquals("apex", back.nightTheme); assertEquals(listOf(home), back.places)
        assertEquals("dune", back.handTo(1).nightTheme); assertEquals("Gomti Nagar", back.handTo(1).places[0].query)
        assertEquals(back, back.handTo(0)); assertEquals(back, back.handTo(7))
        // Taking out the one at the wheel hands over to the other first.
        val left = back.without(0)
        assertTrue(left.drivers.isEmpty()); assertEquals(0, left.driver); assertEquals("dune", left.nightTheme)
        assertEquals("apex", back.without(1).nightTheme)
        val three = back.copy(drivers = back.drivers + DriverSlot("Dev")).handTo(2).without(0)
        assertEquals(listOf("Ravi", "Dev"), three.drivers.map { it.name }); assertEquals(1, three.driver)
    }

    @Test fun backupHoldsTripsAndSafeLinksOnly() {
        val c = HelmConfig(drivers = listOf(DriverSlot("Asha"), DriverSlot("Ravi")), fills = listOf(Fill(1, 500.0, 5.0)))
        val songs = listOf(Song("com.spotify.music", "Mix", "Playlist", "spotify:playlist:37i9dQZF1DXcBWIGoYBM5M", pinned = true, driver = 1), Song("a", "b", "c", "intent://evil"))
        val text = ConfigStore.backup(c, songs, listOf(trip(5000, 3.0)))
        assertEquals("spotify:playlist:37i9dQZF1DXcBWIGoYBM5M", ConfigStore.songsIn(text)!![0].uri); assertNull(ConfigStore.songsIn(text)!![1].uri)
        assertEquals(1, ConfigStore.songsIn(text)!![0].driver); assertEquals(3000.0, ConfigStore.tripsIn(text)!!.single().meters, 0.1)
        assertNull(ConfigStore.tripsIn(ConfigStore.backup(c, songs).replace("\"trips\"", "\"other\"")))
    }

    @Test fun sharedLinks() {
        assertEquals("spotify:playlist:37i9dQZF1DXcBWIGoYBM5M", Links.read("Listen to this: https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M?si=abc"))
        assertEquals("spotify:track:11dFghVXANMlKmJXsNCbNl", Links.read("https://open.spotify.com/intl-de/track/11dFghVXANMlKmJXsNCbNl"))
        assertNull(Links.read("https://evil.example/open.spotify.com/")); assertNull(Links.read("https://youtu.be/abc")); assertFalse(Links.isSafe("spotify:track:abc:play&x"))
    }

    @Test fun pinnedSongsComeFirstAndKeepTheirLink() {
        val pin = Song("com.spotify.music", "Kesariya", "", "spotify:track:11dFghVXANMlKmJXsNCbNl", pinned = true)
        val all = Plays.add(listOf(pin, Song("p", "Often", "x", plays = 90)), Song("com.spotify.music", "Kesariya", "Arijit Singh", "spotify:track:11dFghVXANMlKmJXsNCbNl"), 5L)
        assertEquals(listOf("Kesariya", "Often"), all.map { it.title }); assertTrue(all[0].pinned); assertEquals("Arijit Singh", all[0].artist); assertEquals(1, all[0].plays)
        assertTrue(Song("p", "Mix", "", "spotify:album:11dFghVXANMlKmJXsNCbNl").isList); assertFalse(pin.isList); assertFalse(Song("p", "x", "").isList)
    }

    @Test fun numbersForWhatsApp() {
        assertEquals("919876543210", Reach.international("98765 43210", "IN")); assertEquals("919876543210", Reach.international("09876543210", "IN")); assertEquals("919876543210", Reach.international("+91 98765-43210", "US"))
        assertEquals("919876543210", Reach.international("919876543210", "IN")); assertEquals("447700900123", Reach.international("0044 7700 900123", "IN")); assertNull(Reach.international("100", "IN"))
    }

    @Test fun arrivalFromAnotherApp() {
        fun at(summary: String, detail: String = "") = Reach.arrivalIn(NextTurn("maps", "200 m", detail, summary, null))
        assertEquals("10:54", at("12 min · 5.4 km · 10:54 ETA")); assertEquals("10:54 am", at("12 min · 5.4 km · 10:54 am ETA")); assertEquals("9:05 PM", at("", "Arrive 9:05 PM"))
        assertNull(at("12 min · 5.45 km")); assertNull(at("1 hr 5 min · 70 km"))
        assertEquals("I should be home at 10:54.", Reach.arriving("Home", "10:54")); assertEquals("I should reach Lulu Mall at 10:54.", Reach.arriving("Lulu Mall", "10:54")); assertEquals("I should be there at 10:54.", Reach.arriving(null, "10:54"))
        assertEquals("I'm here: https://maps.google.com/?q=26.85000,80.95000", Reach.here(26.85, 80.95))
        Words.use(Language.Hindi); assertEquals("10:54 बजे तक घर पहुँचने की उम्मीद है।", Reach.arriving("Home", "10:54"))
    }

    /** Dashscape may fill in 112, but the call itself is always the driver's own tap. */
    @Test fun emergencyNumbersAreOnlyDialled() {
        val i = Comms.dialler("112")
        assertEquals(android.content.Intent.ACTION_DIAL, i.action); assertEquals("tel:112", i.data.toString())
        assertTrue(listOf("112", "100", "108", "911").all { it in Comms.EMERGENCY })
    }
}
