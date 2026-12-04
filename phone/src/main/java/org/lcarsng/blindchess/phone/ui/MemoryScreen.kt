package org.lcarsng.blindchess.phone.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import org.lcarsng.blindchess.shared.MemoryActions
import org.lcarsng.blindchess.shared.MemoryView
import org.lcarsng.blindchess.shared.PieceGlyph
import org.lcarsng.blindchess.shared.R
import org.lcarsng.blindchess.shared.Tone
import org.lcarsng.blindchess.shared.WidePill

// The memory quiz on the phone (phase 6, user 03.12.2026: the board with the pieces while they
// are shown): like the knight quiz, a board to tap, the pieces on it while the round is shown,
// empty while asking, the piece asked on its square in the feedback.

@Composable
fun MemoryScreen(view: MemoryView, actions: MemoryActions = MemoryActions(), paused: Paused? = null) = Screen(
    across = { side ->
        PausableBoard(view, actions, paused, Modifier.size(side))
        Side {
            TopBar(stringResource(R.string.quiz_memory)) { TopRight(paused, actions.pause) }
            Counts(view.round, view.rounds, view.points, view.mistakes, view.maxMistakes)
            Heading(view)
            Spacer(Modifier.weight(1f))
            Bottom(paused) { Buttons(actions) }
        }
    },
) {
    TopBar(stringResource(R.string.quiz_memory)) { TopRight(paused, actions.pause) }
    Counts(view.round, view.rounds, view.points, view.mistakes, view.maxMistakes)
    Heading(view)
    Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
        PausableBoard(view, actions, paused, Modifier.fillMaxWidth())
    }
    Bottom(paused) { Buttons(actions) }
}

/** The board; a large "resume" in its place while paused. */
@Composable
private fun PausableBoard(view: MemoryView, actions: MemoryActions, paused: Paused?, modifier: Modifier) {
    if (paused != null) ResumeArea(paused, modifier.aspectRatio(1f)) else Board(view, actions.tap, modifier)
}

@Composable
private fun Buttons(actions: MemoryActions) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        WidePill(stringResource(R.string.repeat).uppercase(), Modifier.weight(1f), height = 60.dp, size = 26.sp, onClick = actions.repeat)
        WidePill(stringResource(R.string.skip).uppercase(), Modifier.weight(1f), height = 60.dp, size = 26.sp, onClick = actions.skip)
    }
}

/**
 * While shown, the piece just announced "♞ e4"; while asking, the piece asked "♞ ?"; the message
 * under it, the time to memorize or to answer as a bar.
 */
@Composable
private fun Heading(view: MemoryView) {
    val colors = LocalQuizColors.current
    val bar = when (view.tone) {
        Tone.GOOD -> colors.good
        Tone.BAD -> colors.bad
        Tone.NEUTRAL -> colors.accent
    }
    val piece = view.latest?.piece ?: view.asked
    val text = view.latest?.square?.toString() ?: view.answer?.toString() ?: if (view.asked != null) "?" else ""
    Group(Modifier.fillMaxWidth(), pad = 8.dp) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.height(84.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                piece?.let { PieceGlyph(it, 58.sp) }
                Label(text, 72.sp, weight = FontWeight.SemiBold)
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

/** A board with coordinates and the pieces on it; the answer green, a wrong square red. */
@Composable
private fun Board(view: MemoryView, tap: (Square) -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalQuizColors.current
    Column(modifier.aspectRatio(1f)) {
        for (rank in 7 downTo 0) {
            Row(Modifier.fillMaxWidth().weight(1f)) {
                Box(Modifier.weight(0.5f).fillMaxSize(), contentAlignment = Alignment.Center) {
                    Label("${rank + 1}", 14.sp, colors.dim)
                }
                for (file in 0..7) {
                    val square = Square(file, rank)
                    val fill = when (square) {
                        view.wrong -> colors.bad
                        view.answer -> if (view.tone == Tone.GOOD) colors.good else colors.accent
                        else -> if (square.color == SquareColor.WHITE) colors.line else colors.card
                    }
                    Box(
                        Modifier.weight(1f).fillMaxSize().background(fill).clickable(role = Role.Button) { tap(square) },
                        contentAlignment = Alignment.Center,
                    ) {
                        // The drawing as large as the square (user 03.12.2026: variant A of the matrix
                        // 2026-12-03_handy-figuren-groesse-varianten.png in the documentation repository;
                        // rejected: 34 sp, and 1.1 or 1.2 times the square).
                        view.pieces.firstOrNull { it.square == square }?.let { PieceGlyph(it.piece, Modifier.fillMaxSize()) }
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
