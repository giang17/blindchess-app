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

/** Outcome of a finished [MemorySession.run]. */
data class MemoryResult(val quiz: MemoryQuiz, val previousBest: Int, val newHighscore: Boolean)

/**
 * Plays the memory quiz by voice and taps. A round first shows its pieces: the intro, then each
 * piece announced ([Stage.Showing] with one more piece visible) and a pause to memorize it,
 * [MemoryRules.memorize] after each and [MemoryRules.memorizeLast] after the last; the pause
 * passes on the [Clock]. Then the pieces vanish together and each is asked once with the flow of
 * [QuizSession] (the [Prompter]): speak the question, listen, evaluate, speak the feedback.
 *
 * Answers are squares as in the knight quiz ([SquareParser]), one per question; a tapped square
 * answers like a spoken one, "repeat" asks again, "skip" gives up the piece.
 *
 * Cancelling [run] while the pieces are shown shows them again on the next [run]; cancelling it
 * while asking asks the same piece again.
 *
 * Call [run] from one coroutine at a time.
 *
 * @param haptics vibrates when listening begins, after a right or a wrong answer and when the game
 *   is over ([org.lcarsng.blindchess.core.Pulse])
 */
class MemorySession(
    initial: MemoryQuiz,
    speaker: Speaker,
    listener: Listener,
    private val clock: Clock,
    private val highscores: HighscoreStore,
    language: Language = Language.GERMAN,
    private val phrases: MemoryPhrases = MemoryPhrases.of(language),
    listenTimeout: Duration = 8.seconds,
    private val haptics: Haptics = Haptics.NONE,
) {
    private val vocabulary = Vocabulary.squares(language)
    private val parser = SquareParser(vocabulary)
    private val mutableState = MutableStateFlow(initial)
    private val captioned = CaptionedSpeaker(speaker)
    private val mutableStage = MutableStateFlow<Stage>(Stage.Idle)
    private val prompter = Prompter<SquarePress>(captioned, listener, clock, listenTimeout, mutableStage, haptics)

    /** The quiz as it is now, for the user interface. */
    val state: StateFlow<MemoryQuiz> = mutableState.asStateFlow()

    /** What the session is doing right now, for the user interface. */
    val stage: StateFlow<Stage> = mutableStage.asStateFlow()

    /** The text being spoken, or spoken last while the player answers; null while not running. */
    val caption: StateFlow<String?> = captioned.caption

    /** Repeat or skip was pressed; it answers the question asked right now, else it has no effect. */
    fun press(command: Command) {
        prompter.press(SquarePress.Button(command))
    }

    /** A square was tapped on the board: an answer like a spoken square. */
    fun tap(square: Square) {
        prompter.press(SquarePress.Tap(square))
    }

    /** Plays until the game is over; the highscore is saved with the last answer, before its feedback. */
    suspend fun run(): MemoryResult {
        // Set with the last answer; null after the loop only if the game was over before this run.
        var settled: FinalScore? = null
        try {
            while (true) {
                var quiz = mutableState.value
                if (quiz.isFinished) break
                if (!quiz.shown) {
                    show(quiz)
                    quiz = quiz.afterShowing()
                    mutableState.value = quiz
                }
                val asked = checkNotNull(quiz.currentQuestion)
                val next = quiz.evaluate(ask(asked))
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
            return MemoryResult(quiz, previousBest, newHighscore)
        } finally {
            mutableStage.value = Stage.Idle
            captioned.clear()
        }
    }

    /** Introduces the round, then announces each piece and lets the player memorize it. */
    private suspend fun show(quiz: MemoryQuiz) {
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

    /** Asks for [asked] until there is a reply; "repeat" asks again without using an attempt. */
    private suspend fun ask(asked: PlacedPiece): MemoryReply {
        while (true) {
            val responseTime: Duration
            val said: SquareAnswer
            when (val answer = prompter.ask(phrases.question(asked.piece), asked.square, vocabulary)) {
                Answer.Silence -> return MemoryReply.Silence
                Answer.Failed -> return MemoryReply.Failed
                is Answer.Spoken -> {
                    said = parser.parse(answer.candidates) ?: return MemoryReply.Unrecognized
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
                // One piece, one square: two squares in one answer are no answer.
                is SquareAnswer.Squares ->
                    return said.squares.singleOrNull()?.let { MemoryReply.At(it, responseTime) } ?: MemoryReply.Unrecognized
                is SquareAnswer.Said -> when (said.command) {
                    Command.REPEAT -> continue
                    Command.SKIP -> return MemoryReply.Skip
                    // No colours in this quiz; a stray colour button is no answer.
                    Command.WHITE, Command.BLACK -> continue
                }
            }
        }
    }
}
