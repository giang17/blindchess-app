package org.lcarsng.blindchess.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SquareTest {

    private fun color(name: String) = Square.parse(name)!!.color

    @Test
    fun cornersAndCentre() {
        assertEquals(SquareColor.BLACK, color("a1"))
        assertEquals(SquareColor.WHITE, color("h1"))
        assertEquals(SquareColor.WHITE, color("a8"))
        assertEquals(SquareColor.BLACK, color("h8"))
        assertEquals(SquareColor.WHITE, color("e4"))
        assertEquals(SquareColor.BLACK, color("d4"))
        assertEquals(SquareColor.WHITE, color("d5"))
        assertEquals(SquareColor.BLACK, color("e5"))
    }

    @Test
    fun halfOfTheBoardIsWhite() {
        assertEquals(64, Square.all.size)
        assertEquals(32, Square.all.count { it.color == SquareColor.WHITE })
    }

    @Test
    fun parseAndPrintRoundTrip() {
        Square.all.forEach { assertEquals(it, Square.parse(it.toString())) }
        assertEquals(Square(4, 3), Square.parse(" E4 "))
    }

    @Test
    fun parseRejectsNonSquares() {
        listOf("", "e", "e9", "i4", "e0", "e44", "4e").forEach { assertNull(it, Square.parse(it)) }
    }
}
