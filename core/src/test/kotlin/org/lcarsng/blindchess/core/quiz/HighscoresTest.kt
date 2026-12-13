package org.lcarsng.blindchess.core.quiz

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class HighscoresTest {

    @Test
    fun `a quiz without a score has 0`() {
        assertEquals(0, Highscores.NONE[QuizKind.POSITION])
        assertEquals(0, Highscores.NONE[QuizKind.KNIGHT])
    }

    @Test
    fun `with keeps only a higher score`() {
        val highscores = Highscores.of(QuizKind.POSITION to 50)
        assertSame(highscores, highscores.with(QuizKind.POSITION, 40))
        assertSame(highscores, highscores.with(QuizKind.POSITION, 50))
        assertEquals(60, highscores.with(QuizKind.POSITION, 60)[QuizKind.POSITION])
    }

    @Test
    fun `each quiz has its own score`() {
        val highscores = Highscores.NONE.with(QuizKind.KNIGHT, 120)
        assertEquals(120, highscores[QuizKind.KNIGHT])
        assertEquals(0, highscores[QuizKind.POSITION])
    }

    @Test
    fun `max takes the higher score of each quiz`() {
        val phone = Highscores.of(QuizKind.POSITION to 80, QuizKind.KNIGHT to 30)
        val watch = Highscores.of(QuizKind.POSITION to 60, QuizKind.KNIGHT to 90)
        assertEquals(Highscores.of(QuizKind.POSITION to 80, QuizKind.KNIGHT to 90), phone.max(watch))
        assertEquals(phone.max(watch), watch.max(phone))
    }

    @Test
    fun `the square colour quiz keeps the field of older versions`() {
        val fields = Highscores.of(QuizKind.POSITION to 80, QuizKind.KNIGHT to 30).toFields()
        assertEquals(mapOf("best" to 80, "best_knight" to 30), fields)
    }

    @Test
    fun `an item of an older version has the square colour score only`() {
        val highscores = Highscores.fromFields(mapOf("best" to 70))
        assertEquals(70, highscores[QuizKind.POSITION])
        assertEquals(0, highscores[QuizKind.KNIGHT])
    }

    @Test
    fun `fields round trip and unknown fields are ignored`() {
        val highscores = Highscores.of(QuizKind.POSITION to 5, QuizKind.KNIGHT to 140, QuizKind.MEMORY to 230)
        assertEquals(mapOf("best" to 5, "best_knight" to 140, "best_memory" to 230), highscores.toFields())
        assertEquals(highscores, Highscores.fromFields(highscores.toFields() + ("best_queen" to 9)))
    }

    @Test
    fun `no score means no field`() {
        assertEquals(mapOf("best_knight" to 10), Highscores.of(QuizKind.KNIGHT to 10).toFields())
        assertEquals(emptyMap<String, Int>(), Highscores.NONE.toFields())
    }

    @Test
    fun `quiz ids are stable`() {
        assertEquals("position", QuizKind.POSITION.id)
        assertEquals("knight", QuizKind.KNIGHT.id)
        assertEquals("bishop", QuizKind.BISHOP.id)
        assertEquals("memory", QuizKind.MEMORY.id)
        assertEquals("moves", QuizKind.MOVES.id)
        assertEquals(QuizKind.KNIGHT, QuizKind.of("knight"))
        assertEquals(QuizKind.BISHOP, QuizKind.of("bishop"))
        assertEquals("best_bishop", Highscores.field(QuizKind.BISHOP))
        assertNull(QuizKind.of("queen"))
        assertNull(QuizKind.of(null))
    }
}
