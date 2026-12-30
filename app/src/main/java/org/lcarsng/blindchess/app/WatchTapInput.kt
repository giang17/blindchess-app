package org.lcarsng.blindchess.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.lcarsng.blindchess.core.Square
import org.lcarsng.blindchess.shared.CaptionLine
import org.lcarsng.blindchess.shared.Label
import org.lcarsng.blindchess.shared.LocalQuizColors
import org.lcarsng.blindchess.shared.MemoryActions
import org.lcarsng.blindchess.shared.MemoryView
import org.lcarsng.blindchess.shared.MovesActions
import org.lcarsng.blindchess.shared.MovesView
import org.lcarsng.blindchess.shared.PieceGlyph
import org.lcarsng.blindchess.shared.Pill
import org.lcarsng.blindchess.shared.R
import org.lcarsng.blindchess.shared.ReachActions
import org.lcarsng.blindchess.shared.ReachView
import kotlin.math.cos
import kotlin.math.sin

// Naming a square by taps on the watch, for a game by buttons only: without a voice the watch had
// no way to name one (user 03.12.2026). The letters a–h around the edge like the hours of a dial,
// a tap turns them into the numbers 1–8, a second tap names the square (variant B of the matrix
// 2026-12-03_uhr-tippen-varianten.png in the documentation repository; rejected: A, a board as
// large as fits, squares of 21 dp; C, a quarter of the board first, then the square).

/**
 * The eight buttons around the edge and [center] in the middle, given the file picked so far
 * (null before the first tap). [key] changes with each question, which forgets a picked file.
 *
 * @param firstStep a file already picked, for screenshots of the second step
 */
@Composable
private fun BoxWithConstraintsScope.FileRankPicker(
    d: Dp,
    key: Any?,
    tap: (Square) -> Unit,
    firstStep: Int?,
    center: @Composable ColumnScope.(file: Int?, back: () -> Unit) -> Unit,
) {
    val colors = LocalQuizColors.current
    var file by remember(key) { mutableStateOf(firstStep) }
    // Picking the file taps; naming the square answers, its vibration follows (withTap).
    val haptics = LocalHapticFeedback.current
    val radius = d * 0.36f
    val button = d * 0.17f
    for (i in 0..7) {
        // Clockwise from the top, like the hours: a and 1 at the top.
        val angle = Math.toRadians(-90.0 + i * 45.0)
        Box(
            Modifier.align(Alignment.Center)
                .offset(radius * cos(angle).toFloat(), radius * sin(angle).toFloat())
                .size(button).clip(CircleShape).background(colors.card)
                .clickable(role = Role.Button) {
                    val picked = file
                    if (picked == null) {
                        haptics.performHapticFeedback(HapticFeedbackType.VirtualKey)
                        file = i
                    } else {
                        file = null
                        tap(Square(picked, i))
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize()) {
                drawCircle(colors.accent, radius = size.minDimension / 2 - 1.dp.toPx(), style = Stroke(1.5.dp.toPx()))
            }
            Label(file?.let { "${i + 1}" } ?: "${'a' + i}", 20.sp, colors.accent, weight = FontWeight.SemiBold)
        }
    }
    Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
        center(file) { file = null }
    }
}

/** Repeat and skip as signs (there is no room for the words), or "back" once a file is picked. */
@Composable
private fun CenterButtons(file: Int?, back: () -> Unit, repeat: () -> Unit, skip: () -> Unit, active: Boolean = true) {
    if (file != null) {
        Pill(stringResource(R.string.back_short).uppercase(), height = 24.dp, size = 10.sp, onClick = back)
    } else {
        Row(Modifier.alpha(if (active) 1f else DIMMED), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            Pill("↻", height = 24.dp, size = 12.sp, enabled = active, onClick = repeat)
            Pill("»", height = 24.dp, size = 12.sp, enabled = active, onClick = skip)
        }
    }
}

/** The memory quiz asking by taps: the piece asked in the middle, "♛ d?" while picking, "♛ d8" in the feedback. */
@Composable
internal fun BoxWithConstraintsScope.MemoryTapInput(view: MemoryView, actions: MemoryActions, d: Dp, firstStep: Int? = null) =
    // Not the phase: a file picked while the question is spoken stays when listening begins.
    FileRankPicker(d, Pair(view.asked, view.round), actions.tap, firstStep) { file, back ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            view.asked?.let { PieceGlyph(it, 22.sp) }
            Label(view.answer?.toString() ?: file?.let { "${'a' + it}?" } ?: "?", 28.sp, weight = FontWeight.SemiBold)
        }
        if (view.answer != null) {
            CaptionLine(view.caption, view.tone, 11.sp, Modifier.width(d * 0.42f), lines = 1)
        } else {
            CenterButtons(file, back, actions.repeat, actions.skip)
        }
    }

/**
 * The knight and bishop quiz by taps: "♞ e4" in the middle, under it what is said (the squares
 * found so far, the feedback) or the file picked.
 */
@Composable
internal fun BoxWithConstraintsScope.ReachTapInput(view: ReachView, actions: ReachActions, d: Dp, firstStep: Int? = null) {
    val colors = LocalQuizColors.current
    FileRankPicker(d, Triple(view.square, view.found.size, view.wrong.size), actions.tap, firstStep) { file, back ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            BasicText(view.symbol, style = TextStyle(fontSize = 20.sp, color = colors.accent, lineHeight = 20.sp))
            Label(view.square, 24.sp, weight = FontWeight.SemiBold)
        }
        if (file != null) {
            Label("${'a' + file}?", 24.sp, colors.accent, weight = FontWeight.SemiBold)
        } else {
            CaptionLine(view.caption, view.tone, 11.sp, Modifier.width(d * 0.44f), lines = 3)
        }
        CenterButtons(file, back, actions.repeat, actions.skip, active = !view.looking)
    }
}

/**
 * The moves quiz by taps: the piece asked "♗ c1" in the middle, under it what is said (the
 * squares found so far, the feedback) or the file picked.
 */
@Composable
internal fun BoxWithConstraintsScope.MovesTapInput(view: MovesView, actions: MovesActions, d: Dp, firstStep: Int? = null) {
    val colors = LocalQuizColors.current
    FileRankPicker(d, Triple(view.asked, view.found.size, view.wrong.size), actions.tap, firstStep) { file, back ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            view.asked?.let { PieceGlyph(it.piece, 20.sp) }
            Label(view.asked?.square?.toString() ?: "", 24.sp, weight = FontWeight.SemiBold)
        }
        if (file != null) {
            Label("${'a' + file}?", 24.sp, colors.accent, weight = FontWeight.SemiBold)
        } else {
            CaptionLine(view.caption, view.tone, 11.sp, Modifier.width(d * 0.44f), lines = 3)
        }
        CenterButtons(file, back, actions.repeat, actions.skip)
    }
}
