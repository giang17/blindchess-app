package org.lcarsng.blindchess.core.speech

import java.util.Locale

/**
 * Finds a [Command] in what the recognizer heard.
 *
 * The recognizer returns several candidates, and the right one is not always first (measured
 * 01.12.2026: "Preis" 1.0 before "weiß" 0.78). So every candidate is checked, in the order the
 * recognizer gives them, and the first one that names exactly one command wins. Confidence is
 * ignored. A candidate naming two commands ("weiß oder schwarz") is ambiguous and skipped.
 *
 * Matching is on whole words after normalising case, punctuation, ß and umlauts, so "Weiß.",
 * "weiss" and "schwarz bitte" are understood, "Preis" and "weißt" are not.
 */
class AnswerParser(vocabulary: Vocabulary) {

    private val patterns: List<Pair<Command, List<String>>> =
        vocabulary.phrases.flatMap { (command, phrases) -> phrases.map { command to words(it) } }

    /** The command of the first candidate that names exactly one; null if none does. */
    fun parse(candidates: List<String>): Command? = candidates.firstNotNullOfOrNull(::parse)

    /** The command [text] names; null if it names none or more than one. */
    fun parse(text: String): Command? {
        val heard = words(text)
        val found = patterns.filter { (_, phrase) -> heard.containsSequence(phrase) }
            .map { it.first }
            .toSet()
        return found.singleOrNull()
    }

    private fun List<String>.containsSequence(phrase: List<String>): Boolean =
        phrase.isNotEmpty() && windowed(phrase.size).any { it == phrase }

    private companion object {
        private val separators = Regex("[^\\p{L}\\p{N}]+")

        fun words(text: String): List<String> =
            text.lowercase(Locale.ROOT)
                .replace("ß", "ss")
                .replace("ä", "ae")
                .replace("ö", "oe")
                .replace("ü", "ue")
                .split(separators)
                .filter { it.isNotEmpty() }
    }
}
