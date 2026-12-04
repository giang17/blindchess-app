@file:OptIn(ExperimentalCoroutinesApi::class)

package org.lcarsng.blindchess.core.quiz

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import org.lcarsng.blindchess.core.Clock
import org.lcarsng.blindchess.core.Haptics
import org.lcarsng.blindchess.core.HighscoreStore
import org.lcarsng.blindchess.core.Pulse
import org.lcarsng.blindchess.core.speech.Candidate
import org.lcarsng.blindchess.core.speech.Heard
import org.lcarsng.blindchess.core.speech.Listener
import org.lcarsng.blindchess.core.speech.Speaker
import org.lcarsng.blindchess.core.speech.Vocabulary
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

// Fakes run on the virtual time of kotlinx-coroutines-test: delay() here simulates how long
// speaking and recognising take on a device, it does not synchronise anything.

/** Clock on the virtual time of the test. */
fun TestScope.virtualClock(): Clock = Clock { testScheduler.currentTime }

/** Records what was spoken; every text takes [duration]. */
class FakeSpeaker(private val duration: Duration = 2.seconds) : Speaker {
    /** Texts whose speaking started. */
    val started = mutableListOf<String>()

    /** Texts spoken to the end. */
    val spoken = mutableListOf<String>()

    override suspend fun speak(text: String) {
        started += text
        delay(duration)
        spoken += text
    }
}

/** Plays a script of answers; listening after the end of the script fails the test. */
class FakeListener(private val clock: Clock) : Listener {
    private val script = ArrayDeque<suspend (Duration) -> Heard>()

    /** Number of listen() calls so far. */
    var calls = 0
        private set

    /**
     * The player starts speaking [firstSound] after listening began; the recognizer delivers
     * [candidates] [recognition] later.
     */
    fun says(
        vararg candidates: String,
        firstSound: Duration = 2.seconds,
        recognition: Duration = 1500.milliseconds,
    ) = apply {
        script += {
            delay(firstSound)
            val start = clock.nowMillis()
            delay(recognition)
            Heard.Speech(candidates.map { Candidate(it) }, start)
        }
    }

    /** Nobody speaks until the timeout. */
    fun silent() = apply { script += { timeout -> delay(timeout); Heard.Silence } }

    /** The recognizer fails after a short while. */
    fun fails() = apply { script += { delay(300); Heard.Failure("network") } }

    override suspend fun listen(vocabulary: Vocabulary, timeout: Duration): Heard {
        calls++
        val step = script.removeFirstOrNull() ?: error("listener script exhausted")
        return step(timeout)
    }
}

class FakeHighscoreStore(var stored: Int = 0) : HighscoreStore {
    override suspend fun best() = stored

    override suspend fun save(score: Int) {
        stored = score
    }
}

/** Records each pulse with the text [speaker] had spoken last when it came (null before any). */
class FakeHaptics(private val speaker: FakeSpeaker) : Haptics {
    val pulses = mutableListOf<Pair<Pulse, String?>>()

    override fun pulse(pulse: Pulse) {
        pulses += pulse to speaker.spoken.lastOrNull()
    }
}
