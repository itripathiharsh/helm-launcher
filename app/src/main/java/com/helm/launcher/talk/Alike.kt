package com.helm.launcher.talk

/** Finds the name that was meant among the ones Dashscape knows, however the recogniser spelled it. */
object Alike {
    private const val ENOUGH = 0.76

    /** The best match, or null when nothing is close. */
    fun <T> find(said: String, all: List<T>, name: (T) -> String): T? =
        all.map { it to score(said, name(it)) }.filter { it.second >= ENOUGH }.maxByOrNull { it.second }?.first

    fun score(said: String, name: String): Double {
        val a = sound(said)
        val b = sound(name)
        if (a.isEmpty() || b.isEmpty()) return 0.0
        if (a == b) return 1.0
        if (SAME.any { a in it && b in it }) return 0.98
        val x = a.split(' ')
        val y = b.split(' ')
        // "Ravi" is enough for "Ravi Mehta", and a song is often asked for by its first words.
        val short = if (x.size <= y.size) x else y
        val long = if (x.size <= y.size) y else x
        if (short.any { it.length > 2 } && short.all { s -> long.any { near(s, it) >= 0.8 } }) return 0.80 + 0.15 * short.size / long.size
        return near(a.replace(" ", ""), b.replace(" ", "")) * 0.97
    }

    private fun near(a: String, b: String): Double {
        val most = maxOf(a.length, b.length)
        if (most == 0) return 0.0
        var row = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val next = IntArray(b.length + 1)
            next[0] = i
            for (j in 1..b.length) next[j] = minOf(next[j - 1] + 1, row[j] + 1, row[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            row = next
        }
        return 1.0 - row[b.length].toDouble() / most
    }

    /** One rough spelling for everything that sounds the same, in Latin letters. */
    fun sound(s: String): String {
        var t = latin(Orders.fold(s))
        for ((from, to) in SOUNDS) t = t.replace(from, to)
        // Doubled letters say the same thing twice.
        // An "e" at the end is silent in English (YouTube), and Hindi spells such a word without it.
        return t.replace(Regex("([a-z])\\1+"), "$1").replace(Regex("(?<=[a-z]{3})e\\b"), "").replace(Regex("\\s+"), " ").trim()
    }

    private val SOUNDS = listOf("ph" to "f", "ee" to "i", "oo" to "u", "ou" to "u", "sh" to "s", "ck" to "k", "w" to "v", "z" to "j", "y" to "i", "q" to "k")

    private val LETTERS = mapOf(
        'अ' to "a", 'आ' to "aa", 'इ' to "i", 'ई' to "i", 'उ' to "u", 'ऊ' to "u", 'ए' to "e", 'ऐ' to "ai", 'ओ' to "o", 'औ' to "au", 'ऑ' to "o", 'ऋ' to "ri", 'ऍ' to "e",
        'ा' to "a", 'ि' to "i", 'ी' to "i", 'ु' to "u", 'ू' to "u", 'े' to "e", 'ै' to "ai", 'ो' to "o", 'ौ' to "au", 'ॉ' to "o", 'ृ' to "ri", 'ॅ' to "e", 'ं' to "n", 'ः' to "",
    )
    private val CONSONANTS = mapOf(
        'क' to "k", 'ख' to "kh", 'ग' to "g", 'घ' to "gh", 'ङ' to "n", 'च' to "ch", 'छ' to "chh", 'ज' to "j", 'झ' to "jh", 'ञ' to "n", 'ट' to "t", 'ठ' to "th", 'ड' to "d", 'ढ' to "dh", 'ण' to "n",
        'त' to "t", 'थ' to "th", 'द' to "d", 'ध' to "dh", 'न' to "n", 'प' to "p", 'फ' to "f", 'ब' to "b", 'भ' to "bh", 'म' to "m", 'य' to "y", 'र' to "r", 'ल' to "l", 'व' to "v", 'श' to "sh", 'ष' to "sh", 'स' to "s", 'ह' to "h", 'ळ' to "l",
    )

    // Below the tables above, because it needs them.
    private val SAME = listOf(
        setOf("mum", "mom", "mummy", "mommy", "mammi", "mami", "maa", "ma", "mother", "amma", "mata ji"),
        setOf("dad", "daddy", "papa", "pappa", "father", "pitaji", "baba", "abba"),
        setOf("wife", "biwi", "patni", "wifey"), setOf("husband", "hubby", "pati"),
        setOf("brother", "bhai", "bhaiya", "bro"), setOf("sister", "behan", "didi", "bahan"),
        setOf("home", "ghar", "house"), setOf("work", "office", "ofis", "offis", "daftar"),
    ).map { s -> s.map(::sound).toSet() }

    private fun latin(s: String): String = buildString {
        s.forEachIndexed { i, c ->
            // Heard as an "n" inside a word (चाँद) and hardly at its end (माँ).
            if (c == 'ँ' || c == 'ं') { if (s.getOrElse(i + 1) { ' ' } != ' ') append('n'); return@forEachIndexed }
            val k = CONSONANTS[c]
            if (k == null) { if (c != '्') append(LETTERS[c] ?: c.toString()); return@forEachIndexed }
            append(k)
            val next = s.getOrNull(i + 1)
            // The "a" that every consonant carries, unless a vowel sign, a joined letter or the end of the word replaces it.
            if (next != null && next != ' ' && next != '्' && (next in CONSONANTS || next == 'ं')) append('a')
        }
    }
}
