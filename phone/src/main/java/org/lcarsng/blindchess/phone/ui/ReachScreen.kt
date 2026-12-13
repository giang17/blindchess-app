package org.lcarsng.blindchess.phone.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.lcarsng.blindchess.core.Piece
import org.lcarsng.blindchess.core.PieceColor
import org.lcarsng.blindchess.core.Square
import org.lcarsng.blindchess.shared.squareFill
import org.lcarsng.blindchess.shared.CaptionLine
import org.lcarsng.blindchess.shared.Group
import org.lcarsng.blindchess.shared.Label
import org.lcarsng.blindchess.shared.LocalQuizColors
import org.lcarsng.blindchess.shared.PieceGlyph
import org.lcarsng.blindchess.shared.Pill
import org.lcarsng.blindchess.shared.R
import org.lcarsng.blindchess.shared.ReachActions
import org.lcarsng.blindchess.shared.ReachView
import org.lcarsng.blindchess.shared.Tone
import org.lcarsng.blindchess.shared.WidePill

// The knight and bishop quiz on the phone: a board to tap without the piece on it, the square
// spoken and written, found squares green, wrong ones red (user 02.12.2026: variant B of the
// matrix 2026-12-02_handy-springer-varianten.png in the documentation repository). Once a bishop
// position is done its board stays a moment with the piece and the squares not named, framed.

@Composable
fun ReachScreen(view: ReachView, actions: ReachActions = ReachActions(), paused: Paused? = null) = Screen(
    across = { side ->
        PausableBoard(view, actions, paused, Modifier.size(side))
        Side {
            TopBar(stringResource(view.name)) { TopRight(paused, actions.pause) }
            Counts(view.round, view.rounds, view.points, view.mistakes, view.maxMistakes)
            Heading(view)
            Spacer(Modifier.weight(1f))
            Bottom(paused) { Buttons(actions, active = !view.looking) }
        }
    },
) {
    TopBar(stringResource(view.name)) { TopRight(paused, actions.pause) }
    Counts(view.round, view.rounds, view.points, view.mistakes, view.maxMistakes)
    Heading(view)
    Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
        PausableBoard(view, actions, paused, Modifier.fillMaxWidth())
    }
    Bottom(paused) { Buttons(actions, active = !view.looking) }
}

/** The board; a large "resume" in its place while paused. */
@Composable
private fun PausableBoard(view: ReachView, actions: ReachActions, paused: Paused?, modifier: Modifier) {
    if (paused != null) ResumeArea(paused, modifier.aspectRatio(1f)) else Board(view, actions.tap, modifier)
}

/**
 * Repeat and skip; while the board of a done position stays ([active] false) they take no taps and
 * are dimmed as in a paused game (user 13.12.2026: variant A of the matrix
 * 2026-12-13_laeufer-nachschau-knoepfe-varianten.png in the documentation repository; rejected:
 * B, hidden).
 */
@Composable
private fun Buttons(actions: ReachActions, active: Boolean = true) {
    Row(Modifier.fillMaxWidth().alpha(if (active) 1f else DIMMED), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        WidePill(stringResource(R.string.repeat).uppercase(), Modifier.weight(1f), height = 60.dp, size = 26.sp, enabled = active, onClick = actions.repeat)
        WidePill(stringResource(R.string.skip).uppercase(), Modifier.weight(1f), height = 60.dp, size = 26.sp, enabled = active, onClick = actions.skip)
    }
}

/** "♞ e4" with the message under it; the listening time (or the time the board stays) as a bar. */
@Composable
private fun Heading(view: ReachView) {
    val colors = LocalQuizColors.current
    val bar = when (view.tone) {
        Tone.GOOD -> colors.good
        Tone.BAD -> colors.bad
        Tone.NEUTRAL -> colors.accent
    }
    Group(Modifier.fillMaxWidth(), pad = 8.dp) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PieceSymbol(view.symbol, 58.sp, colors.accent)
                Label(view.square, 72.sp, weight = FontWeight.SemiBold)
            }
            CaptionLine(view.caption, view.tone, 22.sp)
            Canvas(Modifier.fillMaxWidth().height(8.dp).padding(top = 4.dp)) {
                val y = size.height / 2
                drawLine(colors.line, Offset(0f, y), Offset(size.width, y), size.height, StrokeCap.Round)
                drawLine(bar, Offset(0f, y), Offset(size.width * view.timeLeft, y), size.height, StrokeCap.Round)
            }
        }
    }
}

/**
 * A board with coordinates, without the piece; found squares green, wrong ones red. While the
 * board of a done position stays ([ReachView.looking]), the piece on its square framed and the
 * squares not named framed in the accent colour.
 */
@Composable
private fun Board(view: ReachView, tap: (Square) -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalQuizColors.current
    val onMark = if (colors.light) Color.White else Color.Black
    Column(modifier.aspectRatio(1f)) {
        for (rank in 7 downTo 0) {
            Row(Modifier.fillMaxWidth().weight(1f)) {
                Box(Modifier.weight(0.5f).fillMaxSize(), contentAlignment = Alignment.Center) {
                    Label("${rank + 1}", 14.sp, colors.dim)
                }
                for (file in 0..7) {
                    val square = Square(file, rank)
                    val name = square.toString()
                    val found = name in view.found
                    val wrong = name in view.wrong
                    val rest = name in view.rest
                    val piece = view.looking && name == view.square
                    val fill = when {
                        found -> colors.good
                        wrong -> colors.bad
                        else -> colors.squareFill(square)
                    }
                    val frame = when {
                        rest -> Modifier.border(3.dp, colors.accent)
                        piece -> Modifier.border(3.dp, colors.text)
                        else -> Modifier
                    }
                    Box(
                        Modifier.weight(1f).fillMaxSize().background(fill).then(frame)
                            .clickable(role = Role.Button) { tap(square) },
                        contentAlignment = Alignment.Center,
                    ) {
                        when {
                            piece -> PieceGlyph(Piece(PieceColor.WHITE, view.piece.kind), Modifier.fillMaxSize())
                            found || wrong -> Label(name, 15.sp, onMark, weight = FontWeight.SemiBold)
                            rest -> Label(name, 15.sp, colors.accent, weight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().height(20.dp)) {
            Box(Modifier.weight(0.5f))
            for (file in 'a'..'h') {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { Label("$file", 14.sp, colors.dim) }
            }
        }
    }
}
