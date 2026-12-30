package org.lcarsng.blindchess.core.speech

import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** Speech output. Implemented on Android with TextToSpeech (module `voice`). */
interface Speaker {
    /**
     * Speaks [text] and returns once it has been spoken completely. Cancelling the calling
     * coroutine stops the output.
     */
    suspend fun speak(text: String)

    /**
     * Gets ready to speak (e.g. loads the voice), so the first text is not late. Optional:
     * [speak] must work without it.
     */
    suspend fun prepare() {}
}

/** One hypothesis of the recognizer. [confidence] is informational; the parser ignores it. */
data class Candidate(val text: String, val confidence: Float? = null)

/** What one listening attempt produced. */
sealed interface Heard {
    /**
     * Speech was heard.
     *
     * @property candidates hypotheses in the order of the recognizer; may be empty when the
     *   recognizer noticed speech but matched nothing
     * @property speechStartMillis [org.lcarsng.blindchess.core.Clock] time of the first sound
     *   of the answer (Android: from the sound level, see [SoundLevels]); null if unknown, then
     *   the time of the result is used instead
     */
    data class Speech(val candidates: List<Candidate>, val speechStartMillis: Long?) : Heard

    /** Nothing was said before the timeout. */
    data object Silence : Heard

    /**
     * The recognizer failed (network, busy, no language). Treated like no answer, so a broken
     * microphone uses up the attempts instead of hanging the quiz.
     */
    data class Failure(val message: String) : Heard
}

/** Speech input. Implemented on Android with SpeechRecognizer (module `voice`). */
interface Listener {
    /**
     * Listens once and returns what was heard. [vocabulary] tells the engine which words to
     * expect (biasing or grammar); [timeout] is how long to wait for the first sound.
     * Cancelling the calling coroutine stops listening.
     */
    suspend fun listen(vocabulary: Vocabulary, timeout: Duration): Heard

    /**
     * Gets ready to listen in [language] (e.g. loads a model), so the first answer is not late.
     * Optional: [listen] must work without it.
     */
    suspend fun prepare(language: Language) {}
}

/** Listens with the listener of the vocabulary's language; [default] for all others. */
class ListenerByLanguage(
    private val default: Listener,
    private val byLanguage: Map<Language, Listener>,
) : Listener {
    private fun of(language: Language) = byLanguage[language] ?: default

    override suspend fun listen(vocabulary: Vocabulary, timeout: Duration): Heard =
        of(vocabulary.language).listen(vocabulary, timeout)

    override suspend fun prepare(language: Language) = of(language).prepare(language)
}

/**
 * Says nothing and takes as long as reading [text] takes: for a game by buttons only (user
 * 03.12.2026), where the screen shows the text instead (the caption of the session). The game keeps
 * its pace without a voice: the feedback and the round stay readable before the next question,
 * like a text that is spoken; the time is the length of the text, not a guess about the device.
 *
 * @param perCharacter reading time per character; the voice needs about 75 ms (a question of 29
 *   characters took 2.1 s, docs/messungen in the documentation repository), reading is faster
 * @param least the shortest time, so "Richtig." does not flash by
 */
class SilentSpeaker(
    private val perCharacter: Duration = 60.milliseconds,
    private val least: Duration = 1.seconds,
) : Speaker {
    fun readingTime(text: String): Duration = (perCharacter * text.length).coerceAtLeast(least)

    override suspend fun speak(text: String) = delay(readingTime(text))
}

/** Hears nothing and never returns: for a game answered by buttons only. */
object NoListener : Listener {
    override suspend fun listen(vocabulary: Vocabulary, timeout: Duration): Heard = awaitCancellation()
}

/**
 * Hears nothing and reports silence once [timeout] is up: for a game by buttons only, with the
 * same time to answer as by voice (user 03.12.2026). The ring runs down, "time's up" uses a try,
 * and a game without answers ends instead of waiting forever (user 01.12.2026).
 */
object TimedNoListener : Listener {
    override suspend fun listen(vocabulary: Vocabulary, timeout: Duration): Heard {
        delay(timeout)
        return Heard.Silence
    }
}
