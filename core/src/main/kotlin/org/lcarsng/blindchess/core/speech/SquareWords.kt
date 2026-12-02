package org.lcarsng.blindchess.core.speech

import org.lcarsng.blindchess.core.Square

/**
 * The ways to say a file or a rank: [spoken] forms go into the grammar of an offline
 * recognizer (the first one is the canonical form), [heard] forms are only understood, because
 * another recognizer may write them (Google: "be", "zeh"), but they stay out of the grammar.
 */
class Spellings(val spoken: List<String>, val heard: List<String> = emptyList()) {
    init {
        require(spoken.isNotEmpty()) { "need at least one spoken form" }
    }
}

/**
 * How squares are said in one language: the spellings of each file and each rank. A square is
 * said as file and rank ("e fünf", "Emil fünf").
 *
 * German after the measurement on the watch with Vosk (`docs/messungen/2026-12-02-felder-uhr.md`
 * in the docs repository): with single letters 12 of 16 squares were recognized, b never; with
 * the spelling names (Anton … Heinrich) all as said; with both in one grammar 13 of 14. The
 * user's decision (02.12.2026): allow both. So the grammar holds every square with the letter
 * and with the name, and 2 also as "zwo" (144 phrases). The model does not know "ef", "eff",
 * "beh", "deh"; "geh", "hah", "zeh" in the grammar drew other letters. They are only understood.
 *
 * Google offline on the phone (`docs/messungen/2026-12-02-felder-handy.md`) wrote the names as
 * "Gustaf", "Caesar", "Bertha" and "Emil" as "E-Mail" (second run: 14 of 16 understood, all 16
 * with "Gustaf" and "E-Mail" added).
 *
 * English is not measured; its grammar is the canonical form only.
 *
 * @param joined word sequences a recognizer writes for one word, normalised like [words]
 *   ("E-Mail" -> "e", "mail" for "emil")
 */
class SquareWords private constructor(
    val language: Language,
    private val files: List<Spellings>,
    private val ranks: List<Spellings>,
    private val joined: Map<List<String>, String> = emptyMap(),
) {
    init {
        require(files.size == 8 && ranks.size == 8) { "need 8 files and 8 ranks" }
    }

    // Keys are normalised like [words] ("Cäsar" -> "caesar"); a letter or digit always counts.
    private val fileOf: Map<String, Int> = ('a'..'h').mapIndexed { i, c -> "$c" to i }.toMap() + index(files)
    private val rankOf: Map<String, Int> = ('1'..'8').mapIndexed { i, c -> "$c" to i }.toMap() + index(ranks)

    /** The canonical way to say [square], e.g. "e fünf". */
    fun spoken(square: Square): String = spokenForms(square).first()

    /** All ways to say [square] that go into the grammar, the canonical one first. */
    fun spokenForms(square: Square): List<String> =
        files[square.file].spoken.flatMap { file -> ranks[square.rank].spoken.map { rank -> "$file $rank" } }

    /**
     * The grammar of the squares for an offline recognizer: the 64 canonical forms in the order
     * of [Square.all], then the other spoken forms.
     */
    val allSpoken: List<String> by lazy {
        Square.all.map(::spoken) + Square.all.flatMap { spokenForms(it).drop(1) }
    }

    /** The file (0..7) a normalised word names, also the letter itself; null if none. */
    internal fun file(word: String): Int? = fileOf[word]

    /** [heard] with the word sequences of [joined] replaced by their one word. */
    internal fun join(heard: List<String>): List<String> {
        if (joined.isEmpty()) return heard
        val out = ArrayList<String>(heard.size)
        var i = 0
        while (i < heard.size) {
            val match = joined.entries.firstOrNull { (seq, _) -> heard.subList(i, minOf(heard.size, i + seq.size)) == seq }
            if (match != null) {
                out += match.value
                i += match.key.size
            } else {
                out += heard[i++]
            }
        }
        return out
    }

    /** The rank (0..7) a normalised word names, also the digit itself; null if none. */
    internal fun rank(word: String): Int? = rankOf[word]

    companion object {
        private fun index(lists: List<Spellings>): Map<String, Int> =
            lists.flatMapIndexed { i, s -> (s.spoken + s.heard).map { words(it).single() to i } }.toMap()

        val GERMAN = SquareWords(
            Language.GERMAN,
            files = listOf(
                Spellings(listOf("a", "anton"), listOf("ah")),
                Spellings(listOf("b", "berta"), listOf("be", "beh", "bertha")),
                Spellings(listOf("c", "cäsar"), listOf("ce", "ze", "zeh", "tse", "tseh", "zäsar")),
                Spellings(listOf("d", "dora"), listOf("de", "deh", "dee")),
                Spellings(listOf("e", "emil"), listOf("eh", "email")),
                Spellings(listOf("f", "friedrich"), listOf("ef", "eff")),
                Spellings(listOf("g", "gustav"), listOf("ge", "geh", "gustaf")),
                Spellings(listOf("h", "heinrich"), listOf("ha", "hah")),
            ),
            ranks = listOf(
                Spellings(listOf("eins"), listOf("ein", "eine")),
                Spellings(listOf("zwei", "zwo")),
                Spellings(listOf("drei")),
                Spellings(listOf("vier")),
                Spellings(listOf("fünf")),
                Spellings(listOf("sechs")),
                Spellings(listOf("sieben")),
                Spellings(listOf("acht")),
            ),
            joined = mapOf(listOf("e", "mail") to "emil"),
        )

        val ENGLISH = SquareWords(
            Language.ENGLISH,
            files = listOf(
                Spellings(listOf("a"), listOf("ay")),
                Spellings(listOf("bee"), listOf("be")),
                Spellings(listOf("see"), listOf("sea", "cee")),
                Spellings(listOf("dee")),
                Spellings(listOf("e"), listOf("ee")),
                Spellings(listOf("ef"), listOf("eff")),
                Spellings(listOf("gee"), listOf("jee")),
                Spellings(listOf("aitch"), listOf("age")),
            ),
            ranks = listOf(
                Spellings(listOf("one"), listOf("won")),
                Spellings(listOf("two"), listOf("to", "too")),
                Spellings(listOf("three")),
                Spellings(listOf("four"), listOf("for")),
                Spellings(listOf("five")),
                Spellings(listOf("six")),
                Spellings(listOf("seven")),
                Spellings(listOf("eight"), listOf("ate")),
            ),
        )

        fun of(language: Language): SquareWords = when (language) {
            Language.GERMAN -> GERMAN
            Language.ENGLISH -> ENGLISH
        }
    }
}
