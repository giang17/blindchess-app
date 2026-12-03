package org.lcarsng.blindchess.core.quiz

import org.lcarsng.blindchess.core.PlacedPiece
import org.lcarsng.blindchess.core.Square
import org.lcarsng.blindchess.core.speech.Command
import org.lcarsng.blindchess.core.speech.Language
import org.lcarsng.blindchess.core.speech.Vocabulary
import java.util.Locale

/**
 * Spoken texts of the moves quiz for one language: the pieces as in the memory quiz ("Weißer
 * Läufer c1."), the question "Wohin kann der weiße Läufer auf c1 ziehen?", the feedback as in
 * the knight quiz ("Richtig: d2. Noch 3."). Like [Phrases], the text follows the state.
 */
interface MovesPhrases {
    /** Before the pieces of a round: how many there are (and in the first round, what to do). */
    fun intro(quiz: MovesQuiz): String

    /** One piece as it is shown. */
    fun announce(placed: PlacedPiece): String

    /**
     * The question for the piece asked. The first round explains the task; a repeated question
     * that is under way says what has been found so far.
     */
    fun question(quiz: MovesQuiz): String

    /**
     * Spoken after a reply: the verdict on each square, how many are left or that all are found,
     * the missed squares of a skipped question, a round summary if the round is over.
     */
    fun feedback(quiz: MovesQuiz): String

    /** Spoken once the game is over. */
    fun finished(quiz: MovesQuiz, newHighscore: Boolean): String

    companion object {
        fun of(language: Language): MovesPhrases = when (language) {
            Language.GERMAN -> GermanMovesPhrases
            Language.ENGLISH -> EnglishMovesPhrases
        }
    }
}

private fun List<Square>.spoken() = joinToString(", ")

private fun seconds(locale: Locale, quiz: MovesQuiz): String? =
    quiz.averageAnswerTime?.let { String.format(locale, "%.1f", it.inWholeMilliseconds / 1000.0) }

object GermanMovesPhrases : MovesPhrases {
    private val skip = Vocabulary.GERMAN.canonical(Command.SKIP)

    override fun intro(quiz: MovesQuiz): String = when {
        quiz.roundIndex == 0 -> "Merk dir ${quiz.pieces} Figuren."
        else -> "Runde ${quiz.round}, ${quiz.pieces} Figuren."
    }

    override fun announce(placed: PlacedPiece) = "${GermanPieceNames.named(placed.piece)} ${placed.square}."

    override fun question(quiz: MovesQuiz): String {
        val asked = checkNotNull(quiz.currentQuestion) { "no question now" }
        val found = quiz.targets.filter { it in quiz.found }
        return when {
            found.isNotEmpty() ->
                "${GermanPieceNames.named(asked.piece)} auf ${asked.square}. Gefunden: ${found.spoken()}. " +
                    "Noch ${quiz.targets.size - found.size}."
            quiz.roundIndex == 0 ->
                "Wohin kann ${GermanPieceNames.the(asked.piece)} auf ${asked.square} ziehen? Nenne alle Felder."
            else -> "Wohin kann ${GermanPieceNames.the(asked.piece)} auf ${asked.square} ziehen?"
        }
    }

    override fun feedback(quiz: MovesQuiz): String {
        val verdict = checkNotNull(quiz.lastVerdict) { "no reply evaluated yet" }
        val text = when (verdict.outcome) {
            SquaresOutcome.ANSWERED -> buildList {
                verdict.named(SquareOutcome.FOUND).takeIf { it.isNotEmpty() }?.let { add("Richtig: ${it.spoken()}.") }
                verdict.named(SquareOutcome.WRONG).takeIf { it.isNotEmpty() }?.let { add("Falsch: ${it.spoken()}.") }
                verdict.named(SquareOutcome.ALREADY_FOUND).takeIf { it.isNotEmpty() }
                    ?.let { add("Schon gefunden: ${it.spoken()}.") }
                when {
                    verdict.allFound -> add("Alle ${verdict.targets.size} gefunden.")
                    !quiz.isFinished -> add("Noch ${verdict.missed.size}.")
                }
            }.joinToString(" ")
            SquaresOutcome.NOT_UNDERSTOOD -> "Nicht verstanden. Sag ein Feld wie e5, oder $skip."
            SquaresOutcome.NO_ANSWER -> "Zeit abgelaufen. ${germanTriesLeft(verdict.attemptsLeft)}"
            SquaresOutcome.LISTEN_FAILED -> GERMAN_LISTEN_FAILED
            SquaresOutcome.SKIPPED -> when (verdict.skipReason) {
                SkipReason.PLAYER, null -> "Übersprungen. Verpasst: ${verdict.missed.spoken()}."
                SkipReason.NO_ANSWER -> "Zeit abgelaufen. Verpasst: ${verdict.missed.spoken()}."
                else -> "Ich überspringe die Frage. Verpasst: ${verdict.missed.spoken()}."
            }
        }
        return if (quiz.roundJustCompleted && !quiz.isFinished) {
            "$text Runde ${quiz.round - 1} geschafft, ${quiz.score} Punkte."
        } else {
            text
        }
    }

    override fun finished(quiz: MovesQuiz, newHighscore: Boolean): String = buildString {
        append(if (quiz.endedByMistakes) "Spiel vorbei nach ${quiz.mistakes} Fehlern. " else "Quiz beendet. ")
        append("${quiz.score} Punkte")
        if (quiz.timeBonus > 0) append(", davon ${quiz.timeBonus} Zeitbonus")
        append(".")
        seconds(Locale.GERMAN, quiz)?.let { append(" Im Schnitt $it Sekunden je Antwort.") }
        if (newHighscore) append(" Neuer Highscore!")
    }
}

object EnglishMovesPhrases : MovesPhrases {
    private val skip = Vocabulary.ENGLISH.canonical(Command.SKIP)

    private fun capital(placed: PlacedPiece) = EnglishPieceNames.named(placed.piece).replaceFirstChar { it.uppercase() }

    override fun intro(quiz: MovesQuiz): String = when {
        quiz.roundIndex == 0 -> "Remember ${quiz.pieces} pieces."
        else -> "Round ${quiz.round}, ${quiz.pieces} pieces."
    }

    override fun announce(placed: PlacedPiece) = "${capital(placed)} ${placed.square}."

    override fun question(quiz: MovesQuiz): String {
        val asked = checkNotNull(quiz.currentQuestion) { "no question now" }
        val found = quiz.targets.filter { it in quiz.found }
        val where = "Where can the ${EnglishPieceNames.named(asked.piece)} on ${asked.square} move?"
        return when {
            found.isNotEmpty() ->
                "${capital(asked)} on ${asked.square}. Found: ${found.spoken()}. ${quiz.targets.size - found.size} to go."
            quiz.roundIndex == 0 -> "$where Name all its squares."
            else -> where
        }
    }

    override fun feedback(quiz: MovesQuiz): String {
        val verdict = checkNotNull(quiz.lastVerdict) { "no reply evaluated yet" }
        val text = when (verdict.outcome) {
            SquaresOutcome.ANSWERED -> buildList {
                verdict.named(SquareOutcome.FOUND).takeIf { it.isNotEmpty() }?.let { add("Correct: ${it.spoken()}.") }
                verdict.named(SquareOutcome.WRONG).takeIf { it.isNotEmpty() }?.let { add("Wrong: ${it.spoken()}.") }
                verdict.named(SquareOutcome.ALREADY_FOUND).takeIf { it.isNotEmpty() }
                    ?.let { add("Already found: ${it.spoken()}.") }
                when {
                    verdict.allFound -> add("All ${verdict.targets.size} found.")
                    !quiz.isFinished -> add("${verdict.missed.size} to go.")
                }
            }.joinToString(" ")
            SquaresOutcome.NOT_UNDERSTOOD -> "Sorry, I didn't get that. Say a square like e5, or $skip."
            SquaresOutcome.NO_ANSWER -> "Time's up. ${englishTriesLeft(verdict.attemptsLeft)}"
            SquaresOutcome.LISTEN_FAILED -> ENGLISH_LISTEN_FAILED
            SquaresOutcome.SKIPPED -> when (verdict.skipReason) {
                SkipReason.PLAYER, null -> "Skipped. Missed: ${verdict.missed.spoken()}."
                SkipReason.NO_ANSWER -> "Time's up. Missed: ${verdict.missed.spoken()}."
                else -> "Skipping the question. Missed: ${verdict.missed.spoken()}."
            }
        }
        return if (quiz.roundJustCompleted && !quiz.isFinished) {
            "$text Round ${quiz.round - 1} done, ${quiz.score} points."
        } else {
            text
        }
    }

    override fun finished(quiz: MovesQuiz, newHighscore: Boolean): String = buildString {
        append(if (quiz.endedByMistakes) "Game over after ${quiz.mistakes} mistakes. " else "Quiz finished. ")
        append("${quiz.score} points")
        if (quiz.timeBonus > 0) append(", including a time bonus of ${quiz.timeBonus}")
        append(".")
        seconds(Locale.ENGLISH, quiz)?.let { append(" On average $it seconds per answer.") }
        if (newHighscore) append(" New high score!")
    }
}
