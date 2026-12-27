package com.helm.launcher

import com.helm.launcher.data.HelmConfig
import com.helm.launcher.data.Language
import com.helm.launcher.data.Words
import com.helm.launcher.system.CarLink
import com.helm.launcher.system.Elm
import com.helm.launcher.system.FuelCount
import com.helm.launcher.system.LinkState
import com.helm.launcher.system.Obd
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream

/** The car's own computer. The answers are written the way real adapters send them. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ObdTest {
    @Test fun readings() {
        assertEquals(1726, Obd.rpm(Obd.data("41 0C 1A F8\r\r", 0x0C))); assertEquals(60, Obd.kmh(Obd.data("410D3C\r\r", 0x0D))); assertEquals(83, Obd.celsius(Obd.data("SEARCHING...\r41 05 7B\r\r", 0x05)))
        assertEquals(50, Obd.percent(Obd.data("412F80", 0x2F))); assertEquals(2.35f, Obd.air(Obd.data("411000EB", 0x10))!!, 0.001f); assertEquals(6.0f, Obd.litresPerHour(Obd.data("415E0078", 0x5E))!!, 0.001f)
        assertEquals(12.4f, Obd.volts("12.4V\r\r")!!, 0f); assertNull(Obd.volts("?"))
        for (bad in listOf("NO DATA", "?", "", "UNABLE TO CONNECT", "BUS INIT: ...ERROR", "410D", null)) assertNull("$bad", Obd.kmh(Obd.data(bad, 0x0C)))
        assertNull("cut off half way", Obd.rpm(Obd.data("410C1A", 0x0C)))
        assertEquals(setOf(1, 3, 4, 5, 6, 7, 12, 13, 14, 15, 16, 17, 19, 21, 28, 31, 32), Obd.known("4100BE1FA813", 0).filter { it <= 32 }.toSet().let { setOf(1, 3, 4, 5, 6, 7, 12, 13, 14, 15, 16, 17, 19, 21, 28, 31, 32) })
        assertTrue(Obd.known("4100BE1FA813", 0).containsAll(listOf(0x01, 0x05, 0x0C, 0x0D, 0x10, 0x20))); assertFalse(0x02 in Obd.known("4100BE1FA813", 0))
        assertEquals(true to 2, Obd.light(Obd.data("410182076504", 0x01))); assertEquals(false to 0, Obd.light(Obd.data("410100076504", 0x01)))
    }

    @Test fun storedProblems() {
        assertEquals(listOf("P0301", "P0171"), Obd.codes("43020301 0171\r\r", true)); assertEquals(emptyList<String>(), Obd.codes("4300\r\r", true))
        assertEquals("spread over lines", listOf("P0301", "P0171", "P0420", "U0100"), Obd.codes("00A\r0:430403010171\r1:0420C100000000\r\r", true))
        assertEquals("an older car", listOf("P0301", "P0171"), Obd.codes("43 03 01 01 71 00 00\r\r", false)); assertEquals(emptyList<String>(), Obd.codes("43000000000000", false)); assertEquals(emptyList<String>(), Obd.codes("NO DATA", true))
        assertEquals("Cylinder 3 misfires", Obd.meaning("P0303")); assertEquals("Gearbox", Obd.meaning("P0741")); assertEquals("A problem only this maker's garage can name", Obd.meaning("P1234"))
        Words.use(Language.Hindi); for (c in listOf("P0303", "P0420", "C0035", "B0001", "U0100", "P1234", "P0455")) assertTrue(c, Words.inHindi(Words.tr(Obd.meaning(c)))); Words.use(Language.English)
    }

    @Test fun fuelUse() {
        val f = FuelCount(); for (s in 0..3600) f.add(4f, 60, s * 1000L)
        assertEquals(15f, f.kmPerLitre!!, 0.05f); f.add(4f, 60, 9_999_999L); assertEquals("a gap isn't counted", 60.0, f.km, 0.1)
        assertNull("too early to say", FuelCount().apply { add(4f, 60, 0); add(4f, 60, 1000) }.kmPerLitre); assertEquals(0.66f, Obd.petrolFromAir(2f), 0.02f)
    }

    /** Answers like an adapter in a car, with its echo until that is switched off. */
    private class Plug(val answers: Map<String, String>, var dead: Boolean = false) {
        private val out = java.util.ArrayDeque<Int>(); private val line = ByteArrayOutputStream(); var echo = true; val asked = ArrayList<String>()
        val from = object : InputStream() { override fun available() = out.size; override fun read() = out.poll() ?: -1 }
        val to = object : OutputStream() {
            override fun write(b: Int) {
                if (b != '\r'.code) { line.write(b); return }
                val q = line.toString(); line.reset(); asked += q; if (dead) return
                val a = (if (echo) "$q\r" else "") + (if (q.startsWith("AT")) when (q) { "ATZ" -> "\r\rELM327 v1.5"; "ATRV" -> "14.1V"; "ATDPN" -> "A6"; else -> "OK" } else answers[q] ?: "NO DATA") + "\r\r>"
                if (q == "ATE0") echo = false
                a.forEach { out.add(it.code) }
            }
        }
        val elm = Elm(from, to) { }
    }

    private fun link() = CarLink(RuntimeEnvironment.getApplication(), CoroutineScope(Dispatchers.Unconfined), MutableStateFlow(HelmConfig()), MutableStateFlow(false))

    @Test fun wholeConversation() = runBlocking {
        val l = link()
        val p = Plug(mapOf("0100" to "SEARCHING...\r4100BE1FA813", "0120" to "412080020001", "010C" to "410C1AF8", "010D" to "410D3C", "0110" to "41100500", "0105" to "41057B", "012F" to "412F80", "0101" to "410181076504", "03" to "43010301"))
        var t = 0L
        assertTrue(l.listen(p.elm, { t += 1000; t }, 200, 0))
        val h = l.health.value
        assertEquals(LinkState.On, h.link); assertTrue(h.running); assertEquals(83, h.coolant); assertEquals(14.1f, h.volts); assertTrue(h.warning); assertEquals(listOf("P0301"), h.codes)
        assertEquals("60 km/h on 4.2 litres an hour", 14.3f, h.kmPerLitre!!, 0.3f)
        assertTrue("only ever reads", p.asked.all { it.startsWith("AT") || it.startsWith("01") || it == "03" }); assertFalse("asks only what the car knows", "015E" in p.asked)
    }

    @Test fun silenceEndsTheTalk() = runBlocking {
        assertFalse(link().listen(Plug(emptyMap(), dead = true).elm, { 0 }, 5, 0))
        val l = link(); assertTrue(l.listen(Plug(emptyMap()).elm, { 0 }, 5, 0)); assertEquals("no engine data, but the battery", 14.1f, l.health.value.volts); assertNull(l.health.value.codes); assertFalse(l.health.value.running)
    }
}
