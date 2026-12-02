package org.lcarsng.blindchess.shared

import android.content.Context
import android.content.pm.ApplicationInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.lcarsng.blindchess.core.quiz.PositionQuiz
import org.lcarsng.blindchess.core.quiz.QuizSession
import org.lcarsng.blindchess.core.quiz.SessionResult
import org.lcarsng.blindchess.core.speech.Command
import org.lcarsng.blindchess.core.speech.Language
import org.lcarsng.blindchess.core.speech.Listener
import org.lcarsng.blindchess.core.speech.ListenerByLanguage
import org.lcarsng.blindchess.core.speech.NoListener
import org.lcarsng.blindchess.voice.AndroidListener
import org.lcarsng.blindchess.voice.AudioFocus
import org.lcarsng.blindchess.voice.ElapsedRealtimeClock
import org.lcarsng.blindchess.voice.TraceFile
import org.lcarsng.blindchess.voice.TtsSpeaker
import org.lcarsng.blindchess.voice.VoiceException
import org.lcarsng.blindchess.voice.VoiceTrace
import org.lcarsng.blindchess.voice.traceNetwork
import java.io.File

/**
 * The game of an app: the session, the engines and the stores. The application object holds it,
 * so it outlives the screen and a new activity does not end a game.
 *
 * The quiz runs as one coroutine. [pause] cancels it; the state stays in the session and [play]
 * asks the current square again.
 *
 * @param recognizers listeners per language that replace the system recognizer (the watch:
 *   Vosk for German); called once with the trace flag of the build
 */
class Game(
    private val context: Context,
    recognizers: (trace: Boolean) -> Map<Language, Listener> = { emptyMap() },
) {

    private val scope = MainScope()
    private val trace = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0

    init {
        // Debug builds keep the trace in a file and note the network: a skipped question can be
        // read after the fact, logcat on the watch reaches back only minutes.
        if (trace) {
            VoiceTrace.sink = TraceFile(File(context.filesDir, "voice-trace.log"))::write
            traceNetwork(context)
        }
    }

    val settings = SettingsStore(context)
    val highscores = StoredHighscores(context).also { scope.launch { it.sync() } }

    private val speakers = mutableMapOf<Language, TtsSpeaker>()
    private val listener = ListenerByLanguage(AndroidListener(context, ElapsedRealtimeClock, trace = trace), recognizers(trace))
    private val focus = AudioFocus(context, trace = trace)
    private var job: Job? = null

    private val mutableSession = MutableStateFlow<QuizSession?>(null)
    private val mutablePlaying = MutableStateFlow(false)
    private val mutableResult = MutableStateFlow<SessionResult?>(null)

    /** The game in progress or the last one; null before the first. */
    val session: StateFlow<QuizSession?> = mutableSession.asStateFlow()

    /** True while the quiz is speaking or listening. */
    val playing: StateFlow<Boolean> = mutablePlaying.asStateFlow()

    /** Result of the last finished game. */
    val result: StateFlow<SessionResult?> = mutableResult.asStateFlow()

    /** Why speech does not work, to show to the player. */
    val problem = MutableStateFlow<String?>(null)

    private fun speaker(language: Language) =
        speakers.getOrPut(language) { TtsSpeaker(context, language, trace = trace) }

    /** Loads the voice and the recognizer, so the first question is not late. Not during a game. */
    fun warmUp(language: Language) {
        if (job != null) return
        // Its own coroutine: a model takes seconds to load (Vosk on the watch: 5.5 s) and must
        // not hold up the voice; a game that starts meanwhile waits for it in listen().
        scope.launch {
            try {
                listener.prepare(language)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Shows in the game as a failed listening attempt.
            }
        }
        scope.launch {
            try {
                speaker(language).warmUp()
            } catch (e: VoiceException) {
                // A question that starts meanwhile cuts the warm-up off; real trouble shows in play().
            }
        }
    }

    /** Starts a new game, or resumes the one that was paused. [listen] false: buttons only. */
    fun play(language: Language, listen: Boolean) {
        if (job != null) return
        problem.value = null
        val current = session.value?.takeUnless { it.state.value.isFinished }
            ?: QuizSession(
                PositionQuiz.start(), speaker(language), if (listen) listener else NoListener,
                ElapsedRealtimeClock, highscores, language,
            ).also {
                mutableSession.value = it
                mutableResult.value = null
            }
        // Lazy, so `job` is set before the coroutine can end.
        val started = scope.launch(start = CoroutineStart.LAZY) {
            try {
                // Music pauses for the game and comes back when it ends or is paused.
                mutableResult.value = focus.hold {
                    // No question before the recognizer is ready: on the watch an answer given
                    // while the Vosk model was still loading (7 s) was lost (02.12.2026).
                    if (listen) listener.prepare(language)
                    current.run()
                }
            } catch (e: VoiceException) {
                problem.value = e.message
            } finally {
                job = null
                mutablePlaying.value = false
            }
        }
        job = started
        mutablePlaying.value = true
        started.start()
    }

    fun pause() {
        job?.cancel()
    }

    /** Drops a paused game. */
    fun newGame() {
        if (job != null) return
        mutableSession.value = null
        mutableResult.value = null
    }

    fun press(command: Command) {
        session.value?.press(command)
    }
}
