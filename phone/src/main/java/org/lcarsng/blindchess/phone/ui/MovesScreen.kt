package org.lcarsng.blindchess.phone.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.lcarsng.blindchess.core.Square
import org.lcarsng.blindchess.core.SquareColor
import org.lcarsng.blindchess.shared.CaptionLine
import org.lcarsng.blindchess.shared.Group
import org.lcarsng.blindchess.shared.Label
import org.lcarsng.blindchess.shared.LocalQuizColors
import org.lcarsng.blindchess.shared.MovesActions
import org.lcarsng.blindchess.shared.MovesView
import org.lcarsng.blindchess.shared.PieceGlyph
import org.lcarsng.blindchess.shared.R
import org.lcarsng.blindchess.shared.Tone
import org.lcarsng.blindchess.shared.WidePill

// The moves quiz on the phone (phase 7): the board of the memory quiz while the pieces are shown,
// then a board to tap as in the knight quiz, found squares green, wrong ones red; once the
// question is done all pieces come back, the missed squares framed. While asking the piece asked
// stands on its square (user 03.12.2026: variant A of the matrix 2026-12-03_handy-zuege-varianten.png
// in the documentation repository; rejected: B, the board empty, the piece only above it).

@Composable
fun MovesScreen(
    view: MovesView,
    actions: MovesActions = MovesActions(),
    paused: Paused? = null,
) = Screen(
    across = { side ->
        PausableBoard(view, actions, paused, Modifier.size(side))
        Side {
            TopBar(stringResource(R.string.quiz_moves)) { TopRight(paused, actions.pause) }
            Counts(view.round, view.rounds, view.points, view.mistakes, view.maxMistakes)
            Heading(view)
            Spacer(Modifier.weight(1f))
            Bottom(paused) { Buttons(actions) }
        }
    },
) {
    TopBar(stringResource(R.string.quiz_moves)) { TopRight(paused, actions.pause) }
    Counts(view.round, view.rounds, view.points, view.mistakes, view.maxMistakes)
    Heading(view)
    Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
        PausableBoard(view, actions, paused, Modifier.fillMaxWidth())
    }
    Bottom(paused) { Buttons(actions) }
}

/** The board; a large "resume" in its place while paused. */
@Composable
private fun PausableBoard(view: MovesView, actions: MovesActions, paused: Paused?, modifier: Modifier) {
    if (paused != null) ResumeArea(paused, modifier.aspectRatio(1f)) else Board(view, actions.tap, modifier)
}

@Composable
private fun Buttons(actions: MovesActions) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        WidePill(stringResource(R.string.repeat).uppercase(), Modifier.weight(1f), height = 60.dp, size = 26.sp, onClick = actions.repeat)
        WidePill(stringResource(R.string.skip).uppercase(), Modifier.weight(1f), height = 60.dp, size = 26.sp, onClick = actions.skip)
    }
}

/**
 * While shown, the piece just announced "♝ e3"; while asking, the piece asked "♗ c1" and the
 * squares found "1 / 2" once the first is found; the message under it, the time as a bar.
 */
@Composable
private fun Heading(view: MovesView) {
    val colors = LocalQuizColors.current
    val bar = when (view.tone) {
        Tone.GOOD -> colors.good
        Tone.BAD -> colors.bad
        Tone.NEUTRAL -> colors.accent
    }
    val shown = view.latest ?: view.asked
    Group(Modifier.fillMaxWidth(), pad = 8.dp) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.height(84.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                shown?.let { PieceGlyph(it.piece, 58.sp) }
                Label(shown?.square?.toString() ?: "", 72.sp, weight = FontWeight.SemiBold)
                if (view.asked != null && view.latest == null && (view.found.isNotEmpty() || view.done)) {
                    Label("${view.found.size}/${view.targets}", 34.sp, colors.dim)
                }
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
 * A board with coordinates: the pieces on it (while asking the piece asked), found squares green, wrong ones red, missed ones
 * framed; the piece asked framed once the question is done.
 */
@Composable
private fun Board(view: MovesView, tap: (Square) -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalQuizColors.current
    val onMark = if (colors.light) Color.White else Color.Black
    val pieces = if (!view.done && view.asked != null) listOfNotNull(view.asked) else view.pieces
    Column(modifier.aspectRatio(1f)) {
        for (rank in 7 downTo 0) {
            Row(Modifier.fillMaxWidth().weight(1f)) {
                Box(Modifier.weight(0.5f).fillMaxSize(), contentAlignment = Alignment.Center) {
                    Label("${rank + 1}", 14.sp, colors.dim)
                }
                for (file in 0..7) {
                    val square = Square(file, rank)
                    val found = square in view.found
                    val wrong = square in view.wrong
                    val missed = square in view.missed
                    val piece = pieces.firstOrNull { it.square == square }
                    val fill = when {
                        found -> colors.good
                        wrong -> colors.bad
                        square.color == SquareColor.WHITE -> colors.line
                        else -> colors.card
                    }
                    val frame = when {
                        missed -> Modifier.border(3.dp, colors.accent)
                        view.done && piece != null && piece == view.asked -> Modifier.border(3.dp, colors.text)
                        else -> Modifier
                    }
                    Box(
                        Modifier.weight(1f).fillMaxSize().background(fill).then(frame)
                            .clickable(role = Role.Button) { tap(square) },
                        contentAlignment = Alignment.Center,
                    ) {
                        when {
                            piece != null -> PieceGlyph(piece.piece, Modifier.fillMaxSize())
                            found || wrong -> Label("$square", 15.sp, onMark, weight = FontWeight.SemiBold)
                            missed -> Label("$square", 15.sp, colors.accent, weight = FontWeight.SemiBold)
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
