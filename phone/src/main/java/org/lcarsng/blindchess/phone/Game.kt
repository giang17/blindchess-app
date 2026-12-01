package org.lcarsng.blindchess.phone

import android.app.Application
import android.content.Context
import android.content.pm.ApplicationInfo
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import org.lcarsng.blindchess.core.quiz.PositionQuiz
import org.lcarsng.blindchess.core.quiz.QuizSession
import org.lcarsng.blindchess.core.quiz.SessionResult
import org.lcarsng.blindchess.core.speech.Command
import org.lcarsng.blindchess.core.speech.Language
import org.lcarsng.blindchess.core.speech.NoListener
import org.lcarsng.blindchess.voice.AndroidListener
import org.lcarsng.blindchess.voice.AudioFocus
import org.lcarsng.blindchess.voice.ElapsedRealtimeClock
import org.lcarsng.blindchess.voice.TtsSpeaker
import org.lcarsng.blindchess.voice.VoiceException

/** Everything is wired by hand here; the app object lives as long as the process. */
class BlindChessApp : Application() {
    val game by lazy { Game(this) }
}

/**
 * The game of the phone app: the session, the engines and the stores. It outlives the screen,
 * so turning the phone does not end a game.
 *
 * The quiz runs as one coroutine. [pause] cancels it; the state stays in the session and [play]
 * asks the current square again.
 */
class Game(private val context: Context) {

    private val scope = MainScope()
    private val trace = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0

    val settings = SettingsStore(context)
    val highscores = StoredHighscores(context)

    private val speakers = mutableMapOf<Language, TtsSpeaker>()
    private val listener = AndroidListener(context, ElapsedRealtimeClock, trace = trace)
    private val focus = AudioFocus(context, trace = trace)
    private var job: Job? = null

    /** The game in progress or the last one; null before the first. */
    var session by mutableStateOf<QuizSession?>(null)
        private set

    /** True while the quiz is speaking or listening. */
    var playing by mutableStateOf(false)
        private set

    /** Result of the last finished game. */
    var result by mutableStateOf<SessionResult?>(null)
        private set

    /** Why speech does not work, to show to the player. */
    var problem by mutableStateOf<String?>(null)

    private fun speaker(language: Language) =
        speakers.getOrPut(language) { TtsSpeaker(context, language, trace = trace) }

    /** Loads the voice, so the first question is not late. */
    fun warmUp(language: Language) {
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
        problem = null
        val current = session?.takeUnless { it.state.value.isFinished }
            ?: QuizSession(
                PositionQuiz.start(), speaker(language), if (listen) listener else NoListener,
                ElapsedRealtimeClock, highscores, language,
            ).also {
                session = it
                result = null
            }
        // Lazy, so `job` is set before the coroutine can end.
        val started = scope.launch(start = CoroutineStart.LAZY) {
            try {
                // Music pauses for the game and comes back when it ends or is paused.
                result = focus.hold { current.run() }
            } catch (e: VoiceException) {
                problem = e.message
            } finally {
                job = null
                playing = false
            }
        }
        job = started
        playing = true
        started.start()
    }

    fun pause() {
        job?.cancel()
    }

    /** Drops a paused game. */
    fun newGame() {
        if (job != null) return
        session = null
        result = null
    }

    fun press(command: Command) {
        session?.press(command)
    }
}
