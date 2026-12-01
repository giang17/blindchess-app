package org.lcarsng.blindchess.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import org.lcarsng.blindchess.core.Clock
import org.lcarsng.blindchess.core.speech.Candidate
import org.lcarsng.blindchess.core.speech.Heard
import org.lcarsng.blindchess.core.speech.Language
import org.lcarsng.blindchess.core.speech.Listener
import org.lcarsng.blindchess.core.speech.SoundLevels
import org.lcarsng.blindchess.core.speech.Vocabulary
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * [Listener] on the default speech recognizer of the system.
 *
 * Offline recognition is preferred. Where the language is not installed on the device (measured
 * 01.12.2026: German on the watch) the recognizer answers with error 12 or 13; from then on
 * this language is recognised online.
 *
 * The moment the answer began comes from the sound level ([SoundLevels]), not from the
 * recognizer's `onBeginningOfSpeech`: measured 01.12.2026, that fires offline 0.4 s after every
 * start, even in silence, and online 0.3 to 0.45 s late.
 *
 * How recognizer errors end (measurements: docs/messungen in the documentation repository):
 * - 6 `SPEECH_TIMEOUT`, or 7 `NO_MATCH` without any sound: silence. The recognizer gives up
 *   after 5 s (online) or 8 s (offline); if the timeout of the caller is longer, listening
 *   starts again for the rest. Then [Heard.Silence].
 * - 7 `NO_MATCH` after a sound -> [Heard.Speech] without candidates (not understood)
 * - 12/13 language not available -> once more online
 * - 5/8/11 client, busy, disconnected -> new recognizer, at most [MAX_RESTARTS] times
 * - everything else (network, audio, permission) -> [Heard.Failure]
 *
 * @param clock must be the clock of the session; the first sound is stamped with it
 * @param resultTimeout how long to wait for the result once the first sound was heard
 * @param preferOffline false: always recognise online
 * @param trace write timing lines to logcat (tag [VOICE_TAG])
 */
class AndroidListener(
    context: Context,
    private val clock: Clock = ElapsedRealtimeClock,
    private val resultTimeout: Duration = 10.seconds,
    private val preferOffline: Boolean = true,
    private val trace: Boolean = false,
) : Listener, AutoCloseable {

    private val context = context.applicationContext

    // Both only touched on the main thread.
    private var recognizer: SpeechRecognizer? = null
    private val onlineOnly = mutableSetOf<Language>()

    /** What one startListening() ended with. */
    private sealed interface Attempt {
        data class Results(val candidates: List<Candidate>, val speechStart: Long?) : Attempt
        data class Error(val code: Int, val heardSound: Boolean, val speechStart: Long?) : Attempt
        data object NoSound : Attempt
        data object NoResult : Attempt
    }

    override suspend fun listen(vocabulary: Vocabulary, timeout: Duration): Heard =
        withContext(Dispatchers.Main.immediate) { listenOnMain(vocabulary, timeout) }

    private suspend fun listenOnMain(vocabulary: Vocabulary, timeout: Duration): Heard {
        val language = vocabulary.language
        val deadline = clock.nowMillis() + timeout.inWholeMilliseconds
        var restarts = 0
        while (true) {
            val offline = preferOffline && language !in onlineOnly
            val left = (deadline - clock.nowMillis()).coerceAtLeast(MIN_LISTEN_MILLIS).milliseconds
            when (val attempt = attempt(vocabulary, offline, left)) {
                is Attempt.Results -> return Heard.Speech(attempt.candidates, attempt.speechStart)
                Attempt.NoSound -> return Heard.Silence
                Attempt.NoResult -> return Heard.Failure("no result from the recognizer")
                is Attempt.Error -> when (attempt.code) {
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT, SpeechRecognizer.ERROR_NO_MATCH -> {
                        if (attempt.code == SpeechRecognizer.ERROR_NO_MATCH && attempt.heardSound) {
                            return Heard.Speech(emptyList(), attempt.speechStart)
                        }
                        // The recognizer gave up on silence before our timeout: keep listening.
                        if (deadline - clock.nowMillis() < MIN_LISTEN_MILLIS) return Heard.Silence
                    }
                    SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
                    SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE,
                    -> {
                        if (!offline) return Heard.Failure("language ${language.tag} not available")
                        onlineOnly += language
                    }
                    SpeechRecognizer.ERROR_CLIENT,
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
                    SpeechRecognizer.ERROR_SERVER_DISCONNECTED,
                    -> {
                        release()
                        if (++restarts > MAX_RESTARTS) return Heard.Failure("recognizer error ${attempt.code}")
                    }
                    else -> return Heard.Failure("recognizer error ${attempt.code}")
                }
            }
        }
    }

    /** One startListening(); returns when the recognizer is done or no sound came in time. */
    private suspend fun attempt(vocabulary: Vocabulary, offline: Boolean, firstSoundTimeout: Duration): Attempt {
        val recognizer = recognizer ?: SpeechRecognizer.createSpeechRecognizer(context).also { recognizer = it }
        val firstSound = CompletableDeferred<Unit>()
        val outcome = CompletableDeferred<Attempt>()
        val started = clock.nowMillis()
        val log = JSONObject().put("lang", vocabulary.language.tag).put("offline", offline)
        val logLevels = JSONArray()   // [ms, dB] pairs, only when tracing

        // Written and read on the main thread only (recognizer callbacks arrive there).
        val sound = SoundLevels()
        var firstReport: Long? = null   // first partial text or end of speech: the answer lies before it

        /** When the answer began: from the sound level, see [SoundLevels]. */
        fun speechStart(now: Long): Long? = sound.onsetBefore(firstReport ?: now)

        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                log.put("readyMs", clock.nowMillis() - started)
            }

            // Not used for timing: offline it fires 0.4 s after every start, online 0.3-0.45 s late.
            override fun onBeginningOfSpeech() {
                log.put("beginMs", clock.nowMillis() - started)
            }

            override fun onRmsChanged(rmsdB: Float) {
                val now = clock.nowMillis()
                sound.add(now, rmsdB)
                if (sound.heardSound) firstSound.complete(Unit)
                if (trace) logLevels.put(JSONArray().put(now - started).put(Math.round(rmsdB * 10) / 10.0))
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val text = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (text.isNullOrBlank()) return
                val now = clock.nowMillis()
                if (firstReport == null) firstReport = now
                firstSound.complete(Unit)
                if (!log.has("partialMs")) log.put("partialMs", now - started).put("partial", text)
            }

            override fun onEndOfSpeech() {
                val now = clock.nowMillis()
                if (firstReport == null) firstReport = now
                log.put("endMs", now - started)
            }

            override fun onResults(results: Bundle?) {
                val now = clock.nowMillis()
                val texts = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                val confidence = results?.getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES)
                val start = speechStart(now)
                log.put("resultMs", now - started).put("texts", JSONArray(texts))
                    .put("confidence", confidence?.let { JSONArray(it.toList()) } ?: JSONObject.NULL)
                    .put("speechMs", start?.let { it - started } ?: JSONObject.NULL)
                outcome.complete(
                    Attempt.Results(texts.mapIndexed { i, text -> Candidate(text, confidence?.getOrNull(i)) }, start),
                )
            }

            override fun onError(error: Int) {
                val now = clock.nowMillis()
                log.put("errorMs", now - started).put("error", error).put("heardSound", sound.heardSound)
                outcome.complete(Attempt.Error(error, sound.heardSound, speechStart(now)))
            }

            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        val request = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, vocabulary.language.tag)
            .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, offline)
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, MAX_RESULTS)
            .putStringArrayListExtra(RecognizerIntent.EXTRA_BIASING_STRINGS, ArrayList(vocabulary.allPhrases))
        recognizer.startListening(request)

        try {
            val anything = withTimeoutOrNull(firstSoundTimeout) {
                select {
                    firstSound.onAwait { }
                    outcome.onAwait { }
                }
            }
            val result = when (anything) {
                null -> Attempt.NoSound
                else -> withTimeoutOrNull(resultTimeout) { outcome.await() } ?: Attempt.NoResult
            }
            if (!outcome.isCompleted) {
                log.put("gaveUpMs", clock.nowMillis() - started)
                recognizer.cancel()
            }
            return result
        } catch (e: CancellationException) {
            log.put("cancelledMs", clock.nowMillis() - started)
            recognizer.cancel()
            throw e
        } finally {
            if (trace) trace("listen", log.put("rms", logLevels))
        }
    }

    private fun release() {
        recognizer?.destroy()
        recognizer = null
    }

    /** Releases the recognizer. Call on the main thread. */
    override fun close() = release()

    private companion object {
        const val MAX_RESTARTS = 2
        const val MAX_RESULTS = 5

        /** Shortest time worth listening again after the recognizer gave up on silence. */
        const val MIN_LISTEN_MILLIS = 1000L
    }
}
