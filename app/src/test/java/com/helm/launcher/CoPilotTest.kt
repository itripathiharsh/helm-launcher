package com.helm.launcher

import com.helm.launcher.data.HelmConfig
import com.helm.launcher.data.Language
import com.helm.launcher.data.Paper
import com.helm.launcher.data.PaperKind
import com.helm.launcher.data.Papers
import com.helm.launcher.data.Words
import com.helm.launcher.system.BreakWatch
import com.helm.launcher.system.CrashWatch
import com.helm.launcher.system.Road
import com.helm.launcher.system.RoadCell
import com.helm.launcher.system.RoadSense
import com.helm.launcher.system.SpeedVolume
import com.helm.launcher.system.limitNow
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
import java.util.GregorianCalendar

/** What looks after the driver: limits, cameras, papers, breaks, volume and crashes. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CoPilotTest {
    @After fun english() = Words.use(Language.English)

    // --- Road ---

    private val answer = """{"elements":[
        {"type":"way","id":1,"geometry":[{"lat":28.600,"lon":77.200},{"lat":28.610,"lon":77.200}],"tags":{"highway":"primary","maxspeed":"50"}},
        {"type":"way","id":2,"geometry":[{"lat":28.605,"lon":77.195},{"lat":28.605,"lon":77.205}],"tags":{"highway":"residential","maxspeed":"30"}},
        {"type":"way","id":3,"geometry":[{"lat":28.600,"lon":77.2002},{"lat":28.610,"lon":77.2002}],"tags":{"highway":"trunk","oneway":"yes","maxspeed":"80"}},
        {"type":"way","id":4,"geometry":[{"lat":28.620,"lon":77.200},{"lat":28.630,"lon":77.200}],"tags":{"highway":"secondary"}},
        {"type":"way","id":5,"geometry":[{"lat":28.640,"lon":77.200},{"lat":28.650,"lon":77.200}],"tags":{"highway":"primary","maxspeed":"2030"}},
        {"type":"way","id":6,"geometry":[{"lat":28.660,"lon":77.200},{"lat":28.670,"lon":77.200}],"tags":{"highway":"primary","maxspeed:forward":"60","maxspeed:backward":"40 mph"}},
        {"type":"node","id":9,"lat":28.6200,"lon":77.2000,"tags":{"highway":"speed_camera"}}]}"""
    private val cell = RoadCell.parse(answer)
    private fun limit(lat: Double, lon: Double, heading: Float, c: RoadCell = cell) = RoadSense().limit(listOf(c), lat, lon, heading, 12f, 1_000)

    @Test fun knowsTheRoadItIsOn() {
        assertEquals(50f, limit(28.602, 77.19995, 180f))
        assertEquals("a crossing road counts only for those driving along it", 30f, limit(28.605, 77.1965, 90f))
        assertNull("two roads side by side with different limits: nothing is better than wrong", limit(28.602, 77.2001, 0f))
        assertEquals("the one-way road beside it can't be the one when driving against it", 50f, limit(28.602, 77.2001, 180f))
        assertNull("no limit on the map", limit(28.625, 77.200, 0f))
        assertNull("a typing mistake on the map", limit(28.645, 77.200, 0f))
        assertEquals(60f, limit(28.665, 77.200, 0f)); assertEquals(64.4f, limit(28.665, 77.200, 180f)!!, 0.1f)
        assertNull("far from any road", limit(28.60, 77.25, 0f))
    }

    @Test fun keepsTheLimitAtARedLightButNotForever() {
        val s = RoadSense()
        assertEquals(50f, s.limit(listOf(cell), 28.602, 77.19995, 180f, 12f, 0))
        assertEquals(50f, s.limit(listOf(cell), 28.602, 77.19995, null, 0f, 60_000))
        assertNull(s.limit(listOf(cell), 28.602, 77.19995, null, 0f, 400_000))
        s.limit(listOf(cell), 28.602, 77.19995, 180f, 12f, 500_000)
        assertNull("off onto an unknown road", s.limit(listOf(cell), 28.602, 77.21, 90f, 12f, 510_000))
    }

    @Test fun storedAreaIsTheSame() {
        val again = RoadCell.unpack(cell.pack())
        assertEquals(cell.ways.size, again.ways.size); assertEquals(1, again.cams.size)
        assertEquals(50f, limit(28.602, 77.19995, 180f, again)); assertEquals(60f, limit(28.665, 77.200, 0f, again))
        assertEquals(0, RoadCell.unpack("w x y\nc\nnonsense").ways.size)
    }

    @Test fun onlyTheRoughAreaIsSent() {
        val url = android.net.Uri.decode(RoadCell.url(RoadCell.key(28.6139, 77.2090)))
        assertTrue(url, "bbox:28.6000,77.2000,28.6500,77.2500" in url)
        assertFalse("6139" in url || "2090" in url)
        assertEquals("south-west of zero too", -1 to -1, RoadCell.key(-0.01, -0.01))
    }

    @Test fun camerasAheadOnly() {
        fun cam(lat: Double, lon: Double, heading: Float?) = RoadSense.camera(listOf(cell), lat, lon, heading, 20f)?.second
        assertEquals(333.0, cam(28.617, 77.2000, 0f)!!, 5.0)
        assertNull("behind the car", cam(28.623, 77.2000, 0f)); assertNull("on the next road", cam(28.617, 77.2010, 0f)); assertNull("too far to matter", cam(28.605, 77.2000, 0f)); assertNull(cam(28.617, 77.2, null))
    }

    @Test fun lowerLimitWins() {
        val c = HelmConfig(speedAlert = 80)
        assertEquals(50, c.limitNow(Road(50f))); assertEquals(80, c.limitNow(Road(100f))); assertEquals(80, c.limitNow(Road()))
        assertEquals("switched off", 80, c.copy(roadLimits = false).limitNow(Road(50f))); assertEquals(0, HelmConfig().limitNow(Road()))
        assertEquals(30, HelmConfig(speedUnit = com.helm.launcher.data.SpeedUnit.Mph).limitNow(Road(48.28f)))
    }

    // --- Papers ---

    private fun at(y: Int, m: Int, d: Int, h: Int = 13) = GregorianCalendar(y, m - 1, d, h, 0).timeInMillis

    @Test fun paperDates() {
        assertEquals(20270305, Papers.day("5", "3", "2027")); assertEquals(20270305, Papers.day("05", "03", "27")); assertEquals(20280229, Papers.day("29", "2", "2028"))
        for ((d, m, y) in listOf(Triple("29", "2", "2027"), Triple("31", "4", "2027"), Triple("0", "1", "2027"), Triple("1", "13", "2027"), Triple("", "1", "2027"), Triple("1", "1", "1890"))) assertNull("$d $m $y", Papers.day(d, m, y))
        assertEquals(0, Papers.daysLeft(20261228, at(2026, 12, 28))); assertEquals(1, Papers.daysLeft(20261229, at(2026, 12, 28, 23))); assertEquals(-1, Papers.daysLeft(20261227, at(2026, 12, 28, 0))); assertEquals(365, Papers.daysLeft(20271228, at(2026, 12, 28)))
    }

    @Test fun paperRemindersAreRare() {
        val told = (45 downTo -21).map(Papers::stage)
        assertEquals("never goes back", told.sorted(), told); assertEquals(0, Papers.stage(31)); assertEquals(1, Papers.stage(30))
        assertEquals("30, 14, 7, then 3, 2, 1, 0, then weekly", listOf(30, 14, 7, 3, 2, 1, 0, -1, -8, -15), (45 downTo -21).filter { Papers.stage(it) != Papers.stage(it + 1) })
    }

    @Test fun paperWords() {
        val p = Paper(PaperKind.Insurance, 20270109)
        assertEquals("Insurance runs out in 12 days", Papers.say(p, at(2026, 12, 28))); assertEquals("Insurance has run out", Papers.say(p, at(2027, 1, 10)))
        Words.use(Language.Hindi)
        assertEquals("बीमा (इंश्योरेंस) 12 दिन में ख़त्म हो रहा है", Words.tr(Papers.say(p, at(2026, 12, 28))))
        assertEquals("आप 2 घंटे 5 मिनट से गाड़ी चला रहे हैं", Words.tr("You have been driving for 2 h 5 min")); assertEquals("300 मी आगे स्पीड कैमरा है", Words.tr("Speed camera in 300 m"))
    }

    @Test fun fastagMessages() {
        assertEquals(415.0, Papers.balanceIn("Rs.85.00 debited from your ICICI FASTag for toll at Kherki Daula. Avl Bal: Rs.415.00")!!, 0.0)
        assertEquals(1240.5, Papers.balanceIn("Dear Customer, toll of INR 120 paid via FASTag UP32AB1234. Available balance is INR 1,240.50.")!!, 0.0)
        assertNull("another account", Papers.balanceIn("Your a/c XX12 is debited by Rs.500. Avl Bal Rs.12,000")); assertNull(Papers.balanceIn("Recharge your FASTag today and win"))
    }

    // --- Break and volume ---

    @Test fun suggestsABreak() {
        val b = BreakWatch(); var told = ArrayList<Int>()
        for (min in 0..200) b.fix(20f, 1_000_000L + min * 60_000L, 120)?.let { told += min }
        assertEquals(listOf(120, 165), told)
        val c = BreakWatch(); told = ArrayList()
        for (min in 0..200) b.takeIf { false } ?: c.fix(if (min in 60..80) 0f else 20f, 1_000_000L + min * 60_000L, 120)?.let { told += min }
        assertEquals("a stop of 20 minutes starts the count again", listOf<Int>(), told)
        assertNull("switched off", BreakWatch(1L, 9_000_000L).fix(20f, 9_060_000L, 0))
        assertNull("the unit's clock jumped to the right year", BreakWatch(1_000L, 2_000L).fix(20f, at(2026, 12, 28), 120))
    }

    private class Knob(var at: Int) { val s = SpeedVolume(); fun drive(kmh: Float, strength: Int = 2) { at += s.step(kmh, strength, at, 15) } }

    @Test fun volumeFollowsTheRoad() {
        val k = Knob(6)
        k.drive(20f); assertEquals(6, k.at)
        k.drive(110f); assertEquals(9, k.at)
        k.drive(108f); assertEquals("steady", 9, k.at)
        k.at = 5; k.drive(110f); assertEquals("the driver's own choice stays", 5, k.at)
        k.drive(0f); assertEquals(2, k.at)
        val top = Knob(14); top.drive(110f, 3); assertEquals(15, top.at); top.drive(0f, 3); assertEquals("only what was added is taken away", 14, top.at)
        val mute = Knob(0); mute.drive(110f, 3); assertEquals("muted stays muted", 0, mute.at)
        val off = Knob(6); off.drive(110f); off.drive(110f, 0); assertEquals("switched off on the way", 6, off.at)
        val slow = Knob(6); for (v in 0..110) slow.drive(v.toFloat()); for (v in 110 downTo 0) slow.drive(v.toFloat()); assertEquals("there and back", 6, slow.at)
        val shake = Knob(6); var changes = 0; repeat(60) { val b = shake.at; shake.drive(60f + it % 4); if (b != shake.at) changes++ }; assertTrue("$changes", changes <= 1)
    }

    // --- Crash ---

    /** One GPS speed a second, with a knock just before second [at]. */
    private fun ride(force: Float, at: Int, vararg mps: Float): Boolean {
        val w = CrashWatch(30f); var crash = false
        mps.forEachIndexed { i, v -> if (i == at) w.knock(force, 1_000_000L + i * 1000L - 200); if (w.speed(v, 1_000_000L + i * 1000L)) crash = true }
        return crash
    }

    @Test fun crashes() {
        assertTrue("into a wall", ride(60f, 3, 15f, 15f, 15f, 3f, 0f, 0f)); assertTrue("off the road", ride(45f, 3, 25f, 25f, 25f, 14f, 6f, 2f, 1f, 0f))
        assertFalse("a pothole", ride(60f, 3, 15f, 15f, 15f, 14f, 14f, 15f, 15f, 15f, 15f, 15f, 15f, 15f, 0f))
        assertFalse("a pothole before a red light", ride(60f, 3, 15f, 15f, 15f, 14f, 13f, 11f, 9f, 8f, 5f, 3f, 1f, 0f, 0f))
        assertFalse("hard braking without a knock", ride(9f, 3, 20f, 20f, 20f, 12f, 4f, 0f, 0f)); assertFalse("a door slammed while parked", ride(60f, 3, 0f, 0f, 0f, 0f, 0f)); assertFalse("a speed bump", ride(35f, 3, 4f, 4f, 4f, 3f, 1f, 0f))
        assertNotNull(CrashWatch(30f))
    }
}
