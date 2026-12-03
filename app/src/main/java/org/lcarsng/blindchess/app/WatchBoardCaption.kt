package org.lcarsng.blindchess.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.lcarsng.blindchess.shared.Label
import org.lcarsng.blindchess.shared.LocalQuizColors
import org.lcarsng.blindchess.shared.Tone
import org.lcarsng.blindchess.shared.toneColor

/**
 * The spoken text over a board on a screen [d] wide: in the middle of the round screen, where its
 * lines are longest, in white on an almost solid box framed in the colour of the verdict, so that
 * it stays readable over red and green squares. Below the board a long text ran into it and was
 * lost on a red square (user 03.12.2026: variant C of the matrix
 * 2026-12-03_uhr-text-ueber-brett-varianten.png in the documentation repository; rejected: A and B,
 * the text in the colour of the verdict on a 70 % or 45 % dark box).
 */
@Composable
fun BoxScope.BoardCaption(caption: String?, tone: Tone, d: Dp) {
    if (caption.isNullOrBlank()) return
    val colors = LocalQuizColors.current
    val frame = if (tone == Tone.NEUTRAL) colors.accent else toneColor(tone)
    val shape = RoundedCornerShape(10.dp)
    Box(
        Modifier.align(BiasAlignment(0f, 0.02f)).width(d * 0.84f)
            .background(Color.Black.copy(alpha = 0.88f), shape).border(1.5.dp, frame, shape)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Label(caption, 15.sp, colors.text)
    }
}
