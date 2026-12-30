package org.lcarsng.blindchess.voice

import android.content.Context
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONObject
import org.lcarsng.blindchess.core.speech.Language
import org.lcarsng.blindchess.core.speech.Speaker
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * [Speaker] on Android's TextToSpeech.
 *
 * [speak] suspends until the engine reports the end of the utterance (`onDone`), so the caller
 * knows the text has been spoken without tracking any state. Cancelling stops the output.
 *
 * An engine whose process dies reports nothing at all (measured 30.12.2026: the question hung for
 * as long as the game was left alone), and the TextToSpeech object refuses every text after it.
 * So while a text is due the engine is asked whether it is still speaking ([failWhenIdle]); a
 * speaker that failed is of no more use ([org.lcarsng.blindchess.core.speech.RenewingSpeaker]).
 *
 * @param volume 0..1, relative to the media volume of the device
 * @param speechRate 1.0 is the normal rate of the voice; null follows the rate the user has set
 *   for speech output in the system settings, slowed down for languages whose voice speaks
 *   faster (see [tempo])
 * @param trace write timing lines to logcat (tag [VOICE_TAG])
 */
class TtsSpeaker(
    context: Context,
    private val language: Language,
    private val volume: Float = 1f,
    private val speechRate: Float? = null,
    private val trace: Boolean = false,
) : Speaker, AutoCloseable {

    /** One waiting caller per utterance id. */
    private val waiting = ConcurrentHashMap<String, CancellableContinuation<Unit>>()
    private val ids = AtomicInteger()
    private val created = SystemClock.elapsedRealtime()
    private val ready = CompletableDeferred<TextToSpeech>()

    /** Speech rate of the system settings, 1.0 = normal. An own rate replaces it, so it is read here. */
    @Suppress("DEPRECATION")
    private val systemRate: Float =
        Settings.Secure.getInt(context.contentResolver, Settings.Secure.TTS_DEFAULT_RATE, 100) / 100f
    private val tts: TextToSpeech = TextToSpeech(context.applicationContext, ::onInit)

    private fun onInit(status: Int) {
        if (trace) trace("tts_init", JSONObject().put("status", status).put("ms", SystemClock.elapsedRealtime() - created))
        if (status != TextToSpeech.SUCCESS) {
            ready.completeExceptionally(VoiceException("text-to-speech engine failed to start ($status)"))
            return
        }
        val available = tts.setLanguage(Locale.forLanguageTag(language.tag))
        if (available < TextToSpeech.LANG_AVAILABLE) {
            ready.completeExceptionally(VoiceException("no voice for ${language.tag} ($available)"))
            return
        }
        val rate = speechRate ?: (systemRate * tempo(language)).takeIf { tempo(language) != 1f }
        if (rate != null) tts.setSpeechRate(rate)
        if (trace) trace("tts_rate", JSONObject().put("system", systemRate.toDouble()).put("set", rate?.toDouble() ?: JSONObject.NULL))
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String) {
                if (trace) trace("tts_start", JSONObject().put("id", utteranceId).put("at", SystemClock.elapsedRealtime()))
            }

            override fun onDone(utteranceId: String) {
                if (trace) trace("tts_done", JSONObject().put("id", utteranceId).put("at", SystemClock.elapsedRealtime()))
                waiting.remove(utteranceId)?.resume(Unit)
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String) = failed(utteranceId, "error")

            override fun onError(utteranceId: String, errorCode: Int) = failed(utteranceId, "error $errorCode")

            // Our own stop() removes the caller first; this is a stop from outside.
            override fun onStop(utteranceId: String, interrupted: Boolean) = failed(utteranceId, "stopped")
        })
        ready.complete(tts)
    }

    private fun failed(utteranceId: String, why: String) {
        val caller = waiting.remove(utteranceId) ?: return
        if (trace) trace("tts_failed", JSONObject().put("id", utteranceId).put("at", SystemClock.elapsedRealtime()).put("why", why))
        caller.resumeWithException(VoiceException("speech output failed: $why"))
    }

    @Volatile
    private var warm = false

    /**
     * Starts the engine and loads the voice by speaking a short text without sound. Call when
     * the quiz opens: measured 01.12.2026, the first utterance is late by up to 3.7 s on the watch.
     *
     * Only once, and queued behind what is being spoken: a warm-up that flushed the queue cut off
     * a question that had already started ("speech output failed: stopped", watch 02.12.2026).
     */
    override suspend fun prepare() {
        if (warm) return
        utter("a", 0f, TextToSpeech.QUEUE_ADD)
        warm = true
    }

    override suspend fun speak(text: String) = utter(text, volume, TextToSpeech.QUEUE_FLUSH)

    private suspend fun utter(text: String, volume: Float, queue: Int) = coroutineScope {
        val tts = ready.await()
        val id = "u${ids.incrementAndGet()}"
        if (trace) trace("tts_speak", JSONObject().put("id", id).put("at", SystemClock.elapsedRealtime()).put("text", text))
        val guard = launch { failWhenIdle(tts, id) }
        suspendCancellableCoroutine { caller ->
            waiting[id] = caller
            caller.invokeOnCancellation { if (waiting.remove(id) != null) tts.stop() }
            val params = Bundle().apply { putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, volume) }
            if (tts.speak(text, queue, params, id) != TextToSpeech.SUCCESS) {
                failed(id, "engine refused")
            }
        }
        guard.cancel()
    }

    /**
     * Fails the text [id] once the engine has been idle for [IDLE_CHECKS] checks in a row without
     * reporting its end. A living engine is busy from taking the text to its end, also while it
     * loads the voice; a dead one is never busy.
     */
    private suspend fun failWhenIdle(tts: TextToSpeech, id: String) {
        var idle = 0
        while (idle < IDLE_CHECKS) {
            delay(IDLE_CHECK_MILLIS)
            idle = if (tts.isSpeaking) 0 else idle + 1
        }
        failed(id, "engine gone")
    }

    private companion object {
        const val IDLE_CHECK_MILLIS = 1000L
        const val IDLE_CHECKS = 3

        /**
         * Factor on the system rate per language, so the languages sound equally fast. Measured
         * 01.12.2026 on a watch: at the same rate the English voice needs 26 to 31 % less time
         * than the German one for the texts of the quiz.
         */
        fun tempo(language: Language): Float = when (language) {
            Language.GERMAN -> 1f
            Language.ENGLISH -> 0.75f
        }
    }

    /** Stops the output and releases the engine. */
    override fun close() {
        tts.stop()
        tts.shutdown()
        waiting.keys.toList().forEach { failed(it, "closed") }
    }
}
