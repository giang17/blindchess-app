package org.lcarsng.blindchess.core.quiz

import org.lcarsng.blindchess.core.Piece
import org.lcarsng.blindchess.core.PieceColor
import org.lcarsng.blindchess.core.PieceKind
import org.lcarsng.blindchess.core.PlacedPiece
import org.lcarsng.blindchess.core.speech.Command
import org.lcarsng.blindchess.core.speech.Language
import org.lcarsng.blindchess.core.speech.Vocabulary
import java.util.Locale

/**
 * Spoken texts of the memory quiz for one language. Like [Phrases], the text follows the state.
 * Short, as they come after every piece: "Weißer Springer e4.", "Wo stand der weiße Springer?",
 * "Falsch, er stand auf d3." (user 03.12.2026).
 */
interface MemoryPhrases {
    /** Before the pieces of a round: how many there are (and in the first round, what to do). */
    fun intro(quiz: MemoryQuiz): String

    /** One piece as it is shown. */
    fun announce(placed: PlacedPiece): String

    /** The question for [piece]. */
    fun question(piece: Piece): String

    /** Spoken after a reply: the verdict, the square if it was wrong or skipped, a round summary. */
    fun feedback(quiz: MemoryQuiz): String

    /** Spoken once the game is over. */
    fun finished(quiz: MemoryQuiz, newHighscore: Boolean): String

    companion object {
        fun of(language: Language): MemoryPhrases = when (language) {
            Language.GERMAN -> GermanMemoryPhrases
            Language.ENGLISH -> EnglishMemoryPhrases
        }
    }
}

private fun seconds(locale: Locale, quiz: MemoryQuiz): String? =
    quiz.averageAnswerTime?.let { String.format(locale, "%.1f", it.inWholeMilliseconds / 1000.0) }

object GermanMemoryPhrases : MemoryPhrases {
    private val skip = Vocabulary.GERMAN.canonical(Command.SKIP)

    private fun noun(kind: PieceKind) = when (kind) {
        PieceKind.KING -> "König"
        PieceKind.QUEEN -> "Dame"
        PieceKind.ROOK -> "Turm"
        PieceKind.BISHOP -> "Läufer"
        PieceKind.KNIGHT -> "Springer"
        PieceKind.PAWN -> "Bauer"
    }

    private val Piece.feminine get() = kind == PieceKind.QUEEN

    private val Piece.colour get() = if (color == PieceColor.WHITE) "weiß" else "schwarz"

    /** "Weißer Springer", "Weiße Dame". */
    private fun Piece.named() = colour.replaceFirstChar { it.uppercase() } + (if (feminine) "e " else "er ") + noun(kind)

    /** "der weiße Springer", "die weiße Dame". */
    private fun Piece.the() = (if (feminine) "die " else "der ") + colour + "e " + noun(kind)

    /** "Er stand auf d3." */
    private fun stood(placed: PlacedPiece) = (if (placed.piece.feminine) "Sie" else "Er") + " stand auf ${placed.square}."

    override fun intro(quiz: MemoryQuiz): String = when {
        quiz.roundIndex == 0 -> "Merk dir ${quiz.pieces} Figuren."
        else -> "Runde ${quiz.round}, ${quiz.pieces} Figuren."
    }

    override fun announce(placed: PlacedPiece) = "${placed.piece.named()} ${placed.square}."

    override fun question(piece: Piece) = "Wo stand ${piece.the()}?"

    override fun feedback(quiz: MemoryQuiz): String {
        val verdict = checkNotNull(quiz.lastVerdict) { "no reply evaluated yet" }
        val asked = verdict.asked
        val text = when (verdict.outcome) {
            Outcome.CORRECT -> "Richtig."
            Outcome.WRONG -> "Falsch, " + stood(asked).replaceFirstChar { it.lowercase() }
            Outcome.NOT_UNDERSTOOD -> "Nicht verstanden. Sag ein Feld wie e5, oder $skip."
            Outcome.NO_ANSWER -> "Zeit abgelaufen. ${germanTriesLeft(verdict.attemptsLeft)}"
            Outcome.LISTEN_FAILED -> GERMAN_LISTEN_FAILED
            Outcome.SKIPPED -> when (verdict.skipReason) {
                SkipReason.PLAYER, null -> "Übersprungen. ${stood(asked)}"
                SkipReason.NO_ANSWER -> "Zeit abgelaufen. ${stood(asked)}"
                else -> "Ich überspringe die Frage. ${stood(asked)}"
            }
        }
        return if (quiz.roundJustCompleted && !quiz.isFinished) {
            "$text Runde ${quiz.round - 1} geschafft, ${quiz.score} Punkte."
        } else {
            text
        }
    }

    override fun finished(quiz: MemoryQuiz, newHighscore: Boolean): String = buildString {
        append(if (quiz.endedByMistakes) "Spiel vorbei nach ${quiz.mistakes} Fehlern. " else "Quiz beendet. ")
        append("${quiz.score} Punkte")
        if (quiz.timeBonus > 0) append(", davon ${quiz.timeBonus} Zeitbonus")
        append(".")
        seconds(Locale.GERMAN, quiz)?.let { append(" Im Schnitt $it Sekunden je Figur.") }
        if (newHighscore) append(" Neuer Highscore!")
    }
}

object EnglishMemoryPhrases : MemoryPhrases {
    private val skip = Vocabulary.ENGLISH.canonical(Command.SKIP)

    private fun Piece.named() = (if (color == PieceColor.WHITE) "white " else "black ") + kind.name.lowercase()

    private fun stood(placed: PlacedPiece) = "It was on ${placed.square}."

    override fun intro(quiz: MemoryQuiz): String = when {
        quiz.roundIndex == 0 -> "Remember ${quiz.pieces} pieces."
        else -> "Round ${quiz.round}, ${quiz.pieces} pieces."
    }

    override fun announce(placed: PlacedPiece) =
        "${placed.piece.named().replaceFirstChar { it.uppercase() }} ${placed.square}."

    override fun question(piece: Piece) = "Where was the ${piece.named()}?"

    override fun feedback(quiz: MemoryQuiz): String {
        val verdict = checkNotNull(quiz.lastVerdict) { "no reply evaluated yet" }
        val asked = verdict.asked
        val text = when (verdict.outcome) {
            Outcome.CORRECT -> "Correct."
            Outcome.WRONG -> "Wrong, it was on ${asked.square}."
            Outcome.NOT_UNDERSTOOD -> "Sorry, I didn't get that. Say a square like e5, or $skip."
            Outcome.NO_ANSWER -> "Time's up. ${englishTriesLeft(verdict.attemptsLeft)}"
            Outcome.LISTEN_FAILED -> ENGLISH_LISTEN_FAILED
            Outcome.SKIPPED -> when (verdict.skipReason) {
                SkipReason.PLAYER, null -> "Skipped. ${stood(asked)}"
                SkipReason.NO_ANSWER -> "Time's up. ${stood(asked)}"
                else -> "Skipping the question. ${stood(asked)}"
            }
        }
        return if (quiz.roundJustCompleted && !quiz.isFinished) {
            "$text Round ${quiz.round - 1} done, ${quiz.score} points."
        } else {
            text
        }
    }

    override fun finished(quiz: MemoryQuiz, newHighscore: Boolean): String = buildString {
        append(if (quiz.endedByMistakes) "Game over after ${quiz.mistakes} mistakes. " else "Quiz finished. ")
        append("${quiz.score} points")
        if (quiz.timeBonus > 0) append(", including a time bonus of ${quiz.timeBonus}")
        append(".")
        seconds(Locale.ENGLISH, quiz)?.let { append(" On average $it seconds per piece.") }
        if (newHighscore) append(" New high score!")
    }
}
