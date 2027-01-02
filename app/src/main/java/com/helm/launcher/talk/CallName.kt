package com.helm.launcher.talk

import kotlin.math.ln

/** The driver's own name for Dashscape: "Hey Jarvis" instead of "Hey Dashscape". */
object CallName {
    const val OURS = "Dashscape"
    const val LONGEST = 20
    const val LESSONS = 3
    private const val WAYS = 5
    private const val MOST = 24

    enum class Wrong { Letters, Short }

    /** What was typed, as it is kept. A "Hey" in front is there already. */
    fun clean(typed: String): String = typed.trim().replace(Regex("\\s+"), " ").replace(Regex("^hey\\b[ ,]*", RegexOption.IGNORE_CASE), "").trim()

    /** Null when it can be used. The engine hears English letters, and a very short name turns up in ordinary talk all the time. */
    fun wrong(name: String): Wrong? = when {
        name.any { it !in 'a'..'z' && it !in 'A'..'Z' && it != ' ' } -> Wrong.Letters
        name.count { it != ' ' } < 4 -> Wrong.Short
        else -> null
    }

    /**
     * Spelling alone isn't enough: of a driver's nine calls in a real car, once loud enough, one was heard by its spelling and seven by what the
     * engine had written down from the other calls. "Hey Nexon" is "HA NIXON" to it. So the driver also says the name [LESSONS] times: see [taught].
     *
     * The engine's lines for [name], or null when there is nothing to add to "Hey Dashscape". [parts] are the model's, the most common first. */
    fun lines(name: String, parts: List<String>, taught: List<String> = emptyList()): String? =
        listOfNotNull(spelled(name, parts), taught.filter { l -> l.split(' ').all { it in parts } }.joinToString("/") { "$it :4 #0.1 @OWN" }.ifEmpty { null }).joinToString("/").ifEmpty { null }

    /** What to keep from what the engine wrote down for each call. Short ones turn up in ordinary talk, so they count only when heard twice. */
    fun taught(takes: List<List<String>>): List<String> {
        val times = takes.flatMap { it.distinct() }.groupingBy { it }.eachCount()
        return times.keys.filter { l -> val n = l.split(' ').size; n in 5..12 || n in 3..4 && times.getValue(l) > 1 }.sortedByDescending(times::getValue).take(18)
    }

    /** Whether [said] is one of the [taught] ways, give or take a letter in six. */
    fun same(said: String, taught: List<String>): Boolean { val s = letters(said); return taught.any { val t = letters(it); apart(s, t) <= maxOf(s.length, t.length) / 6 } }
    /** Worth listening to once more: about half the bones are there. */
    fun maybe(said: String, name: String): Boolean { val want = bones(name); val got = bones(said); return got.isNotEmpty() && apart(got, want) <= want.length / 2 }

    private fun letters(s: String) = s.filter { it.isLetter() }
    private fun apart(a: String, b: String): Int {
        var row = IntArray(b.length + 1) { it }
        for (i in a.indices) { val next = IntArray(b.length + 1); next[0] = i + 1; for (j in b.indices) next[j + 1] = minOf(next[j] + 1, row[j + 1] + 1, row[j] + if (a[i] == b[j]) 0 else 1); row = next }
        return row[b.length]
    }

    private fun spelled(name: String, parts: List<String>): String? {
        val n = clean(name)
        if (n.isEmpty() || n.equals(OURS, true) || wrong(n) != null) return null
        val rank = HashMap<String, Int>().apply { parts.forEachIndexed { i, p -> put(p, i) } }
        val ways = spellings(n.uppercase()).flatMapIndexed { i, s -> split(s, rank).take(if (i == 0) WAYS else 2) }.distinct().take(MOST)
        return ways.joinToString("/") { "▁HE Y ${it.joinToString(" ")} :4 #0.1 @OWN" }.ifEmpty { null }
    }

    /** As typed first, then the way an English ear would write the same sound, whole and in two halves: "Chetak", "Chetack", "Che tack". */
    private fun spellings(n: String): List<String> {
        val one = listOf(n) + SAME.filter { it.first.containsMatchIn(n) }.map { it.first.replace(n, it.second) }
        val all = SAME.fold(n) { s, (from, to) -> from.replace(s, to) }
        val whole = (one + all).distinct()
        return (whole + (listOf(n, all) + one).map { HALVES.replace(it, "$1 $2") }).distinct()
    }

    private val SAME = listOf("AA" to "A", "EE" to "I", "OO" to "U", "BH" to "B", "DH" to "D", "GH" to "G", "KH" to "K", "PH" to "F", "V" to "W", "I\\b" to "Y", "A\\b" to "ER", "([AEIOU])K\\b" to "$1CK", "(?<=[^AEIOU ])E(?=[^AEIOU ][AEIOU])" to "EE", "(?<=[^AEIOU ])A(?=[^AEIOU ][AEIOU])" to "AR").map { Regex(it.first) to it.second }
    /** Between a vowel and the next consonant that starts a syllable. */
    private val HALVES = Regex("([AEIOU])([^AEIOU ]H?[AEIOU])")

    /** The likeliest ways to put [text] together from the model's parts, best first. A common part is likelier than a rare one. */
    private fun split(text: String, rank: Map<String, Int>): List<List<String>> {
        val s = "▁" + text.replace(" ", "▁")
        val best = Array(s.length + 1) { listOf<Pair<Double, List<String>>>() }
        best[0] = listOf(0.0 to emptyList())
        for (end in 1..s.length) best[end] = (maxOf(0, end - 10) until end).flatMap { from ->
            val r = rank[s.substring(from, end)] ?: return@flatMap emptyList()
            best[from].map { (cost, way) -> cost + ln(r + 10.0) to way + s.substring(from, end) }
        }.sortedBy { it.first }.take(WAYS)
        return best[s.length].map { it.second }
    }

    /**
     * Over music the engine still gets the bones of a call right, but not its vowels: "hey next on", "the nixon" and "in x on" were all
     * "Hey Nexon". Only for names with enough bones to be sure, and only with something said before the name.
     */
    fun near(said: String, name: String): Boolean {
        val want = bones(name)
        if (want.length < 4) return false
        val text = letters(said)
        val got = bones(text)
        if (text.isEmpty() || got.isEmpty() || bones(text.take(1)).isNotEmpty() && got[0] == want[0]) return false
        return apart(got, want) <= if (want.length >= 8) 2 else 1
    }

    /** What stays of a word without its vowels and breath. */
    internal fun bones(s: String): String = letters(s).uppercase().replace("CK", "K").replace("QU", "K").replace("PH", "F").replace("SH", "S").replace("X", "KS").replace('C', 'K').replace('Q', 'K').replace('Z', 'S').filterNot { it in "AEIOUYHW" }
}
