package org.lcarsng.blindchess.core.speech

import org.lcarsng.blindchess.core.Square

/**
 * How squares are said in one language: a word for each file and each rank. The first word of
 * each list is the canonical one ([spoken], the grammar of an offline recognizer); the others
 * are spellings a recognizer may write for the same sound. All words are given normalised like
 * [words] (lower case, umlauts as ae/oe/ue).
 *
 * Which spellings the recognizers really write for "be", "ce", "de", "ge" is still to be
 * measured (Phase 5, step 2); the lists are a first guess.
 */
class SquareWords private constructor(
    val language: Language,
    private val files: List<List<String>>,
    private val ranks: List<List<String>>,
    /** How the canonical words are written in [spoken] (with umlauts). */
    private val display: Map<String, String> = emptyMap(),
) {
    init {
        require(files.size == 8 && ranks.size == 8) { "need 8 files and 8 ranks" }
    }

    private val fileOf: Map<String, Int> = index(files) + ('a'..'h').mapIndexed { i, c -> "$c" to i }
    private val rankOf: Map<String, Int> = index(ranks) + ('1'..'8').mapIndexed { i, c -> "$c" to i }

    /** How [square] is said, e.g. "e fünf"; the phrase for a recognizer grammar. */
    fun spoken(square: Square): String =
        listOf(files[square.file].first(), ranks[square.rank].first()).joinToString(" ") { display[it] ?: it }

    /** All 64 squares as they are said, in the order of [Square.all]. */
    val allSpoken: List<String> by lazy { Square.all.map(::spoken) }

    /** The file (0..7) a normalised word names, also the letter itself; null if none. */
    internal fun file(word: String): Int? = fileOf[word]

    /** The rank (0..7) a normalised word names, also the digit itself; null if none. */
    internal fun rank(word: String): Int? = rankOf[word]

    companion object {
        private fun index(lists: List<List<String>>): Map<String, Int> =
            lists.flatMapIndexed { i, list -> list.map { it to i } }.toMap()

        val GERMAN = SquareWords(
            Language.GERMAN,
            files = listOf(
                listOf("a", "ah"),
                listOf("be", "beh"),
                listOf("ce", "ze", "zeh", "tse", "tseh"),
                listOf("de", "deh"),
                listOf("e", "eh"),
                listOf("ef", "eff"),
                listOf("ge", "geh"),
                listOf("ha", "hah"),
            ),
            ranks = listOf(
                listOf("eins", "ein", "eine"),
                listOf("zwei", "zwo"),
                listOf("drei"),
                listOf("vier"),
                listOf("fuenf"),
                listOf("sechs"),
                listOf("sieben"),
                listOf("acht"),
            ),
            display = mapOf("fuenf" to "fünf"),
        )

        val ENGLISH = SquareWords(
            Language.ENGLISH,
            files = listOf(
                listOf("a", "ay"),
                listOf("bee", "be"),
                listOf("see", "sea", "cee"),
                listOf("dee"),
                listOf("e", "ee"),
                listOf("ef", "eff"),
                listOf("gee", "jee"),
                listOf("aitch", "age"),
            ),
            ranks = listOf(
                listOf("one", "won"),
                listOf("two", "to", "too"),
                listOf("three"),
                listOf("four", "for"),
                listOf("five"),
                listOf("six"),
                listOf("seven"),
                listOf("eight", "ate"),
            ),
        )

        fun of(language: Language): SquareWords = when (language) {
            Language.GERMAN -> GERMAN
            Language.ENGLISH -> ENGLISH
        }
    }
}
