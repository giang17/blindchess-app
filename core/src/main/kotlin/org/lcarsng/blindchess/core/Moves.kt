package org.lcarsng.blindchess.core

/**
 * The squares this piece can move to among [others], by the simple rules of the moves quiz
 * (user 03.12.2026, as in the first version of the app): a piece moves to empty squares and
 * captures a piece of the other colour; any piece in its way stops it. No check, pins, castling
 * or en passant. A pawn moves one square ahead, two from its starting rank if both are empty,
 * and captures one square diagonally ahead only.
 *
 * Returns the squares in board order (a1, a2, ..., h8). [others] may contain this piece itself;
 * it is ignored.
 */
fun PlacedPiece.targets(others: Collection<PlacedPiece>): List<Square> {
    val board = others.filter { it.square != square }.associate { it.square to it.piece.color }
    val color = piece.color
    fun at(df: Int, dr: Int): Square? {
        val f = square.file + df
        val r = square.rank + dr
        return if (f in 0..7 && r in 0..7) Square(f, r) else null
    }
    fun enterable(target: Square?) = target != null && board[target] != color
    val reached = mutableSetOf<Square>()
    fun slide(directions: List<Pair<Int, Int>>) {
        for ((df, dr) in directions) {
            var step = 1
            while (true) {
                val target = at(df * step, dr * step) ?: break
                val occupant = board[target]
                if (occupant != color) reached += target
                if (occupant != null) break
                step++
            }
        }
    }
    when (piece.kind) {
        PieceKind.KING -> KING_STEPS.mapNotNull { (df, dr) -> at(df, dr) }.filterTo(reached, ::enterable)
        PieceKind.KNIGHT -> KNIGHT_STEPS.mapNotNull { (df, dr) -> at(df, dr) }.filterTo(reached, ::enterable)
        PieceKind.ROOK -> slide(STRAIGHT)
        PieceKind.BISHOP -> slide(DIAGONAL)
        PieceKind.QUEEN -> slide(STRAIGHT + DIAGONAL)
        PieceKind.PAWN -> {
            val ahead = if (color == PieceColor.WHITE) 1 else -1
            val start = if (color == PieceColor.WHITE) 1 else 6
            val one = at(0, ahead)
            if (one != null && one !in board) {
                reached += one
                val two = at(0, 2 * ahead)
                if (square.rank == start && two != null && two !in board) reached += two
            }
            for (side in listOf(-1, 1)) {
                val capture = at(side, ahead)
                if (capture != null && board[capture]?.let { it != color } == true) reached += capture
            }
        }
    }
    return Square.all.filter { it in reached }
}

private val STRAIGHT = listOf(0 to 1, 0 to -1, 1 to 0, -1 to 0)
private val DIAGONAL = listOf(1 to 1, 1 to -1, -1 to 1, -1 to -1)
private val KING_STEPS = STRAIGHT + DIAGONAL
private val KNIGHT_STEPS = listOf(1 to 2, 2 to 1, 2 to -1, 1 to -2, -1 to -2, -2 to -1, -2 to 1, -1 to 2)
