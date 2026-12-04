package org.lcarsng.blindchess.phone.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import org.lcarsng.blindchess.shared.BoxShape
import org.lcarsng.blindchess.shared.Label
import org.lcarsng.blindchess.shared.LocalQuizColors
import org.lcarsng.blindchess.shared.Pill
import org.lcarsng.blindchess.shared.R
import org.lcarsng.blindchess.shared.withTap

/**
 * A paused game stays on its own screen: the middle (ring or board) becomes a large "resume",
 * "selection" on top right leads back to the start page, the buttons are dimmed (user
 * 02.12.2026: variant A of the matrix 2026-12-02_handy-pause-varianten.png in the documentation
 * repository).
 */
class Paused(
    val points: Int,
    val resume: () -> Unit = {},
    val leave: () -> Unit = {},
)

/** Share of light left on the buttons of a paused game. */
internal const val DIMMED = 0.25f

/** A filled area, as large as the ring or the board, that resumes the game. */
@Composable
internal fun ResumeArea(paused: Paused, modifier: Modifier) {
    val colors = LocalQuizColors.current
    Box(
        modifier.clip(BoxShape).background(colors.accent).clickable(role = Role.Button, onClick = withTap(paused.resume)),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Label(stringResource(R.string.resume).uppercase(), 96.sp, colors.onAccent, weight = FontWeight.SemiBold)
            Label(stringResource(R.string.paused_at, paused.points).uppercase(), 22.sp, colors.onAccent.copy(alpha = 0.75f))
        }
    }
}

/** Back to the selection, where the pause button was. */
@Composable
internal fun LeavePill(paused: Paused) = Pill(stringResource(R.string.to_selection).uppercase(), onClick = paused.leave)
