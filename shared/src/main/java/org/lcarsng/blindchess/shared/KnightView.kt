package org.lcarsng.blindchess.shared

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import org.lcarsng.blindchess.core.Square
import org.lcarsng.blindchess.core.quiz.KnightOutcome
import org.lcarsng.blindchess.core.quiz.KnightQuiz
import org.lcarsng.blindchess.core.quiz.KnightResult
import org.lcarsng.blindchess.core.quiz.SquareOutcome
import org.lcarsng.blindchess.core.quiz.Stage

/**
 * What the screen of the knight quiz shows (phase 5; phone: board without the knight, watch:
 * like the square colour quiz with the squares found so far).
 *
 * @property found squares found in this position so far, in the order of the board
 * @property wrong wrong squares named in this position
 * @property targets how many squares the knight reaches
 * @property listenLeft share of the listening time that is left, 1..0
 * @property caption the text being spoken, or spoken last while the player answers; shown on the
 *   phone (user 03.12.2026)
 */
data class KnightView(
    val knight: String,
    val round: Int,
    val rounds: Int,
    val points: Int,
    val mistakes: Int,
    val maxMistakes: Int,
    val found: List<String>,
    val wrong: List<String>,
    val targets: Int,
    val phase: Phase,
    val message: String,
    val tone: Tone = Tone.NEUTRAL,
    val listenLeft: Float = 1f,
    val caption: String? = null,
)

/** What the board and buttons of the knight quiz do. */
class KnightActions(
    val tap: (Square) -> Unit = {},
    val repeat: () -> Unit = {},
    val skip: () -> Unit = {},
    val pause: () -> Unit = {},
)

/** The knight screen for the state of the session. */
@Composable
fun knightView(quiz: KnightQuiz, stage: Stage, listening: Boolean, caption: String? = null): KnightView {
    val verdict = quiz.lastVerdict
    // During the feedback to the last answer of a position, that position stays on screen.
    val showVerdict = verdict != null && (stage == Stage.Feedback || stage == Stage.Closing) && verdict.positionDone
    val knight = when {
        stage is Stage.Asking -> stage.square
        stage is Stage.Listening -> stage.square
        showVerdict -> verdict?.knight
        else -> quiz.currentKnight
    } ?: verdict?.knight
    val found = if (showVerdict) verdict!!.found else quiz.found
    val wrong = if (showVerdict) verdict!!.wrong else quiz.wrong
    val targets = if (showVerdict) verdict!!.targets.size else quiz.targets.size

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
            when (verdict.outcome) {
                KnightOutcome.ANSWERED -> {
                    val wrongNow = verdict.named(SquareOutcome.WRONG)
                    val foundNow = verdict.named(SquareOutcome.FOUND)
                    when {
                        wrongNow.isNotEmpty() -> {
                            message = stringResource(R.string.knight_wrong, wrongNow.joinToString(" "))
                            tone = Tone.BAD
                        }
                        verdict.allFound && foundNow.isNotEmpty() -> {
                            message = stringResource(R.string.knight_all_found, verdict.targets.size)
                            tone = Tone.GOOD
                        }
                        foundNow.isNotEmpty() -> {
                            message = stringResource(R.string.knight_found_of, verdict.found.size, verdict.targets.size)
                            tone = Tone.GOOD
                        }
                        else -> message = stringResource(R.string.knight_already, verdict.named(SquareOutcome.ALREADY_FOUND).joinToString(" "))
                    }
                }
                KnightOutcome.NOT_UNDERSTOOD -> message = stringResource(R.string.not_understood)
                KnightOutcome.NO_ANSWER -> message = pluralStringResource(R.plurals.time_up_left, verdict.attemptsLeft, verdict.attemptsLeft)
                KnightOutcome.LISTEN_FAILED -> message = stringResource(R.string.listen_failed)
                KnightOutcome.SKIPPED -> message = stringResource(R.string.knight_missed, verdict.missed.joinToString(" "))
            }
        }
        else -> Unit
    }
    return KnightView(
        knight = knight?.toString() ?: "–",
        round = quiz.round,
        rounds = quiz.rules.rounds,
        points = quiz.points,
        mistakes = quiz.mistakes,
        maxMistakes = quiz.rules.maxMistakes,
        found = found.sortedBy { it.toString() }.map { it.toString() },
        wrong = wrong.sortedBy { it.toString() }.map { it.toString() },
        targets = targets,
        phase = phase,
        message = message,
        tone = tone,
        listenLeft = listenLeft(stage, listening),
        caption = caption,
    )
}

/** The end view of a finished knight game; null while there is none or it is not over. */
fun endView(quiz: KnightQuiz?, result: KnightResult?): EndView? {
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

/** One line about the paused or finished knight game for the start screen. */
@Composable
fun lastGame(quiz: KnightQuiz?, result: KnightResult?): String? = when {
    quiz == null -> null
    !quiz.isFinished -> stringResource(R.string.paused_at, quiz.points)
    result?.newHighscore == true -> stringResource(R.string.new_highscore)
    quiz.endedByMistakes -> stringResource(R.string.game_over_with, quiz.score)
    quiz.timeBonus > 0 -> stringResource(R.string.finished_bonus, quiz.score, quiz.timeBonus)
    else -> stringResource(R.string.finished_with, quiz.score)
}
