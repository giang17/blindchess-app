package org.lcarsng.blindchess.app

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.lcarsng.blindchess.shared.Label
import org.lcarsng.blindchess.shared.LocalQuizColors
import org.lcarsng.blindchess.shared.Phase

/**
 * True while the spoken text of a quiz screen lies on the veil: while anything is said (question,
 * feedback, result), not while listening (user 04.12.2026, all quizzes on the watch).
 */
fun veiled(phase: Phase): Boolean = phase != Phase.LISTENING

/**
 * Where the buttons of the quiz screens sit, as bias from the middle: the same in every quiz, high
 * enough not to cling to the ring now that the line under the square is gone (user 04.12.2026:
 * variant A of 2026-12-04_uhr-knoepfe-schrift-varianten.png; rejected: B and C, higher, with the
 * middle lifted and the text at 18 and 19 sp).
 */
internal const val BUTTONS_BIAS = 0.52f

/**
 * How much the middle of a quiz screen shows under the veil, for `Modifier.alpha`: it fades out as
 * the veil fades in and back as it goes, so that it never shows through the text.
 */
@Composable
fun underVeil(veiled: Boolean): Float = animateFloatAsState(if (veiled) 0f else 1f, label = "underVeil").value

/**
 * The spoken text over a board on a screen [d] wide: white in the middle of the round screen, where
 * its lines are longest, on a dark veil as large as the circle inside the ring (black, 30 %
 * transparent), so that the board still shows through. [shown] false fades it out, so that the
 * board can be seen once the text is said (the time to memorize a piece, the board of a finished
 * question).
 *
 * User 03.12.2026: before, a long text ran from a narrow line below the board into it and was lost
 * on a red square; a framed box in the middle (variant C of 2026-12-03_uhr-text-ueber-brett-varianten.png
 * in the documentation repository) was replaced the same evening by this simpler veil, first 60 %,
 * then 30 % transparent. The text 17 sp since 04.12.2026 (15 before).
 */
@Composable
fun BoxScope.BoardCaption(caption: String?, d: Dp, shown: Boolean = true) {
    AnimatedVisibility(
        visible = shown && !caption.isNullOrBlank(),
        modifier = Modifier.matchParentSize(),
        enter = fadeIn(),
        exit = fadeOut(),
    ) {
        // Inside the ring (2 dp padding + 7 dp stroke), so the ring keeps its colour.
        Box(
            Modifier.fillMaxSize().padding(9.dp).background(Color.Black.copy(alpha = 0.7f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Label(caption ?: "", 17.sp, LocalQuizColors.current.text, modifier = Modifier.width(d * 0.8f))
        }
    }
}
