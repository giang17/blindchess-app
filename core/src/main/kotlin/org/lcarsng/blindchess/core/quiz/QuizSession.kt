package org.lcarsng.blindchess.core.quiz

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.lcarsng.blindchess.core.Clock
import org.lcarsng.blindchess.core.Haptics
import org.lcarsng.blindchess.core.Pulse
import org.lcarsng.blindchess.core.HighscoreStore
import org.lcarsng.blindchess.core.Square
import org.lcarsng.blindchess.core.SquareColor
import org.lcarsng.blindchess.core.speech.AnswerParser
import org.lcarsng.blindchess.core.speech.Command
import org.lcarsng.blindchess.core.speech.Language
import org.lcarsng.blindchess.core.speech.Listener
import org.lcarsng.blindchess.core.speech.Speaker
import org.lcarsng.blindchess.core.speech.Vocabulary
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * What the session is doing right now, for the user interface (a ring that runs down while
 * listening, a text). It is only published; nothing in the flow reads it.
 */
sealed interface Stage {
    /** Not running: before the game, paused, or over. */
    data object Idle : Stage

    /** The question for [square] is being spoken (in the knight quiz: the knight's square). */
    data class Asking(val square: Square) : Stage

    /**
     * Waiting for the answer to [square] since [sinceMillis] ([Clock] time, the end of the
     * question or, in the knight quiz, of the feedback). The listener gives up [timeout] later.
     */
    data class Listening(val square: Square, val sinceMillis: Long, val timeout: Duration) : Stage

    /**
     * The feedback to the last reply is being spoken; see [PositionQuiz.lastVerdict] or
     * [ReachQuiz.lastVerdict]. In the reach quiz, while the position is not done, the player
     * may answer during it (a tap stops it) and listening follows it.
     */
    data object Feedback : Stage

    /** The game is over and the result is being spoken. */
    data object Closing : Stage

    /**
     * Memory quiz: the pieces of the round are being shown, the first [visible] of
     * [MemoryQuiz.placed] are on screen (0 while the round is introduced). While the newest one
     * is announced [pauseSinceMillis] is null; then the player has [pause] from
     * [pauseSinceMillis] ([Clock] time) to memorize it.
     */
    data class Showing(
        val visible: Int,
        val pauseSinceMillis: Long? = null,
        val pause: Duration = Duration.ZERO,
    ) : Stage

    /**
     * Moves and bishop quiz: the feedback that ended a question, or the result of the game (moves
     * quiz), has been said; the board with the verdict stays on screen from [sinceMillis]
     * ([Clock] time) for [pause].
     */
    data class Review(val sinceMillis: Long, val pause: Duration) : Stage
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
 * Asking, listening, buttons and the answer time are the [Prompter], shared with [ReachSession].
 *
 * Call [run] from one coroutine at a time.
 *
 * @param haptics vibrates when listening begins, after a right or a wrong answer and when the game
 *   is over ([org.lcarsng.blindchess.core.Pulse])
 */
class QuizSession(
    initial: PositionQuiz,
    speaker: Speaker,
    listener: Listener,
    clock: Clock,
    private val highscores: HighscoreStore,
    private val vocabulary: Vocabulary = Vocabulary.GERMAN,
    private val phrases: Phrases = Phrases.of(vocabulary.language),
    listenTimeout: Duration = 8.seconds,
    private val haptics: Haptics = Haptics.NONE,
) {
    constructor(
        initial: PositionQuiz,
        speaker: Speaker,
        listener: Listener,
        clock: Clock,
        highscores: HighscoreStore,
        language: Language,
        haptics: Haptics = Haptics.NONE,
    ) : this(initial, speaker, listener, clock, highscores, Vocabulary.of(language), haptics = haptics)

    private val parser = AnswerParser(vocabulary)
    private val mutableState = MutableStateFlow(initial)
    private val captioned = CaptionedSpeaker(speaker)
    private val mutableStage = MutableStateFlow<Stage>(Stage.Idle)
    private val prompter = Prompter<Command>(captioned, listener, clock, listenTimeout, mutableStage, haptics)

    /**
     * A button was pressed. It answers the question that is being asked right now; a press
     * outside a question (during the feedback, after the game) has no effect.
     */
    fun press(command: Command) {
        prompter.press(command)
    }

    /** The quiz as it is now, for the user interface. */
    val state: StateFlow<PositionQuiz> = mutableState.asStateFlow()

    /** What the session is doing right now, for the user interface. */
    val stage: StateFlow<Stage> = mutableStage.asStateFlow()

    /** The text being spoken, or spoken last while the player answers; null while not running. */
    val caption: StateFlow<String?> = captioned.caption

    /** Plays until the game is over; the highscore is saved with the last answer, before its feedback. */
    suspend fun run(): SessionResult {
        // Set with the last answer; null after the loop only if the game was over before this run.
        var settled: FinalScore? = null
        try {
            while (true) {
                val quiz = mutableState.value
                val square = quiz.currentSquare ?: break
                val next = quiz.evaluate(ask(square))
                mutableState.value = next
                next.lastVerdict?.outcome?.pulse?.let(haptics::pulse)
                mutableStage.value = Stage.Feedback
                if (next.isFinished) settled = highscores.settle(next.score, next::isNewHighscore)
                captioned.speak(phrases.feedback(next))
            }
            val quiz = mutableState.value
            val (previousBest, newHighscore) = settled ?: highscores.settle(quiz.score, quiz::isNewHighscore)
            mutableStage.value = Stage.Closing
            haptics.pulse(Pulse.FINISHED)
            captioned.speak(phrases.finished(quiz, newHighscore))
            return SessionResult(quiz, previousBest, newHighscore)
        } finally {
            mutableStage.value = Stage.Idle
            captioned.clear()
        }
    }

    /** Asks for [square] until there is a reply; "repeat" asks again without using an attempt. */
    private suspend fun ask(square: Square): Reply {
        while (true) {
            val command: Command
            val responseTime: Duration
            when (val answer = prompter.ask(phrases.question(square), square, vocabulary)) {
                Answer.Silence -> return Reply.Silence
                Answer.Failed -> return Reply.Failed
                is Answer.Spoken -> {
                    command = parser.parse(answer.candidates) ?: return Reply.Unrecognized
                    responseTime = answer.responseTime
                }
                is Answer.Pressed -> {
                    command = answer.button
                    responseTime = answer.responseTime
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
}
