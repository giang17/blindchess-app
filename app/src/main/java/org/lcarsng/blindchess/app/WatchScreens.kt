package org.lcarsng.blindchess.app

import androidx.compose.foundation.Canvas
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
import org.lcarsng.blindchess.core.speech.Language
import org.lcarsng.blindchess.shared.Label
import org.lcarsng.blindchess.shared.LocalQuizColors
import org.lcarsng.blindchess.shared.Pill
import org.lcarsng.blindchess.shared.QuizActions
import org.lcarsng.blindchess.shared.QuizView
import org.lcarsng.blindchess.shared.R
import org.lcarsng.blindchess.shared.StartActions
import org.lcarsng.blindchess.shared.StartView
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
fun WatchQuiz(view: QuizView, actions: QuizActions = QuizActions()) = Watch {
    val d = maxWidth
    Ring(view, Modifier.fillMaxSize().padding(2.dp), 7.dp)
    Label(status(view).uppercase(), 12.sp, LocalQuizColors.current.dim, modifier = Modifier.align(BiasAlignment(0f, -0.62f)))
    Column(Modifier.align(BiasAlignment(0f, -0.12f)), horizontalAlignment = Alignment.CenterHorizontally) {
        Label(view.square, 64.sp, weight = FontWeight.SemiBold)
        Label(view.message.uppercase(), 13.sp, toneColor(view.tone))
    }
    Row(Modifier.align(BiasAlignment(0f, 0.6f)), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Pill(stringResource(R.string.white).uppercase(), Modifier.width(d * 0.31f), height = 38.dp, size = 15.sp, onClick = actions.white)
        Pill(stringResource(R.string.black).uppercase(), Modifier.width(d * 0.31f), height = 38.dp, size = 15.sp, onClick = actions.black)
    }
}

// --- Start: highscore small on top, a large start, the settings on a page of their own (user
// 02.12.2026: variant C of the matrix 2026-12-02_uhr-start-varianten.png in the documentation
// repository) ------------------------------------------------------------------------------------

/** The value of the language setting and the next one a tap moves on to. */
@Composable
private fun languageSetting(view: StartView): Pair<String, Language?> = when (view.language) {
    null -> stringResource(R.string.language_system) to Language.GERMAN
    Language.GERMAN -> "Deutsch" to Language.ENGLISH
    Language.ENGLISH -> "English" to null
}

/** A large filled button, found without looking. */
@Composable
private fun BigButton(text: String, modifier: Modifier, onClick: () -> Unit) {
    val colors = LocalQuizColors.current
    Box(
        modifier.clip(RoundedCornerShape(50)).background(colors.accent).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Label(text.uppercase(), 30.sp, colors.onAccent, weight = FontWeight.SemiBold) }
}

/** Highscore in one line and the last game (or "ready") under it. */
@Composable
private fun SmallHighscore(view: StartView) {
    val colors = LocalQuizColors.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Label(stringResource(R.string.highscore).uppercase(), 12.sp, colors.dim)
        Label("${view.highscore}", 26.sp, weight = FontWeight.SemiBold)
    }
    Label((view.lastGame ?: stringResource(R.string.ready)).uppercase(), 11.sp, toneColor(view.lastGameTone))
}

/** The start: a large button for start or resume, and a button to the settings. */
@Composable
fun WatchStart(view: StartView, actions: StartActions = StartActions(), openSettings: () -> Unit = {}) = Watch {
    val d = maxWidth
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        SmallHighscore(view)
        view.problem?.let { Label(it, 10.sp, LocalQuizColors.current.bad, modifier = Modifier.width(d * 0.7f)) }
        BigButton(stringResource(if (view.resumable) R.string.resume else R.string.start), Modifier.width(d * 0.74f).height(d * 0.3f), actions.play)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (view.resumable) {
                Pill(stringResource(R.string.new_game_short).uppercase(), Modifier.width(d * 0.22f), height = 30.dp, size = 12.sp, onClick = actions.newGame)
            }
            Pill(stringResource(R.string.settings).uppercase(), Modifier.width(d * 0.4f), height = 30.dp, size = 12.sp, onClick = openSettings)
        }
    }
}

/** The settings page; a tap moves on to the next value, back with the back gesture. */
@Composable
fun WatchSettings(view: StartView, actions: StartActions = StartActions()) = Watch {
    val d = maxWidth
    val colors = LocalQuizColors.current
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Label(stringResource(R.string.settings).uppercase(), 13.sp, colors.accent)
        Label(stringResource(R.string.setting_language).uppercase(), 11.sp, colors.dim)
        val (language, next) = languageSetting(view)
        Pill(language.uppercase(), Modifier.width(d * 0.66f), height = 40.dp, size = 17.sp) { actions.language(next) }
        Label(stringResource(R.string.setting_answers).uppercase(), 11.sp, colors.dim)
        Pill(
            stringResource(if (view.listen) R.string.answers_voice else R.string.answers_buttons).uppercase(),
            Modifier.width(d * 0.66f), height = 40.dp, size = 15.sp,
        ) { actions.listen(!view.listen) }
    }
}
