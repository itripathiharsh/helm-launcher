package com.helm.launcher

import com.helm.launcher.data.Book
import com.helm.launcher.data.HINDI_WORDS
import com.helm.launcher.data.Words
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class WordsTest {
    private val book = Words.book

    @Test fun everyLineIsWhole() {
        val slot = Regex("""\{t?\}""")
        val lines = HINDI_WORDS.lines().filter { it.isNotBlank() }
        lines.forEach { l ->
            val sides = l.split(" = ")
            assertEquals(l, 2, sides.size)
            assertEquals("Slots of: $l", slot.findAll(sides[0]).map { it.value }.toList(), slot.findAll(sides[1]).map { it.value }.toList())
            assertTrue("Still English: $l", Words.inHindi(sides[1]) || sides[1].none { it.isLetter() } || sides[1] == "Dashscape")
        }
        val twice = lines.groupBy { it.substringBefore(" = ") }.filter { it.value.size > 1 }.keys
        assertTrue("Listed twice: $twice", twice.isEmpty())
    }

    @Test fun slotsKeepNamesAndTranslateTheRest() {
        val b = Book("Fuel = पेट्रोल\n{t} near you = पास में {t}\nCall {} = {} को कॉल करें")
        assertEquals("पास में पेट्रोल", b.find("Fuel near you"))
        assertEquals("Fuel को कॉल करें", b.find("Call Fuel"))
        assertNull(b.find("Midnight Highway"))
    }

    /** Reads Dashscape's own source, so a new text can't be added without its Hindi. */
    @Test fun everyTextOnScreenHasHindi() {
        val root = File("src/main/java/com/helm/launcher").takeIf { it.isDirectory } ?: File("app/src/main/java/com/helm/launcher")
        val files = root.walk().filter { it.extension == "kt" && it.name !in setOf("Hindi.kt", "Words.kt", "Route.kt", "Icons.kt", "Kit.kt") }
        val missing = files.flatMap { f ->
            texts(f.readText()).filter(::isShown).filter { book.find(it) == null && it !in NOT_SHOWN }.map { "${f.name}: $it" }
        }.toSortedSet()
        assertTrue("No Hindi for ${missing.size}:\n" + missing.joinToString("\n"), missing.isEmpty())
    }

    /** A capital, then small letters, and nothing that only code would have. */
    private fun isShown(s: String) = s.length > 1 && s.first().isUpperCase() && s.any { it.isLowerCase() } && s.none { it in "\\_" }

    /** Every string in a Kotlin file, with 7 where a value goes in. Strings inside a value are read too. */
    private fun texts(code: String): List<String> {
        val found = ArrayList<String>()
        var i = 0
        fun string(): String {
            val s = StringBuilder()
            while (code[i] != '"') when {
                code[i] == '\\' -> { s.append(if (code[i + 1] in "\"'") code[i + 1] else '\\'); i += 2 }
                code.startsWith("\${", i) -> {
                    i += 2
                    var deep = 1
                    while (deep > 0) when (code[i++]) { '{' -> deep++; '}' -> deep--; '"' -> found += string() }
                    s.append('7')
                }
                code[i] == '$' && code[i + 1].isLetter() -> { i++; while (code[i].isLetterOrDigit()) i++; s.append('7') }
                else -> s.append(code[i++])
            }
            i++
            return s.toString()
        }
        while (i < code.length) when {
            code.startsWith("//", i) -> i = code.indexOf('\n', i).let { if (it < 0) code.length else it }
            code.startsWith("/*", i) -> i = code.indexOf("*/", i) + 2
            code.startsWith("\"\"\"", i) -> i = code.indexOf("\"\"\"", i + 3) + 3
            code.startsWith("'\"'", i) -> i += 3
            code[i] == '"' -> { i++; found += string() }
            else -> i++
        }
        return found
    }

    private companion object {
        /** Theme names, date patterns, log lines and notes to the compiler. */
        val NOT_SHOWN = setOf(
            "Apex", "Altitude", "CarReadout", "Cassette", "Gazette", "Matrix", "Monaco", "Neon City", "Quartz", "Signal", "Dune", "Heritage", "Nocturne", "Obsidian", "Porcelain", "Titanium", "Afterglow", "Capsule", "Cobalt", "Copperline", "Eclipse", "Graphite", "Harbour", "Meadow", "Midnight", "Mosaic", "Orchid", "Skyline", "Sonar", "Voltage", "Viridian", "Viridian 2.0", "Riviera", "Alabaster", "Bullion", "Fjord", "Parade", "Pulse", "Vector", "Lagoon", "Breeze", "Corsa", "Dashscape", "Dashscape 7",
            "EEE d MMM", "EEEdMMM", "HH:mm", "User-Agent", "Dashscape-launcher/2.13 (Android)", "HelmCurtain", "HelmSpeed", "NewApi", "MissingPermission", "Deprecated in Java",
            "Widget setup has no result contract", "Could not replace 7", "Could not save settings", "Could not cover the player", "TLSv1.3", "Almost the name", "Request failed: 7 7", "Listened to 7% of the last minute, 7 ms lost", "Could not save the played songs", "Could not note the last song",
            "Request failed: 7", "Weather unavailable: 7", "Bad length", "Bad varint", "Bad wire type",
            // Said, not shown, and Navigator holds both languages.
            "Let's go. 7", "I should 7 at 7.", "I'm here: ",
            "Asia/Kolkata", "Asia/Calcutta", "Track", "Could not save the trips",
            "Europe/Berlin", "Europe/Busingen", "Europe/Paris", "Europe/Zurich", "HelmButton", "ClickableViewAccessibility", "Could not show the Dashscape button",
            "Car adapter: 7", "CarReadout: 7", "Could not keep the speed limits", "Hey Dashscape could not start", "Hey Dashscape lost the microphone",
            "Update download: 7", "Could not install the update", "Install ended: 7 7", "Voice download: 7", "HelmSound", "Sound: 7", "Welcome: 7", "Copy of the music: 7", "Listened to 7% of the last minute", "ViewConstructor", "Opening: waited %.1f s, %d frames, %d slow, worst %d ms", "Hey", "Android ", "Answer 7", "Cut short", "Not downloaded", "Range", "Accept-Encoding", "UnsafeDynamicallyLoadedCode",
        )
    }
}
