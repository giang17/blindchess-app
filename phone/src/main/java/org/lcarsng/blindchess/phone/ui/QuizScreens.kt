package org.lcarsng.blindchess.phone.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.lcarsng.blindchess.core.speech.Language
import org.lcarsng.blindchess.shared.BoxShape
import org.lcarsng.blindchess.shared.EndView
import org.lcarsng.blindchess.shared.Group
import org.lcarsng.blindchess.shared.Label
import org.lcarsng.blindchess.shared.LocalQuizColors
import org.lcarsng.blindchess.shared.Pill
import org.lcarsng.blindchess.shared.QuizActions
import org.lcarsng.blindchess.shared.QuizView
import org.lcarsng.blindchess.shared.R
import org.lcarsng.blindchess.shared.StartActions
import org.lcarsng.blindchess.shared.StartView
import org.lcarsng.blindchess.shared.Tone
import org.lcarsng.blindchess.shared.WidePill
import org.lcarsng.blindchess.shared.toneColor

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
                Label(view.message.uppercase(), 24.sp, toneColor(view.tone))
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

// --- Start: the start as a large area, found without looking; highscore and last game on top
// (user 02.12.2026: C, matrix 2026-12-02_handy-start-varianten.png in the documentation repository)

@Composable
fun StartScreen(view: StartView, actions: StartActions = StartActions(), end: EndView? = null) = Screen {
    val colors = LocalQuizColors.current
    TopBar()
    if (end != null) {
        Result(view, end)
    } else {
        HighscoreAndLastGame(view)
    }
    view.problem?.let { Label(it, 18.sp, colors.bad, modifier = Modifier.fillMaxWidth()) }
    val main = when {
        view.resumable -> R.string.resume
        end != null -> R.string.again
        else -> R.string.start
    }
    Box(
        Modifier.fillMaxWidth().weight(1f).clip(BoxShape).background(colors.accent)
            .clickable(role = Role.Button, onClick = actions.play),
        contentAlignment = Alignment.Center,
    ) { Label(stringResource(main).uppercase(), 96.sp, colors.onAccent, weight = FontWeight.SemiBold) }
    if (view.resumable) {
        WidePill(stringResource(R.string.new_game).uppercase(), height = 60.dp, size = 26.sp, onClick = actions.newGame)
    }
    SettingsGroup(view, actions)
}

@Composable
private fun HighscoreAndLastGame(view: StartView) {
    val colors = LocalQuizColors.current
    Row(Modifier.fillMaxWidth().height(96.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Group(Modifier.weight(1f).fillMaxSize(), pad = 8.dp) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Label(stringResource(R.string.highscore).uppercase(), 15.sp, colors.dim)
                Label("${view.highscore}", 50.sp, weight = FontWeight.SemiBold)
            }
        }
        Group(Modifier.weight(2f).fillMaxSize(), pad = 8.dp) {
            // Before the first game since the app opened: "ready" instead of an empty box.
            Label((view.lastGame ?: stringResource(R.string.ready)).uppercase(), 22.sp, toneColor(view.lastGameTone))
        }
    }
}

/**
 * After a game: the score large, above it how the game ended (and a new highscore), below it the
 * highscore, correct answers, mistakes and bonus (user 02.12.2026: variant C of the matrix
 * 2026-12-02_handy-ende-varianten.png in the documentation repository).
 */
@Composable
private fun Result(view: StartView, end: EndView) {
    val colors = LocalQuizColors.current
    val title = stringResource(if (end.gameOver) R.string.result_game_over else R.string.result_finished)
    Group(Modifier.fillMaxWidth(), pad = 10.dp) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Label(
                (title + if (end.newHighscore) " · " + stringResource(R.string.result_new_highscore) else "").uppercase(),
                22.sp, if (end.newHighscore) colors.good else if (end.gameOver) colors.bad else colors.accent,
            )
            Label("${end.score}", 84.sp, weight = FontWeight.SemiBold)
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Figure(stringResource(R.string.highscore), "${view.highscore}", Modifier.weight(1f))
        Figure(stringResource(R.string.result_correct), "${end.correct}", Modifier.weight(1f))
        Figure(stringResource(R.string.mistakes), "${end.mistakes}/${end.maxMistakes}", Modifier.weight(1f))
        Figure(stringResource(R.string.result_bonus), "${end.bonus}", Modifier.weight(1f))
    }
}

@Composable
private fun SettingsGroup(view: StartView, actions: StartActions) {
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
