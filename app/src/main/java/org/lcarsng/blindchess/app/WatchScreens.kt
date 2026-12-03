package org.lcarsng.blindchess.app

import androidx.compose.foundation.Canvas
import org.lcarsng.blindchess.shared.StartPageActions
import org.lcarsng.blindchess.shared.StartPage
import org.lcarsng.blindchess.shared.KnightView
import org.lcarsng.blindchess.shared.KnightActions
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.lcarsng.blindchess.shared.Label
import org.lcarsng.blindchess.shared.LocalQuizColors
import org.lcarsng.blindchess.shared.Pill
import org.lcarsng.blindchess.shared.QuizActions
import org.lcarsng.blindchess.shared.QuizView
import org.lcarsng.blindchess.shared.R
import org.lcarsng.blindchess.shared.Tone
import org.lcarsng.blindchess.shared.toneColor

// The screens of the watch app. Sizes follow the round screen.

@Composable
private fun Watch(content: @Composable BoxWithConstraintsScope.() -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center, content = content)
}

/** "R 2/3 · 25 P · F 1/3" */
@Composable
private fun status(view: QuizView): String =
    "${stringResource(R.string.round_short)} ${view.round}/${view.rounds}  ·  ${view.points} ${stringResource(R.string.points_short)}  ·  ${stringResource(R.string.mistakes_short)} ${view.mistakes}/${view.maxMistakes}"

/** The ring for the listening time. */
@Composable
private fun Ring(view: QuizView, modifier: Modifier, width: Dp) {
    val colors = LocalQuizColors.current
    val ring = when (view.tone) {
        Tone.GOOD -> colors.good
        Tone.BAD -> colors.bad
        Tone.NEUTRAL -> colors.accent
    }
    Canvas(modifier) {
        val w = width.toPx()
        val arc = Size(size.width - w, size.height - w)
        drawArc(colors.line, 0f, 360f, false, Offset(w / 2, w / 2), arc, style = Stroke(w))
        drawArc(ring, -90f, 360f * view.listenLeft, false, Offset(w / 2, w / 2), arc, style = Stroke(w, cap = StrokeCap.Round))
    }
}

// --- The quiz: ring at the edge, the square, two buttons (user 02.12.2026: variant A of the
// matrix 2026-12-02_uhr-quiz-varianten.png in the documentation repository) ----------------------

@Composable
fun WatchQuiz(view: QuizView, actions: QuizActions = QuizActions(), paused: WatchPaused? = null) = Watch {
    val d = maxWidth
    Ring(if (paused != null) view.copy(listenLeft = 0f) else view, Modifier.fillMaxSize().padding(2.dp), 7.dp)
    Label(status(view).uppercase(), 12.sp, LocalQuizColors.current.dim, modifier = Modifier.align(BiasAlignment(0f, -0.62f)))
    if (paused != null) {
        ResumeCircle(paused, d * 0.4f, Modifier.align(BiasAlignment(0f, -0.04f)))
    } else {
        // A tap on the middle pauses the game.
        Column(
            Modifier.align(BiasAlignment(0f, -0.12f)).clickable(interactionSource = null, indication = null, onClick = actions.pause),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Label(view.square, 64.sp, weight = FontWeight.SemiBold)
            Label(view.message.uppercase(), 13.sp, toneColor(view.tone))
        }
    }
    val bottom = Modifier.align(BiasAlignment(0f, 0.6f))
    if (paused != null) {
        PauseChoices(paused, d, bottom)
    } else {
        Row(bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Pill(stringResource(R.string.white).uppercase(), Modifier.width(d * 0.31f), height = 38.dp, size = 15.sp, onClick = actions.white)
            Pill(stringResource(R.string.black).uppercase(), Modifier.width(d * 0.31f), height = 38.dp, size = 15.sp, onClick = actions.black)
        }
    }
}

// --- Start: one large button per quiz, the one played last on top, highscore inside; the
// settings on a page of their own (user 02.12.2026: variant A of the matrix
// 2026-12-02_uhr-auswahl-varianten.png in the documentation repository) ------------------------

/** The start: a button per quiz, under them "new" for a paused game and the settings. */
@Composable
fun WatchStart(page: StartPage, actions: StartPageActions = StartPageActions(), openSettings: () -> Unit = {}) = Watch {
    val d = maxWidth
    val colors = LocalQuizColors.current
    val first = page.entries.first()
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        // The game that just ended or is paused, above the buttons.
        first.note?.let { Label(it.uppercase(), 11.sp, toneColor(first.noteTone), modifier = Modifier.width(d * 0.7f)) }
        page.problem?.let { Label(it, 10.sp, colors.bad, modifier = Modifier.width(d * 0.7f)) }
        // Three quizzes need flatter buttons to stay inside the round screen.
        val (wide, high) = if (page.entries.size > 2) d * 0.76f to d * 0.19f else d * 0.8f to d * 0.25f
        page.entries.forEach { entry ->
            Box(
                Modifier.width(wide).height(high).clip(RoundedCornerShape(50)).background(colors.accent)
                    .clickable(role = Role.Button) { actions.play(entry.kind) },
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Label(entry.name.uppercase(), 24.sp, colors.onAccent, weight = FontWeight.SemiBold)
                    Label(
                        if (entry.resumable) stringResource(R.string.resume).uppercase()
                        else "${stringResource(R.string.highscore).uppercase()} ${entry.highscore}",
                        11.sp, colors.onAccent.copy(alpha = 0.75f),
                    )
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (first.resumable) {
                Pill(stringResource(R.string.new_game_short).uppercase(), Modifier.width(d * 0.22f), height = 30.dp, size = 12.sp) { actions.newGame(first.kind) }
            }
            Pill(stringResource(R.string.settings).uppercase(), Modifier.width(d * 0.4f), height = 30.dp, size = 12.sp, onClick = openSettings)
        }
    }
}

/** The settings page; a tap moves on to the next value, back with the back gesture. */
@Composable
fun WatchSettings(listen: Boolean, setListen: (Boolean) -> Unit = {}) = Watch {
    val d = maxWidth
    val colors = LocalQuizColors.current
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Label(stringResource(R.string.settings).uppercase(), 13.sp, colors.accent)
        Label(stringResource(R.string.setting_answers).uppercase(), 11.sp, colors.dim)
        Pill(
            stringResource(if (listen) R.string.answers_voice else R.string.answers_buttons).uppercase(),
            Modifier.width(d * 0.66f), height = 40.dp, size = 15.sp,
        ) { setListen(!listen) }
    }
}

// --- The knight quiz: like the square colour quiz -- ring, the knight's square large, the
// squares found so far as text, two buttons (user 02.12.2026: variant A of the matrix
// 2026-12-02_uhr-springer-varianten.png in the documentation repository) ----------------------

@Composable
fun WatchKnight(view: KnightView, actions: KnightActions = KnightActions(), paused: WatchPaused? = null) = Watch {
    val d = maxWidth
    val colors = LocalQuizColors.current
    val status = "${stringResource(R.string.round_short)} ${view.round}/${view.rounds}  ·  ${view.points} ${stringResource(R.string.points_short)}  ·  ${stringResource(R.string.mistakes_short)} ${view.mistakes}/${view.maxMistakes}"
    val ring = when (view.tone) {
        Tone.GOOD -> colors.good
        Tone.BAD -> colors.bad
        Tone.NEUTRAL -> colors.accent
    }
    Canvas(Modifier.fillMaxSize().padding(2.dp)) {
        val w = 7.dp.toPx()
        val arc = Size(size.width - w, size.height - w)
        drawArc(colors.line, 0f, 360f, false, Offset(w / 2, w / 2), arc, style = Stroke(w))
        if (paused == null) {
            drawArc(ring, -90f, 360f * view.listenLeft, false, Offset(w / 2, w / 2), arc, style = Stroke(w, cap = StrokeCap.Round))
        }
    }
    Label(status.uppercase(), 12.sp, colors.dim, modifier = Modifier.align(BiasAlignment(0f, -0.66f)))
    if (paused != null) {
        ResumeCircle(paused, d * 0.4f, Modifier.align(BiasAlignment(0f, -0.04f)))
    } else {
        // A tap on the middle pauses the game.
        Column(
            Modifier.align(BiasAlignment(0f, -0.1f)).clickable(interactionSource = null, indication = null, onClick = actions.pause),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                BasicText("\u265E", style = TextStyle(fontSize = 40.sp, color = colors.accent, lineHeight = 40.sp))
                Label(view.knight, 56.sp, weight = FontWeight.SemiBold)
            }
            Label(view.message.uppercase(), 13.sp, toneColor(view.tone), modifier = Modifier.width(d * 0.76f))
            Label(view.found.joinToString("  ").uppercase(), 15.sp, colors.text, modifier = Modifier.width(d * 0.76f))
        }
    }
    val bottom = Modifier.align(BiasAlignment(0f, 0.66f))
    if (paused != null) {
        PauseChoices(paused, d, bottom)
    } else {
        Row(bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Pill(stringResource(R.string.repeat).uppercase(), Modifier.width(d * 0.31f), height = 34.dp, size = 12.sp, onClick = actions.repeat)
            Pill(stringResource(R.string.skip_short).uppercase(), Modifier.width(d * 0.31f), height = 34.dp, size = 12.sp, onClick = actions.skip)
        }
    }
}
