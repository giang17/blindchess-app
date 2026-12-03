package org.lcarsng.blindchess.shared

import android.os.SystemClock
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.TextUnit
import org.lcarsng.blindchess.core.Piece
import org.lcarsng.blindchess.core.PieceColor
import org.lcarsng.blindchess.core.PieceKind
import org.lcarsng.blindchess.core.PlacedPiece
import org.lcarsng.blindchess.core.Square
import org.lcarsng.blindchess.core.quiz.MemoryQuiz
import org.lcarsng.blindchess.core.quiz.MemoryResult
import org.lcarsng.blindchess.core.quiz.Outcome
import org.lcarsng.blindchess.core.quiz.SkipReason
import org.lcarsng.blindchess.core.quiz.Stage

/**
 * What the screen of the memory quiz shows (phase 6): while a round is shown the pieces so far
 * on the board, the newest one as "♞ e4"; while asking an empty board and the piece asked; in
 * the feedback the piece asked on its square, and a wrong square named.
 *
 * @property pieces the pieces on the board now
 * @property latest the piece just announced while the round is shown; null otherwise
 * @property asked the piece asked (also during its feedback); null while the round is shown
 * @property answer the square of [asked], once it has been answered or skipped
 * @property wrong a wrong square named for [asked]
 * @property timeLeft share of the time left, 1..0: to memorize while the round is shown, to
 *   answer while listening
 */
data class MemoryView(
    val round: Int,
    val rounds: Int,
    val points: Int,
    val mistakes: Int,
    val maxMistakes: Int,
    val pieces: List<PlacedPiece>,
    val latest: PlacedPiece?,
    val asked: Piece?,
    val answer: Square? = null,
    val wrong: Square? = null,
    val phase: Phase,
    val message: String,
    val tone: Tone = Tone.NEUTRAL,
    val timeLeft: Float = 1f,
)

/** Made-up memory screens for design comparisons and screenshots (`--es demo`). */
object MemoryDemo {
    /** White knight e4, black queen d8, white rook a1, black pawn c5, black king g7. */
    val pieces = listOf(
        PlacedPiece(Piece(PieceColor.WHITE, PieceKind.KNIGHT), Square(4, 3)),
        PlacedPiece(Piece(PieceColor.BLACK, PieceKind.QUEEN), Square(3, 7)),
        PlacedPiece(Piece(PieceColor.WHITE, PieceKind.ROOK), Square(0, 0)),
        PlacedPiece(Piece(PieceColor.BLACK, PieceKind.PAWN), Square(2, 4)),
        PlacedPiece(Piece(PieceColor.BLACK, PieceKind.KING), Square(6, 6)),
    )

    /** [count] pieces shown, the last one just announced, its pause half over. */
    fun showing(count: Int, message: String) = MemoryView(
        round = 3, rounds = 6, points = 50, mistakes = 1, maxMistakes = 3,
        pieces = pieces.take(count), latest = pieces[count - 1], asked = null,
        phase = Phase.SPEAKING, message = message, timeLeft = 0.5f,
    )

    /** The pieces gone, the black queen asked, listening. */
    fun asking(message: String) = showing(3, message).copy(
        pieces = emptyList(), latest = null, asked = pieces[1].piece, phase = Phase.LISTENING, timeLeft = 0.62f,
    )
}

/** What the board and buttons of the memory quiz do. */
class MemoryActions(
    val tap: (Square) -> Unit = {},
    val repeat: () -> Unit = {},
    val skip: () -> Unit = {},
    val pause: () -> Unit = {},
)

/** The memory screen for the state of the session. */
@Composable
fun memoryView(quiz: MemoryQuiz, stage: Stage, listening: Boolean): MemoryView {
    val verdict = quiz.lastVerdict
    var pieces = emptyList<PlacedPiece>()
    var latest: PlacedPiece? = null
    var asked: Piece? = quiz.currentQuestion?.piece
    var answer: Square? = null
    var wrong: Square? = null
    var message = stringResource(R.string.asking)
    var tone = Tone.NEUTRAL
    var phase = Phase.SPEAKING
    var timeLeft = 1f
    when (stage) {
        is Stage.Showing -> {
            pieces = quiz.placed.take(stage.visible)
            latest = pieces.lastOrNull()
            asked = null
            message = if (stage.visible == 0) {
                pluralStringResource(R.plurals.memory_pieces, quiz.pieces, quiz.pieces)
            } else {
                stringResource(R.string.memory_memorize, stage.visible, quiz.pieces)
            }
            stage.pauseSinceMillis?.let { timeLeft = timeLeft(it, stage.pause.inWholeMilliseconds) }
        }
        is Stage.Listening -> {
            phase = Phase.LISTENING
            message = stringResource(if (listening) R.string.listening else R.string.answer_now)
            timeLeft = listenLeft(stage, listening)
        }
        Stage.Feedback, Stage.Closing -> if (verdict != null) {
            phase = if (stage == Stage.Closing) Phase.FINISHED else Phase.FEEDBACK
            asked = verdict.asked.piece
            val at = verdict.asked.square.toString()
            if (verdict.outcome.isFinal) {
                pieces = listOf(verdict.asked)
                answer = verdict.asked.square
            }
            when (verdict.outcome) {
                Outcome.CORRECT -> {
                    message = stringResource(R.string.memory_correct, at)
                    tone = Tone.GOOD
                }
                Outcome.WRONG -> {
                    message = stringResource(R.string.memory_wrong, at)
                    wrong = verdict.said
                    tone = Tone.BAD
                }
                Outcome.NOT_UNDERSTOOD -> message = stringResource(R.string.not_understood)
                Outcome.NO_ANSWER -> message = pluralStringResource(R.plurals.time_up_left, verdict.attemptsLeft, verdict.attemptsLeft)
                Outcome.LISTEN_FAILED -> message = stringResource(R.string.listen_failed)
                Outcome.SKIPPED -> message = stringResource(
                    if (verdict.skipReason == SkipReason.NO_ANSWER) R.string.memory_time_up else R.string.memory_skipped, at,
                )
            }
        }
        else -> Unit
    }
    return MemoryView(
        round = quiz.round,
        rounds = quiz.rules.rounds,
        points = quiz.points,
        mistakes = quiz.mistakes,
        maxMistakes = quiz.rules.maxMistakes,
        pieces = pieces,
        latest = latest,
        asked = asked,
        answer = answer,
        wrong = wrong,
        phase = phase,
        message = message,
        tone = tone,
        timeLeft = timeLeft,
    )
}

/** Share of [total] ms from [sinceMillis] that is left; runs down frame by frame. */
@Composable
private fun timeLeft(sinceMillis: Long, total: Long): Float {
    var now by remember(sinceMillis) { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(sinceMillis) {
        while (true) withFrameMillis { now = SystemClock.elapsedRealtime() }
    }
    return (1f - (now - sinceMillis) / total.toFloat()).coerceIn(0f, 1f)
}

/** The end view of a finished memory game; null while there is none or it is not over. */
fun endView(quiz: MemoryQuiz?, result: MemoryResult?): EndView? {
    if (quiz == null || !quiz.isFinished) return null
    return EndView(
        score = quiz.score,
        bonus = quiz.timeBonus,
        correct = quiz.correct,
        mistakes = quiz.mistakes,
        maxMistakes = quiz.rules.maxMistakes,
        newHighscore = result?.newHighscore == true,
        gameOver = quiz.endedByMistakes,
    )
}

/** One line about the paused or finished memory game for the start screen. */
@Composable
fun lastGame(quiz: MemoryQuiz?, result: MemoryResult?): String? = when {
    quiz == null -> null
    !quiz.isFinished -> stringResource(R.string.paused_at, quiz.points)
    result?.newHighscore == true -> stringResource(R.string.new_highscore)
    quiz.endedByMistakes -> stringResource(R.string.game_over_with, quiz.score)
    quiz.timeBonus > 0 -> stringResource(R.string.finished_bonus, quiz.score, quiz.timeBonus)
    else -> stringResource(R.string.finished_with, quiz.score)
}

// --- Pieces as chess symbols --------------------------------------------------------------------

/**
 * The chess symbols of Noto Sans Symbols 2 (SIL Open Font License 1.1, see
 * OFL-NotoSansSymbols2.txt in this module), the twelve pieces only. The system fonts differ: on
 * the watch the solid symbols are mere lines, so black pieces looked white (03.12.2026).
 */
val ChessPieces = FontFamily(Font(R.font.chess_pieces))

private fun PieceKind.offset() = when (this) {
    PieceKind.KING -> 0
    PieceKind.QUEEN -> 1
    PieceKind.ROOK -> 2
    PieceKind.BISHOP -> 3
    PieceKind.KNIGHT -> 4
    PieceKind.PAWN -> 5
}

/** The solid symbol of the kind, e.g. ♞ (the "black" one of Unicode), for any colour; set in [ChessPieces]. */
fun PieceKind.solid(): String = (0x265A + offset()).toChar().toString()

/**
 * A piece as a chess symbol: the solid shape filled white or black, with a contour in the other
 * tone around it, so both stand out on light and dark squares and on the black of the watch.
 */
@Composable
fun PieceGlyph(piece: Piece, size: TextUnit, modifier: Modifier = Modifier) {
    val white = piece.color == PieceColor.WHITE
    // Black ones dark grey, not black: on the black of the watch they would look hollow.
    val fill = if (white) Color.White else Color(0xFF3C3C3C)
    val line = if (white) Color.Black else Color(0xFFE6E6E6)
    val contour = with(LocalDensity.current) { (size.toPx() / 12f).coerceAtLeast(2f) }
    val style = TextStyle(fontFamily = ChessPieces, fontSize = size, lineHeight = size)
    Box(modifier, contentAlignment = Alignment.Center) {
        BasicText(piece.kind.solid(), style = style.copy(color = line, drawStyle = Stroke(contour, join = StrokeJoin.Round)))
        BasicText(piece.kind.solid(), style = style.copy(color = fill))
    }
}
