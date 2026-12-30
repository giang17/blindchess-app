package org.lcarsng.blindchess.core.quiz

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.lcarsng.blindchess.core.Clock
import org.lcarsng.blindchess.core.Haptics
import org.lcarsng.blindchess.core.Pulse
import org.lcarsng.blindchess.core.HighscoreStore
import org.lcarsng.blindchess.core.Square
import org.lcarsng.blindchess.core.speech.Command
import org.lcarsng.blindchess.core.speech.Language
import org.lcarsng.blindchess.core.speech.Listener
import org.lcarsng.blindchess.core.speech.SquareAnswer
import org.lcarsng.blindchess.core.speech.SquareParser
import org.lcarsng.blindchess.core.speech.Speaker
import org.lcarsng.blindchess.core.speech.Vocabulary
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** Outcome of a finished [ReachSession.run]. */
data class ReachResult(val quiz: ReachQuiz, val previousBest: Int, val newHighscore: Boolean)

/**
 * Plays the reach quiz (knight or bishop) by voice and taps, with the same flow as
 * [QuizSession] (the [Prompter]): speak, listen, evaluate, speak.
 *
 * A position takes several answers: the question names the piece, then the session listens
 * until the position is solved, skipped or the game is lost. Within a position the feedback to
 * an answer ("Richtig: e5. Noch 5.") is spoken as [Stage.Feedback] and listening follows it at
 * once; the answer time runs from the end of the feedback. A tap or a button during the feedback
 * answers at once and stops it; its time counts from the start of the feedback. "Repeat" asks
 * the question again with the squares found so far. Once a position is done, its feedback is
 * spoken on its own, its board stays for [ReachPiece.review] ([Stage.Review], the bishop: the
 * squares not named are shown) and the next question follows.
 *
 * Cancelling [run] keeps [state] as it was after the last evaluated answer; calling [run]
 * again asks the current position again, with the squares found so far.
 *
 * Call [run] from one coroutine at a time.
 *
 * @param haptics vibrates when listening begins, after a right or a wrong answer and when the game
 *   is over ([org.lcarsng.blindchess.core.Pulse])
 * @param listenTimeout time to think and answer before "time's up": 12 s, longer than the 8 s of
 *   the colour quiz, since finding a knight square takes thought (user 02.12.2026)
 */
class ReachSession(
    initial: ReachQuiz,
    speaker: Speaker,
    listener: Listener,
    private val clock: Clock,
    private val highscores: HighscoreStore,
    language: Language = Language.GERMAN,
    private val phrases: ReachPhrases = ReachPhrases.of(language),
    listenTimeout: Duration = 12.seconds,
    private val haptics: Haptics = Haptics.NONE,
) {
    private val vocabulary = Vocabulary.squares(language)
    private val parser = SquareParser(vocabulary)
    private val mutableState = MutableStateFlow(initial)
    private val captioned = CaptionedSpeaker(speaker)
    private val mutableStage = MutableStateFlow<Stage>(Stage.Idle)
    private val prompter = Prompter<SquarePress>(captioned, listener, clock, listenTimeout, mutableStage, haptics)

    /** The quiz as it is now, for the user interface. */
    val state: StateFlow<ReachQuiz> = mutableState.asStateFlow()

    /** What the session is doing right now, for the user interface. */
    val stage: StateFlow<Stage> = mutableStage.asStateFlow()

    /** The text being spoken, or spoken last while the player answers; null while not running. */
    val caption: StateFlow<String?> = captioned.caption

    /**
     * Repeat or skip was pressed. Like [tap], it answers while a question or the feedback
     * within a position is spoken or listened to; at other times it has no effect.
     */
    fun press(command: Command) {
        prompter.press(SquarePress.Button(command))
    }

    /**
     * A square was tapped on the board: an answer like a spoken square. A tap on a square that was
     * already wrong in this position has no effect: a double tap by accident would cost two of the
     * three mistakes. Said again, it counts again.
     */
    fun tap(square: Square) {
        if (square in mutableState.value.wrong) return
        prompter.press(SquarePress.Tap(square))
    }

    /** Plays until the game is over; the highscore is saved with the last answer, before its feedback. */
    suspend fun run(): ReachResult {
        // Set with the last answer; null after the loop only if the game was over before this run.
        var settled: FinalScore? = null
        try {
            // The feedback to the last answer while its position goes on; spoken before listening.
            var followUp: String? = null
            while (true) {
                val quiz = mutableState.value
                val square = quiz.currentSquare ?: break
                val next = quiz.evaluate(ask(square, followUp))
                mutableState.value = next
                next.lastVerdict?.named?.let(::pulseOf)?.let(haptics::pulse)
                val feedback = phrases.feedback(next)
                if (!next.isFinished && next.position == quiz.position) {
                    followUp = feedback
                } else {
                    followUp = null
                    mutableStage.value = Stage.Feedback
                    if (next.isFinished) settled = highscores.settle(next.score, next::isNewHighscore)
                    captioned.speak(feedback)
                    if (next.lastVerdict?.positionDone == true) review(next.piece.review)
                }
            }
            val quiz = mutableState.value
            val (previousBest, newHighscore) = settled ?: highscores.settle(quiz.score, quiz::isNewHighscore)
            mutableStage.value = Stage.Closing
            haptics.pulse(Pulse.FINISHED)
            captioned.speak(phrases.finished(quiz, newHighscore))
            return ReachResult(quiz, previousBest, newHighscore)
        } finally {
            mutableStage.value = Stage.Idle
            captioned.clear()
        }
    }

    /** The board of the position just finished stays on screen for [pause], without speech. */
    private suspend fun review(pause: Duration) {
        if (pause <= Duration.ZERO) return
        mutableStage.value = Stage.Review(clock.nowMillis(), pause)
        clock.sleep(pause)
    }

    /**
     * Speaks [followUp] (or the question) and listens until there is a reply; "repeat" asks the
     * question again without counting as an attempt.
     */
    private suspend fun ask(square: Square, followUp: String?): SquaresReply {
        var feedback = followUp
        while (true) {
            val answer = if (feedback != null) {
                prompter.ask(feedback, square, vocabulary, speaking = Stage.Feedback, earlyPressTimesFromStart = true)
            } else {
                prompter.ask(phrases.question(mutableState.value), square, vocabulary)
            }
            feedback = null
            val responseTime: Duration
            val said: SquareAnswer
            when (answer) {
                Answer.Silence -> return SquaresReply.Silence
                Answer.Failed -> return SquaresReply.Failed
                is Answer.Spoken -> {
                    said = parser.parse(answer.candidates) ?: return SquaresReply.Unrecognized
                    responseTime = answer.responseTime
                }
                is Answer.Pressed -> {
                    said = when (val press = answer.button) {
                        is SquarePress.Button -> SquareAnswer.Said(press.command)
                        is SquarePress.Tap -> SquareAnswer.Squares(listOf(press.square))
                    }
                    responseTime = answer.responseTime
                }
            }
            when (said) {
                is SquareAnswer.Squares -> return SquaresReply.Squares(said.squares, responseTime)
                is SquareAnswer.Said -> when (said.command) {
                    Command.REPEAT -> continue
                    Command.SKIP -> return SquaresReply.Skip
                    // No colours in this quiz; a stray colour button is no answer.
                    Command.WHITE, Command.BLACK -> continue
                }
            }
        }
    }
}
