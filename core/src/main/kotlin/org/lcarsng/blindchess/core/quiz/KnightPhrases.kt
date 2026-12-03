package org.lcarsng.blindchess.core.quiz

import org.lcarsng.blindchess.core.Square
import org.lcarsng.blindchess.core.speech.Command
import org.lcarsng.blindchess.core.speech.Language
import org.lcarsng.blindchess.core.speech.Vocabulary
import java.util.Locale

/**
 * Spoken texts of the knight quiz for one language, after the texts of the first version
 * (`knight_quiz_*`), shorter: they are heard after every square. Like [Phrases], the text
 * follows the state.
 */
interface KnightPhrases {
    /**
     * The question for the current knight. The first position of a game explains the task; a
     * repeated question in a position that is under way says what has been found so far.
     */
    fun question(quiz: KnightQuiz): String

    /**
     * Spoken after a reply: the verdict on each square, how many are left or that all are
     * found, the missed squares of a skipped position, a round summary if the round is over.
     */
    fun feedback(quiz: KnightQuiz): String

    /** Spoken once the game is over. */
    fun finished(quiz: KnightQuiz, newHighscore: Boolean): String

    companion object {
        fun of(language: Language): KnightPhrases = when (language) {
            Language.GERMAN -> GermanKnightPhrases
            Language.ENGLISH -> EnglishKnightPhrases
        }
    }
}

private fun List<Square>.spoken() = joinToString(", ")

private fun seconds(locale: Locale, quiz: KnightQuiz): String? =
    quiz.averageAnswerTime?.let { String.format(locale, "%.1f", it.inWholeMilliseconds / 1000.0) }

object GermanKnightPhrases : KnightPhrases {
    private val skip = Vocabulary.GERMAN.canonical(Command.SKIP)

    override fun question(quiz: KnightQuiz): String {
        val knight = checkNotNull(quiz.currentKnight) { "the quiz is over" }
        val found = quiz.targets.filter { it in quiz.found }
        return when {
            found.isNotEmpty() ->
                "Springer auf $knight. Gefunden: ${found.spoken()}. Noch ${quiz.targets.size - found.size}."
            quiz.position == 0 -> "Springer auf $knight. Nenne alle Felder, die er erreicht."
            else -> "Springer auf $knight."
        }
    }

    override fun feedback(quiz: KnightQuiz): String {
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
                else -> "Ich überspringe den Springer auf ${verdict.knight}. Verpasst: ${verdict.missed.spoken()}."
            }
        }
        return if (quiz.roundJustCompleted && !quiz.isFinished) {
            "$text Runde ${quiz.round - 1} geschafft, ${quiz.score} Punkte."
        } else {
            text
        }
    }

    override fun finished(quiz: KnightQuiz, newHighscore: Boolean): String = buildString {
        append(if (quiz.endedByMistakes) "Spiel vorbei nach ${quiz.mistakes} Fehlern. " else "Quiz beendet. ")
        append("${quiz.score} Punkte")
        if (quiz.timeBonus > 0) append(", davon ${quiz.timeBonus} Zeitbonus")
        append(".")
        seconds(Locale.GERMAN, quiz)?.let { append(" Im Schnitt $it Sekunden je Antwort.") }
        if (newHighscore) append(" Neuer Highscore!")
    }
}

object EnglishKnightPhrases : KnightPhrases {
    private val skip = Vocabulary.ENGLISH.canonical(Command.SKIP)

    override fun question(quiz: KnightQuiz): String {
        val knight = checkNotNull(quiz.currentKnight) { "the quiz is over" }
        val found = quiz.targets.filter { it in quiz.found }
        return when {
            found.isNotEmpty() ->
                "Knight on $knight. Found: ${found.spoken()}. ${quiz.targets.size - found.size} to go."
            quiz.position == 0 -> "Knight on $knight. Name all squares it reaches."
            else -> "Knight on $knight."
        }
    }

    override fun feedback(quiz: KnightQuiz): String {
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
                else -> "Skipping the knight on ${verdict.knight}. Missed: ${verdict.missed.spoken()}."
            }
        }
        return if (quiz.roundJustCompleted && !quiz.isFinished) {
            "$text Round ${quiz.round - 1} done, ${quiz.score} points."
        } else {
            text
        }
    }

    override fun finished(quiz: KnightQuiz, newHighscore: Boolean): String = buildString {
        append(if (quiz.endedByMistakes) "Game over after ${quiz.mistakes} mistakes. " else "Quiz finished. ")
        append("${quiz.score} points")
        if (quiz.timeBonus > 0) append(", including a time bonus of ${quiz.timeBonus}")
        append(".")
        seconds(Locale.ENGLISH, quiz)?.let { append(" On average $it seconds per answer.") }
        if (newHighscore) append(" New high score!")
    }
}
