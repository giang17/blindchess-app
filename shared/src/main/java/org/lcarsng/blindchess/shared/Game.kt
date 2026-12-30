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
import org.lcarsng.blindchess.core.HighscoreStore
import org.lcarsng.blindchess.core.Square
import org.lcarsng.blindchess.core.quiz.MemoryQuiz
import org.lcarsng.blindchess.core.quiz.MemoryResult
import org.lcarsng.blindchess.core.quiz.MemorySession
import org.lcarsng.blindchess.core.quiz.MovesQuiz
import org.lcarsng.blindchess.core.quiz.MovesResult
import org.lcarsng.blindchess.core.quiz.MovesSession
import org.lcarsng.blindchess.core.quiz.PositionQuiz
import org.lcarsng.blindchess.core.quiz.QuizKind
import org.lcarsng.blindchess.core.quiz.QuizSession
import org.lcarsng.blindchess.core.quiz.ReachPiece
import org.lcarsng.blindchess.core.quiz.ReachQuiz
import org.lcarsng.blindchess.core.quiz.ReachResult
import org.lcarsng.blindchess.core.quiz.ReachSession
import org.lcarsng.blindchess.core.quiz.SessionResult
import org.lcarsng.blindchess.core.speech.Command
import org.lcarsng.blindchess.core.speech.Language
import org.lcarsng.blindchess.core.speech.Listener
import org.lcarsng.blindchess.core.speech.ListenerByLanguage
import org.lcarsng.blindchess.core.speech.RenewingSpeaker
import org.lcarsng.blindchess.core.speech.TimedNoListener
import org.lcarsng.blindchess.core.speech.Speaker
import org.lcarsng.blindchess.core.speech.Heard
import org.lcarsng.blindchess.core.speech.SilentSpeaker
import org.lcarsng.blindchess.core.speech.Vocabulary
import kotlin.time.Duration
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
 * One quiz of the [Game]: its session, in progress, paused or the last one, and the result of
 * the last finished game. Each quiz keeps its own: a paused game of one quiz stays while the
 * other is played.
 */
class QuizSlot<S : Any, R : Any> internal constructor(
    val kind: QuizKind,
    internal val create: (Speaker, Listener, HighscoreStore, Language) -> S,
    internal val run: suspend (S) -> R,
    internal val isFinished: (S) -> Boolean,
) {
    internal val mutableSession = MutableStateFlow<S?>(null)
    internal val mutableResult = MutableStateFlow<R?>(null)

    /** The game in progress or the last one; null before the first. */
    val session: StateFlow<S?> = mutableSession.asStateFlow()

    /** Result of the last finished game; null while a new one runs or is paused. */
    val result: StateFlow<R?> = mutableResult.asStateFlow()

    /** A game is paused and [Game.play] goes on with it. */
    val resumable: Boolean get() = session.value?.let { !isFinished(it) } == true
}

/**
 * The game of an app: the sessions of the quizzes, the engines and the stores. The application
 * object holds it, so it outlives the screen and a new activity does not end a game.
 *
 * One quiz runs at a time, as one coroutine. [pause] cancels it; the state stays in the session
 * and [play] asks the current question again.
 *
 * @param recognizers listeners per language that replace the system recognizer (the watch:
 *   Vosk for German); called once with the trace flag of the build. They get the vocabulary of
 *   the quiz with each listening: colours and commands, or the squares of the knight, bishop, memory and moves quizzes.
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

    /** The best score of each quiz, shared with the other device. */
    val highscores = StoredHighscores(context).also { scope.launch { it.sync() } }

    /** The quiz played last; the tile and the start page offer it first. */
    val lastQuiz = LastQuizStore(context)

    private val speakers = mutableMapOf<Language, Speaker>()
    private val listener = ListenerByLanguage(AndroidListener(context, ElapsedRealtimeClock, trace = trace), recognizers(trace))
    private val focus = AudioFocus(context, trace = trace)

    /** Vibrates when listening begins, after a right or a wrong answer and when the game is over. */
    private val haptics = VibratorHaptics(context)
    private var job: Job? = null

    /** The square colour quiz. */
    val position = QuizSlot<QuizSession, SessionResult>(
        QuizKind.POSITION,
        create = { speaker, listener, highscores, language ->
            QuizSession(PositionQuiz.start(), speaker, listener, ElapsedRealtimeClock, highscores, language, haptics = haptics)
        },
        run = { it.run() },
        isFinished = { it.state.value.isFinished },
    )

    /** The knight quiz. */
    val knight = reach(ReachPiece.KNIGHT)

    /** The bishop quiz. */
    val bishop = reach(ReachPiece.BISHOP)

    private fun reach(piece: ReachPiece) = QuizSlot<ReachSession, ReachResult>(
        piece.quiz,
        create = { speaker, listener, highscores, language ->
            ReachSession(ReachQuiz.start(piece), speaker, listener, ElapsedRealtimeClock, highscores, language, haptics = haptics)
        },
        run = { it.run() },
        isFinished = { it.state.value.isFinished },
    )

    /** The memory quiz. */
    val memory = QuizSlot<MemorySession, MemoryResult>(
        QuizKind.MEMORY,
        create = { speaker, listener, highscores, language ->
            MemorySession(MemoryQuiz.start(), speaker, listener, ElapsedRealtimeClock, highscores, language, haptics = haptics)
        },
        run = { it.run() },
        isFinished = { it.state.value.isFinished },
    )

    /** The moves quiz. */
    val moves = QuizSlot<MovesSession, MovesResult>(
        QuizKind.MOVES,
        create = { speaker, listener, highscores, language ->
            MovesSession(MovesQuiz.start(), speaker, listener, ElapsedRealtimeClock, highscores, language, haptics = haptics)
        },
        run = { it.run() },
        isFinished = { it.state.value.isFinished },
    )

    /** The game of [kind]: its session, its result, whether it is paused. */
    fun slot(kind: QuizKind): QuizSlot<*, *> = when (kind) {
        QuizKind.POSITION -> position
        QuizKind.KNIGHT -> knight
        QuizKind.BISHOP -> bishop
        QuizKind.MEMORY -> memory
        QuizKind.MOVES -> moves
    }

    private val mutableActive = MutableStateFlow<QuizKind?>(null)
    private val mutablePlaying = MutableStateFlow(false)
    private val mutableByVoice = MutableStateFlow(true)

    /** The quiz that is speaking or listening; null while none is. */
    val active: StateFlow<QuizKind?> = mutableActive.asStateFlow()

    /** True while a quiz is speaking or listening. */
    val playing: StateFlow<Boolean> = mutablePlaying.asStateFlow()

    private val mutableProblem = MutableStateFlow<String?>(null)

    /** Why speech does not work, to show to the player; until the next [play]. */
    val problem: StateFlow<String?> = mutableProblem.asStateFlow()

    private fun speaker(language: Language) =
        speakers.getOrPut(language) { RenewingSpeaker { TtsSpeaker(context, language, trace = trace) } }

    /**
     * A game by voice, or by buttons only: then no voice and no microphone, each text stays on
     * screen for as long as reading it takes, the time to answer runs as by voice, and music goes on
     * (user 03.12.2026, phone and watch).
     * Set by each [play], so a paused game goes on in the mode chosen since. The screens go by
     * this, not by the setting: without the microphone a game runs by buttons whatever is set.
     */
    val byVoice: StateFlow<Boolean> = mutableByVoice.asStateFlow()
    private val silent = SilentSpeaker()

    /** What a session speaks with: the voice of [language], or [silent]. */
    private fun sessionSpeaker(language: Language) = object : Speaker {
        override suspend fun speak(text: String) = if (byVoice.value) speaker(language).speak(text) else silent.speak(text)
    }

    /** What a session listens with: the recognizers, or nothing until the time is up ([TimedNoListener]). */
    private val sessionListener = object : Listener {
        override suspend fun listen(vocabulary: Vocabulary, timeout: Duration): Heard =
            (if (byVoice.value) listener else TimedNoListener).listen(vocabulary, timeout)

        override suspend fun prepare(language: Language) {
            if (byVoice.value) listener.prepare(language)
        }
    }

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
                speaker(language).prepare()
            } catch (e: VoiceException) {
                // A question that starts meanwhile cuts the warm-up off; real trouble shows in play().
            }
        }
    }

    /**
     * Starts a new game of [kind], or resumes the one that was paused. [listen] false: buttons
     * (and taps) only, without a voice, the texts only on screen. [problem] says why, if that is
     * not what the player chose. Nothing happens while a quiz is playing.
     */
    fun play(kind: QuizKind, language: Language, listen: Boolean, problem: String? = null) {
        if (job != null) return
        mutableProblem.value = problem
        start(slot(kind), language, listen)
    }

    private fun <S : Any, R : Any> start(slot: QuizSlot<S, R>, language: Language, listen: Boolean) {
        mutableByVoice.value = listen
        val current = slot.session.value?.takeUnless(slot.isFinished)
            ?: slot.create(sessionSpeaker(language), sessionListener, highscores.of(slot.kind), language).also {
                slot.mutableSession.value = it
                slot.mutableResult.value = null
            }
        scope.launch { lastQuiz.set(slot.kind) }
        // Lazy, so `job` is set before the coroutine can end.
        val started = scope.launch(start = CoroutineStart.LAZY) {
            try {
                // By voice, music pauses for the game and comes back when it ends or is paused.
                slot.mutableResult.value = if (listen) {
                    focus.hold {
                        // No question before the recognizer is ready: on the watch an answer given
                        // while the Vosk model was still loading (7 s) was lost (02.12.2026).
                        listener.prepare(language)
                        slot.run(current)
                    }
                } else {
                    slot.run(current)
                }
            } catch (e: VoiceException) {
                mutableProblem.value = e.message
            } finally {
                job = null
                mutableActive.value = null
                mutablePlaying.value = false
            }
        }
        job = started
        mutableActive.value = slot.kind
        mutablePlaying.value = true
        started.start()
    }

    fun pause() {
        job?.cancel()
    }

    /** Drops a paused game of [kind]. Not while a quiz is playing. */
    fun newGame(kind: QuizKind) {
        if (job != null) return
        val slot = slot(kind)
        slot.mutableSession.value = null
        slot.mutableResult.value = null
    }

    /** A button of the quiz that is playing: a colour, repeat or skip. */
    fun press(command: Command) {
        when (active.value) {
            QuizKind.POSITION -> position.session.value?.press(command)
            QuizKind.KNIGHT -> knight.session.value?.press(command)
            QuizKind.BISHOP -> bishop.session.value?.press(command)
            QuizKind.MEMORY -> memory.session.value?.press(command)
            QuizKind.MOVES -> moves.session.value?.press(command)
            null -> Unit
        }
    }

    /** A square tapped on the board of the knight, bishop, memory or moves quiz: an answer like a spoken square. */
    fun tap(square: Square) {
        when (active.value) {
            QuizKind.KNIGHT -> knight.session.value?.tap(square)
            QuizKind.BISHOP -> bishop.session.value?.tap(square)
            QuizKind.MEMORY -> memory.session.value?.tap(square)
            QuizKind.MOVES -> moves.session.value?.tap(square)
            else -> Unit
        }
    }
}
