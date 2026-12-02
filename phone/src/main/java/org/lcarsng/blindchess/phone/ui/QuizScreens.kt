package org.lcarsng.blindchess.phone.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import org.lcarsng.blindchess.core.quiz.QuizKind
import org.lcarsng.blindchess.shared.QuizEntry
import org.lcarsng.blindchess.shared.StartPage
import org.lcarsng.blindchess.shared.StartPageActions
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
import org.lcarsng.blindchess.shared.BoxShape
import org.lcarsng.blindchess.shared.EndView
import org.lcarsng.blindchess.shared.Group
import org.lcarsng.blindchess.shared.Label
import org.lcarsng.blindchess.shared.LocalQuizColors
import org.lcarsng.blindchess.shared.Pill
import org.lcarsng.blindchess.shared.QuizActions
import org.lcarsng.blindchess.shared.QuizView
import org.lcarsng.blindchess.shared.R
import org.lcarsng.blindchess.shared.Tone
import org.lcarsng.blindchess.shared.WidePill
import org.lcarsng.blindchess.shared.toneColor

@Composable
internal fun Screen(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().background(LocalQuizColors.current.outer).safeDrawingPadding().padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) { content() }
}

@Composable
internal fun TopBar(title: String = stringResource(R.string.quiz_square_colour), right: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
        Label(title.uppercase(), 24.sp, LocalQuizColors.current.accent)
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
internal fun Figure(label: String, value: String, modifier: Modifier = Modifier) {
    Group(modifier, pad = 8.dp) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Label(label.uppercase(), 15.sp, LocalQuizColors.current.dim)
            Label(value, 34.sp)
        }
    }
}

// --- Start: the quiz played last as the large start, found without looking; the other quizzes
// as bars below (user 02.12.2026: variant B of the matrix 2026-12-02_handy-auswahl-varianten.png
// in the documentation repository; before: one quiz, variant C of 2026-12-02_handy-start-varianten.png)

@Composable
fun StartScreen(page: StartPage, actions: StartPageActions = StartPageActions()) = Screen {
    val colors = LocalQuizColors.current
    val first = page.entries.first()
    Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
        Label(stringResource(R.string.choose_quiz).uppercase(), 24.sp, colors.accent)
    }
    // After a game: its result on top, the large area starts the next one.
    first.end?.let { Result(first, it) }
    page.problem?.let { Label(it, 18.sp, colors.bad, modifier = Modifier.fillMaxWidth()) }
    val main = when {
        first.resumable -> R.string.resume
        first.end != null -> R.string.again
        else -> R.string.start
    }
    Box(
        Modifier.fillMaxWidth().weight(1f).clip(BoxShape).background(colors.accent)
            .clickable(role = Role.Button) { actions.play(first.kind) },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Label(first.name.uppercase(), 34.sp, colors.onAccent)
            Label(stringResource(main).uppercase(), 96.sp, colors.onAccent, weight = FontWeight.SemiBold)
            Label(
                "${stringResource(R.string.highscore).uppercase()} ${first.highscore}" +
                    (first.note?.takeIf { first.end == null }?.let { "  ·  ${it.uppercase()}" } ?: ""),
                20.sp, colors.onAccent.copy(alpha = 0.75f),
            )
        }
    }
    if (first.resumable) {
        WidePill(stringResource(R.string.new_game).uppercase(), height = 60.dp, size = 26.sp) { actions.newGame(first.kind) }
    }
    page.entries.drop(1).forEach { entry -> QuizBar(entry) { actions.play(entry.kind) } }
    SettingsGroup(page.listen, actions.listen)
}

/** A quiz as an outlined bar: symbol, name and its last game, highscore on the right. */
@Composable
private fun QuizBar(entry: QuizEntry, onClick: () -> Unit) {
    val colors = LocalQuizColors.current
    Row(
        Modifier.fillMaxWidth().height(110.dp).clip(BoxShape).background(colors.card)
            .border(1.5.dp, colors.accent, BoxShape).clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        QuizSymbol(entry.kind, 55.dp, colors.accent)
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
            Label(entry.name.uppercase(), 44.sp, colors.accent, weight = FontWeight.SemiBold)
            Label(
                ((if (entry.resumable) stringResource(R.string.resume) + " · " else "") +
                    (entry.note ?: stringResource(R.string.not_played).takeIf { entry.highscore == 0 } ?: "")).uppercase(),
                18.sp, toneColor(entry.noteTone).takeIf { entry.noteTone != Tone.NEUTRAL } ?: colors.dim,
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Label(stringResource(R.string.highscore).uppercase(), 14.sp, colors.dim)
            Label("${entry.highscore}", 40.sp, weight = FontWeight.SemiBold)
        }
    }
}

/** The symbol of a quiz: a white and a black square, or a knight. */
@Composable
private fun QuizSymbol(kind: QuizKind, size: Dp, color: Color) {
    when (kind) {
        QuizKind.POSITION -> Canvas(Modifier.size(size)) {
            val half = this.size.width / 2
            drawRect(color, Offset(0f, 0f), Size(half, half))
            drawRect(color, Offset(half, half), Size(half, half))
            drawRect(color, Offset(0f, 0f), this.size, style = Stroke(3.dp.toPx()))
        }
        QuizKind.KNIGHT -> KnightGlyph((size.value * 0.95f).sp, color)
    }
}

/** The knight as a chess symbol (a font with chess figures, not Antonio). */
@Composable
internal fun KnightGlyph(size: TextUnit, color: Color) =
    BasicText("\u265E", style = TextStyle(fontSize = size, color = color, lineHeight = size))

/**
 * After a game: the score large, above it how the game ended (and a new highscore), below it the
 * highscore, correct answers, mistakes and bonus (user 02.12.2026: variant C of the matrix
 * 2026-12-02_handy-ende-varianten.png in the documentation repository).
 */
@Composable
private fun Result(entry: QuizEntry, end: EndView) {
    val colors = LocalQuizColors.current
    val title = stringResource(if (end.gameOver) R.string.result_game_over else R.string.result_finished)
    Group(Modifier.fillMaxWidth(), pad = 10.dp) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Label(
                (entry.name + " · " + title + if (end.newHighscore) " · " + stringResource(R.string.result_new_highscore) else "").uppercase(),
                22.sp, if (end.newHighscore) colors.good else if (end.gameOver) colors.bad else colors.accent,
            )
            Label("${end.score}", 84.sp, weight = FontWeight.SemiBold)
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Figure(stringResource(R.string.highscore), "${entry.highscore}", Modifier.weight(1f))
        Figure(stringResource(R.string.result_correct), "${end.correct}", Modifier.weight(1f))
        Figure(stringResource(R.string.mistakes), "${end.mistakes}/${end.maxMistakes}", Modifier.weight(1f))
        Figure(stringResource(R.string.result_bonus), "${end.bonus}", Modifier.weight(1f))
    }
}

@Composable
private fun SettingsGroup(listen: Boolean, setListen: (Boolean) -> Unit) {
    Group(Modifier.fillMaxWidth(), pad = 10.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Choice(stringResource(R.string.setting_answers)) {
                Option(stringResource(R.string.answers_voice), listen) { setListen(true) }
                Option(stringResource(R.string.answers_buttons), !listen) { setListen(false) }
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
