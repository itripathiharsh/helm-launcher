package com.helm.launcher.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.Serializable
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

@Serializable
enum class Language(val label: String) { Auto("Same as the unit"), English("English"), Hindi("हिन्दी") }

/**
 * Dashscape is written in English, and [tr] swaps a text for the driver's language as it is shown.
 * Names of songs, people, apps and roads never come through here, so they stay as they are.
 */
object Words {
    /** Read while drawing, so changing the language redraws every screen at once. */
    var hindi by mutableStateOf(false)
        private set

    fun use(language: Language) { hindi = language == Language.Hindi || language == Language.Auto && Locale.getDefault().language == "hi" }

    val locale: Locale get() = if (hindi) HINDI else Locale.getDefault()
    val HINDI = Locale("hi", "IN")

    fun tr(text: String): String = if (hindi) book.find(text) ?: text else text

    /** For names the driver may have typed: only Dashscape's own ready-made ones are swapped. */
    fun name(text: String): String = if (text in ours) tr(text) else text
    private val ours = setOf("Home", "Work", "Parked car")

    fun inHindi(text: String) = text.any { it in '\u0900'..'\u097F' }

    val book by lazy { Book(HINDI_WORDS) }
}

/** One "English = translation" per line. {} stands for a name or number kept as it is, {t} for a part that is translated too. */
class Book(text: String) {
    private class Pattern(val find: Regex, val to: List<String>, val translate: List<Boolean>)

    val plain = HashMap<String, String>()
    private val patterns = ArrayList<Pattern>()
    private val seen = ConcurrentHashMap<String, String>()

    init {
        for (line in text.lineSequence()) {
            if (line.isBlank()) continue
            val (from, to) = line.trim().split(" = ", limit = 2)
            if (!SLOT.containsMatchIn(from)) { plain[from] = to; continue }
            patterns += Pattern(
                Regex(SLOT.split(from).joinToString("(.+?)", "^", "$") { Regex.escape(it) }, RegexOption.DOT_MATCHES_ALL),
                SLOT.split(to), SLOT.findAll(from).map { it.value == "{t}" }.toList(),
            )
        }
    }

    fun find(text: String): String? {
        plain[text]?.let { return it }
        seen[text]?.let { return it.ifEmpty { null } }
        val made = patterns.firstNotNullOfOrNull { p ->
            p.find.matchEntire(text)?.let { m ->
                buildString {
                    p.to.forEachIndexed { i, part ->
                        append(part)
                        if (i < p.to.lastIndex) m.groupValues[i + 1].let { v -> append(if (p.translate[i]) find(v) ?: v else v) }
                    }
                }
            }
        }
        if (seen.size > 500) seen.clear()
        seen[text] = made.orEmpty()
        return made
    }

    private companion object { val SLOT = Regex("""\{t?\}""") }
}
