package org.lcarsng.blindchess.shared

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import org.lcarsng.blindchess.core.SquareColor
import org.lcarsng.blindchess.core.quiz.Outcome
import org.lcarsng.blindchess.core.quiz.PositionQuiz
import org.lcarsng.blindchess.core.quiz.SessionResult
import org.lcarsng.blindchess.core.quiz.SkipReason
import org.lcarsng.blindchess.core.quiz.Stage

// What the screens of the quiz show, the same on the phone and on the watch; the layouts are in
// the apps.

/** What the quiz is doing right now. */
enum class Phase { SPEAKING, LISTENING, FEEDBACK, PAUSED, FINISHED }

/** Colour of a message and of the ring. */
enum class Tone { NEUTRAL, GOOD, BAD }

/**
 * What the quiz screen shows: built from the session while playing, made up for design
 * comparisons.
 *
 * @property listenLeft share of the listening time that is left, 1..0
 * @property caption the text being spoken, or spoken last while the player answers; shown on the
 *   phone (user 03.12.2026)
 */
data class QuizView(
    val square: String,
    val round: Int,
    val rounds: Int,
    val points: Int,
    val mistakes: Int,
    val maxMistakes: Int,
    val phase: Phase,
    val message: String,
    val tone: Tone = Tone.NEUTRAL,
    val listenLeft: Float = 1f,
    val caption: String? = null,
)

/** What the buttons of the quiz screen do. */
class QuizActions(
    val white: () -> Unit = {},
    val black: () -> Unit = {},
    val repeat: () -> Unit = {},
    val skip: () -> Unit = {},
    val pause: () -> Unit = {},
)

/** The colour for a message or the ring. */
@Composable
fun toneColor(tone: Tone): Color = when (tone) {
    Tone.NEUTRAL -> LocalQuizColors.current.dim
    Tone.GOOD -> LocalQuizColors.current.good
    Tone.BAD -> LocalQuizColors.current.bad
}

/**
 * What the start screen shows.
 *
 * @property lastGame summary of the game that just ended or is paused; null if there is none
 * @property resumable a game is paused
 */
data class StartView(
    val highscore: Int,
    val lastGame: String? = null,
    val lastGameTone: Tone = Tone.NEUTRAL,
    val resumable: Boolean = false,
    val listen: Boolean = true,
    val problem: String? = null,
)

class StartActions(
    val play: () -> Unit = {},
    val newGame: () -> Unit = {},
    val listen: (Boolean) -> Unit = {},
)

/** The end of a game: the score and how it came about. */
data class EndView(
    val score: Int,
    val bonus: Int,
    val correct: Int,
    val mistakes: Int,
    val maxMistakes: Int,
    val newHighscore: Boolean,
    val gameOver: Boolean,
)

/** The end view of a finished game; null while there is none or it is not over. */
fun endView(quiz: PositionQuiz?, result: SessionResult?): EndView? {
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

/** One line about the paused or finished game for the start screen. */
@Composable
fun lastGame(quiz: PositionQuiz?, result: SessionResult?): String? = when {
    quiz == null -> null
    !quiz.isFinished -> stringResource(R.string.paused_at, quiz.points)
    result?.newHighscore == true -> stringResource(R.string.new_highscore)
    quiz.endedByMistakes -> stringResource(R.string.game_over_with, quiz.score)
    quiz.timeBonus > 0 -> stringResource(R.string.finished_bonus, quiz.score, quiz.timeBonus)
    else -> stringResource(R.string.finished_with, quiz.score)
}

/** The quiz screen for the state of the session. */
@Composable
fun quizView(quiz: PositionQuiz, stage: Stage, listening: Boolean, caption: String? = null): QuizView {
    val verdict = quiz.lastVerdict
    // During the feedback the square that was answered stays on screen, not the next one.
    val square = when (stage) {
        is Stage.Asking -> stage.square
        is Stage.Listening -> stage.square
        Stage.Feedback, Stage.Closing -> verdict?.square
        Stage.Idle, is Stage.Showing -> quiz.currentSquare
    } ?: quiz.currentSquare ?: verdict?.square
    val index = quiz.squares.indexOf(square).coerceAtLeast(0)

    var message = stringResource(R.string.asking)
    var tone = Tone.NEUTRAL
    var phase = Phase.SPEAKING
    when (stage) {
        is Stage.Listening -> {
            phase = Phase.LISTENING
            message = stringResource(if (listening) R.string.listening else R.string.answer_now)
        }
        Stage.Feedback, Stage.Closing -> if (verdict != null) {
            phase = if (stage == Stage.Closing) Phase.FINISHED else Phase.FEEDBACK
            val colour = stringResource(if (verdict.square.color == SquareColor.WHITE) R.string.white else R.string.black)
            when (verdict.outcome) {
                Outcome.CORRECT -> {
                    message = stringResource(R.string.correct)
                    tone = Tone.GOOD
                }
                Outcome.WRONG -> {
                    message = stringResource(R.string.wrong_is, verdict.square.toString(), colour)
                    tone = Tone.BAD
                }
                Outcome.NOT_UNDERSTOOD -> message = stringResource(R.string.not_understood)
                Outcome.NO_ANSWER -> message = pluralStringResource(R.plurals.time_up_left, verdict.attemptsLeft, verdict.attemptsLeft)
                Outcome.LISTEN_FAILED -> message = stringResource(R.string.listen_failed)
                Outcome.SKIPPED -> message = stringResource(
                    if (verdict.skipReason == SkipReason.NO_ANSWER) R.string.time_up_is else R.string.skipped_is,
                    verdict.square.toString(), colour,
                )
            }
        }
        else -> Unit
    }
    return QuizView(
        square = square?.toString() ?: "–",
        round = index / quiz.rules.squaresPerRound + 1,
        rounds = quiz.rules.rounds,
        points = quiz.points,
        mistakes = quiz.mistakes,
        maxMistakes = quiz.rules.maxMistakes,
        phase = phase,
        message = message,
        tone = tone,
        listenLeft = listenLeft(stage, listening),
        caption = caption,
    )
}

/** Share of the listening time that is left; runs down frame by frame while listening. */
@Composable
internal fun listenLeft(stage: Stage, listening: Boolean): Float {
    if (stage !is Stage.Listening || !listening) return 1f
    var now by remember(stage) { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(stage) {
        while (true) withFrameMillis { now = SystemClock.elapsedRealtime() }
    }
    val total = stage.timeout.inWholeMilliseconds.toFloat()
    return (1f - (now - stage.sinceMillis) / total).coerceIn(0f, 1f)
}
