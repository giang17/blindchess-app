package org.lcarsng.blindchess.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.lcarsng.blindchess.core.PlacedPiece
import org.lcarsng.blindchess.core.Square
import org.lcarsng.blindchess.core.SquareColor
import org.lcarsng.blindchess.shared.Label
import org.lcarsng.blindchess.shared.LocalQuizColors
import org.lcarsng.blindchess.shared.MovesActions
import org.lcarsng.blindchess.shared.MovesView
import org.lcarsng.blindchess.shared.PieceGlyph
import org.lcarsng.blindchess.shared.Pill
import org.lcarsng.blindchess.shared.R
import org.lcarsng.blindchess.shared.Tone
import org.lcarsng.blindchess.shared.withTap

// The moves quiz on the watch (phase 7). While a round is shown a small board with the pieces as
// in the memory quiz, the newest one framed; once the question is done the same board with all
// pieces, the squares found green, wrong ones red, missed ones framed. While asking as the knight
// quiz: "♗ c1" large, the squares found as text (user 03.12.2026: variant B of the matrix
// 2026-12-03_uhr-zuege-varianten.png in the documentation repository; rejected: A, a smaller board
// with the piece asked, too small to read). In a game by buttons only the squares by taps ([MovesTapInput]).

@Composable
fun WatchMoves(
    view: MovesView,
    actions: MovesActions = MovesActions(),
    paused: WatchPaused? = null,
    byTaps: Boolean = false,
    firstStep: Int? = null,
) =
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
        val d = maxWidth
        val colors = LocalQuizColors.current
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
        val status = "${stringResource(R.string.round_short)} ${view.round}/${view.rounds}  ·  ${view.points} ${stringResource(R.string.points_short)}  ·  ${stringResource(R.string.mistakes_short)} ${view.mistakes}/${view.maxMistakes}"
        if (paused != null) {
            Label(status.uppercase(), 12.sp, colors.dim, modifier = Modifier.align(BiasAlignment(0f, -0.66f)))
            ResumeCircle(paused, d * 0.4f, Modifier.align(BiasAlignment(0f, -0.04f)))
            PauseChoices(paused, d, Modifier.align(BiasAlignment(0f, 0.66f)))
            return@BoxWithConstraints
        }
        // A tap on the middle pauses the game.
        val pause = Modifier.clickable(interactionSource = null, indication = null, onClick = withTap(actions.pause))
        when {
            view.asked == null || view.done -> {
                Label(status.uppercase(), 12.sp, colors.dim, modifier = Modifier.align(BiasAlignment(0f, -0.72f)))
                MovesBoard(view, d * 0.56f, view.pieces, 15.sp, Modifier.align(BiasAlignment(0f, 0.02f)).then(pause))
                BoardCaption(view.caption, d, shown = !view.looking)
            }
            byTaps -> MovesTapInput(view, actions, d, firstStep)
            else -> {
                // The spoken text on the veil, the middle fades out under it; taps go through.
                val veiled = veiled(view.phase)
                StatusMiddleButtons(
                    statusBias = -0.66f,
                    middleBias = -0.1f,
                    status = { Label(status.uppercase(), 12.sp, colors.dim) },
                    middle = {
                        Column(Modifier.alpha(underVeil(veiled)).then(pause), horizontalAlignment = Alignment.CenterHorizontally) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                view.asked?.let { PieceGlyph(it.piece, 40.sp) }
                                Label(view.asked?.square?.toString() ?: "", 56.sp, weight = FontWeight.SemiBold)
                            }
                            Label(view.found.joinToString("  ").uppercase(), 15.sp, colors.text, modifier = Modifier.width(d * 0.76f))
                        }
                    },
                    buttons = { Buttons(actions, d, Modifier) },
                )
                BoardCaption(view.caption, d, shown = veiled)
            }
        }
    }

@Composable
private fun Buttons(actions: MovesActions, d: Dp, modifier: Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Pill(stringResource(R.string.repeat).uppercase(), Modifier.width(d * 0.31f), height = 34.dp, size = 12.sp, onClick = actions.repeat)
        Pill(stringResource(R.string.skip_short).uppercase(), Modifier.width(d * 0.31f), height = 34.dp, size = 12.sp, onClick = actions.skip)
    }
}

/**
 * A small board [side] wide with [pieces]: the newest one announced framed in the accent colour,
 * the squares found green, wrong ones red, missed ones framed in the accent colour, the piece
 * asked framed in white once the question is done.
 */
@Composable
private fun MovesBoard(view: MovesView, side: Dp, pieces: List<PlacedPiece>, glyph: TextUnit, modifier: Modifier) {
    val colors = LocalQuizColors.current
    val cell = side / 8
    Box(modifier.size(side)) {
        Canvas(Modifier.fillMaxSize()) {
            val c = size.width / 8
            for (f in 0..7) for (r in 0..7) {
                val square = Square(f, r)
                drawRect(
                    when (square) {
                        in view.found -> colors.good
                        in view.wrong -> colors.bad
                        else -> if (square.color == SquareColor.WHITE) colors.line else Color(0xFF202020)
                    },
                    Offset(f * c, (7 - r) * c), Size(c, c),
                )
            }
        }
        for (square in view.missed) {
            Box(
                Modifier.offset(cell * square.file, cell * (7 - square.rank)).size(cell).border(1.5.dp, colors.accent),
            )
        }
        for (placed in pieces) {
            val frame = when {
                placed == view.latest -> Modifier.border(1.5.dp, colors.accent)
                view.done && placed == view.asked -> Modifier.border(1.5.dp, Color.White)
                else -> Modifier
            }
            Box(
                Modifier.offset(cell * placed.square.file, cell * (7 - placed.square.rank)).size(cell).then(frame),
                contentAlignment = Alignment.Center,
            ) { PieceGlyph(placed.piece, glyph) }
        }
    }
}
