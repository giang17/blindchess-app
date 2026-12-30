package org.lcarsng.blindchess.shared

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import org.lcarsng.blindchess.core.PieceKind
import org.lcarsng.blindchess.core.Square
import org.lcarsng.blindchess.core.quiz.ReachPiece
import org.lcarsng.blindchess.core.quiz.ReachQuiz
import org.lcarsng.blindchess.core.quiz.ReachResult
import org.lcarsng.blindchess.core.quiz.SquareOutcome
import org.lcarsng.blindchess.core.quiz.SquaresOutcome
import org.lcarsng.blindchess.core.quiz.Stage

/**
 * What the screen of the reach quiz (knight or bishop) shows (phase 5; phone: board without the
 * piece, watch: like the square colour quiz with the squares found so far).
 *
 * @property piece the piece asked, for its symbol and the name of its quiz
 * @property square where it stands
 * @property found squares found in this position so far, in the order of the board
 * @property wrong wrong squares named in this position
 * @property rest the squares not named, once a bishop position is done and its board stays on
 *   screen ([looking]); empty otherwise
 * @property timeLeft share of the listening time, or of the time the board stays, that is left, 1..0
 * @property caption the text being spoken, or spoken last while the player answers; shown on the
 *   phone (user 03.12.2026)
 * @property looking nothing is spoken and the board of a finished position is there to be seen
 *   ([Stage.Review])
 */
data class ReachView(
    val piece: ReachPiece,
    val square: String,
    val round: Int,
    val rounds: Int,
    val points: Int,
    val mistakes: Int,
    val maxMistakes: Int,
    val found: List<String>,
    val wrong: List<String>,
    val phase: Phase,
    val rest: List<String> = emptyList(),
    val tone: Tone = Tone.NEUTRAL,
    val timeLeft: Float = 1f,
    val caption: String? = null,
    val looking: Boolean = false,
) {
    /** The piece as a chess symbol, "♞" or "♝". */
    val symbol: String get() = pieceSymbol(piece.kind)

    /** The name of the quiz, "Knight" or "Bishop". */
    @get:StringRes
    val name: Int get() = quizName(piece.quiz)
}

/** What the board and buttons of the reach quiz do. */
class ReachActions(
    val tap: (Square) -> Unit = {},
    val repeat: () -> Unit = {},
    val skip: () -> Unit = {},
    val pause: () -> Unit = {},
)

/** A piece as a chess symbol of the font (the black ones, filled): "♞" for the knight. */
fun pieceSymbol(kind: PieceKind): String = when (kind) {
    PieceKind.KING -> "♚"
    PieceKind.QUEEN -> "♛"
    PieceKind.ROOK -> "♜"
    PieceKind.BISHOP -> "♝"
    PieceKind.KNIGHT -> "♞"
    PieceKind.PAWN -> "♟"
}

/** The reach screen for the state of the session. */
@Composable
fun reachView(quiz: ReachQuiz, stage: Stage, caption: String? = null): ReachView {
    val verdict = quiz.lastVerdict
    // During the feedback to the last answer of a position, and while its board stays, that
    // position stays on screen.
    val showVerdict = verdict != null && (stage == Stage.Feedback || stage == Stage.Closing || stage is Stage.Review) &&
        verdict.positionDone
    val square = when {
        stage is Stage.Asking -> stage.square
        stage is Stage.Listening -> stage.square
        showVerdict -> verdict?.square
        else -> quiz.currentSquare
    } ?: verdict?.square
    val found = if (showVerdict) verdict!!.found else quiz.found
    val wrong = if (showVerdict) verdict!!.wrong else quiz.wrong

    var tone = Tone.NEUTRAL
    var phase = Phase.SPEAKING
    var timeLeft = 1f
    var rest = emptyList<Square>()
    when (stage) {
        is Stage.Listening -> {
            phase = Phase.LISTENING
            timeLeft = listenLeft(stage)
        }
        Stage.Feedback, Stage.Closing, is Stage.Review -> if (verdict != null) {
            phase = if (stage == Stage.Closing) Phase.FINISHED else Phase.FEEDBACK
            if (stage is Stage.Review) {
                timeLeft = timeLeft(stage.sinceMillis, stage.pause.inWholeMilliseconds)
                if (showVerdict) rest = verdict.missed
            }
            if (verdict.outcome == SquaresOutcome.ANSWERED) {
                tone = when {
                    verdict.named(SquareOutcome.WRONG).isNotEmpty() -> Tone.BAD
                    verdict.named(SquareOutcome.FOUND).isNotEmpty() -> Tone.GOOD
                    else -> Tone.NEUTRAL
                }
            }
        }
        else -> Unit
    }
    return ReachView(
        piece = quiz.piece,
        square = square?.toString() ?: "–",
        round = if (showVerdict) quiz.verdictRound else quiz.round,
        rounds = quiz.rules.rounds,
        points = quiz.points,
        mistakes = quiz.mistakes,
        maxMistakes = quiz.rules.maxMistakes,
        found = Square.all.filter { it in found }.map { it.toString() },
        wrong = Square.all.filter { it in wrong }.map { it.toString() },
        rest = rest.map { it.toString() },
        phase = phase,
        tone = tone,
        timeLeft = timeLeft,
        caption = caption,
        looking = stage is Stage.Review,
    )
}

/** The end view of a finished reach game; null while there is none or it is not over. */
fun endView(quiz: ReachQuiz?, result: ReachResult?): EndView? {
    if (quiz == null || !quiz.isFinished) return null
    return EndView(
        score = quiz.score,
        bonus = quiz.timeBonus,
        correct = quiz.foundTotal,
        mistakes = quiz.mistakes,
        maxMistakes = quiz.rules.maxMistakes,
        newHighscore = result?.newHighscore == true,
        gameOver = quiz.endedByMistakes,
    )
}

/** One line about the paused or finished reach game for the start screen. */
@Composable
fun lastGame(quiz: ReachQuiz?, result: ReachResult?): String? = when {
    quiz == null -> null
    !quiz.isFinished -> stringResource(R.string.paused_at, quiz.points)
    result?.newHighscore == true -> stringResource(R.string.new_highscore)
    quiz.endedByMistakes -> stringResource(R.string.game_over_with, quiz.score)
    quiz.timeBonus > 0 -> stringResource(R.string.finished_bonus, quiz.score, quiz.timeBonus)
    else -> stringResource(R.string.finished_with, quiz.score)
}
