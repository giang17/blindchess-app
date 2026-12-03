package org.lcarsng.blindchess.core

import org.junit.Assert.assertEquals
import org.junit.Test

class MovesTest {

    private fun sq(name: String) = Square.parse(name)!!

    private fun white(kind: PieceKind, at: String) = PlacedPiece(Piece(PieceColor.WHITE, kind), sq(at))

    private fun black(kind: PieceKind, at: String) = PlacedPiece(Piece(PieceColor.BLACK, kind), sq(at))

    private fun names(squares: List<Square>) = squares.joinToString(" ")

    @Test
    fun aRookOnAnEmptyBoardReachesItsFileAndRank() {
        assertEquals(14, white(PieceKind.ROOK, "a1").targets(emptyList()).size)
    }

    @Test
    fun aQueenInTheMiddleReaches27Squares() {
        assertEquals(27, white(PieceKind.QUEEN, "d4").targets(emptyList()).size)
    }

    @Test
    fun ownPiecesBlockAndEnemyPiecesCanBeCapturedButBlockToo() {
        val bishop = white(PieceKind.BISHOP, "c1")
        val board = listOf(bishop, white(PieceKind.PAWN, "d2"), black(PieceKind.KNIGHT, "a3"))
        // board order: a1, a2, ..., h8
        assertEquals("a3 b2", names(bishop.targets(board)))
    }

    @Test
    fun theTargetsAreInBoardOrder() {
        assertEquals("a3 b2 d2 e3 f4 g5 h6", names(white(PieceKind.BISHOP, "c1").targets(emptyList())))
    }

    @Test
    fun aKnightJumpsOverPiecesButNotOntoItsOwn() {
        val knight = white(PieceKind.KNIGHT, "b1")
        val board = listOf(knight, white(PieceKind.PAWN, "b2"), white(PieceKind.PAWN, "d2"), black(PieceKind.ROOK, "c3"))
        assertEquals("a3 c3", names(knight.targets(board)))
    }

    @Test
    fun aKingStepsOneSquare() {
        assertEquals("d1 d2 e2 f1 f2", names(white(PieceKind.KING, "e1").targets(emptyList())))
    }

    @Test
    fun aPawnMovesTwoFromItsStartingRankAndCapturesDiagonally() {
        assertEquals("e3 e4", names(white(PieceKind.PAWN, "e2").targets(emptyList())))
        assertEquals("d5 d6", names(black(PieceKind.PAWN, "d7").targets(emptyList())))
        assertEquals("e4", names(white(PieceKind.PAWN, "e3").targets(emptyList())))
    }

    @Test
    fun aBlockedPawnCannotMoveAheadButStillCaptures() {
        val pawn = white(PieceKind.PAWN, "e2")
        assertEquals("", names(pawn.targets(listOf(black(PieceKind.KNIGHT, "e3")))))
        assertEquals("e3", names(pawn.targets(listOf(white(PieceKind.KNIGHT, "e4")))))
        assertEquals(
            "d3 e3 e4",
            names(pawn.targets(listOf(black(PieceKind.KNIGHT, "d3"), white(PieceKind.KNIGHT, "f3")))),
        )
    }

    @Test
    fun aBlackPawnCapturesDownTheBoard() {
        val pawn = black(PieceKind.PAWN, "e5")
        assertEquals("d4 e4", names(pawn.targets(listOf(white(PieceKind.BISHOP, "d4"), white(PieceKind.BISHOP, "f6")))))
    }

    @Test
    fun thePieceItselfInTheListIsIgnored() {
        val rook = white(PieceKind.ROOK, "a1")
        assertEquals(rook.targets(emptyList()), rook.targets(listOf(rook)))
    }
}
