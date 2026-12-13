package org.lcarsng.blindchess.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.lcarsng.blindchess.shared.Label
import org.lcarsng.blindchess.shared.LocalQuizColors
import org.lcarsng.blindchess.shared.Pill
import org.lcarsng.blindchess.shared.R
import org.lcarsng.blindchess.shared.withTap

/**
 * A paused game on the watch stays on its screen: a tap on the middle (or back) pauses, the
 * middle becomes a light circle with "resume", "new" and "selection" take the place of the buttons
 * (user 02.12.2026: variant C of the matrix 2026-12-02_uhr-pause-varianten.png in the
 * documentation repository).
 */
class WatchPaused(
    val points: Int,
    val resume: () -> Unit = {},
    val newGame: () -> Unit = {},
    val leave: () -> Unit = {},
)

/** A light circle that resumes the game. */
@Composable
internal fun ResumeCircle(paused: WatchPaused, size: Dp, modifier: Modifier) {
    val colors = LocalQuizColors.current
    Box(
        modifier.size(size).clip(CircleShape).background(colors.accent).clickable(role = Role.Button, onClick = withTap(paused.resume)),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Label(stringResource(R.string.resume).uppercase(), 26.sp, colors.onAccent, weight = FontWeight.SemiBold)
            Label("${stringResource(R.string.pause)} · ${paused.points} ${stringResource(R.string.points_short)}".uppercase(), 11.sp, colors.onAccent.copy(alpha = 0.75f))
        }
    }
}

/** "New" and "selection" in place of the buttons of the game. */
@Composable
internal fun PauseChoices(paused: WatchPaused, d: Dp, modifier: Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Pill(stringResource(R.string.new_game_short).uppercase(), Modifier.width(d * 0.31f), height = 34.dp, size = 13.sp, onClick = paused.newGame)
        Pill(stringResource(R.string.to_selection).uppercase(), Modifier.width(d * 0.31f), height = 34.dp, size = 13.sp, onClick = paused.leave)
    }
}

/** Share of light left on buttons that take no taps, as on the phone. */
internal const val DIMMED = 0.25f
