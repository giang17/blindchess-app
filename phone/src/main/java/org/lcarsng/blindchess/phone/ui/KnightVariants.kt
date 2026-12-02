package org.lcarsng.blindchess.phone.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.lcarsng.blindchess.shared.BoxShape
import org.lcarsng.blindchess.shared.Group
import org.lcarsng.blindchess.shared.Label
import org.lcarsng.blindchess.shared.LocalQuizColors
import org.lcarsng.blindchess.shared.Pill
import org.lcarsng.blindchess.shared.R
import org.lcarsng.blindchess.shared.WidePill

// Knight quiz screen on the phone (phase 5): user 02.12.2026 variant B of the matrix
// 2026-12-02_handy-springer-varianten.png in the documentation repository -- a board to tap
// without the knight on it (the square is spoken and written), found squares green, wrong ones
// red. Demo with made-up content until the real screen: --es demo knight-b, "-wrong" for the
// feedback to a wrong square.

/** Made-up state of one knight position. */
private class KnightDemo(val wrong: Boolean) {
    val knight = "e4"
    val targets = listOf("c3", "c5", "d2", "d6", "f2", "f6", "g3", "g5")
    val found = setOf("c3", "d6", "f2")
    val wrongSquares = if (wrong) setOf("b1") else emptySet()
    val round = "2/3"
    val points = if (wrong) "42" else "45"
    val mistakes = if (wrong) "2/3" else "1/3"
    val listenLeft = if (wrong) 1f else 0.62f
    val message = if (wrong) "Falsch · b1" else "Richtig · 3 von 8"
}

@Composable
fun KnightDemoScreen(variant: String) {
    val demo = KnightDemo(variant.endsWith("-wrong"))
    KnightB(demo)
}

@Composable
private fun KnightPage(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().background(LocalQuizColors.current.outer).safeDrawingPadding().padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
            Label(stringResource(R.string.quiz_knight).uppercase(), 24.sp, LocalQuizColors.current.accent)
            Box(Modifier.weight(1f))
            Pill(stringResource(R.string.pause).uppercase()) {}
        }
        content()
    }
}

@Composable
private fun Figures(demo: KnightDemo) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Figure(stringResource(R.string.round), demo.round, Modifier.weight(1f))
        Figure(stringResource(R.string.points), demo.points, Modifier.weight(1f))
        Figure(stringResource(R.string.mistakes), demo.mistakes, Modifier.weight(1f))
    }
}

@Composable
private fun Figure(label: String, value: String, modifier: Modifier) {
    Group(modifier, pad = 8.dp) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Label(label.uppercase(), 15.sp, LocalQuizColors.current.dim)
            Label(value, 34.sp)
        }
    }
}

@Composable
private fun Knight(size: TextUnit, color: Color) =
    BasicText("♞", style = TextStyle(fontSize = size, color = color, lineHeight = size))

/** "Springer e4" with the message under it; the listening time as a bar. */
@Composable
private fun Heading(demo: KnightDemo, square: TextUnit = 64.sp) {
    val colors = LocalQuizColors.current
    val tone = if (demo.wrong) colors.bad else colors.good
    Group(Modifier.fillMaxWidth(), pad = 8.dp) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Knight(square * 0.8f, colors.accent)
                Label(demo.knight, square, weight = FontWeight.SemiBold)
            }
            Label(demo.message.uppercase(), 22.sp, tone)
            Canvas(Modifier.fillMaxWidth().height(8.dp).padding(top = 4.dp)) {
                drawLine(colors.line, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), size.height, StrokeCap.Round)
                drawLine(
                    if (demo.wrong) colors.bad else colors.accent, Offset(0f, size.height / 2),
                    Offset(size.width * demo.listenLeft, size.height / 2), size.height, StrokeCap.Round,
                )
            }
        }
    }
}

@Composable
private fun Buttons() {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        WidePill(stringResource(R.string.repeat).uppercase(), Modifier.weight(1f), height = 60.dp, size = 26.sp) {}
        WidePill(stringResource(R.string.skip).uppercase(), Modifier.weight(1f), height = 60.dp, size = 26.sp) {}
    }
}

/**
 * A board with coordinates; found squares filled, wrong ones in red, the knight shown only when
 * [showKnight]. A tap on a square answers it.
 */
@Composable
private fun Board(demo: KnightDemo, showKnight: Boolean, modifier: Modifier = Modifier) {
    val colors = LocalQuizColors.current
    Column(modifier.aspectRatio(1f)) {
        for (rank in 8 downTo 1) {
            Row(Modifier.fillMaxWidth().weight(1f)) {
                Box(Modifier.weight(0.5f).fillMaxSize(), contentAlignment = Alignment.Center) {
                    Label("$rank", 14.sp, colors.dim)
                }
                for (file in 'a'..'h') {
                    val square = "$file$rank"
                    val dark = (file - 'a' + rank) % 2 == 1
                    val fill = when {
                        square in demo.found -> colors.good
                        square in demo.wrongSquares -> colors.bad
                        dark -> colors.line
                        else -> colors.card
                    }
                    Box(
                        Modifier.weight(1f).fillMaxSize().background(fill).clickable(role = Role.Button) {},
                        contentAlignment = Alignment.Center,
                    ) {
                        when {
                            showKnight && square == demo.knight -> Knight(30.sp, colors.accent)
                            square in demo.found || square in demo.wrongSquares ->
                                Label(square, 15.sp, if (colors.light) Color.White else Color.Black, weight = FontWeight.SemiBold)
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

// --- B: the board without the knight: the square only spoken and written, found ones marked ----

@Composable
private fun KnightB(demo: KnightDemo) = KnightPage {
    Figures(demo)
    Heading(demo, square = 72.sp)
    Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
        Board(demo, showKnight = false, Modifier.fillMaxWidth())
    }
    Buttons()
}
