package org.lcarsng.blindchess.core.speech

import kotlinx.coroutines.awaitCancellation
import kotlin.time.Duration

/** Speech output. Implemented on Android with TextToSpeech (module `voice`). */
interface Speaker {
    /**
     * Speaks [text] and returns once it has been spoken completely. Cancelling the calling
     * coroutine stops the output.
     */
    suspend fun speak(text: String)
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

/** Hears nothing and never returns: for a game answered by buttons only. */
object NoListener : Listener {
    override suspend fun listen(vocabulary: Vocabulary, timeout: Duration): Heard = awaitCancellation()
}
