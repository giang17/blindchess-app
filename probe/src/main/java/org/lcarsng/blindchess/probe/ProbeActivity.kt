package org.lcarsng.blindchess.probe

import android.app.Activity
import android.content.Intent
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.RecognitionListener
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import android.view.WindowManager
import android.widget.ScrollView
import android.widget.TextView
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import org.lcarsng.blindchess.core.HighscoreStore
import org.lcarsng.blindchess.core.quiz.PositionQuiz
import org.lcarsng.blindchess.core.quiz.QuizRules
import org.lcarsng.blindchess.core.quiz.QuizSession
import org.lcarsng.blindchess.core.quiz.SessionResult
import org.lcarsng.blindchess.core.speech.Language
import org.lcarsng.blindchess.core.speech.Listener
import org.lcarsng.blindchess.core.speech.Vocabulary
import org.lcarsng.blindchess.voice.AndroidListener
import org.lcarsng.blindchess.voice.AudioFocus
import org.lcarsng.blindchess.voice.ElapsedRealtimeClock
import org.lcarsng.blindchess.voice.TtsSpeaker
import org.lcarsng.blindchess.voice.VoiceTrace
import org.lcarsng.blindchess.voice.describeNetwork
import org.lcarsng.blindchess.vosk.VoskListener
import org.lcarsng.blindchess.vosk.VOSK_MODEL_DE
import org.lcarsng.blindchess.vosk.VoskModel
import java.io.File
import java.util.Locale
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * Measures what the device offers for speech output and recognition (phase 0).
 *
 * Modes (extra `mode`):
 * - `info`: TTS init time, engines, voices per language, speaking latency and duration,
 *   audio outputs, recognizer availability and on-device language support. Speaks aloud.
 * - `listen`: the quiz flow for real: speak a question, then listen; `rounds` times. Extras:
 *   `lang` (de-DE), `ondevice` (true), `offline` (true, EXTRA_PREFER_OFFLINE), `rounds` (5). Needs RECORD_AUDIO (pm grant).
 * - `session`: the real thing: a QuizSession of core with the engines of the module voice
 *   (phase 2). Extras: `lang` (de-DE), `rounds` (1), `squares` per round (3), `timeout` in
 *   seconds to the first sound (8), `volume` 0..1 (1; 0 runs without sound), `warmup` (true),
 *   `offline` (true, prefer offline recognition), `rate` (speech rate; 0 = system setting),
 *   `engine` (android; vosk: [VoskListener], German only, with the model from the assets of
 *   the watch app, or with the extra `model` a directory in `files/` copied there with adb and
 *   run-as; `voskend` seconds of silence that end an answer, 0 = as in the model, without it
 *   the default of the listener),
 *   `focus` (true): hold the audio focus for the whole game, so music pauses,
 *   `awaitnowifi` (false): wait until the default network is no longer Wi-Fi (at most 5 minutes)
 *   before the quiz starts, to measure a watch on the network of the phone; use with `wifi false`.
 *
 * Extra `wifi` (true): request Wi-Fi while the activity lives (adb to a watch).
 *
 * Every line also goes to the file `files/probe.log` of the app (emptied at every start), for
 * runs without adb: `adb shell run-as org.lcarsng.blindchess cat files/probe.log`.
 * - `say`: speaks the texts of the extra `texts` (separated by `|`) one after the other, to
 *   compare wordings by ear. Extras: `lang` (de-DE), `gap` in milliseconds between texts (700),
 *   `rates` (e.g. `1.0,1.3`): speaks all texts once per speech rate, each round announced as
 *   "Tempo 1", "Tempo 2", ...; without it the rate of the system settings is used.
 *   The engines write their timing with the tag BlindChessVoice.
 *
 * Every measurement is one JSON line in logcat, tag [TAG], and on screen.
 */
class ProbeActivity : Activity() {

    private val main = Handler(Looper.getMainLooper())
    private lateinit var out: TextView
    private var tts: TextToSpeech? = null
    private var recognizer: SpeechRecognizer? = null
    private val scope = MainScope()
    private var wifi: ConnectivityManager.NetworkCallback? = null
    private var log: File? = null
    private var appSink: ((String) -> Unit)? = null
    private var speaker: TtsSpeaker? = null
    private var listener: AutoCloseable? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // A watch that falls asleep drops Wi-Fi and with it adb: stay awake while measuring.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        // Started on a sleeping watch, a run stalls (measured 01.12.2026: a 0.7 s pause took 22 s,
        // the first utterance 91 s): turn the screen on.
        setTurnScreenOn(true)
        out = TextView(this).apply { textSize = 11f; setPadding(24, 48, 24, 48) }
        setContentView(ScrollView(this).apply { addView(out) })
        log = File(filesDir, "probe.log").apply { writeText("") }
        appSink = VoiceTrace.sink
        VoiceTrace.sink = ::toFile
        if (intent.getBooleanExtra("wifi", true)) holdWifi()
        when (intent.getStringExtra("mode") ?: "info") {
            "listen" -> startListenMode()
            "session" -> startSessionMode()
            "say" -> startSayMode()
            "squares" -> SquareProbe(this, intent, scope, ::emit, ::done).start()
            else -> startInfoMode()
        }
    }

    /**
     * Asks for Wi-Fi as long as the activity lives. A watch switches Wi-Fi off while Bluetooth
     * to the phone will do, and adb over Wi-Fi goes with it (measured 01.12.2026: about a
     * minute after this activity covered the Wi-Fi settings).
     */
    private fun holdWifi() {
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                main.post { emit("wifi", JSONObject().put("held", true)) }
            }

            override fun onLost(network: Network) {
                main.post { emit("wifi", JSONObject().put("held", false)) }
            }
        }
        try {
            val request = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build()
            getSystemService(ConnectivityManager::class.java).requestNetwork(request, callback)
            wifi = callback
        } catch (e: Exception) {
            emit("wifi", JSONObject().put("error", e.toString()))
        }
    }

    override fun onDestroy() {
        wifi?.let { getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(it) }
        VoiceTrace.sink = appSink   // the app's trace file (debug builds) goes on
        scope.cancel()
        listener?.close()
        speaker?.close()
        recognizer?.destroy()
        tts?.shutdown()
        super.onDestroy()
    }

    private fun emit(kind: String, data: JSONObject) {
        data.put("kind", kind)
        val line = data.toString()
        Log.i(TAG, line)
        toFile(line)
        out.append(line + "\n\n")
    }

    /** Appends a line with the wall-clock time; called from several threads. */
    @Synchronized
    private fun toFile(line: String) {
        log?.appendText("${System.currentTimeMillis()} $line\n")
    }

    /** Transports and state of the default network, e.g. "BLUETOOTH validated". */
    private fun network(): String {
        val cm = getSystemService(ConnectivityManager::class.java)
        return describeNetwork(cm.getNetworkCapabilities(cm.activeNetwork))
    }

    /** Suspends until the default network is not Wi-Fi (or gone); returns what it is then, null on timeout. */
    private suspend fun awaitNoWifi(): String? {
        val cm = getSystemService(ConnectivityManager::class.java)
        val changed = CompletableDeferred<String>()
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) changed.complete(describeNetwork(caps))
            }

            override fun onLost(network: Network) {
                changed.complete("none")
            }
        }
        cm.registerDefaultNetworkCallback(callback)
        try {
            return withTimeoutOrNull(5.minutes) { changed.await() }
        } finally {
            cm.unregisterNetworkCallback(callback)
        }
    }

    private fun now() = SystemClock.elapsedRealtime()

    // --- TTS ------------------------------------------------------------------------------

    /** Creates the TTS engine and reports init time; [then] runs on success. */
    private fun initTts(then: (TextToSpeech) -> Unit) {
        val t0 = now()
        var engine: TextToSpeech? = null
        engine = TextToSpeech(this) { status ->
            main.post {
                emit("tts_init", JSONObject().put("ok", status == TextToSpeech.SUCCESS).put("ms", now() - t0)
                    .put("engine", engine?.defaultEngine))
                if (status == TextToSpeech.SUCCESS) then(engine!!) else done()
            }
        }
        tts = engine
    }

    private fun describeTts(t: TextToSpeech) {
        emit("tts_engines", JSONObject().put("engines", JSONArray(t.engines.map { it.name }))
            .put("defaultVoice", t.defaultVoice?.name))
        for (tag in LANGS) {
            val locale = Locale.forLanguageTag(tag)
            val voices = t.voices.orEmpty().filter { it.locale.language == locale.language }
            emit("tts_lang", JSONObject()
                .put("lang", tag)
                .put("available", t.isLanguageAvailable(locale))   // >= 0: available, -1 missing data, -2 not supported
                .put("voices", voices.size)
                .put("local", voices.count { !it.isNetworkConnectionRequired && "notInstalled" !in it.features })
                .put("notInstalled", voices.count { "notInstalled" in it.features }))
        }
    }

    /** Speaks [text] in [tag]; reports time to onStart and onStart..onDone. */
    private fun speakTimed(t: TextToSpeech, tag: String, text: String, then: () -> Unit) {
        t.language = Locale.forLanguageTag(tag)
        val id = "u" + now()
        val t0 = now()
        var start = 0L
        t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String) { start = now() }
            override fun onDone(utteranceId: String) {
                val end = now()
                main.post {
                    emit("tts_speak", JSONObject().put("lang", tag).put("text", text)
                        .put("toStartMs", start - t0).put("durationMs", end - start))
                    then()
                }
            }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String) {
                main.post { emit("tts_speak", JSONObject().put("lang", tag).put("error", true)); then() }
            }
        })
        t.speak(text, TextToSpeech.QUEUE_FLUSH, null, id)
    }

    // --- Info mode ------------------------------------------------------------------------

    private fun startInfoMode() {
        val am = getSystemService(AudioManager::class.java)
        emit("audio", JSONObject()
            .put("outputs", JSONArray(am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).map { typeName(it.type) }))
            .put("inputs", JSONArray(am.getDevices(AudioManager.GET_DEVICES_INPUTS).map { typeName(it.type) }))
            .put("musicVolume", am.getStreamVolume(AudioManager.STREAM_MUSIC))
            .put("musicMax", am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)))
        emit("recognizer", JSONObject()
            .put("available", SpeechRecognizer.isRecognitionAvailable(this))
            .put("onDeviceAvailable", SpeechRecognizer.isOnDeviceRecognitionAvailable(this)))

        initTts { t ->
            describeTts(t)
            speakTimed(t, "de-DE", "Welche Farbe hat das Feld e4?") {
                speakTimed(t, "en-US", "What colour is the square e4?") {
                    checkSupport(onDevice = true) { checkSupport(onDevice = false) { done() } }
                }
            }
        }
    }

    private fun checkSupport(onDevice: Boolean, then: () -> Unit) {
        val r = try {
            if (onDevice) SpeechRecognizer.createOnDeviceSpeechRecognizer(this) else SpeechRecognizer.createSpeechRecognizer(this)
        } catch (e: Exception) {
            emit("support", JSONObject().put("onDevice", onDevice).put("error", e.toString())); then(); return
        }
        val t0 = now()
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        // Measured 01.12.2026 (moto g85, default recognizer): onError(14) first, then onSupportResult
        // twice. Report every callback, continue only once.
        var continued = false
        fun next() { if (!continued) { continued = true; main.postDelayed({ r.destroy(); then() }, 500) } }
        r.checkRecognitionSupport(intent, mainExecutor, object : RecognitionSupportCallback {
            override fun onSupportResult(s: RecognitionSupport) {
                emit("support", JSONObject().put("onDevice", onDevice).put("ms", now() - t0)
                    .put("installed", JSONArray(s.installedOnDeviceLanguages.filter(::relevant)))
                    .put("pending", JSONArray(s.pendingOnDeviceLanguages.filter(::relevant)))
                    .put("supportedOnDevice", JSONArray(s.supportedOnDeviceLanguages.filter(::relevant)))
                    .put("online", JSONArray(s.onlineLanguages.filter(::relevant)))
                    .put("supportedOnDeviceTotal", s.supportedOnDeviceLanguages.size))
                next()
            }
            override fun onError(error: Int) {
                emit("support", JSONObject().put("onDevice", onDevice).put("error", error).put("ms", now() - t0))
                next()
            }
        })
    }

    private fun relevant(lang: String) = lang.startsWith("de") || lang.startsWith("en")

    // --- Listen mode ----------------------------------------------------------------------

    private fun startListenMode() {
        val lang = intent.getStringExtra("lang") ?: "de-DE"
        val onDevice = intent.getBooleanExtra("ondevice", true)
        val rounds = intent.getIntExtra("rounds", 5)
        val squares = listOf("e4", "a1", "h1", "d5", "c7", "f2", "b8", "g3")
        recognizer = try {
            if (onDevice) SpeechRecognizer.createOnDeviceSpeechRecognizer(this) else SpeechRecognizer.createSpeechRecognizer(this)
        } catch (e: Exception) {
            emit("listen_setup", JSONObject().put("error", e.toString())); done(); return
        }
        emit("listen_setup", JSONObject().put("lang", lang).put("onDevice", onDevice).put("rounds", rounds))
        initTts { t ->
            fun round(i: Int) {
                if (i >= rounds) { done(); return }
                val sq = squares[i % squares.size]
                val q = if (lang.startsWith("de")) "Welche Farbe hat das Feld $sq?" else "What colour is the square $sq?"
                speakTimed(t, lang, q) { listenOnce(lang, i) { round(i + 1) } }
            }
            round(0)
        }
    }

    private fun listenOnce(lang: String, round: Int, then: () -> Unit) {
        val r = recognizer!!
        val t0 = now()
        val ev = JSONObject().put("round", round)
        var endOfSpeech = 0L
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { ev.put("readyMs", now() - t0) }
            override fun onBeginningOfSpeech() { ev.put("beginMs", now() - t0) }
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { endOfSpeech = now(); ev.put("endMs", endOfSpeech - t0) }
            override fun onPartialResults(partialResults: Bundle?) {
                val p = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (!p.isNullOrBlank() && !ev.has("firstPartialMs")) ev.put("firstPartialMs", now() - t0).put("firstPartial", p)
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
            override fun onResults(results: Bundle?) {
                val texts = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                val conf = results?.getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES)
                ev.put("resultMs", now() - t0)
                    .put("afterEndMs", if (endOfSpeech > 0) now() - endOfSpeech else JSONObject.NULL)
                    .put("texts", JSONArray(texts))
                    .put("confidence", if (conf != null) JSONArray(conf.toList()) else JSONObject.NULL)
                emit("listen", ev); then()
            }
            override fun onError(error: Int) {
                ev.put("errorMs", now() - t0).put("error", error)
                emit("listen", ev); then()
            }
        })
        val preferOffline = intent.getBooleanExtra("offline", true)
        ev.put("preferOffline", preferOffline)
        val request = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang)
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, preferOffline)
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            .putStringArrayListExtra(RecognizerIntent.EXTRA_BIASING_STRINGS,
                if (lang.startsWith("de")) arrayListOf("weiß", "schwarz", "wiederholen", "überspringen")
                else arrayListOf("white", "black", "repeat", "skip"))
        r.startListening(request)
    }

    // --- Session mode (phase 2) -----------------------------------------------------------

    private fun startSessionMode() {
        val language = if ((intent.getStringExtra("lang") ?: "de-DE").startsWith("de")) Language.GERMAN else Language.ENGLISH
        val rules = QuizRules(rounds = intent.getIntExtra("rounds", 1), squaresPerRound = intent.getIntExtra("squares", 3))
        val timeout = intent.getIntExtra("timeout", 8)
        val volume = intent.getFloatExtra("volume", 1f)
        val warmup = intent.getBooleanExtra("warmup", true)
        emit("session_setup", JSONObject().put("lang", language.tag).put("rounds", rules.rounds)
            .put("squares", rules.squaresPerRound).put("timeout", timeout).put("engine", intent.getStringExtra("engine") ?: "android").put("volume", volume.toDouble()).put("warmup", warmup))

        val rate = intent.getFloatExtra("rate", 0f).takeIf { it > 0f }
        val speaker = TtsSpeaker(this, language, volume, rate, trace = true).also { speaker = it }
        val engine = intent.getStringExtra("engine") ?: "android"
        val vosk = if (engine == "vosk") {
            // A model copied by adb goes in with run-as: the app cannot read files that adb put
            // into its external directory (measured 02.12.2026, permission denied).
            val model = intent.getStringExtra("model")?.let { VoskModel.at(File(filesDir, it)) }
                ?: VoskModel.fromAssets(this, VOSK_MODEL_DE)
            if (intent.hasExtra("voskend")) {
                val end = intent.getFloatExtra("voskend", 0f).takeIf { it > 0f }
                VoskListener(mapOf(Language.GERMAN to model), ElapsedRealtimeClock, endSilence = end, trace = true)
            } else {
                VoskListener(mapOf(Language.GERMAN to model), ElapsedRealtimeClock, trace = true)
            }
        } else {
            null
        }
        val listener: Listener = vosk ?: AndroidListener(
            this, ElapsedRealtimeClock, preferOffline = intent.getBooleanExtra("offline", true), trace = true,
        )
        this.listener = listener as AutoCloseable
        val highscores = object : HighscoreStore {
            var stored = 0
            override suspend fun best() = stored
            override suspend fun save(score: Int) { stored = score }
        }
        val session = QuizSession(
            PositionQuiz.start(rules), speaker, listener, ElapsedRealtimeClock, highscores,
            Vocabulary.of(language), listenTimeout = timeout.seconds,
        )
        scope.launch {
            session.state.collect { quiz ->
                val v = quiz.lastVerdict ?: return@collect
                emit("session_verdict", JSONObject().put("square", v.square.toString()).put("outcome", v.outcome.name)
                    .put("responseMs", v.responseTime?.inWholeMilliseconds ?: JSONObject.NULL)
                    .put("attemptsLeft", v.attemptsLeft).put("skipReason", v.skipReason?.name ?: JSONObject.NULL)
                    .put("points", quiz.points).put("at", now()).put("net", network()))
            }
        }
        scope.launch {
            try {
                if (intent.getBooleanExtra("awaitnowifi", false)) {
                    emit("session_wait", JSONObject().put("net", network()))
                    val t0 = now()
                    val net = awaitNoWifi()
                    emit("session_nowifi", JSONObject().put("ms", now() - t0).put("net", net ?: JSONObject.NULL).put("now", network()))
                }
                val play: suspend () -> SessionResult = {
                    if (vosk != null) {
                        val t0 = now()
                        vosk.load(language)
                        emit("session_vosk", JSONObject().put("ms", now() - t0))
                    }
                    if (warmup) {
                        val t0 = now()
                        speaker.prepare()
                        emit("session_warmup", JSONObject().put("ms", now() - t0))
                    }
                    session.run()
                }
                val t0 = now()
                val result = if (intent.getBooleanExtra("focus", true)) {
                    AudioFocus(this@ProbeActivity, trace = true).hold(play)
                } else {
                    play()
                }
                emit("session_done", JSONObject().put("ms", now() - t0).put("score", result.quiz.score)
                    .put("correct", result.quiz.correct).put("mistakes", result.quiz.mistakes)
                    .put("skipped", result.quiz.skipped).put("bonus", result.quiz.timeBonus)
                    .put("net", network())
                    .put("avgMs", result.quiz.averageAnswerTime?.inWholeMilliseconds ?: JSONObject.NULL))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emit("session_error", JSONObject().put("error", e.toString()))
            } finally {
                done()
            }
        }
    }

    // --- Say mode ------------------------------------------------------------------------

    private fun startSayMode() {
        val language = if ((intent.getStringExtra("lang") ?: "de-DE").startsWith("de")) Language.GERMAN else Language.ENGLISH
        val texts = intent.getStringExtra("texts").orEmpty().split("|").map { it.trim() }.filter { it.isNotEmpty() }
        val gap = intent.getIntExtra("gap", 700).toLong()
        val rates: List<Float?> = intent.getStringExtra("rates")?.split(",")?.mapNotNull { it.trim().toFloatOrNull() }
            ?.takeIf { it.isNotEmpty() } ?: listOf(null)
        emit("say_setup", JSONObject().put("lang", language.tag).put("texts", texts.size).put("rates", rates.toString()))
        scope.launch {
            try {
                rates.forEachIndexed { round, rate ->
                    speaker?.close()
                    val speaker = TtsSpeaker(this@ProbeActivity, language, speechRate = rate, trace = true).also { speaker = it }
                    speaker.prepare()
                    if (rates.size > 1) {
                        speaker.speak("Tempo ${round + 1}.")
                        delay(gap)
                    }
                    for (text in texts) {
                        speaker.speak(text)
                        delay(gap)   // a pause for the listener, nothing waits on it
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emit("say_error", JSONObject().put("error", e.toString()))
            } finally {
                done()
            }
        }
    }

    private fun done() = emit("done", JSONObject())

    private fun typeName(type: Int) = when (type) {
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "speaker"
        AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> "earpiece"
        AudioDeviceInfo.TYPE_BUILTIN_MIC -> "mic"
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "bt_a2dp"
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "bt_sco"
        AudioDeviceInfo.TYPE_BLE_HEADSET -> "ble_headset"
        AudioDeviceInfo.TYPE_BLE_SPEAKER -> "ble_speaker"
        AudioDeviceInfo.TYPE_TELEPHONY -> "telephony"
        else -> "type$type"
    }

    companion object {
        const val TAG = "BlindChessProbe"
        private val LANGS = listOf("de-DE", "en-US")
    }
}
