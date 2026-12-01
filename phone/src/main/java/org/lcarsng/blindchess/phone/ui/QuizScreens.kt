package org.lcarsng.blindchess.phone.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.lcarsng.blindchess.core.speech.Language
import org.lcarsng.blindchess.phone.R

/** What the quiz is doing right now. */
enum class Phase { SPEAKING, LISTENING, FEEDBACK, PAUSED, FINISHED }

/** Colour of a message and of the ring. */
enum class Tone { NEUTRAL, GOOD, BAD }

/**
 * What the quiz screen shows: built from the session while playing, made up for design
 * comparisons.
 *
 * @property listenLeft share of the listening time that is left, 1..0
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
)

/** What the buttons of the quiz screen do. */
class QuizActions(
    val white: () -> Unit = {},
    val black: () -> Unit = {},
    val repeat: () -> Unit = {},
    val skip: () -> Unit = {},
    val pause: () -> Unit = {},
)

@Composable
private fun tone(tone: Tone): Color = when (tone) {
    Tone.NEUTRAL -> LocalQuizColors.current.dim
    Tone.GOOD -> LocalQuizColors.current.good
    Tone.BAD -> LocalQuizColors.current.bad
}

@Composable
private fun Screen(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().background(LocalQuizColors.current.outer).safeDrawingPadding().padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) { content() }
}

@Composable
private fun TopBar(right: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
        Label(stringResource(R.string.quiz_square_colour).uppercase(), 24.sp, LocalQuizColors.current.accent)
        Spacer(Modifier.weight(1f))
        right?.invoke()
    }
}

// --- The quiz: figures on top, a ring for the listening time (user 02.12.2026: C with the
// figures of A, matrix 2026-12-02_handy-quiz-varianten.png in the documentation repository) -----

@Composable
fun QuizScreen(view: QuizView, actions: QuizActions = QuizActions()) = Screen {
    val colors = LocalQuizColors.current
    TopBar { Pill(stringResource(R.string.pause).uppercase(), onClick = actions.pause) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Figure(stringResource(R.string.round), "${view.round}/${view.rounds}", Modifier.weight(1f))
        Figure(stringResource(R.string.points), "${view.points}", Modifier.weight(1f))
        Figure(stringResource(R.string.mistakes), "${view.mistakes}/${view.maxMistakes}", Modifier.weight(1f))
    }
    Group(Modifier.fillMaxWidth().weight(1f)) {
        Box(Modifier.fillMaxWidth(0.86f).aspectRatio(1f), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val width = 10.dp.toPx()
                val inset = width / 2
                val arc = Size(size.width - width, size.height - width)
                drawArc(colors.line, 0f, 360f, false, Offset(inset, inset), arc, style = Stroke(width))
                val ring = when (view.tone) {
                    Tone.GOOD -> colors.good
                    Tone.BAD -> colors.bad
                    Tone.NEUTRAL -> colors.accent
                }
                drawArc(ring, -90f, 360f * view.listenLeft, false, Offset(inset, inset), arc, style = Stroke(width, cap = StrokeCap.Round))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Label(view.square, 150.sp, weight = FontWeight.SemiBold)
                Label(view.message.uppercase(), 24.sp, tone(view.tone))
            }
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        WidePill(stringResource(R.string.white).uppercase(), Modifier.weight(1f), height = 76.dp, size = 34.sp, onClick = actions.white)
        WidePill(stringResource(R.string.black).uppercase(), Modifier.weight(1f), height = 76.dp, size = 34.sp, onClick = actions.black)
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        WidePill(stringResource(R.string.repeat).uppercase(), Modifier.weight(1f), onClick = actions.repeat)
        WidePill(stringResource(R.string.skip).uppercase(), Modifier.weight(1f), onClick = actions.skip)
    }
}

@Composable
private fun Figure(label: String, value: String, modifier: Modifier = Modifier) {
    Group(modifier, pad = 8.dp) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Label(label.uppercase(), 15.sp, LocalQuizColors.current.dim)
            Label(value, 34.sp)
        }
    }
}

// --- Start: highscore, last game, settings, start ------------------------------------------------

/**
 * What the start screen shows.
 *
 * @property lastGame summary of the game that just ended or is paused; null if there is none
 * @property resumable a game is paused
 * @property language chosen language of the quiz; null follows the system
 */
data class StartView(
    val highscore: Int,
    val lastGame: String? = null,
    val lastGameTone: Tone = Tone.NEUTRAL,
    val resumable: Boolean = false,
    val language: Language? = null,
    val listen: Boolean = true,
    val problem: String? = null,
)

class StartActions(
    val play: () -> Unit = {},
    val newGame: () -> Unit = {},
    val language: (Language?) -> Unit = {},
    val listen: (Boolean) -> Unit = {},
)

@Composable
fun StartScreen(view: StartView, actions: StartActions = StartActions()) = Screen {
    val colors = LocalQuizColors.current
    TopBar()
    Group(Modifier.fillMaxWidth().weight(1f)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Label(stringResource(R.string.highscore).uppercase(), 20.sp, colors.dim)
            Label("${view.highscore}", 150.sp, weight = FontWeight.SemiBold)
            view.lastGame?.let { Label(it.uppercase(), 24.sp, tone(view.lastGameTone)) }
            view.problem?.let { Label(it, 18.sp, colors.bad) }
        }
    }
    Group(Modifier.fillMaxWidth(), pad = 10.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Choice(stringResource(R.string.setting_language)) {
                Option(stringResource(R.string.language_system), view.language == null) { actions.language(null) }
                Option("Deutsch", view.language == Language.GERMAN) {
                    actions.language(Language.GERMAN)
                }
                Option("English", view.language == Language.ENGLISH) {
                    actions.language(Language.ENGLISH)
                }
            }
            Choice(stringResource(R.string.setting_answers)) {
                Option(stringResource(R.string.answers_voice), view.listen) { actions.listen(true) }
                Option(stringResource(R.string.answers_buttons), !view.listen) { actions.listen(false) }
            }
        }
    }
    if (view.resumable) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            WidePill(stringResource(R.string.new_game).uppercase(), Modifier.weight(1f), height = 76.dp, size = 30.sp, onClick = actions.newGame)
            WidePill(stringResource(R.string.resume).uppercase(), Modifier.weight(1f), filled = true, height = 76.dp, size = 34.sp, onClick = actions.play)
        }
    } else {
        WidePill(stringResource(R.string.start).uppercase(), filled = true, height = 76.dp, size = 34.sp, onClick = actions.play)
    }
}

/** A setting: its name and the options in a row, the chosen one filled. */
@Composable
private fun Choice(label: String, options: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Label(label.uppercase(), 16.sp, LocalQuizColors.current.dim, modifier = Modifier.width(86.dp))
        options()
    }
}

@Composable
private fun RowScope.Option(text: String, chosen: Boolean, onClick: () -> Unit) {
    Pill(text.uppercase(), Modifier.weight(1f), filled = chosen, height = 40.dp, size = 18.sp, onClick = onClick)
}
