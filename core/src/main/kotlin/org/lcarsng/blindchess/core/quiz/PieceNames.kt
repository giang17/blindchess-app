package org.lcarsng.blindchess.core.quiz

import org.lcarsng.blindchess.core.Piece
import org.lcarsng.blindchess.core.PieceColor
import org.lcarsng.blindchess.core.PieceKind

/** Names of the pieces in German, for the memory and moves quizzes. */
internal object GermanPieceNames {
    private fun noun(kind: PieceKind) = when (kind) {
        PieceKind.KING -> "König"
        PieceKind.QUEEN -> "Dame"
        PieceKind.ROOK -> "Turm"
        PieceKind.BISHOP -> "Läufer"
        PieceKind.KNIGHT -> "Springer"
        PieceKind.PAWN -> "Bauer"
    }

    /** True for the queen: "die Dame", "sie". */
    fun feminine(piece: Piece) = piece.kind == PieceKind.QUEEN

    private fun colour(piece: Piece) = if (piece.color == PieceColor.WHITE) "weiß" else "schwarz"

    /** "Weißer Springer", "Weiße Dame". */
    fun named(piece: Piece) =
        colour(piece).replaceFirstChar { it.uppercase() } + (if (feminine(piece)) "e " else "er ") + noun(piece.kind)

    /** "der weiße Springer", "die weiße Dame". */
    fun the(piece: Piece) = (if (feminine(piece)) "die " else "der ") + colour(piece) + "e " + noun(piece.kind)

    /** "Er", "Sie". */
    fun pronoun(piece: Piece) = if (feminine(piece)) "Sie" else "Er"
}

/** Names of the pieces in English. */
internal object EnglishPieceNames {
    /** "white knight". */
    fun named(piece: Piece) = (if (piece.color == PieceColor.WHITE) "white " else "black ") + piece.kind.name.lowercase()
}
