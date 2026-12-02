package org.lcarsng.blindchess.core.speech

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

class ListenerByLanguageTest {

    private class Named(val name: String) : Listener {
        val prepared = mutableListOf<Language>()
        override suspend fun listen(vocabulary: Vocabulary, timeout: Duration): Heard =
            Heard.Speech(listOf(Candidate(name)), null)

        override suspend fun prepare(language: Language) {
            prepared += language
        }
    }

    @Test
    fun picksByLanguage() = runTest {
        val default = Named("default")
        val german = Named("german")
        val listener = ListenerByLanguage(default, mapOf(Language.GERMAN to german))

        assertEquals("german", (listener.listen(Vocabulary.GERMAN, 8.seconds) as Heard.Speech).candidates.single().text)
        assertEquals("default", (listener.listen(Vocabulary.ENGLISH, 8.seconds) as Heard.Speech).candidates.single().text)

        listener.prepare(Language.GERMAN)
        listener.prepare(Language.ENGLISH)
        assertEquals(listOf(Language.GERMAN), german.prepared)
        assertEquals(listOf(Language.ENGLISH), default.prepared)
    }
}
