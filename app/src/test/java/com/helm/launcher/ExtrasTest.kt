package com.helm.launcher

import com.helm.launcher.data.ConfigStore
import com.helm.launcher.data.HelmConfig
import com.helm.launcher.data.Language
import com.helm.launcher.data.SpeedUnit
import com.helm.launcher.data.Words
import com.helm.launcher.map.Guide
import com.helm.launcher.map.OfflineMap
import com.helm.launcher.map.Router
import com.helm.launcher.map.TileKey
import com.helm.launcher.map.Turn
import com.helm.launcher.system.Song
import com.helm.launcher.system.Updates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Stops, toll-free routes, saved areas, the update check and the songs in a backup. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ExtrasTest {
    private val market = com.helm.launcher.data.Place("Khan Market", lat = 28.6001, lon = 77.2271)

    private fun checkStop(r: com.helm.launcher.map.Route) {
        assertEquals(Delhi.gate, r.dest)
        val via = r.vias.single()
        assertEquals(market, via.place)
        assertTrue("stop at ${via.along} of ${r.meters}", via.along > 1000 && via.along < r.meters - 500)
        // Only the last step is the arrival; the stop is a stop.
        assertEquals(Turn.Arrive, r.steps.last().turn)
        assertEquals("steps in order", r.steps.map { it.along }, r.steps.map { it.along }.sorted())
        val at = r.pointAt(via.along)
        assertTrue("the stop is on the road", com.helm.launcher.system.metersBetween(at.lat, at.lon, market.lat!!, market.lon!!) < 400)
        r.steps.forEach { assertTrue("Hindi for ${it.phrase}: ${it.hindi}", Words.inHindi(it.hindi)) }
    }

    @Test fun aStopOnTheWay() = Router.osrm(Delhi.text("route-stop.json"), Delhi.gate, listOf(market)).first().let { checkStop(it); assertNull(it.toll) }

    @Test fun aRouteWithoutTolls() = Router.valhalla(Delhi.text("route-no-toll.json"), Delhi.gate, listOf(market)).first().let { checkStop(it); assertEquals(false, it.toll) }

    /** Drives the whole way: every turn is announced, and the guide reaches the end past the stop. */
    @Test fun drivingPastAStop() {
        for (hindi in listOf(false, true)) {
            val r = Router.osrm(Delhi.text("route-stop.json"), Delhi.gate, listOf(market)).first()
            val g = Guide(r) { hindi }
            val said = ArrayList<String>()
            var m = 0.0
            while (m <= r.meters) { val p = r.pointAt(m); g.update(p.lat, p.lon, 12f, SpeedUnit.Kmh)?.let(said::add); m += 12 }
            assertTrue("$said", said.any { "Khan Market" in it })
            assertTrue("$said", g.progress.left < 60)
        }
    }

    @Test fun aSavedAreaIsRoundAndComplete() {
        val all = OfflineMap.around(28.6305, 77.2190, 10)
        assertEquals("no tile twice", all.size, all.toSet().size)
        assertTrue("the car's own street", TileKey(14, 11706, 6831) in all)
        assertEquals("all zooms", (4..14).toSet(), all.map { it.z }.toSet())
        val near = all.count { it.z == 14 }
        // A 10 km circle in tiles of about 2.1 km: 70 or so inside, plus the ones it only touches.
        assertTrue("$near tiles", near in 70..115)
        assertEquals(TileKey(14, 11706, 6831), all.first { it.z == 14 })
        assertTrue("50 km: ${OfflineMap.around(28.6305, 77.2190, 50).size}", OfflineMap.around(28.6305, 77.2190, 50).size in 1700..3200)
    }

    @Test fun onlyANewerHelmIsNews() {
        assertTrue(Updates.isAfter("2.1.0", "2.0.0"))
        assertTrue(Updates.isAfter("2.10", "2.9.4"))
        assertFalse(Updates.isAfter("2.1", "2.1.0"))
        assertFalse(Updates.isAfter("1.0.0", "2.1.0"))
        fun release(tag: String, link: String, more: String = "") = """{"tag_name":"$tag","html_url":"https://github.com/a/b"$more,"assets":[{"browser_download_url":"https://github.com/a/notes.txt"},{"browser_download_url":"$link"}]}"""
        val u = Updates.newer(release("v2.2.0", "https://github.com/a/Helm.apk"), "2.1.0")
        assertEquals("2.2.0" to "https://github.com/a/Helm.apk", u?.version to u?.url)
        assertNull("a link to somewhere else", Updates.newer(release("v2.2.0", "https://example.com/Helm.apk"), "2.1.0"))
        assertNull(Updates.newer(release("v2.2.0", "https://github.com/a/Helm.apk", ""","prerelease":true"""), "2.1.0"))
        assertNull(Updates.newer(release("v2.1.0", "https://github.com/a/Helm.apk"), "2.1.0"))
        assertNull(Updates.newer("""{"message":"Not Found"}""", "2.1.0"))
    }

    @Test fun aBackupCarriesTheSongs() {
        val c = HelmConfig(language = Language.Hindi, avoidTolls = true)
        val good = Song("com.spotify.music", "Kesariya", "Arijit Singh", "spotify:track:11dFghVXANMlKmJXsNCbNl", 7, 5L)
        val text = ConfigStore.backup(c, listOf(good, good.copy(title = "Odd", uri = "intent:#Intent;end", plays = -4)))
        assertEquals(c, ConfigStore.decode(text))
        val back = ConfigStore.songsIn(text)
        assertNotNull(back)
        assertEquals(good, back!!.first())
        assertNull("only song links", back[1].uri)
        assertEquals(1, back[1].plays)
        // Backups from 2.0 have no songs. The ones on the unit then stay.
        assertNull(ConfigStore.songsIn(ConfigStore.backup(c, emptyList()).replace("\"songs\"", "\"other\"")))
        assertNull(ConfigStore.songsIn("not a backup"))
    }
}
