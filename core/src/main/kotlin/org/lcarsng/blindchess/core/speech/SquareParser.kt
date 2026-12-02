package org.lcarsng.blindchess.core.speech

import org.lcarsng.blindchess.core.Square

/** What the player said in a quiz that asks for squares. */
sealed interface SquareAnswer {
    /** One or more squares, in the order they were said, each once. */
    data class Squares(val squares: List<Square>) : SquareAnswer

    /** A command of the vocabulary (repeat, skip). */
    data class Said(val command: Command) : SquareAnswer
}

/**
 * Finds squares or a command in what the recognizer heard, for the knight quiz.
 *
 * A square is a file and a rank, written together ("e5", "E5") or as two words ("e 5",
 * "E-Fünf", "e fünf", "be drei", "ha acht", with the spelling names "Emil fünf", "Cäsar zwo";
 * English "e five", "bee three", "see two"). The words are those of [SquareWords]. Several
 * squares may be named in one answer ("e5 und f6"); other words are ignored.
 *
 * Like [AnswerParser], every candidate of the recognizer is checked in its order, and the first
 * one that names squares or exactly one command wins. A candidate naming squares and a command
 * ("e5 weiter") or two commands is ambiguous and skipped.
 */
class SquareParser(vocabulary: Vocabulary) {
    private val commands = AnswerParser(vocabulary)
    private val squareWords = SquareWords.of(vocabulary.language)

    /** The answer of the first candidate that gives one; null if none does. */
    fun parse(candidates: List<String>): SquareAnswer? = candidates.firstNotNullOfOrNull(::parse)

    /** The answer [text] gives; null if it names nothing or is ambiguous. */
    fun parse(text: String): SquareAnswer? {
        val heard = words(text)
        val squares = squaresIn(squareWords.join(heard))
        val said = commands.commandsIn(heard)
        return when {
            squares.isNotEmpty() && said.isEmpty() -> SquareAnswer.Squares(squares)
            squares.isEmpty() && said.size == 1 -> SquareAnswer.Said(said.single())
            else -> null
        }
    }

    private fun squaresIn(heard: List<String>): List<Square> {
        val found = LinkedHashSet<Square>()
        var i = 0
        while (i < heard.size) {
            val word = heard[i]
            val together = Square.parse(word)
            if (together != null) {
                found += together
                i++
                continue
            }
            val file = squareWords.file(word)
            val rank = heard.getOrNull(i + 1)?.let(squareWords::rank)
            if (file != null && rank != null) {
                found += Square(file, rank)
                i += 2
                continue
            }
            i++
        }
        return found.toList()
    }
}
