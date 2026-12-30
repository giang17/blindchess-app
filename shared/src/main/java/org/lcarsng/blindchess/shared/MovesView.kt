package org.lcarsng.blindchess.shared

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import org.lcarsng.blindchess.core.Piece
import org.lcarsng.blindchess.core.PieceColor
import org.lcarsng.blindchess.core.PieceKind
import org.lcarsng.blindchess.core.PlacedPiece
import org.lcarsng.blindchess.core.Square
import org.lcarsng.blindchess.core.quiz.MovesQuiz
import org.lcarsng.blindchess.core.quiz.MovesResult
import org.lcarsng.blindchess.core.quiz.SquareOutcome
import org.lcarsng.blindchess.core.quiz.SquaresOutcome
import org.lcarsng.blindchess.core.quiz.Stage

/**
 * What the screen of the moves quiz shows (phase 7): while a round is shown the pieces so far
 * on the board as in the memory quiz; while asking the piece asked and the squares found so
 * far, the other pieces hidden; once the question is done all pieces again, with the squares
 * found, missed and named wrongly.
 *
 * @property pieces the pieces on the board now: those announced while the round is shown, all
 *   of the question once it is [done], none while asking
 * @property latest the piece just announced while the round is shown; null otherwise
 * @property asked the piece asked, on its square (also during its feedback); null while the
 *   round is shown
 * @property found squares found for [asked] so far, in board order
 * @property wrong wrong squares named for [asked], in board order
 * @property missed the squares not found, once the question is [done]
 * @property targets how many squares [asked] reaches
 * @property done the question is over: the board shows all its pieces again
 * @property timeLeft share of the time left, 1..0: to memorize while the round is shown, to
 *   answer while listening
 */
data class MovesView(
    val round: Int,
    val rounds: Int,
    val points: Int,
    val mistakes: Int,
    val maxMistakes: Int,
    val pieces: List<PlacedPiece>,
    val latest: PlacedPiece?,
    val asked: PlacedPiece?,
    val found: List<Square> = emptyList(),
    val wrong: List<Square> = emptyList(),
    val missed: List<Square> = emptyList(),
    val targets: Int = 0,
    val done: Boolean = false,
    val phase: Phase,
    val tone: Tone = Tone.NEUTRAL,
    val timeLeft: Float = 1f,
    val caption: String? = null,
    /**
     * Nothing is spoken and the board is there to be seen: the time to memorize a piece, or the
     * board of a finished question after its feedback ([Stage.Review]).
     */
    val looking: Boolean = false,
)

/** What the board and buttons of the moves quiz do. */
class MovesActions(
    val tap: (Square) -> Unit = {},
    val repeat: () -> Unit = {},
    val skip: () -> Unit = {},
    val pause: () -> Unit = {},
)

/** The moves screen for the state of the session. */
@Composable
fun movesView(quiz: MovesQuiz, stage: Stage, caption: String? = null): MovesView {
    val verdict = quiz.lastVerdict
    // During the feedback that ends a question (or the game), that question stays on screen.
    val showVerdict = verdict != null && (stage == Stage.Feedback || stage == Stage.Closing || stage is Stage.Review) &&
        (verdict.positionDone || quiz.isFinished)
    var pieces = emptyList<PlacedPiece>()
    var latest: PlacedPiece? = null
    var asked: PlacedPiece? = quiz.currentQuestion
    var found = quiz.found
    var wrong = quiz.wrong
    var missed = emptyList<Square>()
    var targets = quiz.targets.size
    var tone = Tone.NEUTRAL
    var phase = Phase.SPEAKING
    var timeLeft = 1f
    var looking = false
    when (stage) {
        is Stage.Showing -> {
            pieces = quiz.placed.take(stage.visible)
            latest = pieces.lastOrNull()
            asked = null
            stage.pauseSinceMillis?.let { timeLeft = timeLeft(it, stage.pause.inWholeMilliseconds) }
            looking = stage.pauseSinceMillis != null
        }
        is Stage.Listening -> {
            phase = Phase.LISTENING
            timeLeft = listenLeft(stage)
        }
        Stage.Feedback, Stage.Closing, is Stage.Review -> if (verdict != null) {
            phase = if (stage == Stage.Closing || quiz.isFinished && stage is Stage.Review) Phase.FINISHED else Phase.FEEDBACK
            if (stage is Stage.Review) {
                looking = true
                timeLeft = timeLeft(stage.sinceMillis, stage.pause.inWholeMilliseconds)
            }
            if (verdict.outcome == SquaresOutcome.ANSWERED) {
                tone = when {
                    verdict.named(SquareOutcome.WRONG).isNotEmpty() -> Tone.BAD
                    verdict.named(SquareOutcome.FOUND).isNotEmpty() -> Tone.GOOD
                    else -> Tone.NEUTRAL
                }
            }
            if (showVerdict) {
                pieces = verdict.placed
                asked = verdict.asked
                found = verdict.found
                wrong = verdict.wrong
                missed = verdict.missed
                targets = verdict.targets.size
            }
        }
        else -> Unit
    }
    return MovesView(
        round = if (showVerdict) quiz.verdictRound else quiz.round,
        rounds = quiz.rules.rounds,
        points = quiz.points,
        mistakes = quiz.mistakes,
        maxMistakes = quiz.rules.maxMistakes,
        pieces = pieces,
        latest = latest,
        asked = asked,
        found = Square.all.filter { it in found },
        wrong = Square.all.filter { it in wrong },
        missed = missed,
        targets = targets,
        done = showVerdict,
        phase = phase,
        tone = tone,
        timeLeft = timeLeft,
        caption = caption,
        looking = looking,
    )
}

/** Made-up moves screens for design comparisons and screenshots (`--es demo`). */
object MovesDemo {
    private fun sq(name: String) = Square.parse(name)!!

    /** White bishop c1 (asked), black knight e3, white pawn b2, black rook f6, white king g1. */
    val pieces = listOf(
        PlacedPiece(Piece(PieceColor.WHITE, PieceKind.BISHOP), sq("c1")),
        PlacedPiece(Piece(PieceColor.BLACK, PieceKind.KNIGHT), sq("e3")),
        PlacedPiece(Piece(PieceColor.WHITE, PieceKind.PAWN), sq("b2")),
        PlacedPiece(Piece(PieceColor.BLACK, PieceKind.ROOK), sq("f6")),
        PlacedPiece(Piece(PieceColor.WHITE, PieceKind.KING), sq("g1")),
    )

    /** [count] pieces shown, the last one just announced, its pause half over. */
    fun showing(count: Int) = MovesView(
        round = 3, rounds = 6, points = 75, mistakes = 1, maxMistakes = 3,
        pieces = pieces.take(count), latest = pieces[count - 1], asked = null,
        phase = Phase.SPEAKING, timeLeft = 0.5f,
    )

    /** The pieces gone, the bishop on c1 asked (it reaches d2 e3), d2 found, listening. */
    fun asking() = showing(4).copy(
        pieces = emptyList(), latest = null, asked = pieces[0], found = listOf(sq("d2")), targets = 2,
        phase = Phase.LISTENING, timeLeft = 0.62f,
    )

    /** The question over: f4 named wrongly, e3 missed, all pieces back. */
    fun done() = asking().copy(
        pieces = pieces.take(4), wrong = listOf(sq("f4")), missed = listOf(sq("e3")), done = true,
        points = 87, mistakes = 2, phase = Phase.FEEDBACK, tone = Tone.BAD, timeLeft = 1f,
    )
}

/** The end view of a finished moves game; null while there is none or it is not over. */
fun endView(quiz: MovesQuiz?, result: MovesResult?): EndView? {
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

/** One line about the paused or finished moves game for the start screen. */
@Composable
fun lastGame(quiz: MovesQuiz?, result: MovesResult?): String? = when {
    quiz == null -> null
    !quiz.isFinished -> stringResource(R.string.paused_at, quiz.points)
    result?.newHighscore == true -> stringResource(R.string.new_highscore)
    quiz.endedByMistakes -> stringResource(R.string.game_over_with, quiz.score)
    quiz.timeBonus > 0 -> stringResource(R.string.finished_bonus, quiz.score, quiz.timeBonus)
    else -> stringResource(R.string.finished_with, quiz.score)
}
