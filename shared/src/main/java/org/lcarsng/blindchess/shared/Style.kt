package org.lcarsng.blindchess.shared

import android.content.Context
import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.lcarsng.blindchess.core.Square
import org.lcarsng.blindchess.core.SquareColor

/** Antonio (SIL Open Font License 1.1, see OFL-Antonio.txt in this module). */
val Antonio = FontFamily(
    Font(R.font.antonio_regular, FontWeight.Normal),
    Font(R.font.antonio_semibold, FontWeight.SemiBold),
)

/**
 * Colours of the apps: card = boxes and buttons, outer = screen around the boxes, line =
 * frames, accent = figures and buttons. Taken from the wallpaper (Material You), light or dark
 * like the system.
 */
data class QuizColors(
    val card: Color,
    val outer: Color,
    val line: Color,
    val accent: Color,
    val text: Color,
    val dim: Color,
    val onAccent: Color,
    val good: Color,
    val bad: Color,
    val light: Boolean,
) {
    companion object {
        /** [dark] null follows the system; a watch reports "light" and needs true. */
        fun of(context: Context, dark: Boolean? = null): QuizColors {
            val night = dark ?: (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
                Configuration.UI_MODE_NIGHT_YES)
            return if (night) dark(context) else light(context)
        }

        private fun dark(context: Context): QuizColors {
            fun system(id: Int) = Color(context.getColor(id))
            return QuizColors(
                card = system(android.R.color.system_accent2_800),
                outer = system(android.R.color.system_accent2_900),
                line = system(android.R.color.system_accent2_700),
                accent = system(android.R.color.system_accent1_200),
                text = Color(0xFFFEFEFE),
                dim = system(android.R.color.system_accent2_300),
                onAccent = Color.Black,
                good = Color(0xFF9BE28F),
                bad = Color(0xFFFF9A8C),
                light = false,
            )
        }

        /** Light: boxes pale on a stronger tint of the wallpaper colour (variant C, 02.12.2026). */
        private fun light(context: Context): QuizColors {
            fun system(id: Int) = Color(context.getColor(id))
            return QuizColors(
                card = system(android.R.color.system_accent2_50),
                outer = system(android.R.color.system_accent2_200),
                line = system(android.R.color.system_accent2_400),
                accent = system(android.R.color.system_accent1_700),
                text = system(android.R.color.system_neutral1_900),
                dim = system(android.R.color.system_accent2_700),
                onAccent = Color.White,
                good = Color(0xFF2E7D32),
                bad = Color(0xFFC62828),
                light = true,
            )
        }
    }
}

/**
 * Fill of an empty [square] on a board: white squares get the paler of [QuizColors.card] and
 * [QuizColors.line], which one depends on light or dark (a1 was drawn light in dark, 04.12.2026).
 */
fun QuizColors.squareFill(square: Square): Color =
    if ((square.color == SquareColor.WHITE) == light) card else line

val LocalQuizColors = staticCompositionLocalOf<QuizColors> { error("no QuizColors") }

val BoxShape = RoundedCornerShape(10.dp)

/** A framed box. */
@Composable
fun Group(
    modifier: Modifier = Modifier,
    fill: Color = LocalQuizColors.current.card,
    pad: Dp = 12.dp,
    align: Alignment = Alignment.Center,
    content: @Composable () -> Unit,
) {
    Box(
        modifier
            .clip(BoxShape)
            .background(fill)
            .border(1.dp, LocalQuizColors.current.line, BoxShape)
            .padding(pad),
        contentAlignment = align,
    ) { content() }
}

/** Text in Antonio; labels are set in capitals by the caller. */
@Composable
fun Label(
    text: String,
    size: TextUnit,
    color: Color = LocalQuizColors.current.text,
    weight: FontWeight = FontWeight.Normal,
    modifier: Modifier = Modifier,
) {
    BasicText(
        text,
        modifier = modifier,
        style = TextStyle(
            fontFamily = Antonio, fontSize = size, fontWeight = weight, color = color,
            textAlign = TextAlign.Center, lineHeight = size * 1.15f,
        ),
    )
}

/**
 * [onClick] with the short tap of the system first, for a button that does not answer
 * (user 04.12.2026). A button that answers a question (white, black, a square) gives none: the
 * vibration for right or wrong follows at once, and a tap before it would make a right answer
 * feel like the double click of a wrong one. The tap follows the setting "touch vibration".
 */
@Composable
fun withTap(onClick: () -> Unit): () -> Unit {
    val haptics = LocalHapticFeedback.current
    return {
        haptics.performHapticFeedback(HapticFeedbackType.VirtualKey)
        onClick()
    }
}

/**
 * A button of the bars: outlined, or filled when [filled]. It taps when pressed ([withTap]),
 * unless it [answers] a question.
 */
@Composable
fun Pill(
    text: String,
    modifier: Modifier = Modifier,
    filled: Boolean = false,
    height: Dp = 44.dp,
    size: TextUnit = 20.sp,
    answers: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val colors = LocalQuizColors.current
    val tapping = withTap(onClick)
    val click = if (answers) onClick else tapping
    Box(
        modifier
            .defaultMinSize(minWidth = 48.dp)
            .height(height)
            .clip(BoxShape)
            .background(if (filled) colors.accent else colors.card)
            .then(if (filled) Modifier else Modifier.border(1.5.dp, colors.accent, BoxShape))
            .clickable(enabled = enabled, role = Role.Button, onClick = click)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Label(text, size, if (filled) colors.onAccent else colors.accent)
    }
}

/** A button as wide as its place. */
@Composable
fun WidePill(
    text: String,
    modifier: Modifier = Modifier,
    filled: Boolean = false,
    height: Dp = 44.dp,
    size: TextUnit = 20.sp,
    answers: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) = Pill(text, modifier.fillMaxWidth(), filled, height, size, answers, enabled, onClick)
