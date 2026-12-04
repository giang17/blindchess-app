package org.lcarsng.blindchess.vosk

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Debug
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.lcarsng.blindchess.core.Clock
import org.lcarsng.blindchess.core.speech.Candidate
import org.lcarsng.blindchess.core.speech.Heard
import org.lcarsng.blindchess.core.speech.Language
import org.lcarsng.blindchess.core.speech.Listener
import org.lcarsng.blindchess.core.speech.Vocabulary
import org.lcarsng.blindchess.voice.ElapsedRealtimeClock
import org.lcarsng.blindchess.voice.VOICE_TAG
import org.lcarsng.blindchess.voice.VoiceException
import org.lcarsng.blindchess.voice.trace
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File
import kotlin.coroutines.coroutineContext
import kotlin.math.abs
import kotlin.math.log10
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * [Listener] on Vosk: offline recognition with a model directory on the device, no network.
 *
 * The recognizer only knows the phrases of the [Vocabulary] (a grammar) plus `[unk]` for
 * anything else, so it decides between a handful of words instead of transcribing.
 *
 * - The microphone is read here ([AudioRecord], 16 kHz mono) in steps of [CHUNK_MILLIS].
 * - Speech was heard once the recognizer reports a partial text (`[unk]` included).
 * - The answer is complete at Vosk's endpoint ([endSilence] of silence after speech), at the
 *   latest [resultTimeout] after the first partial text.
 * - The start of the answer comes from the word timing of Vosk (seconds into the recording).
 * - Only `[unk]` heard -> [Heard.Speech] without candidates (not understood).
 *
 * @param models where the model of each language is ([VoskModel]); a language without one
 *   answers with [Heard.Failure]
 * @param clock must be the clock of the session; the first sound is stamped with it
 * @param endSilence seconds of silence after a word that end the answer (Vosk's endpointer);
 *   null keeps the value of the model (0.5 s in the small German model). Measured on the watch
 *   02.12.2026: end of the word to the result 0.88-0.98 s with 0.5 s, 0.54-0.76 s with 0.25 s
 * @param trace write timing lines to logcat (tag [VOICE_TAG])
 */
class VoskListener(
    private val models: Map<Language, VoskModel>,
    private val clock: Clock = ElapsedRealtimeClock,
    private val resultTimeout: Duration = 10.seconds,
    private val endSilence: Float? = 0.25f,
    private val trace: Boolean = false,
) : Listener, AutoCloseable {

    private val lock = Mutex()
    private val loaded = mutableMapOf<Language, Model>()

    /**
     * One recording at a time: a recognizer is not thread-safe, and a cancelled [listen] may
     * still be inside Vosk when the next one starts.
     */
    private val recording = Mutex()

    /**
     * Recognizers kept per language and grammar, most recently used last, reset before each
     * attempt instead of made anew. Vosk crashed natively in its grammar search about 1 s into
     * a fresh recognizer (watch, 04.12.2026: 2 of 23 attempts), whatever the grammar.
     */
    private val recognizers = object : LinkedHashMap<String, Recognizer>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Recognizer>): Boolean =
            (size > MAX_RECOGNIZERS).also { if (it) eldest.value.close() }
    }

    /** Loads the model of [language] once (seconds); [listen] does it too when needed. */
    suspend fun load(language: Language): Unit = withContext(Dispatchers.IO) { model(language) }

    /** Loads the model, if this listener has one for [language]; failures show in [listen]. */
    override suspend fun prepare(language: Language) {
        if (language !in models) return
        try {
            load(language)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (trace) trace("vosk_load", JSONObject().put("lang", language.tag).put("error", e.toString()))
        }
    }

    private suspend fun model(language: Language): Model = lock.withLock {
        loaded[language]?.let { return@withLock it }
        val source = models[language] ?: throw VoiceException("no Vosk model for ${language.tag}")
        val started = clock.nowMillis()
        val dir = source.directory()
        if (!dir.isDirectory) throw VoiceException("Vosk model missing: ${dir.path}")
        val installed = clock.nowMillis()
        val pssBefore = Debug.getPss()
        val model = Model(dir.path)
        if (trace) {
            trace("vosk_load", JSONObject().put("lang", language.tag).put("model", dir.name)
                .put("installMs", installed - started).put("ms", clock.nowMillis() - installed)
                .put("pssKb", Debug.getPss()).put("pssBeforeKb", pssBefore))
        }
        model.also { loaded[language] = it }
    }

    override suspend fun listen(vocabulary: Vocabulary, timeout: Duration): Heard =
        listen(vocabulary.allPhrases, vocabulary.language, timeout)

    /**
     * Listens once for [phrases] (the grammar; `[unk]` is added) in [language]. For measuring
     * other word lists than a [Vocabulary] (the probe, squares like "e fünf").
     */
    suspend fun listen(phrases: List<String>, language: Language, timeout: Duration): Heard = withContext(Dispatchers.IO) {
        val model = try {
            model(language)
        } catch (e: Exception) {
            return@withContext Heard.Failure(e.message ?: e.toString())
        }
        val deadline = clock.nowMillis() + timeout.inWholeMilliseconds
        var restarts = 0
        while (true) {
            val left = (deadline - clock.nowMillis()).coerceAtLeast(MIN_LISTEN_MILLIS)
            recording.withLock { listenWith(model, phrases, language, left.milliseconds) }?.let { return@withContext it }
            if (++restarts > MAX_RESTARTS) return@withContext Heard.Failure("microphone delivers only full scale")
        }
        @Suppress("UNREACHABLE_CODE")
        Heard.Silence
    }

    /**
     * One recording. Null when the microphone delivered garbage: [STUCK_CHUNKS] chunks in a row
     * whose peak is at full scale, before any word. Measured on the watch 02.12.2026: three
     * attempts of 8 s with every chunk peaking at 0 dBFS (speech peaked at -8 dBFS or lower),
     * while the next recording was fine; not every sample was at full scale. Then record again.
     */
    @SuppressLint("MissingPermission")   // the apps ask for RECORD_AUDIO before a game
    private suspend fun listenWith(model: Model, phrases: List<String>, language: Language, timeout: Duration): Heard? {
        val called = clock.nowMillis()
        val log = JSONObject().put("lang", language.tag).put("engine", "vosk")
        val levels = JSONArray()   // [ms, dBFS] per chunk, only when tracing
        val grammar = JSONArray(phrases + UNKNOWN).toString()
        val chunkBytes = SAMPLE_RATE / 1000 * CHUNK_MILLIS * 2
        val record = try {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION, SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                maxOf(AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT), chunkBytes * 4),
            )
        } catch (e: Exception) {
            return Heard.Failure("microphone: $e")
        }
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            return Heard.Failure("microphone not available")
        }
        val key = "${language.tag}|$grammar"
        val kept = recognizers[key]
        // Written before Vosk gets the grammar: the line "listen" comes only at the end, so a
        // native crash inside Vosk would leave no trace of the attempt that caused it.
        if (trace) {
            trace("vosk_start", JSONObject().put("lang", language.tag).put("reused", kept != null)
                .put("grammar", JSONArray(grammar)))
        }
        val recognizer = kept?.also { it.reset() }
            ?: Recognizer(model, SAMPLE_RATE.toFloat(), grammar).also {
                it.setWords(true)
                recognizers[key] = it
            }
        log.put("reused", kept != null)
        try {
            endSilence?.let {
                // Silence alone (nothing decoded) is ended by our own timeout, not by Vosk.
                recognizer.setEndpointerDelays(timeout.inWholeMilliseconds / 1000f + 1, it, resultTimeout.inWholeMilliseconds / 1000f)
                log.put("endSilence", it.toDouble())
            }
            record.startRecording()
            // Origin of Vosk's word times: the first sample read.
            val origin = clock.nowMillis()
            log.put("readyMs", origin - called)
            val buffer = ByteArray(chunkBytes)
            var firstPartial: Long? = null
            var stuck = 0
            while (true) {
                coroutineContext.ensureActive()
                val read = record.read(buffer, 0, buffer.size)
                if (read < 0) return Heard.Failure("microphone read error $read")
                val now = clock.nowMillis()
                val chunk = ChunkStats.of(buffer, read)
                if (trace) levels.put(JSONArray().put(now - origin).put(chunk.peakDb).put(chunk.clipped).put(chunk.meanDb))
                stuck = if (chunk.clipped > 0) stuck + 1 else 0
                if (stuck >= STUCK_CHUNKS && firstPartial == null) {
                    log.put("stuckMs", now - origin)
                    return null
                }
                val endpoint = recognizer.acceptWaveForm(buffer, read)
                if (firstPartial == null && !endpoint) {
                    val partial = JSONObject(recognizer.partialResult).optString("partial")
                    if (partial.isNotBlank()) {
                        firstPartial = now
                        log.put("partialMs", now - origin).put("partial", partial)
                    }
                }
                val result = when {
                    endpoint -> recognizer.result
                    firstPartial != null && now - firstPartial >= resultTimeout.inWholeMilliseconds -> {
                        log.put("forcedMs", now - origin)
                        recognizer.finalResult
                    }
                    firstPartial == null && now - origin >= timeout.inWholeMilliseconds -> {
                        log.put("silenceMs", now - origin)
                        return Heard.Silence
                    }
                    else -> continue
                }
                val heard = parse(result, origin)
                if (heard == null) {
                    // Endpoint on noise without any word: keep listening until the timeout.
                    firstPartial = null
                    continue
                }
                val lastEnd = JSONObject(result).optJSONArray("result")?.let { words ->
                    if (words.length() == 0) null else words.getJSONObject(words.length() - 1).optDouble("end")
                }
                log.put("resultMs", now - origin).put("result", JSONObject(result))
                    // what the player waits for: from the end of the last word to the result
                    .put("afterWordMs", lastEnd?.let { now - origin - (it * 1000).toLong() } ?: JSONObject.NULL)
                    .put("speechMs", heard.speechStartMillis?.let { it - origin } ?: JSONObject.NULL)
                return heard
            }
        } finally {
            log.put("endMs", clock.nowMillis() - called)
            try {
                record.stop()
            } catch (_: IllegalStateException) {
            }
            record.release()
            if (trace) trace("listen", log.put("rms", levels))
        }
    }

    /**
     * Turns a Vosk result into [Heard.Speech]; null when it holds no word at all. Only `[unk]`
     * becomes speech without candidates (something was said, but none of the phrases).
     */
    private fun parse(result: String, origin: Long): Heard.Speech? {
        val json = JSONObject(result)
        val words = json.optJSONArray("result") ?: JSONArray()
        val text = json.optString("text").trim()
        if (text.isEmpty() && words.length() == 0) return null
        val start = (0 until words.length()).map { words.getJSONObject(it) }
            .firstOrNull()?.optDouble("start")?.takeIf { !it.isNaN() }
            ?.let { origin + (it * 1000).toLong() }
        val known = text.split(' ').filter { it.isNotBlank() && it != UNKNOWN }.joinToString(" ")
        if (known.isEmpty()) return Heard.Speech(emptyList(), start)
        val confidences = (0 until words.length()).map { words.getJSONObject(it) }
            .filter { it.optString("word") != UNKNOWN }.map { it.optDouble("conf") }.filter { !it.isNaN() }
        return Heard.Speech(listOf(Candidate(known, confidences.minOrNull()?.toFloat())), start)
    }

    /**
     * Level of one chunk, for the trace and to notice garbage from the microphone.
     *
     * @property peakDb highest sample in dB below full scale (0 = loudest)
     * @property clipped number of samples at full scale
     * @property meanDb mean absolute sample in dB below full scale
     */
    private class ChunkStats(val peakDb: Double, val clipped: Int, val meanDb: Double) {
        companion object {
            fun of(buffer: ByteArray, length: Int): ChunkStats {
                var peak = 1
                var clipped = 0
                var sum = 0L
                var count = 0
                var i = 0
                while (i + 1 < length) {
                    val sample = abs(((buffer[i].toInt() and 0xff) or (buffer[i + 1].toInt() shl 8)).toShort().toInt())
                    peak = maxOf(peak, sample)
                    if (sample >= FULL_SCALE) clipped++
                    sum += sample
                    count++
                    i += 2
                }
                val mean = if (count == 0) 1.0 else maxOf(1.0, sum.toDouble() / count)
                return ChunkStats(db(peak.toDouble()), clipped, db(mean))
            }

            private fun db(value: Double) = Math.round(20 * log10(value / 32768.0) * 10) / 10.0
        }
    }

    /** Frees the recognizers and the models. */
    override fun close() {
        recognizers.values.forEach { it.close() }
        recognizers.clear()
        loaded.values.forEach { it.close() }
        loaded.clear()
    }

    private companion object {
        const val SAMPLE_RATE = 16000
        const val CHUNK_MILLIS = 100
        const val UNKNOWN = "[unk]"
        const val STUCK_CHUNKS = 5
        const val FULL_SCALE = 32767
        const val MAX_RESTARTS = 2

        /** Grammars kept at once: a quiz uses one or two (answers, and squares on the board). */
        const val MAX_RECOGNIZERS = 4

        /** Shortest time worth recording again after a stuck microphone. */
        const val MIN_LISTEN_MILLIS = 1000L
    }
}
