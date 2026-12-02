package org.lcarsng.blindchess.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.lcarsng.blindchess.shared.Label
import org.lcarsng.blindchess.shared.LocalQuizColors
import org.lcarsng.blindchess.shared.Pill
import org.lcarsng.blindchess.shared.R

// Watch start with a choice of quiz (phase 5): user 02.12.2026 variant A of the matrix
// 2026-12-02_uhr-auswahl-varianten.png in the documentation repository -- one large button per
// quiz, highscore inside. Demo with made-up content until the real page: --es demo select-a,
// with "-paused" a paused game of square colour.

private class WatchEntry(val name: String, val highscore: Int, val note: String, val resumable: Boolean)

@Composable
private fun watchEntries(paused: Boolean) = listOf(
    WatchEntry(
        stringResource(R.string.quiz_square_colour), 105,
        if (paused) stringResource(R.string.paused_at, 25) else stringResource(R.string.finished_with, 95), paused,
    ),
    WatchEntry(stringResource(R.string.quiz_knight), 0, stringResource(R.string.not_played), false),
)

@Composable
fun WatchSelectDemo(variant: String) {
    val list = watchEntries(variant.endsWith("-paused"))
    WatchSelectA(list)
}

@Composable
private fun SettingsPill(width: androidx.compose.ui.unit.Dp) =
    Pill(stringResource(R.string.settings).uppercase(), Modifier.width(width), height = 30.dp, size = 12.sp) {}

// --- A: two large buttons of the same size, one per quiz, highscore inside ----------------------

@Composable
private fun WatchSelectA(list: List<WatchEntry>) = BoxWithConstraints(
    Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center,
) {
    val d = maxWidth
    val colors = LocalQuizColors.current
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        list.forEach { entry ->
            Box(
                Modifier.width(d * 0.8f).height(d * 0.27f).clip(RoundedCornerShape(50)).background(colors.accent)
                    .clickable(role = Role.Button) {},
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Label(entry.name.uppercase(), 26.sp, colors.onAccent, weight = FontWeight.SemiBold)
                    Label(
                        if (entry.resumable) stringResource(R.string.resume).uppercase() + " · " + entry.note.uppercase()
                        else "${stringResource(R.string.highscore).uppercase()} ${entry.highscore}",
                        11.sp, colors.onAccent.copy(alpha = 0.75f),
                    )
                }
            }
        }
        SettingsPill(d * 0.4f)
    }
}
