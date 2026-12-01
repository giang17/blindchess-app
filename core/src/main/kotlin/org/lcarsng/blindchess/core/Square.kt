package org.lcarsng.blindchess.core

/** Colour of a square on the board, as the player names it in the position quiz. */
enum class SquareColor { WHITE, BLACK }

/**
 * A square of the chess board.
 *
 * @property file 0..7 for the files a..h
 * @property rank 0..7 for the ranks 1..8
 */
data class Square(val file: Int, val rank: Int) {
    init {
        require(file in 0..7 && rank in 0..7) { "square out of board: file=$file rank=$rank" }
    }

    /** a1 is black; neighbours alternate. */
    val color: SquareColor
        get() = if ((file + rank) % 2 == 1) SquareColor.WHITE else SquareColor.BLACK

    /** Algebraic name, e.g. "e4". */
    override fun toString(): String = "${'a' + file}${rank + 1}"

    companion object {
        /** All 64 squares, a1, a2, ..., h8. */
        val all: List<Square> = (0..7).flatMap { f -> (0..7).map { r -> Square(f, r) } }

        /** Parses "e4" (case-insensitive, surrounding blanks ignored); null if it is no square. */
        fun parse(text: String): Square? {
            val t = text.trim().lowercase()
            if (t.length != 2) return null
            val file = t[0] - 'a'
            val rank = t[1] - '1'
            return if (file in 0..7 && rank in 0..7) Square(file, rank) else null
        }
    }
}
