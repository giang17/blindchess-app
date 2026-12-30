package org.lcarsng.blindchess.core.quiz

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.lcarsng.blindchess.core.Clock
import org.lcarsng.blindchess.core.Haptics
import org.lcarsng.blindchess.core.Pulse
import org.lcarsng.blindchess.core.HighscoreStore
import org.lcarsng.blindchess.core.PlacedPiece
import org.lcarsng.blindchess.core.Square
import org.lcarsng.blindchess.core.speech.Command
import org.lcarsng.blindchess.core.speech.Language
import org.lcarsng.blindchess.core.speech.Listener
import org.lcarsng.blindchess.core.speech.Speaker
import org.lcarsng.blindchess.core.speech.SquareAnswer
import org.lcarsng.blindchess.core.speech.SquareParser
import org.lcarsng.blindchess.core.speech.Vocabulary
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** Outcome of a finished [MovesSession.run]. */
data class MovesResult(val quiz: MovesQuiz, val previousBest: Int, val newHighscore: Boolean)

/**
 * Plays the moves quiz by voice and taps: each round shows its pieces as [MemorySession] does
 * ([Stage.Showing] with one more piece visible, then a pause on the [Clock]), then asks one of
 * them as [ReachSession] asks a knight: the feedback to an answer within a question is spoken
 * as [Stage.Feedback] and listening follows at once; "repeat" asks again with the squares found
 * so far; once the question is done, its feedback is spoken on its own, its board stays for
 * [MovesRules.review] ([Stage.Review], also after the result of the game) and the next round
 * follows.
 *
 * Cancelling [run] while the pieces are shown shows them again on the next [run]; cancelling it
 * while asking asks the same piece again, with the squares found so far.
 *
 * Call [run] from one coroutine at a time.
 *
 * @param haptics vibrates when listening begins, after a right or a wrong answer and when the game
 *   is over ([org.lcarsng.blindchess.core.Pulse])
 * @param listenTimeout 12 s as in the knight quiz: finding a square takes thought
 */
class MovesSession(
    initial: MovesQuiz,
    speaker: Speaker,
    listener: Listener,
    private val clock: Clock,
    private val highscores: HighscoreStore,
    language: Language = Language.GERMAN,
    private val phrases: MovesPhrases = MovesPhrases.of(language),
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
    val state: StateFlow<MovesQuiz> = mutableState.asStateFlow()

    /** What the session is doing right now, for the user interface. */
    val stage: StateFlow<Stage> = mutableStage.asStateFlow()

    /** The text being spoken, or spoken last while the player answers; null while not running. */
    val caption: StateFlow<String?> = captioned.caption

    /**
     * Repeat or skip was pressed. Like [tap], it answers while a question or the feedback within
     * a question is spoken or listened to; at other times it has no effect.
     */
    fun press(command: Command) {
        prompter.press(SquarePress.Button(command))
    }

    /**
     * A square was tapped on the board: an answer like a spoken square. A tap on a square that was
     * already wrong in this question has no effect: a double tap by accident would cost two of the
     * three mistakes. Said again, it counts again.
     */
    fun tap(square: Square) {
        if (square in mutableState.value.wrong) return
        prompter.press(SquarePress.Tap(square))
    }

    /** Plays until the game is over; the highscore is saved with the last answer, before its feedback. */
    suspend fun run(): MovesResult {
        // Set with the last answer; null after the loop only if the game was over before this run.
        var settled: FinalScore? = null
        try {
            // The feedback to the last answer while its question goes on; spoken before listening.
            var followUp: String? = null
            while (true) {
                var quiz = mutableState.value
                if (quiz.isFinished) break
                if (!quiz.shown) {
                    show(quiz)
                    quiz = quiz.afterShowing()
                    mutableState.value = quiz
                }
                val asked = checkNotNull(quiz.currentQuestion)
                val next = quiz.evaluate(ask(asked, followUp))
                mutableState.value = next
                next.lastVerdict?.named?.let(::pulseOf)?.let(haptics::pulse)
                val feedback = phrases.feedback(next)
                if (!next.isFinished && next.roundIndex == quiz.roundIndex) {
                    followUp = feedback
                } else {
                    followUp = null
                    mutableStage.value = Stage.Feedback
                    if (next.isFinished) settled = highscores.settle(next.score, next::isNewHighscore)
                    captioned.speak(feedback)
                    review(next.rules.review)
                }
            }
            val quiz = mutableState.value
            val (previousBest, newHighscore) = settled ?: highscores.settle(quiz.score, quiz::isNewHighscore)
            mutableStage.value = Stage.Closing
            haptics.pulse(Pulse.FINISHED)
            captioned.speak(phrases.finished(quiz, newHighscore))
            review(quiz.rules.review)
            return MovesResult(quiz, previousBest, newHighscore)
        } finally {
            mutableStage.value = Stage.Idle
            captioned.clear()
        }
    }

    /** The board of the question just finished stays on screen for [pause], without speech. */
    private suspend fun review(pause: Duration) {
        if (pause <= Duration.ZERO) return
        mutableStage.value = Stage.Review(clock.nowMillis(), pause)
        clock.sleep(pause)
    }

    /** Introduces the round, then announces each piece and lets the player memorize it. */
    private suspend fun show(quiz: MovesQuiz) {
        mutableStage.value = Stage.Showing(0)
        captioned.speak(phrases.intro(quiz))
        val placed = quiz.placed
        placed.forEachIndexed { i, piece ->
            mutableStage.value = Stage.Showing(i + 1)
            captioned.speak(phrases.announce(piece))
            val pause = if (i == placed.lastIndex) quiz.rules.memorizeLast else quiz.rules.memorize
            mutableStage.value = Stage.Showing(i + 1, clock.nowMillis(), pause)
            clock.sleep(pause)
        }
    }

    /**
     * Speaks [followUp] (or the question) and listens until there is a reply; "repeat" asks the
     * question again without counting as an attempt.
     */
    private suspend fun ask(asked: PlacedPiece, followUp: String?): SquaresReply {
        var feedback = followUp
        while (true) {
            val answer = if (feedback != null) {
                prompter.ask(feedback, asked.square, vocabulary, speaking = Stage.Feedback, earlyPressTimesFromStart = true)
            } else {
                prompter.ask(phrases.question(mutableState.value), asked.square, vocabulary)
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
