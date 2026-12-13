package org.lcarsng.blindchess.app

import androidx.compose.foundation.Canvas
import org.lcarsng.blindchess.shared.StartPageActions
import org.lcarsng.blindchess.shared.StartPage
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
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
import org.lcarsng.blindchess.shared.ReachActions
import org.lcarsng.blindchess.shared.ReachView
import org.lcarsng.blindchess.shared.R
import org.lcarsng.blindchess.shared.Tone
import org.lcarsng.blindchess.shared.withTap

// The screens of the watch app. Sizes follow the round screen.

@Composable
internal fun Watch(content: @Composable BoxWithConstraintsScope.() -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center, content = content)
}

/** "R 2/3 · 25 P · F 1/3" */
@Composable
private fun status(view: QuizView): String = status(view.round, view.rounds, view.points, view.mistakes, view.maxMistakes)

/** Highscore of the quiz on screen, for the status line; null shows none. */
internal val LocalHighscore = staticCompositionLocalOf<Int?> { null }

/** The status line of a quiz: "R 2/3 · 25 P · F 1/3 · HS 120", the highscore from [LocalHighscore]. */
@Composable
internal fun status(round: Int, rounds: Int, points: Int, mistakes: Int, maxMistakes: Int): String {
    val r = "${stringResource(R.string.round_short)} $round/$rounds"
    val p = stringResource(R.string.points_short)
    val m = "${stringResource(R.string.mistakes_short)} $mistakes/$maxMistakes"
    val line = "$r  ·  $points $p  ·  $m"
    // Chosen from three variants on the watch (04.12.2026): appended, not a second line.
    return LocalHighscore.current?.let { "$line  ·  ${stringResource(R.string.highscore_short)} $it" } ?: line
}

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
// matrix 2026-12-02_uhr-quiz-varianten.png in the documentation repository). What is spoken lies
// on the veil of the boards ([BoardCaption]) over the whole circle, buttons included, and the square
// is left out under it so that it does not show through the text; while listening the veil is gone
// and the square stands alone (user 04.12.2026: variant D of 2026-12-04_uhr-farbquiz-schleier-varianten.png;
// rejected: A, the square through the veil; B, the buttons bright above it; C, a veil only for the
// feedback) ------------------------------------------------------------------------------------

@Composable
fun WatchQuiz(view: QuizView, actions: QuizActions = QuizActions(), paused: WatchPaused? = null) = Watch {
    val d = maxWidth
    // The veil lets taps through: the buttons answer under it, a tap on the middle pauses.
    val veiled = paused == null && veiled(view.phase)
    Ring(if (paused != null) view.copy(listenLeft = 0f) else view, Modifier.fillMaxSize().padding(2.dp), 7.dp)
    val status = status(view).uppercase()
    if (paused != null) {
        Label(status, 12.sp, LocalQuizColors.current.dim, modifier = Modifier.align(BiasAlignment(0f, -0.62f)))
        ResumeCircle(paused, d * 0.4f, Modifier.align(BiasAlignment(0f, -0.04f)))
        PauseChoices(paused, d, Modifier.align(BiasAlignment(0f, 0.6f)))
    } else {
        val pause = withTap(actions.pause)
        StatusMiddleButtons(
            statusBias = -0.62f,
            middleBias = -0.26f,
            status = { Label(status, 12.sp, LocalQuizColors.current.dim) },
            // A tap on the middle pauses the game; the square is left out while the veil is on.
            middle = {
                Label(
                    view.square, 60.sp, weight = FontWeight.SemiBold,
                    modifier = Modifier.alpha(underVeil(veiled)).clickable(interactionSource = null, indication = null, onClick = pause),
                )
            },
            buttons = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Pill(stringResource(R.string.white).uppercase(), Modifier.width(d * 0.31f), height = 38.dp, size = 15.sp, answers = true, onClick = actions.white)
                    Pill(stringResource(R.string.black).uppercase(), Modifier.width(d * 0.31f), height = 38.dp, size = 15.sp, answers = true, onClick = actions.black)
                }
            },
        )
    }
    BoardCaption(view.caption, d, shown = veiled)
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

// --- The knight and bishop quiz: like the square colour quiz -- ring, the piece's square large,
// the squares found so far as text, two buttons (user 02.12.2026: variant A of the matrix
// 2026-12-02_uhr-springer-varianten.png in the documentation repository). What is spoken lies on
// the veil as in the square colour quiz, the middle fades out under it (user 04.12.2026); the
// game by taps keeps its text in the middle of the dial. Once a bishop position is done, the
// squares not named stand under the ones found while the ring runs down --------------------------

@Composable
fun WatchReach(
    view: ReachView,
    actions: ReachActions = ReachActions(),
    paused: WatchPaused? = null,
    byTaps: Boolean = false,
    firstStep: Int? = null,
) = Watch {
    val d = maxWidth
    val colors = LocalQuizColors.current
    val status = status(view.round, view.rounds, view.points, view.mistakes, view.maxMistakes)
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
            drawArc(ring, -90f, 360f * view.timeLeft, false, Offset(w / 2, w / 2), arc, style = Stroke(w, cap = StrokeCap.Round))
        }
    }
    if (byTaps && paused == null) {
        // A game by buttons only: the squares by taps, there is no voice to name them.
        ReachTapInput(view, actions, d, firstStep)
        return@Watch
    }
    // The veil lets taps through: the buttons work under it, a tap on the middle pauses. While
    // the board of a done position stays nothing is said: no veil.
    val veiled = paused == null && veiled(view.phase) && !view.looking
    if (paused != null) {
        Label(status.uppercase(), 12.sp, colors.dim, modifier = Modifier.align(BiasAlignment(0f, -0.66f)))
        ResumeCircle(paused, d * 0.4f, Modifier.align(BiasAlignment(0f, -0.04f)))
        PauseChoices(paused, d, Modifier.align(BiasAlignment(0f, 0.66f)))
    } else {
        val pause = withTap(actions.pause)
        StatusMiddleButtons(
            statusBias = -0.66f,
            middleBias = -0.1f,
            status = { Label(status.uppercase(), 12.sp, colors.dim) },
            // A tap on the middle pauses the game; the middle fades out under the veil.
            middle = {
                Column(
                    Modifier.alpha(underVeil(veiled)).clickable(interactionSource = null, indication = null, onClick = pause),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        BasicText(view.symbol, style = TextStyle(fontSize = 40.sp, color = colors.accent, lineHeight = 40.sp))
                        Label(view.square, 56.sp, weight = FontWeight.SemiBold)
                    }
                    Label(view.found.joinToString("  ").uppercase(), 15.sp, colors.text, modifier = Modifier.width(d * 0.76f))
                    if (view.rest.isNotEmpty()) {
                        Label(view.rest.joinToString("  ").uppercase(), 15.sp, colors.accent, modifier = Modifier.width(d * 0.76f))
                    }
                }
            },
            // While the board of a done position stays, the buttons take no taps and are dimmed
            // (user 13.12.2026: variant A of 2026-12-13_laeufer-nachschau-knoepfe-varianten.png).
            buttons = {
                val active = !view.looking
                Row(Modifier.alpha(if (active) 1f else DIMMED), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Pill(stringResource(R.string.repeat).uppercase(), Modifier.width(d * 0.31f), height = 34.dp, size = 12.sp, enabled = active, onClick = actions.repeat)
                    Pill(stringResource(R.string.skip_short).uppercase(), Modifier.width(d * 0.31f), height = 34.dp, size = 12.sp, enabled = active, onClick = actions.skip)
                }
            },
        )
    }
    BoardCaption(view.caption, d, shown = veiled)
}
