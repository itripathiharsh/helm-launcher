package com.helm.launcher.system

import java.io.InputStream
import java.io.OutputStream

/** Talks to an ELM327 adapter, the chip (or its copy) in nearly every plug-in car reader. */
class Elm(private val from: InputStream, private val to: OutputStream, private val nap: (Long) -> Unit = Thread::sleep) {
    /** Everything up to the ">" that means "ready", or null when the adapter has gone quiet. */
    fun ask(command: String, limitMs: Long = 3_000): String? {
        while (from.available() > 0) from.read() // left over from a question that took too long
        to.write((command + "\r").toByteArray())
        to.flush()
        val said = StringBuilder()
        var waited = 0L
        while (waited < limitMs) {
            // Looked at instead of waited for, because a Bluetooth stream can't be told to give up.
            if (from.available() == 0) { nap(10); waited += 10; continue }
            val c = from.read()
            if (c < 0) return null
            if (c == '>'.code) return said.toString()
            if (c != 0 && said.length < 4_000) said.append(c.toChar())
        }
        return null
    }
}

/** Reads the adapter's answers. All of this is the common OBD-II standard, the same in every car. */
object Obd {
    private val HEX = Regex("[0-9A-F]+")

    /** Each answer on its own line, without spaces, echoes or remarks such as SEARCHING... */
    private fun lines(text: String) = text.uppercase().replace("SEARCHING...", "").split('\r', '\n').map { it.replace(" ", "") }.filter { it.isNotEmpty() }

    /** The bytes after "41 0C", or null when this car doesn't know the question. */
    fun data(text: String?, pid: Int): IntArray? {
        val head = "41%02X".format(pid)
        val l = lines(text ?: return null).firstOrNull { it.startsWith(head) && HEX.matches(it) } ?: return null
        return bytes(l.drop(4))
    }

    private fun bytes(s: String) = IntArray(s.length / 2) { s.substring(it * 2, it * 2 + 2).toInt(16) }

    /** Which questions the car can answer, from the answers to 0100, 0120 and 0140. */
    fun known(text: String?, from: Int): Set<Int> {
        val b = data(text, from) ?: return emptySet()
        return (0 until minOf(32, b.size * 8)).filter { b[it / 8] shr (7 - it % 8) and 1 == 1 }.map { from + it + 1 }.toSet()
    }

    fun rpm(b: IntArray?) = b?.takeIf { it.size >= 2 }?.let { (it[0] * 256 + it[1]) / 4 }
    fun kmh(b: IntArray?) = b?.firstOrNull()
    fun celsius(b: IntArray?) = b?.firstOrNull()?.let { it - 40 }
    fun percent(b: IntArray?) = b?.firstOrNull()?.let { it * 100 / 255 }
    /** Grams of air a second. */
    fun air(b: IntArray?) = b?.takeIf { it.size >= 2 }?.let { (it[0] * 256 + it[1]) / 100f }
    fun litresPerHour(b: IntArray?) = b?.takeIf { it.size >= 2 }?.let { (it[0] * 256 + it[1]) / 20f }
    /** A petrol engine burns one gram of petrol with 14.7 grams of air, and a litre weighs about 745 grams. */
    fun petrolFromAir(gramsPerSecond: Float) = gramsPerSecond * 3600f / 14.7f / 745f

    /** "12.4V" */
    fun volts(text: String?) = text?.let { Regex("(\\d{1,2}\\.\\d)\\s*V?").find(it) }?.groupValues?.get(1)?.toFloatOrNull()?.takeIf { it in 5f..30f }

    /** The warning light, and how many problems are stored. */
    fun light(b: IntArray?): Pair<Boolean, Int>? = b?.firstOrNull()?.let { (it and 0x80 != 0) to (it and 0x7F) }

    /**
     * Stored problems such as P0301. Newer cars ([can]) put the number of codes first and may spread them over several
     * numbered lines; older ones send three codes a line, filled up with zeros.
     */
    fun codes(text: String?, can: Boolean): List<String> {
        val l = lines(text ?: return emptyList())
        val found = ArrayList<String>()
        fun pairs(b: IntArray) { for (i in 0 until b.size - 1 step 2) if (b[i] != 0 || b[i + 1] != 0) found += code(b[i], b[i + 1]) }
        val parts = l.filter { it.length > 2 && it[1] == ':' && HEX.matches(it.drop(2)) }
        if (can && parts.isNotEmpty()) {
            val all = parts.joinToString("") { it.drop(2) }
            if (all.startsWith("43") && all.length >= 4) { val b = bytes(all.drop(2)); pairs(b.copyOfRange(1, minOf(b.size, 1 + b[0] * 2))) }
        } else for (line in l) if (line.startsWith("43") && HEX.matches(line)) {
            val b = bytes(line.drop(2))
            if (can) { if (b.isNotEmpty()) pairs(b.copyOfRange(1, minOf(b.size, 1 + b[0] * 2))) } else pairs(b)
        }
        return found.distinct()
    }

    private fun code(a: Int, b: Int) = "PCBU"[a shr 6].toString() + (a shr 4 and 3) + "%X%02X".format(a and 15, b)

    /** What the usual codes mean, in words a driver can take to a garage. */
    fun meaning(code: String): String = MEANINGS[code] ?: when {
        code.matches(Regex("P030[1-9]")) -> "Cylinder ${code.last()} misfires"
        code.startsWith("P030") || code.startsWith("P031") -> "The engine misfires"
        code.startsWith("P00") || code.startsWith("P01") || code.startsWith("P02") -> "Fuel or air supply"
        code.startsWith("P03") -> "Ignition"
        code.startsWith("P04") -> "Exhaust cleaning"
        code.startsWith("P05") -> "Speed or idle control"
        code.startsWith("P06") -> "Engine computer"
        code.startsWith("P07") || code.startsWith("P08") || code.startsWith("P09") -> "Gearbox"
        code.startsWith("C") -> "Brakes, steering or suspension"
        code.startsWith("B") -> "Airbags or body"
        code.startsWith("U") -> "Parts of the car can't reach each other"
        else -> "A problem only this maker's garage can name"
    }

    private val MEANINGS = mapOf(
        "P0101" to "Air flow sensor", "P0102" to "Air flow sensor", "P0113" to "Air temperature sensor", "P0117" to "Engine temperature sensor", "P0118" to "Engine temperature sensor",
        "P0128" to "The engine stays too cold, often the thermostat", "P0130" to "Oxygen sensor", "P0131" to "Oxygen sensor", "P0135" to "Oxygen sensor heater", "P0141" to "Oxygen sensor heater",
        "P0171" to "Too much air or too little fuel", "P0172" to "Too much fuel or too little air", "P0217" to "The engine is too hot", "P0300" to "The engine misfires",
        "P0325" to "Knock sensor", "P0335" to "Crankshaft sensor", "P0340" to "Camshaft sensor", "P0401" to "Exhaust gas recirculation", "P0420" to "The catalytic converter works poorly",
        "P0442" to "A small leak in the fuel vapour system", "P0455" to "A leak in the fuel vapour system, often a loose fuel cap", "P0500" to "Speed sensor", "P0505" to "Idle control",
        "P0562" to "The battery voltage is low", "P0563" to "The battery voltage is high", "P0700" to "Gearbox",
    )
}

/** Adds up fuel and distance from the readings, and says how far a litre takes the car on this drive. */
class FuelCount {
    var litres = 0.0; private set
    var km = 0.0; private set
    private var at = 0L

    fun add(litresPerHour: Float?, kmh: Int?, now: Long) {
        val hours = (now - at) / 3_600_000.0
        // After a gap nobody knows what happened in between.
        if (at != 0L && now - at in 1..10_000 && litresPerHour != null && kmh != null) { litres += litresPerHour * hours; km += kmh * hours }
        at = now
    }

    val kmPerLitre: Float? get() = if (km < 1 || litres < 0.02) null else (km / litres).toFloat()
}
