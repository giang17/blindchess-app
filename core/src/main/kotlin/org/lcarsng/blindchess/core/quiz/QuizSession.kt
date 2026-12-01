package org.lcarsng.blindchess.core.quiz

import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.selects.select
import org.lcarsng.blindchess.core.Clock
import org.lcarsng.blindchess.core.HighscoreStore
import org.lcarsng.blindchess.core.Square
import org.lcarsng.blindchess.core.SquareColor
import org.lcarsng.blindchess.core.speech.AnswerParser
import org.lcarsng.blindchess.core.speech.Command
import org.lcarsng.blindchess.core.speech.Heard
import org.lcarsng.blindchess.core.speech.Language
import org.lcarsng.blindchess.core.speech.Listener
import org.lcarsng.blindchess.core.speech.Speaker
import org.lcarsng.blindchess.core.speech.Vocabulary
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * What the session is doing right now, for the user interface (a ring that runs down while
 * listening, a text). It is only published; nothing in the flow reads it.
 */
sealed interface Stage {
    /** Not running: before the game, paused, or over. */
    data object Idle : Stage

    /** The question for [square] is being spoken. */
    data class Asking(val square: Square) : Stage

    /**
     * Waiting for the answer to [square] since [sinceMillis] ([Clock] time, the end of the
     * question). The listener gives up [timeout] later.
     */
    data class Listening(val square: Square, val sinceMillis: Long, val timeout: Duration) : Stage

    /** The feedback to the last reply is being spoken; see [PositionQuiz.lastVerdict]. */
    data object Feedback : Stage

    /** The game is over and the result is being spoken. */
    data object Closing : Stage
}

/** Outcome of a finished [QuizSession.run]. */
data class SessionResult(val quiz: PositionQuiz, val previousBest: Int, val newHighscore: Boolean)

/**
 * Plays the position quiz by voice: speak the question, listen, evaluate, speak the feedback.
 *
 * One move is one sequence of suspending calls in one coroutine, so speaking and listening can
 * never overlap and there is nothing to synchronise: no flags, no debouncing, no delays.
 * The answer time runs from the end of the question to the first sound of the answer, so it
 * depends neither on the length of the question nor on how fast the recognizer is.
 *
 * Cancelling [run] (pause, screen off, leaving) stops speaking or listening at once. [state] is
 * only replaced after a reply has been evaluated, so it stays as it was before the interrupted
 * move; calling [run] again asks the current square again.
 *
 * Answers can also come from buttons ([press]). A press answers the current question at once,
 * also while it is still being spoken, and stops speaking and listening. A [Listener] that
 * never returns ([org.lcarsng.blindchess.core.speech.NoListener]) makes a game by buttons only.
 *
 * Call [run] from one coroutine at a time.
 */
class QuizSession(
    initial: PositionQuiz,
    private val speaker: Speaker,
    private val listener: Listener,
    private val clock: Clock,
    private val highscores: HighscoreStore,
    private val vocabulary: Vocabulary = Vocabulary.GERMAN,
    private val phrases: Phrases = Phrases.of(vocabulary.language),
    private val listenTimeout: Duration = 8.seconds,
) {
    constructor(
        initial: PositionQuiz,
        speaker: Speaker,
        listener: Listener,
        clock: Clock,
        highscores: HighscoreStore,
        language: Language,
    ) : this(initial, speaker, listener, clock, highscores, Vocabulary.of(language))

    private val parser = AnswerParser(vocabulary)
    private val mutableState = MutableStateFlow(initial)

    /** The latest button press that no question has taken yet. */
    private val buttons = Channel<Command>(Channel.CONFLATED)

    /** Where the answer to one question came from. */
    private sealed interface Answer {
        data class Voice(val heard: Heard) : Answer
        data class Button(val command: Command, val atMillis: Long) : Answer
    }

    /**
     * A button was pressed. It answers the question that is being asked right now; a press
     * outside a question (during the feedback, after the game) has no effect.
     */
    fun press(command: Command) {
        buttons.trySend(command)
    }

    /** The quiz as it is now, for the user interface. */
    val state: StateFlow<PositionQuiz> = mutableState.asStateFlow()

    private val mutableStage = MutableStateFlow<Stage>(Stage.Idle)

    /** What the session is doing right now, for the user interface. */
    val stage: StateFlow<Stage> = mutableStage.asStateFlow()

    /** Plays until the game is over, then compares and saves the highscore. */
    suspend fun run(): SessionResult {
        try {
            while (true) {
                val quiz = mutableState.value
                val square = quiz.currentSquare ?: break
                val next = quiz.evaluate(ask(square))
                mutableState.value = next
                mutableStage.value = Stage.Feedback
                speaker.speak(phrases.feedback(next))
            }
            val quiz = mutableState.value
            val previousBest = highscores.best()
            val newHighscore = quiz.isNewHighscore(previousBest)
            if (newHighscore) highscores.save(quiz.score)
            mutableStage.value = Stage.Closing
            speaker.speak(phrases.finished(quiz, newHighscore))
            return SessionResult(quiz, previousBest, newHighscore)
        } finally {
            mutableStage.value = Stage.Idle
        }
    }

    /** Asks for [square] until there is a reply; "repeat" asks again without using an attempt. */
    private suspend fun ask(square: Square): Reply {
        while (true) {
            // A press from before this question does not answer it: take it out.
            buttons.tryReceive()

            var askedAt: Long? = null // end of the question; null while it is still being spoken
            mutableStage.value = Stage.Asking(square)
            val answer = coroutineScope {
                val voice = async {
                    speaker.speak(phrases.question(square))
                    askedAt = clock.nowMillis().also {
                        mutableStage.value = Stage.Listening(square, it, listenTimeout)
                    }
                    listener.listen(vocabulary, listenTimeout)
                }
                val first = select {
                    voice.onAwait { Answer.Voice(it) }
                    buttons.onReceive { Answer.Button(it, clock.nowMillis()) }
                }
                voice.cancel() // a press stops speaking and listening
                first
            }

            val command: Command
            val responseTime: Duration
            when (answer) {
                is Answer.Button -> {
                    command = answer.command
                    // Pressed before the question ended: no time has passed yet.
                    responseTime = (answer.atMillis - (askedAt ?: answer.atMillis)).coerceAtLeast(0).milliseconds
                }
                is Answer.Voice -> when (val heard = answer.heard) {
                    Heard.Silence, is Heard.Failure -> return Reply.Silence
                    is Heard.Speech -> {
                        command = parser.parse(heard.candidates.map { it.text }) ?: return Reply.Unrecognized
                        responseTime = responseTime(checkNotNull(askedAt), heard)
                    }
                }
            }
            when (command) {
                Command.REPEAT -> continue
                Command.SKIP -> return Reply.Skip
                Command.WHITE -> return Reply.Color(SquareColor.WHITE, responseTime)
                Command.BLACK -> return Reply.Color(SquareColor.BLACK, responseTime)
            }
        }
    }

    private fun responseTime(askedAt: Long, heard: Heard.Speech): Duration {
        val firstSound = heard.speechStartMillis ?: clock.nowMillis()
        return (firstSound - askedAt).coerceAtLeast(0).milliseconds
    }
}
