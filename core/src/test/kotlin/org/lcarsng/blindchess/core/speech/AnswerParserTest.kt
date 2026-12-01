package org.lcarsng.blindchess.core.speech

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AnswerParserTest {

    private val de = AnswerParser(Vocabulary.GERMAN)
    private val en = AnswerParser(Vocabulary.ENGLISH)

    @Test
    fun germanVariants() {
        for (text in listOf("weiß", "Weiß.", "WEISS", "weiss", "Weiß!", "weiß bitte", "ich sage weiß", "weißes Feld")) {
            assertEquals(text, Command.WHITE, de.parse(text))
        }
        for (text in listOf("schwarz", "Schwarz!", "schwarz bitte", "  SCHWARZ  ", "schwarzes")) {
            assertEquals(text, Command.BLACK, de.parse(text))
        }
        for (text in listOf("wiederholen", "Wiederholen bitte", "nochmal", "noch mal")) {
            assertEquals(text, Command.REPEAT, de.parse(text))
        }
        for (text in listOf("überspringen", "Ueberspringen", "Überspring", "weiter")) {
            assertEquals(text, Command.SKIP, de.parse(text))
        }
    }

    @Test
    fun englishVariants() {
        assertEquals(Command.WHITE, en.parse("White."))
        assertEquals(Command.BLACK, en.parse("black please"))
        assertEquals(Command.REPEAT, en.parse("repeat"))
        assertEquals(Command.REPEAT, en.parse("again"))
        assertEquals(Command.SKIP, en.parse("Skip!"))
    }

    @Test
    fun wholeWordsOnly() {
        for (text in listOf("Preis", "weißt du", "Schwarzwald", "", "  ", "e4", "noch")) {
            assertNull(text, de.parse(text))
        }
        assertNull(en.parse("whiteboard"))
    }

    @Test
    fun languagesAreSeparate() {
        assertNull(de.parse("white"))
        assertNull(en.parse("weiß"))
    }

    @Test
    fun twoCommandsInOneCandidateAreAmbiguous() {
        assertNull(de.parse("weiß oder schwarz"))
        assertNull(de.parse("schwarz, nein, wiederholen"))
    }

    @Test
    fun allCandidatesAreChecked() {
        // Measured 01.12.2026 (online recognizer): "Preis" 1.0 before "weiß" 0.78.
        assertEquals(Command.WHITE, de.parse(listOf("Preis", "weiß")))
        assertEquals(Command.BLACK, de.parse(listOf("weiß oder schwarz", "schwarz")))
        assertNull(de.parse(listOf("Preis", "Reis", "heiß")))
        assertNull(de.parse(emptyList<String>()))
    }

    @Test
    fun recognizerOrderWins() {
        assertEquals(Command.WHITE, de.parse(listOf("weiss", "schwarz")))
        assertEquals(Command.BLACK, de.parse(listOf("schwarz", "weiss")))
    }

    @Test
    fun vocabularyListsCanonicalWordsFirst() {
        assertEquals(listOf("weiß", "schwarz", "wiederholen", "überspringen"), Vocabulary.GERMAN.allPhrases.take(4))
        assertTrue("noch mal" in Vocabulary.GERMAN.allPhrases)
        assertEquals(Language.ENGLISH, Vocabulary.of(Language.ENGLISH).language)
    }
}
