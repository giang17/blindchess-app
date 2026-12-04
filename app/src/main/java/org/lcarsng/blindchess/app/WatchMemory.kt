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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.lcarsng.blindchess.core.Square
import org.lcarsng.blindchess.core.SquareColor
import org.lcarsng.blindchess.shared.Label
import org.lcarsng.blindchess.shared.LocalQuizColors
import org.lcarsng.blindchess.shared.MemoryActions
import org.lcarsng.blindchess.shared.MemoryView
import org.lcarsng.blindchess.shared.PieceGlyph
import org.lcarsng.blindchess.shared.Pill
import org.lcarsng.blindchess.shared.R
import org.lcarsng.blindchess.shared.Tone
import org.lcarsng.blindchess.shared.withTap

// The memory quiz on the watch (phase 6). While a round is shown a small board with the pieces,
// the newest one framed (user 03.12.2026: variant A of the matrix 2026-12-03_uhr-figuren-varianten.png
// in the documentation repository; dropped: B the pieces as "♞ e4" along the ring, C a list in
// the middle). While asking like the knight quiz: ring, the piece asked "♛ ?", two buttons;
// in a game by buttons only the square by taps ([MemoryTapInput]).

@Composable
fun WatchMemory(
    view: MemoryView,
    actions: MemoryActions = MemoryActions(),
    paused: WatchPaused? = null,
    byTaps: Boolean = false,
    firstStep: Int? = null,
) =
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
        val d = maxWidth
        val colors = LocalQuizColors.current
        val showing = view.asked == null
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
        if (showing) {
            SmallBoard(view, d, status, pause)
        } else if (byTaps) {
            // A game by buttons only: the square is tapped, there is no voice to name it.
            MemoryTapInput(view, actions, d, firstStep)
        } else {
            // The spoken text on the veil, the middle fades out under it; taps go through.
            val veiled = veiled(view.phase)
            StatusMiddleButtons(
                statusBias = -0.66f,
                middleBias = -0.1f,
                status = { Label(status.uppercase(), 12.sp, colors.dim) },
                middle = {
                    Row(
                        Modifier.alpha(underVeil(veiled)).then(pause),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        view.asked?.let { PieceGlyph(it, 40.sp) }
                        Label(view.answer?.toString() ?: "?", 56.sp, weight = FontWeight.SemiBold)
                    }
                },
                buttons = {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Pill(stringResource(R.string.repeat).uppercase(), Modifier.width(d * 0.31f), height = 34.dp, size = 12.sp, onClick = actions.repeat)
                        Pill(stringResource(R.string.skip_short).uppercase(), Modifier.width(d * 0.31f), height = 34.dp, size = 12.sp, onClick = actions.skip)
                    }
                },
            )
            BoardCaption(view.caption, d, shown = veiled)
        }
    }

/** The status on top, a small board with the pieces, the newest one framed, the message below. */
@Composable
private fun androidx.compose.foundation.layout.BoxWithConstraintsScope.SmallBoard(view: MemoryView, d: Dp, status: String, pause: Modifier) {
    val colors = LocalQuizColors.current
    Label(status.uppercase(), 12.sp, colors.dim, modifier = Modifier.align(BiasAlignment(0f, -0.72f)))
    val side = d * 0.56f
    val cell = side / 8
    Box(Modifier.align(BiasAlignment(0f, 0.02f)).size(side).then(pause)) {
        Canvas(Modifier.fillMaxSize()) {
            val c = size.width / 8
            for (f in 0..7) for (r in 0..7) {
                drawRect(
                    if (Square(f, r).color == SquareColor.WHITE) colors.line else Color(0xFF202020),
                    Offset(f * c, (7 - r) * c), Size(c, c),
                )
            }
        }
        for (placed in view.pieces) {
            val newest = placed == view.latest
            Box(
                Modifier.offset(cell * placed.square.file, cell * (7 - placed.square.rank)).size(cell)
                    .then(if (newest) Modifier.border(1.5.dp, colors.accent) else Modifier),
                contentAlignment = Alignment.Center,
            ) { PieceGlyph(placed.piece, 15.sp) }
        }
    }
    BoardCaption(view.caption, d, shown = !view.looking)
}
