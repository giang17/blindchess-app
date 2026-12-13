package org.lcarsng.blindchess.core.quiz

import org.lcarsng.blindchess.core.Square
import org.lcarsng.blindchess.core.speech.Command
import org.lcarsng.blindchess.core.speech.Language
import org.lcarsng.blindchess.core.speech.Vocabulary
import java.util.Locale

/**
 * Spoken texts of the reach quiz for one language, after the texts of the first version
 * (`knight_quiz_*`), shorter: they are heard after every square. Like [Phrases], the text
 * follows the state.
 *
 * The knight quiz asks for all squares and says the missed ones of a skipped position; the bishop
 * quiz asks for 6 and says only how many were missing: the board shows them.
 */
interface ReachPhrases {
    /**
     * The question for the current square. The first position of a game explains the task; a
     * repeated question in a position that is under way says what has been found so far.
     */
    fun question(quiz: ReachQuiz): String

    /**
     * Spoken after a reply: the verdict on each square, how many are left or that the position
     * is solved, what was missed in a skipped position, a round summary if the round is over.
     */
    fun feedback(quiz: ReachQuiz): String

    /** Spoken once the game is over. */
    fun finished(quiz: ReachQuiz, newHighscore: Boolean): String

    companion object {
        fun of(language: Language): ReachPhrases = when (language) {
            Language.GERMAN -> GermanReachPhrases
            Language.ENGLISH -> EnglishReachPhrases
        }
    }
}

private fun List<Square>.spoken() = joinToString(", ")

private fun seconds(locale: Locale, quiz: ReachQuiz): String? =
    quiz.averageAnswerTime?.let { String.format(locale, "%.1f", it.inWholeMilliseconds / 1000.0) }

object GermanReachPhrases : ReachPhrases {
    private val skip = Vocabulary.GERMAN.canonical(Command.SKIP)

    private fun name(piece: ReachPiece) = when (piece) {
        ReachPiece.KNIGHT -> "Springer"
        ReachPiece.BISHOP -> "Läufer"
    }

    override fun question(quiz: ReachQuiz): String {
        val square = checkNotNull(quiz.currentSquare) { "the quiz is over" }
        val piece = name(quiz.piece)
        val found = quiz.targets.filter { it in quiz.found }
        return when {
            found.isNotEmpty() -> "$piece auf $square. Gefunden: ${found.spoken()}. Noch ${quiz.required - found.size}."
            quiz.position == 0 && quiz.piece.asksAll -> "$piece auf $square. Nenne alle Felder, die er erreicht."
            quiz.position == 0 -> "$piece auf $square. Nenne ${quiz.required} Felder, die er erreicht."
            else -> "$piece auf $square."
        }
    }

    override fun feedback(quiz: ReachQuiz): String {
        val verdict = checkNotNull(quiz.lastVerdict) { "no reply evaluated yet" }
        val text = when (verdict.outcome) {
            SquaresOutcome.ANSWERED -> buildList {
                verdict.named(SquareOutcome.FOUND).takeIf { it.isNotEmpty() }?.let { add("Richtig: ${it.spoken()}.") }
                verdict.named(SquareOutcome.WRONG).takeIf { it.isNotEmpty() }?.let { add("Falsch: ${it.spoken()}.") }
                verdict.named(SquareOutcome.ALREADY_FOUND).takeIf { it.isNotEmpty() }
                    ?.let { add("Schon gefunden: ${it.spoken()}.") }
                when {
                    verdict.solved && verdict.piece.asksAll -> add("Alle ${verdict.targets.size} gefunden.")
                    verdict.solved -> add("${verdict.required} gefunden.")
                    !quiz.isFinished -> add("Noch ${verdict.left}.")
                }
            }.joinToString(" ")
            SquaresOutcome.NOT_UNDERSTOOD -> "Nicht verstanden. Sag ein Feld wie e5, oder $skip."
            SquaresOutcome.NO_ANSWER -> "Zeit abgelaufen. ${germanTriesLeft(verdict.attemptsLeft)}"
            SquaresOutcome.LISTEN_FAILED -> GERMAN_LISTEN_FAILED
            SquaresOutcome.SKIPPED -> {
                val missed = if (verdict.piece.asksAll) "Verpasst: ${verdict.missed.spoken()}." else "${verdict.left} ${if (verdict.left == 1) "fehlte" else "fehlten"} noch."
                when (verdict.skipReason) {
                    SkipReason.PLAYER, null -> "Übersprungen. $missed"
                    SkipReason.NO_ANSWER -> "Zeit abgelaufen. $missed"
                    else -> "Ich überspringe den ${name(verdict.piece)} auf ${verdict.square}. $missed"
                }
            }
        }
        return if (quiz.roundJustCompleted && !quiz.isFinished) {
            "$text Runde ${quiz.round - 1} geschafft, ${quiz.score} Punkte."
        } else {
            text
        }
    }

    override fun finished(quiz: ReachQuiz, newHighscore: Boolean): String = buildString {
        append(if (quiz.endedByMistakes) "Spiel vorbei nach ${quiz.mistakes} Fehlern. " else "Quiz beendet. ")
        append("${quiz.score} Punkte")
        if (quiz.timeBonus > 0) append(", davon ${quiz.timeBonus} Zeitbonus")
        append(".")
        seconds(Locale.GERMAN, quiz)?.let { append(" Im Schnitt $it Sekunden je Antwort.") }
        if (newHighscore) append(" Neuer Highscore!")
    }
}

object EnglishReachPhrases : ReachPhrases {
    private val skip = Vocabulary.ENGLISH.canonical(Command.SKIP)

    private fun name(piece: ReachPiece) = when (piece) {
        ReachPiece.KNIGHT -> "Knight"
        ReachPiece.BISHOP -> "Bishop"
    }

    override fun question(quiz: ReachQuiz): String {
        val square = checkNotNull(quiz.currentSquare) { "the quiz is over" }
        val piece = name(quiz.piece)
        val found = quiz.targets.filter { it in quiz.found }
        return when {
            found.isNotEmpty() -> "$piece on $square. Found: ${found.spoken()}. ${quiz.required - found.size} to go."
            quiz.position == 0 && quiz.piece.asksAll -> "$piece on $square. Name all squares it reaches."
            quiz.position == 0 -> "$piece on $square. Name ${quiz.required} squares it reaches."
            else -> "$piece on $square."
        }
    }

    override fun feedback(quiz: ReachQuiz): String {
        val verdict = checkNotNull(quiz.lastVerdict) { "no reply evaluated yet" }
        val text = when (verdict.outcome) {
            SquaresOutcome.ANSWERED -> buildList {
                verdict.named(SquareOutcome.FOUND).takeIf { it.isNotEmpty() }?.let { add("Correct: ${it.spoken()}.") }
                verdict.named(SquareOutcome.WRONG).takeIf { it.isNotEmpty() }?.let { add("Wrong: ${it.spoken()}.") }
                verdict.named(SquareOutcome.ALREADY_FOUND).takeIf { it.isNotEmpty() }
                    ?.let { add("Already found: ${it.spoken()}.") }
                when {
                    verdict.solved && verdict.piece.asksAll -> add("All ${verdict.targets.size} found.")
                    verdict.solved -> add("${verdict.required} found.")
                    !quiz.isFinished -> add("${verdict.left} to go.")
                }
            }.joinToString(" ")
            SquaresOutcome.NOT_UNDERSTOOD -> "Sorry, I didn't get that. Say a square like e5, or $skip."
            SquaresOutcome.NO_ANSWER -> "Time's up. ${englishTriesLeft(verdict.attemptsLeft)}"
            SquaresOutcome.LISTEN_FAILED -> ENGLISH_LISTEN_FAILED
            SquaresOutcome.SKIPPED -> {
                val missed = if (verdict.piece.asksAll) "Missed: ${verdict.missed.spoken()}." else "${verdict.left} ${if (verdict.left == 1) "was" else "were"} still missing."
                when (verdict.skipReason) {
                    SkipReason.PLAYER, null -> "Skipped. $missed"
                    SkipReason.NO_ANSWER -> "Time's up. $missed"
                    else -> "Skipping the ${name(verdict.piece).lowercase()} on ${verdict.square}. $missed"
                }
            }
        }
        return if (quiz.roundJustCompleted && !quiz.isFinished) {
            "$text Round ${quiz.round - 1} done, ${quiz.score} points."
        } else {
            text
        }
    }

    override fun finished(quiz: ReachQuiz, newHighscore: Boolean): String = buildString {
        append(if (quiz.endedByMistakes) "Game over after ${quiz.mistakes} mistakes. " else "Quiz finished. ")
        append("${quiz.score} points")
        if (quiz.timeBonus > 0) append(", including a time bonus of ${quiz.timeBonus}")
        append(".")
        seconds(Locale.ENGLISH, quiz)?.let { append(" On average $it seconds per answer.") }
        if (newHighscore) append(" New high score!")
    }
}
