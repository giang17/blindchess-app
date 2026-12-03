package org.lcarsng.blindchess.core

/** Colour of a chess piece. */
enum class PieceColor { WHITE, BLACK }

/** Kind of a chess piece. */
enum class PieceKind { KING, QUEEN, ROOK, BISHOP, KNIGHT, PAWN }

/** A chess piece: colour and kind, e.g. the white knight. */
data class Piece(val color: PieceColor, val kind: PieceKind) {
    override fun toString(): String = "${color.name.lowercase()} ${kind.name.lowercase()}"

    companion object {
        /** All 12 pieces: the white ones king to pawn, then the black ones. */
        val all: List<Piece> = PieceColor.entries.flatMap { c -> PieceKind.entries.map { Piece(c, it) } }
    }
}

/** A piece on a square. */
data class PlacedPiece(val piece: Piece, val square: Square) {
    override fun toString(): String = "$piece $square"
}
