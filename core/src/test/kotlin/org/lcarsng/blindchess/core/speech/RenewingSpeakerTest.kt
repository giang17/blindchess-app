@file:OptIn(ExperimentalCoroutinesApi::class)

package org.lcarsng.blindchess.core.speech

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RenewingSpeakerTest {

    private class Engine(val broken: Boolean = false, val hangs: Boolean = false) : Speaker, AutoCloseable {
        val spoken = mutableListOf<String>()
        var prepared = 0
        var closed = false

        override suspend fun prepare() {
            prepared++
            if (broken) error("no engine")
        }

        override suspend fun speak(text: String) {
            if (broken) error("engine refused")
            if (hangs) awaitCancellation()
            spoken += text
        }

        override fun close() {
            closed = true
        }
    }

    /** Hands out [engines] one after the other. */
    private class Setup(vararg val engines: Engine) {
        var made = 0
        val speaker = RenewingSpeaker { engines[made++] }
    }

    @Test
    fun oneSpeakerServesAsLongAsItWorks() = runTest {
        val s = Setup(Engine())
        s.speaker.prepare()
        s.speaker.speak("one")
        s.speaker.speak("two")

        assertEquals(1, s.made)
        assertEquals(1, s.engines[0].prepared)
        assertEquals(listOf("one", "two"), s.engines[0].spoken)
        assertFalse(s.engines[0].closed)
    }

    @Test
    fun aTextThatFailsIsSpokenByANewSpeaker() = runTest {
        val s = Setup(Engine(broken = true), Engine())
        s.speaker.speak("one")
        s.speaker.speak("two")

        assertEquals(2, s.made)
        assertTrue(s.engines[0].closed)
        assertEquals(listOf("one", "two"), s.engines[1].spoken)
    }

    @Test
    fun aSecondFailureGoesToTheCallerAndTheNextTextStartsAfresh() = runTest {
        val s = Setup(Engine(broken = true), Engine(broken = true), Engine())
        val failure = runCatching { s.speaker.speak("one") }.exceptionOrNull()

        assertEquals("engine refused", failure?.message)
        assertEquals(2, s.made)
        assertTrue(s.engines[1].closed)
        s.speaker.speak("two")
        assertEquals(listOf("two"), s.engines[2].spoken)
    }

    @Test
    fun aCancelledTextKeepsTheSpeaker() = runTest {
        val s = Setup(Engine(hangs = true))
        val job = launch { s.speaker.speak("one") }
        runCurrent()
        job.cancel()
        job.join()

        assertTrue(job.isCancelled)
        assertEquals(1, s.made)
        assertFalse(s.engines[0].closed)
    }

    @Test
    fun aFailedPreparationReplacesNothing() = runTest {
        val s = Setup(Engine(broken = true), Engine())
        assertTrue(runCatching { s.speaker.prepare() }.isFailure)

        assertEquals(1, s.made)
        assertFalse(s.engines[0].closed)
    }
}
