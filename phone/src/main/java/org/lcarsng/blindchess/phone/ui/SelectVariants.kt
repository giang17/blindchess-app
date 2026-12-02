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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.lcarsng.blindchess.shared.BoxShape
import org.lcarsng.blindchess.shared.Group
import org.lcarsng.blindchess.shared.Label
import org.lcarsng.blindchess.shared.LocalQuizColors
import org.lcarsng.blindchess.shared.Pill
import org.lcarsng.blindchess.shared.R

// Start page with a choice of quiz (phase 5): user 02.12.2026 variant B of the matrix
// 2026-12-02_handy-auswahl-varianten.png in the documentation repository -- the quiz played last
// as the large start, the others as bars below. Demo with made-up content until the real page:
// --es demo select-b, with "-paused" a paused game of square colour.

/** One quiz on the start page, made-up content. */
private class Entry(val name: String, val symbol: Symbol, val highscore: Int, val note: String, val resumable: Boolean)

private enum class Symbol { SQUARES, KNIGHT }

@Composable
private fun entries(paused: Boolean) = listOf(
    Entry(
        stringResource(R.string.quiz_square_colour), Symbol.SQUARES, 105,
        if (paused) stringResource(R.string.paused_at, 25) else stringResource(R.string.finished_with, 95),
        resumable = paused,
    ),
    Entry(stringResource(R.string.quiz_knight), Symbol.KNIGHT, 0, stringResource(R.string.not_played), resumable = false),
)

@Composable
fun SelectDemo(variant: String) {
    val paused = variant.endsWith("-paused")
    val list = entries(paused)
    SelectB(list)
}

@Composable
private fun Page(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().background(LocalQuizColors.current.outer).safeDrawingPadding().padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
            Label(stringResource(R.string.choose_quiz).uppercase(), 24.sp, LocalQuizColors.current.accent)
        }
        Column(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
        SettingsBar()
    }
}

/** The settings as they are today, under the choice. */
@Composable
private fun SettingsBar() {
    Group(Modifier.fillMaxWidth(), pad = 10.dp) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Label(stringResource(R.string.setting_answers).uppercase(), 16.sp, LocalQuizColors.current.dim, modifier = Modifier.padding(end = 20.dp))
            Pill(stringResource(R.string.answers_voice).uppercase(), Modifier.weight(1f), filled = true, height = 40.dp, size = 18.sp) {}
            Pill(stringResource(R.string.answers_buttons).uppercase(), Modifier.weight(1f), height = 40.dp, size = 18.sp) {}
        }
    }
}

/** The symbol of a quiz: a white and a black square, or a knight. */
@Composable
private fun QuizSymbol(symbol: Symbol, size: Dp, color: Color) {
    when (symbol) {
        Symbol.SQUARES -> Canvas(Modifier.size(size)) {
            val half = this.size.width / 2
            drawRect(color, Offset(0f, 0f), Size(half, half))
            drawRect(color, Offset(half, half), Size(half, half))
            drawRect(color, Offset(0f, 0f), this.size, style = androidx.compose.ui.graphics.drawscope.Stroke(3.dp.toPx()))
        }
        Symbol.KNIGHT -> BasicText(
            "♞",
            style = TextStyle(fontSize = (size.value * 0.95f).sp, color = color, lineHeight = (size.value).sp),
        )
    }
}

// --- B: the quiz played last as the large start of today, the others as bars below ----------

@Composable
private fun SelectB(list: List<Entry>) = Page {
    val colors = LocalQuizColors.current
    val first = list.first()
    Box(
        Modifier.fillMaxWidth().weight(1f).clip(BoxShape).background(colors.accent).clickable(role = Role.Button) {},
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Label(first.name.uppercase(), 34.sp, colors.onAccent)
            Label(stringResource(if (first.resumable) R.string.resume else R.string.start).uppercase(), 96.sp, colors.onAccent, weight = FontWeight.SemiBold)
            Label(
                "${stringResource(R.string.highscore).uppercase()} ${first.highscore}  ·  ${first.note.uppercase()}",
                20.sp, colors.onAccent.copy(alpha = 0.75f),
            )
        }
    }
    list.drop(1).forEach { entry -> Bar(entry, 110.dp) }
}

/** A quiz as an outlined bar: symbol, name and last game, highscore on the right. */
@Composable
private fun Bar(entry: Entry, height: Dp, nameSize: TextUnit = 44.sp) {
    val colors = LocalQuizColors.current
    Row(
        Modifier.fillMaxWidth().height(height).clip(BoxShape).background(colors.card)
            .border(1.5.dp, colors.accent, BoxShape).clickable(role = Role.Button) {}.padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        QuizSymbol(entry.symbol, height * 0.5f, colors.accent)
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
            Label(entry.name.uppercase(), nameSize, colors.accent, weight = FontWeight.SemiBold)
            Label(
                (if (entry.resumable) stringResource(R.string.resume) + " · " else "").uppercase() + entry.note.uppercase(),
                18.sp, colors.dim,
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Label(stringResource(R.string.highscore).uppercase(), 14.sp, colors.dim)
            Label("${entry.highscore}", 40.sp, weight = FontWeight.SemiBold)
        }
    }
}
