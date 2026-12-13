package org.lcarsng.blindchess.shared

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.lcarsng.blindchess.core.quiz.QuizKind
import org.lcarsng.blindchess.core.Piece
import org.lcarsng.blindchess.core.PieceColor
import org.lcarsng.blindchess.core.PieceKind

/**
 * The symbol of a quiz: a white and a black square, a knight, a bishop, a queen for the memory
 * quiz, a rook for the moves quiz.
 * The pieces are the drawings of [PieceGlyph] in one colour, as a silhouette.
 */
@Composable
fun QuizSymbol(kind: QuizKind, size: Dp, color: Color) {
    when (kind) {
        QuizKind.POSITION -> Canvas(Modifier.size(size)) {
            val half = this.size.width / 2
            drawRect(color, Offset(0f, 0f), Size(half, half))
            drawRect(color, Offset(half, half), Size(half, half))
            drawRect(color, Offset(0f, 0f), this.size, style = Stroke((size.value / 18f).coerceIn(1.5f, 3f).dp.toPx()))
        }
        QuizKind.KNIGHT -> Silhouette(PieceKind.KNIGHT, size, color)
        QuizKind.BISHOP -> Silhouette(PieceKind.BISHOP, size, color)
        QuizKind.MEMORY -> Silhouette(PieceKind.QUEEN, size, color)
        QuizKind.MOVES -> Silhouette(PieceKind.ROOK, size, color)
    }
}

@Composable
private fun Silhouette(kind: PieceKind, size: Dp, color: Color) = Image(
    painterResource(Piece(PieceColor.WHITE, kind).drawable()), null,
    Modifier.size(size * 1.2f), colorFilter = ColorFilter.tint(color),
)
