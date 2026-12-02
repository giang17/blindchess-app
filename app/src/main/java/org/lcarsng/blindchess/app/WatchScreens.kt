package org.lcarsng.blindchess.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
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

// Layouts of the quiz for a round watch, for comparison. Sizes follow the screen.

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

// --- A: ring at the edge, two buttons below ----------------------------------------------------

@Composable
fun WatchQuizA(view: QuizView, actions: QuizActions = QuizActions()) = Watch {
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

// --- B: the two halves of the screen are the answers -------------------------------------------

@Composable
fun WatchQuizB(view: QuizView, actions: QuizActions = QuizActions()) = Watch {
    val d = maxWidth
    val light = Color(0xFFF3F0E8)
    val dark = Color(0xFF16181C)
    Row(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxHeight().background(light).clickable(role = Role.Button, onClick = actions.white)) {
            Label(stringResource(R.string.white).uppercase(), 14.sp, dark, modifier = Modifier.align(BiasAlignment(0.35f, 0.8f)))
        }
        Box(Modifier.weight(1f).fillMaxHeight().background(dark).clickable(role = Role.Button, onClick = actions.black)) {
            Label(stringResource(R.string.black).uppercase(), 14.sp, light, modifier = Modifier.align(BiasAlignment(-0.35f, 0.8f)))
        }
    }
    Box(Modifier.size(d * 0.66f).clip(CircleShape).background(Color.Black), contentAlignment = Alignment.Center) {
        Ring(view, Modifier.fillMaxSize(), 6.dp)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Label(status(view).uppercase(), 9.sp, LocalQuizColors.current.dim)
            Label(view.square, 50.sp, weight = FontWeight.SemiBold)
            Label(view.message.uppercase(), 10.sp, toneColor(view.tone))
        }
    }
}

// --- C: only the ring and the square; answers by voice -----------------------------------------

@Composable
fun WatchQuizC(view: QuizView, actions: QuizActions = QuizActions()) = Watch {
    Ring(view, Modifier.fillMaxSize().padding(2.dp), 7.dp)
    Column(Modifier.align(BiasAlignment(0f, -0.1f)), horizontalAlignment = Alignment.CenterHorizontally) {
        Label(view.square, 88.sp, weight = FontWeight.SemiBold)
        Label(view.message.uppercase(), 15.sp, toneColor(view.tone))
    }
    Label(status(view).uppercase(), 12.sp, LocalQuizColors.current.dim, modifier = Modifier.align(BiasAlignment(0f, 0.66f)))
}
