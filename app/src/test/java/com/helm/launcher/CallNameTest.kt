package com.helm.launcher

import com.helm.launcher.talk.CallName
import com.helm.launcher.talk.Gate
import com.helm.launcher.theme.Themes
import com.helm.launcher.ui.CallNameSheet
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CallNameTest {
    private val parts = File("../voice/model/tokens.txt").readLines().map { it.substringBeforeLast(' ') }.filterNot { it.startsWith("<") }

    @Test fun keepsOnlyTheName() {
        assertEquals("Jarvis", CallName.clean("  hey   Jarvis "))
        assertEquals("Heyward", CallName.clean("Heyward"))
        assertEquals("", CallName.clean("Hey"))
    }

    @Test fun saysWhatIsWrong() {
        for (n in listOf("Jarvis", "Raja", "My Car")) assertNull(n, CallName.wrong(n))
        for (n in listOf("राजा", "R2D2", "Raja!", "Zoë")) assertEquals(n, CallName.Wrong.Letters, CallName.wrong(n))
        for (n in listOf("Om", "Leo", "A B")) assertEquals(n, CallName.Wrong.Short, CallName.wrong(n))
    }

    /** One unknown part and the engine refuses the whole list, "Hey Dashscape" with it. */
    @Test fun everyNameIsMadeOfKnownParts() {
        for (n in listOf("Jarvis", "Raja", "Shera", "Chetak", "Toofan", "Xylophone Quiz", "My Car", "zzzz", "Bhaiya", "aaaaaaaaaaaaaaaaaaaa")) {
            val lines = CallName.lines(n, parts)!!.split('/')
            assertTrue(n, lines.size in 1..24)
            for (l in lines) {
                assertTrue(l, l.startsWith("▁HE Y ▁") && l.endsWith(" @OWN"))
                assertEquals(l, emptyList<String>(), l.split(' ').filterNot { it[0] in ":#@" || it in parts })
            }
        }
    }

    @Test fun nothingToAddForDashscapeItself() { for (n in listOf("", "Dashscape", "hey dashscape", "Om")) assertNull(n, CallName.lines(n, parts)) }
}

/** The numbers are from a real car: a voice 55 dB below full, in a quiet of 2 out of 32768. */
class HearingTest {
    private fun tone(level: Int, chunks: Int) = List(chunks) { c -> ShortArray(1600) { i -> (level * 1.41 * kotlin.math.sin((c * 1600 + i) * 0.35)).toInt().toShort() } }
    private fun loud(f: FloatArray) = kotlin.math.sqrt(f.map { it * it }.average()).toFloat()

    @Test fun aFaintVoiceIsBroughtUp() {
        val l = com.helm.launcher.talk.Loudness()
        tone(3, 20).forEach { l.even(it, it.size) }
        for (s in tone(50, 8)) assertTrue(loud(l.even(s, s.size)) in 0.05f..0.12f)
    }

    @Test fun aGoodMicrophoneIsLeftAlone() {
        val l = com.helm.launcher.talk.Loudness()
        tone(60, 20).forEach { assertTrue("noise stays noise", loud(l.even(it, it.size)) < 0.02f) }
        for (s in tone(4000, 8)) { val f = l.even(s, s.size); assertTrue(loud(f) in 0.09f..0.3f); assertTrue(f.all { it in -1f..1f }) }
    }

    @Test fun cutsOutOneShortCall() {
        fun run(vararg s: List<ShortArray>): Int { val t = com.helm.launcher.talk.Takes(); return s.toList().flatten().count { t.hear(it, it.size) != null } }
        assertEquals("said twice", 2, run(tone(2, 10), tone(50, 9), tone(2, 12), tone(50, 9), tone(2, 12)))
        assertEquals("a click", 0, run(tone(2, 10), tone(50, 1), tone(2, 12)))
        assertEquals("a whole sentence", 0, run(tone(2, 10), tone(50, 40), tone(2, 12)))
    }

    @Test fun keepsWhatIsSafeToAnswerTo() {
        val nexon = "▁HA N I X ON"; val data = "▁HERE ▁DA TA"
        assertEquals(listOf(nexon), CallName.taught(listOf(listOf(nexon, nexon), listOf("▁HI T TER"), listOf(nexon))))
        assertEquals("short, but heard twice", listOf(data), CallName.taught(listOf(listOf(data), listOf(data, "▁HI D D A"))))
        assertTrue(CallName.same("▁HE N I X ON", listOf(nexon)))
        for (o in listOf("▁HE LE N A X ON", "▁OR G AN IC S ▁ON", data, "")) assertTrue(o, !CallName.same(o, listOf(nexon)))
        val parts = File("../voice/model/tokens.txt").readLines().map { it.substringBeforeLast(' ') }
        assertTrue(CallName.lines("Nexon", parts, listOf(nexon))!!.endsWith("/$nexon :4 #0.1 @OWN"))
        assertEquals("Dashscape can be taught too", "$nexon :4 #0.1 @OWN", CallName.lines("", parts, listOf(nexon)))
        assertNull("a part the engine doesn't know", CallName.lines("", parts, listOf("▁HA QQQQ")))
    }
}

class CallNameShots : Shots() {
    @Test fun sheet() {
        val a = Themes.byId("obsidian")
        shot("name-new", a) { CallNameSheet("", true, 0, null, false, false, {}, {}, {}, {}) }
        shot("name-teach", a) { CallNameSheet("Nexon", true, 0, 1, false, false, {}, {}, {}, {}) }
        shot("name-try", a) { CallNameSheet("Nexon", true, 0, null, false, true, {}, {}, {}, {}) }
        shot("name-heard", Themes.byId("viridian")) { CallNameSheet("Nexon", true, 2, null, false, true, {}, {}, {}, {}) }
        shot("name-off", a) { CallNameSheet("Raja", false, 0, null, false, false, {}, {}, {}, {}) }
    }
}

/** The unit's own music is taken out of the microphone. */
class EchoTest {
    private val rnd = java.util.Random(7)
    /** Music on channel 1, and on channel 0 the same music after a walk through the cabin, with a [voice] over it. */
    private fun cabin(seconds: Int, voice: (Int) -> Double = { 0.0 }): ShortArray {
        var a = 0.0
        val m = DoubleArray(seconds * 16_000) { a = 0.7 * a + rnd.nextGaussian() * 500; a }
        return ShortArray(m.size * 2) { i -> val t = i / 2; (if (i % 2 == 1) m[t] else 0.1 * (if (t > 18) m[t - 18] else 0.0) + 0.05 * (if (t > 300) m[t - 300] else 0.0) + voice(t)).toInt().toShort() }
    }
    private fun loud(s: List<Short>) = kotlin.math.sqrt(s.map { it.toDouble() * it }.average())
    private fun run(x: ShortArray) = com.helm.launcher.talk.Echo().let { e -> x.asList().chunked(3200).flatMap { e.clean(it.toShortArray(), it.size, 1).asList() } }

    @Test fun musicGoesAndTheVoiceStays() {
        val x = cabin(8) { t -> if (t > 7 * 16_000) 300 * kotlin.math.sin(t * 0.3) else 0.0 }
        val out = run(x)
        val before = loud(x.filterIndexed { i, _ -> i % 2 == 0 }.subList(96_000, 111_000)); val after = loud(out.subList(96_000, 111_000))
        assertTrue("$before to $after", after < before * 0.3)
        assertEquals("the voice", 212.0, loud(out.subList(113_000, 127_000)), 45.0)
    }

    @Test fun withoutMusicNothingChanges() {
        val out = run(ShortArray(64_000) { i -> if (i % 2 == 0) (100 * kotlin.math.sin(i * 0.15)).toInt().toShort() else 0 })
        assertEquals(70.0, loud(out.subList(8_000, 32_000)), 5.0)
    }

    @Test fun onlyACopyIsTakenOut() {
        fun two(a: Int, b: Int) = ShortArray(3200) { i -> ((if (i % 2 == 0) a else b) * 1.41 * kotlin.math.sin((i / 2) * 0.35)).toInt().toShort() }
        val none = com.helm.launcher.talk.Copy.NONE
        val c = com.helm.launcher.talk.Copy()
        repeat(40) { assertEquals("a voice alone proves nothing", none, c.find(two(300, 0), 3200, false)) }
        repeat(40) { c.find(two(60, 500), 3200, true) }
        assertEquals(1, c.find(two(300, 0), 3200, false))
        repeat(40) { assertEquals("a loud voice over music", 1, c.find(two(900, 500), 3200, true)) }
        val twoMics = com.helm.launcher.talk.Copy()
        repeat(60) { assertEquals(none, twoMics.find(two(300, 500), 3200, true)) }
        repeat(40) { c.find(two(300, 280), 3200, false) }
        assertEquals("a second microphone after all", none, c.find(two(300, 280), 3200, false))
    }
}

class NearTest {
    @Test fun overMusicTheBonesAreEnough() {
        for (s in listOf("▁THE ▁ N I X ON", "▁HE Y ▁NEXT ▁ON", "▁IN ▁ X ON", "▁HE ▁K NE X ONE", "▁HA ▁NI X ON")) assertTrue(s, CallName.near(s, "Nexon"))
        for (s in listOf("▁I ▁HAVE ▁SOME B O D Y", "▁NEXT ▁ON E", "▁ N I X ON", "▁PLAY ▁THE ▁SO NG", "▁THANK S", "▁KNOW ▁HIS ▁SO N", "▁AND ▁THEN ▁HE ▁SAID", "")) assertTrue(s, !CallName.near(s, "Nexon"))
        assertTrue("too short to be sure", !CallName.near("▁HE Y ▁TA TA", "Tata"))
    }
}

/** The engine only works while there is something to hear, and never misses the start of a call. */
class GateTest {
    private val r = java.util.Random(4)
    private fun bit(level: Int) = ShortArray(1600) { (r.nextGaussian() * level).toInt().toShort() }
    private fun Gate.run(levels: List<Int>) = levels.map { l -> val s = bit(l); pass(s, 1600, FloatArray(1) { l.toFloat() }).map { it[0].toInt() } }

    @Test fun aQuietCarCostsNothing() {
        val g = Gate()
        g.run(List(30) { 4 })
        assertTrue("quiet", g.run(List(600) { 4 }).all { it.isEmpty() })
        g.run(List(600) { 60 })
        g.run(List(300) { 40 + r.nextInt(40) })
        assertTrue("an engine or a fan, up and down", g.run(List(600) { 40 + r.nextInt(40) }).count { it.isNotEmpty() } < 60)
        assertTrue("a voice over it", g.run(List(4) { 300 }).all { it.isNotEmpty() })
        g.run(List(600) { 60 })
        assertTrue("an even road noise", g.run(List(600) { 60 }).all { it.isEmpty() })
    }

    @Test fun aCallIsHeardFromJustBeforeItsStart() {
        val g = Gate()
        g.run(List(50) { 5 })
        val out = g.run(listOf(200, 300, 20, 250) + List(20) { 5 })
        assertEquals("the moment before comes along", listOf(5, 5, 5, 5, 5, 5, 200), out[0])
        assertEquals(listOf(listOf(300), listOf(20), listOf(250)), out.subList(1, 4))
        assertEquals("a second and a half after it, the engine rests", 13, out.drop(4).count { it.isNotEmpty() })
    }

    @Test fun afterTheLastSoundItSaysSoOnce() {
        val g = Gate()
        g.run(List(50) { 5 }); g.run(listOf(300))
        assertEquals(1, (1..40).count { g.run(listOf(5)); g.shut })
    }
}
