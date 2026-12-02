package org.lcarsng.blindchess.core.speech

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.lcarsng.blindchess.core.Square

class SquareParserTest {

    private val de = SquareParser(Vocabulary.squares(Language.GERMAN))
    private val en = SquareParser(Vocabulary.squares(Language.ENGLISH))

    private fun squares(vararg names: String) = SquareAnswer.Squares(names.map { Square.parse(it)!! })

    @Test
    fun germanForms() {
        for (text in listOf("e5", "E5", "e 5", "E 5", "e fünf", "E-Fünf", "e-5", "E5.", "ich sage e fünf", "e fuenf")) {
            assertEquals(text, squares("e5"), de.parse(text))
        }
        assertEquals(squares("b3"), de.parse("be drei"))
        assertEquals(squares("c2"), de.parse("ce zwei"))
        assertEquals(squares("c2"), de.parse("Zeh zwo"))
        assertEquals(squares("d1"), de.parse("de eins"))
        assertEquals(squares("f6"), de.parse("ef sechs"))
        assertEquals(squares("g7"), de.parse("Ge sieben"))
        assertEquals(squares("h8"), de.parse("ha acht"))
        assertEquals(squares("a4"), de.parse("A vier"))
    }

    @Test
    fun englishForms() {
        assertEquals(squares("e5"), en.parse("e five"))
        assertEquals(squares("b3"), en.parse("bee three"))
        assertEquals(squares("c2"), en.parse("see two"))
        assertEquals(squares("d4"), en.parse("dee for"))
        assertEquals(squares("h8"), en.parse("aitch eight"))
        assertEquals(squares("g1"), en.parse("G1"))
    }

    @Test
    fun severalSquaresInOrderEachOnce() {
        assertEquals(squares("e5", "f6"), de.parse("e5 und f6"))
        assertEquals(squares("e5", "f6", "d3"), de.parse("e fünf, ef sechs und de drei"))
        assertEquals(squares("f6", "e5"), de.parse("f6 e5 f6"))
        assertEquals(squares("c3", "a5"), en.parse("c3 and a five"))
    }

    @Test
    fun commands() {
        assertEquals(SquareAnswer.Said(Command.SKIP), de.parse("weiter"))
        assertEquals(SquareAnswer.Said(Command.SKIP), de.parse("Überspringen bitte"))
        assertEquals(SquareAnswer.Said(Command.REPEAT), de.parse("noch mal"))
        assertEquals(SquareAnswer.Said(Command.SKIP), en.parse("next"))
        assertEquals(SquareAnswer.Said(Command.REPEAT), en.parse("again"))
    }

    @Test
    fun nothingOrAmbiguous() {
        for (text in listOf("", "Preis", "e", "fünf", "e neun", "i5", "e0", "weiß", "schwarz", "fünf e")) {
            assertNull(text, de.parse(text))
        }
        assertNull(de.parse("e5 weiter"))
        assertNull(de.parse("weiter, noch mal"))
        assertNull(en.parse("white"))
    }

    @Test
    fun allCandidatesAreChecked() {
        assertEquals(squares("e5"), de.parse(listOf("Preis", "E5")))
        assertEquals(SquareAnswer.Said(Command.SKIP), de.parse(listOf("e5 weiter", "weiter")))
        assertEquals(squares("b3"), de.parse(listOf("be drei", "d3")))
        assertNull(de.parse(listOf("Preis", "heiß")))
        assertNull(de.parse(emptyList<String>()))
    }

    @Test
    fun spokenFormsAreUnderstood() {
        for (language in Language.entries) {
            val parser = SquareParser(Vocabulary.squares(language))
            val words = SquareWords.of(language)
            for (square in Square.all) {
                for (form in words.spokenForms(square)) {
                    assertEquals(form, SquareAnswer.Squares(listOf(square)), parser.parse(form))
                }
            }
        }
    }

    @Test
    fun germanSpellingNames() {
        assertEquals(squares("e5"), de.parse("Emil fünf"))
        assertEquals(squares("b3"), de.parse("Berta drei"))
        assertEquals(squares("b3"), de.parse("Bertha 3"))
        assertEquals(squares("c2"), de.parse("Cäsar zwo"))
        assertEquals(squares("c2"), de.parse("Caesar zwei"))
        assertEquals(squares("a1"), de.parse("ANTON eins"))
        assertEquals(squares("d7"), de.parse("dora sieben"))
        assertEquals(squares("f4"), de.parse("Friedrich vier"))
        assertEquals(squares("g6"), de.parse("Gustav sechs"))
        assertEquals(squares("h8"), de.parse("Heinrich acht"))
        assertEquals(squares("b3", "e5"), de.parse("Berta drei und e fünf"))
    }

    /** How Google offline wrote the names on the phone (02.12.2026). */
    @Test
    fun germanNamesAsGoogleWritesThem() {
        assertEquals(squares("g3"), de.parse(listOf("Gustaf 3")))
        assertEquals(squares("e5"), de.parse(listOf("E-Mail 5", "E-Mail fünf", "E-Mail")))
        assertEquals(squares("e3"), de.parse(listOf("E-Mail 3", "Emil 3", "email 3")))
        assertEquals(squares("c5"), de.parse(listOf("Caesar 5", "ca 5", "ca fünf")))
        assertEquals(squares("b3"), de.parse(listOf("Berta 3", "Bertha 3", "Bertha drei")))
        assertEquals(squares("f1"), de.parse(listOf("Friedrich 1")))
        // "e mail" alone is no square, and a lone "mail" changes nothing
        assertEquals(null, de.parse("E-Mail"))
        assertEquals(squares("e5"), de.parse("e fünf mail"))
    }

    /** The list measured on the watch (probe `LETTER_SETS["both"]`, 02.12.2026). */
    private val measuredGerman: Set<String> =
        "abcdefgh".toList().zip(listOf("anton", "berta", "cäsar", "dora", "emil", "friedrich", "gustav", "heinrich"))
            .flatMap { (letter, name) -> listOf(letter.toString(), name) }
            .flatMap { file ->
                (listOf("eins", "zwei", "drei", "vier", "fünf", "sechs", "sieben", "acht") + "zwo").map { "$file $it" }
            }
            .toSet()

    @Test
    fun germanGrammarIsTheMeasuredList() {
        val grammar = SquareWords.GERMAN.allSpoken
        assertEquals(144, grammar.size)
        assertEquals(measuredGerman, grammar.toSet())
        // the canonical forms first, in board order
        assertEquals(SquareWords.GERMAN.allSpoken.take(64), Square.all.map { SquareWords.GERMAN.spoken(it) })
        assertEquals("e fünf", SquareWords.GERMAN.spoken(Square.parse("e5")!!))
        assertEquals(listOf("c zwei", "c zwo", "cäsar zwei", "cäsar zwo"), SquareWords.GERMAN.spokenForms(Square.parse("c2")!!))
        // missing in the model or drawing other letters: understood, but not in the grammar
        for (word in listOf("ef", "eff", "beh", "deh", "geh", "hah", "zeh", "be", "ce", "ha")) {
            assertTrue(word, grammar.none { it.split(" ").first() == word })
        }
    }

    @Test
    fun grammarOfTheKnightQuiz() {
        val de = Vocabulary.squares(Language.GERMAN)
        assertEquals("h acht", SquareWords.GERMAN.spoken(Square.parse("h8")!!))
        assertEquals("bee three", SquareWords.ENGLISH.spoken(Square.parse("b3")!!))
        assertEquals(64, SquareWords.ENGLISH.allSpoken.toSet().size)
        assertEquals(listOf("wiederholen", "überspringen", "a eins", "a zwei"), de.allPhrases.take(4))
        assertTrue(SquareWords.GERMAN.allSpoken.all { it in de.allPhrases })
        assertTrue("noch mal" in de.allPhrases)
        assertTrue("weiß" !in de.allPhrases)
        assertEquals(2 + 144 + 3 + 2, de.allPhrases.size)
        assertEquals(Language.ENGLISH, Vocabulary.squares(Language.ENGLISH).language)
    }

    @Test
    fun aVocabularyNeedsPhrases() {
        assertThrows(IllegalArgumentException::class.java) { Vocabulary(Language.GERMAN, emptyMap()) }
        assertThrows(IllegalArgumentException::class.java) {
            Vocabulary(Language.GERMAN, mapOf(Command.SKIP to emptyList()))
        }
    }
}
