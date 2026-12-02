package org.lcarsng.blindchess.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.lcarsng.blindchess.shared.Label
import org.lcarsng.blindchess.shared.LocalQuizColors
import org.lcarsng.blindchess.shared.Pill
import org.lcarsng.blindchess.shared.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// Knight quiz screen on the watch (phase 5): user 02.12.2026 variant A of the matrix
// 2026-12-02_uhr-springer-varianten.png in the documentation repository -- like the square
// colour quiz: ring, the knight's square large, the squares found so far as text. Demo with
// made-up content until the real screen: --es demo knight-a, "-wrong" for a wrong square.

private class WatchKnightDemo(val wrong: Boolean) {
    val knight = "e4"
    val targets = listOf("c3", "c5", "d2", "d6", "f2", "f6", "g3", "g5")
    val found = listOf("c3", "d6", "f2")
    val wrongSquares = if (wrong) setOf("b1") else emptySet()
    val status = if (wrong) "R 2/3  ·  42 P  ·  F 2/3" else "R 2/3  ·  45 P  ·  F 1/3"
    val listenLeft = if (wrong) 1f else 0.62f
    val message = if (wrong) "Falsch · b1" else "Richtig · 3 von 8"
}

@Composable
fun WatchKnightDemoScreen(variant: String) {
    val demo = WatchKnightDemo(variant.endsWith("-wrong"))
    WatchKnightA(demo)
}

@Composable
private fun KnightGlyph(size: TextUnit, color: Color) =
    BasicText("♞", style = TextStyle(fontSize = size, color = color, lineHeight = size))

/** The listening time as a ring at the edge, like the square colour quiz. */
@Composable
private fun ListenRing(demo: WatchKnightDemo, width: Dp) {
    val colors = LocalQuizColors.current
    Canvas(Modifier.fillMaxSize().padding(2.dp)) {
        val w = width.toPx()
        val arc = Size(size.width - w, size.height - w)
        drawArc(colors.line, 0f, 360f, false, Offset(w / 2, w / 2), arc, style = Stroke(w))
        drawArc(if (demo.wrong) colors.bad else colors.accent, -90f, 360f * demo.listenLeft, false, Offset(w / 2, w / 2), arc, style = Stroke(w, cap = StrokeCap.Round))
    }
}

@Composable
private fun TwoButtons(d: Dp, modifier: Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Pill(stringResource(R.string.repeat).uppercase(), Modifier.width(d * 0.31f), height = 34.dp, size = 12.sp) {}
        // Short word on the watch; "Überspringen" breaks into two lines (made-up label of the demo).
        Pill("WEITER", Modifier.width(d * 0.31f), height = 34.dp, size = 12.sp) {}
    }
}

// --- A: like the square colour quiz -- ring, the knight's square large, found squares listed ----

@Composable
private fun WatchKnightA(demo: WatchKnightDemo) = BoxWithConstraints(
    Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center,
) {
    val d = maxWidth
    val colors = LocalQuizColors.current
    ListenRing(demo, 7.dp)
    Label(demo.status, 12.sp, colors.dim, modifier = Modifier.align(BiasAlignment(0f, -0.66f)))
    Column(Modifier.align(BiasAlignment(0f, -0.1f)), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            KnightGlyph(40.sp, colors.accent)
            Label(demo.knight, 56.sp, weight = FontWeight.SemiBold)
        }
        Label(demo.message.uppercase(), 13.sp, if (demo.wrong) colors.bad else colors.good)
        Label(demo.found.joinToString("  ").uppercase(), 15.sp, colors.text)
    }
    TwoButtons(d, Modifier.align(BiasAlignment(0f, 0.66f)))
}
