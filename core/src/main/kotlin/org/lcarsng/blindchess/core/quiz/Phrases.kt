package org.lcarsng.blindchess.core.quiz

import org.lcarsng.blindchess.core.Square
import org.lcarsng.blindchess.core.SquareColor
import org.lcarsng.blindchess.core.speech.Command
import org.lcarsng.blindchess.core.speech.Language
import org.lcarsng.blindchess.core.speech.Vocabulary
import java.util.Locale

/**
 * Spoken texts of the position quiz for one language. The session picks the text from the
 * state, never the other way round: no code looks at what was spoken to decide what happens.
 */
interface Phrases {
    fun question(square: Square): String

    /** Spoken after a reply: the verdict, a round summary if the round is over. */
    fun feedback(quiz: PositionQuiz): String

    /** Spoken once the game is over. */
    fun finished(quiz: PositionQuiz, newHighscore: Boolean): String

    companion object {
        fun of(language: Language): Phrases = when (language) {
            Language.GERMAN -> GermanPhrases
            Language.ENGLISH -> EnglishPhrases
        }
    }
}

/**
 * When the time to listen is up (user 02.12.2026: "time's up" instead of "nothing heard", the
 * player was only thinking), the tries that are left for this square or knight position.
 */
internal fun germanTriesLeft(tries: Int) = if (tries == 1) "Noch ein Versuch." else "Noch $tries Versuche."

internal fun englishTriesLeft(tries: Int) = if (tries == 1) "One try left." else "$tries tries left."

/** The recognizer failed: not the player's doing, so no word about tries. */
internal const val GERMAN_LISTEN_FAILED = "Ich konnte nicht zuhören."
internal const val ENGLISH_LISTEN_FAILED = "I couldn't listen."

private fun seconds(locale: Locale, quiz: PositionQuiz): String? =
    quiz.averageAnswerTime?.let { String.format(locale, "%.1f", it.inWholeMilliseconds / 1000.0) }

object GermanPhrases : Phrases {
    private val words = Vocabulary.GERMAN

    private fun name(color: SquareColor) =
        words.canonical(if (color == SquareColor.WHITE) Command.WHITE else Command.BLACK)

    override fun question(square: Square) = "Welche Farbe hat das Feld $square?"

    override fun feedback(quiz: PositionQuiz): String {
        val verdict = checkNotNull(quiz.lastVerdict) { "no reply evaluated yet" }
        val square = verdict.square
        val text = when (verdict.outcome) {
            Outcome.CORRECT -> "Richtig."
            Outcome.WRONG -> "Falsch, $square ist ${name(square.color)}."
            Outcome.NOT_UNDERSTOOD ->
                "Nicht verstanden. Sag ${name(SquareColor.WHITE)} oder ${name(SquareColor.BLACK)}."
            Outcome.NO_ANSWER -> "Zeit abgelaufen. ${germanTriesLeft(verdict.attemptsLeft)}"
            Outcome.LISTEN_FAILED -> GERMAN_LISTEN_FAILED
            Outcome.SKIPPED -> when (verdict.skipReason) {
                SkipReason.PLAYER, null -> "Übersprungen. $square ist ${name(square.color)}."
                SkipReason.NO_ANSWER -> "Zeit abgelaufen. $square ist ${name(square.color)}."
                else -> "Ich überspringe $square. Es ist ${name(square.color)}."
            }
        }
        return if (quiz.roundJustCompleted && !quiz.isFinished) {
            "$text Runde ${quiz.round - 1} geschafft, ${quiz.score} Punkte."
        } else {
            text
        }
    }

    override fun finished(quiz: PositionQuiz, newHighscore: Boolean): String = buildString {
        append(if (quiz.endedByMistakes) "Spiel vorbei nach ${quiz.mistakes} Fehlern. " else "Quiz beendet. ")
        append("${quiz.score} Punkte")
        if (quiz.timeBonus > 0) append(", davon ${quiz.timeBonus} Zeitbonus")
        append(".")
        seconds(Locale.GERMAN, quiz)?.let { append(" Im Schnitt $it Sekunden je Feld.") }
        if (newHighscore) append(" Neuer Highscore!")
    }
}

object EnglishPhrases : Phrases {
    private val words = Vocabulary.ENGLISH

    private fun name(color: SquareColor) =
        words.canonical(if (color == SquareColor.WHITE) Command.WHITE else Command.BLACK)

    override fun question(square: Square) = "What colour is the square $square?"

    override fun feedback(quiz: PositionQuiz): String {
        val verdict = checkNotNull(quiz.lastVerdict) { "no reply evaluated yet" }
        val square = verdict.square
        val text = when (verdict.outcome) {
            Outcome.CORRECT -> "Correct."
            Outcome.WRONG -> "Wrong, $square is ${name(square.color)}."
            Outcome.NOT_UNDERSTOOD ->
                "Sorry, I didn't get that. Say ${name(SquareColor.WHITE)} or ${name(SquareColor.BLACK)}."
            Outcome.NO_ANSWER -> "Time's up. ${englishTriesLeft(verdict.attemptsLeft)}"
            Outcome.LISTEN_FAILED -> ENGLISH_LISTEN_FAILED
            Outcome.SKIPPED -> when (verdict.skipReason) {
                SkipReason.PLAYER, null -> "Skipped. $square is ${name(square.color)}."
                SkipReason.NO_ANSWER -> "Time's up. $square is ${name(square.color)}."
                else -> "Skipping $square. It is ${name(square.color)}."
            }
        }
        return if (quiz.roundJustCompleted && !quiz.isFinished) {
            "$text Round ${quiz.round - 1} done, ${quiz.score} points."
        } else {
            text
        }
    }

    override fun finished(quiz: PositionQuiz, newHighscore: Boolean): String = buildString {
        append(if (quiz.endedByMistakes) "Game over after ${quiz.mistakes} mistakes. " else "Quiz finished. ")
        append("${quiz.score} points")
        if (quiz.timeBonus > 0) append(", including a time bonus of ${quiz.timeBonus}")
        append(".")
        seconds(Locale.ENGLISH, quiz)?.let { append(" On average $it seconds per square.") }
        if (newHighscore) append(" New high score!")
    }
}
