package org.lcarsng.blindchess.shared

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.lcarsng.blindchess.core.quiz.QuizKind
import org.lcarsng.blindchess.core.PieceKind

/**
 * The symbol of a quiz: a white and a black square, a knight, or a queen for the memory quiz.
 * The pieces come from [ChessPieces]: the system font of the watch draws them as mere lines.
 */
@Composable
fun QuizSymbol(kind: QuizKind, size: Dp, color: Color) {
    val glyph = (size.value * 0.95f).sp
    when (kind) {
        QuizKind.POSITION -> Canvas(Modifier.size(size)) {
            val half = this.size.width / 2
            drawRect(color, Offset(0f, 0f), Size(half, half))
            drawRect(color, Offset(half, half), Size(half, half))
            drawRect(color, Offset(0f, 0f), this.size, style = Stroke((size.value / 18f).coerceIn(1.5f, 3f).dp.toPx()))
        }
        QuizKind.KNIGHT -> BasicText(PieceKind.KNIGHT.solid(), style = TextStyle(fontFamily = ChessPieces, fontSize = glyph, color = color, lineHeight = glyph))
        QuizKind.MEMORY -> BasicText(PieceKind.QUEEN.solid(), style = TextStyle(fontFamily = ChessPieces, fontSize = glyph, color = color, lineHeight = glyph))
    }
}
