package org.lcarsng.blindchess.core.quiz

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.lcarsng.blindchess.core.Clock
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

/** Outcome of a finished [KnightSession.run]. */
data class KnightResult(val quiz: KnightQuiz, val previousBest: Int, val newHighscore: Boolean)

/** A press in the knight quiz: a button, or a square tapped on the board. */
sealed interface KnightPress {
    /** Repeat or skip; the colours have no meaning here and are ignored. */
    data class Button(val command: Command) : KnightPress

    /** A tapped square is an answer like a spoken one. */
    data class Tap(val square: Square) : KnightPress
}

/**
 * Plays the knight quiz by voice and taps, with the same flow as [QuizSession] (the
 * [Prompter]): speak, listen, evaluate, speak.
 *
 * A position takes several answers: the question names the knight, then the session listens
 * until all squares are found, the position is skipped or the game is lost. Within a position
 * the feedback to an answer ("Richtig: e5. Noch 5.") is spoken as [Stage.Feedback] and
 * listening follows it at once; the answer time runs from the end of the feedback. A tap or a
 * button during the feedback answers at once and stops it; its time counts from the start of
 * the feedback. "Repeat" asks the question again with the squares found so far. Once a
 * position is done, its feedback is spoken on its own and the next question follows.
 *
 * Cancelling [run] keeps [state] as it was after the last evaluated answer; calling [run]
 * again asks the current position again, with the squares found so far.
 *
 * Call [run] from one coroutine at a time.
 *
 * @param listenTimeout time to think and answer before "time's up": 12 s, longer than the 8 s of
 *   the colour quiz, since finding a knight square takes thought (user 02.12.2026)
 */
class KnightSession(
    initial: KnightQuiz,
    private val speaker: Speaker,
    listener: Listener,
    clock: Clock,
    private val highscores: HighscoreStore,
    language: Language = Language.GERMAN,
    private val phrases: KnightPhrases = KnightPhrases.of(language),
    listenTimeout: Duration = 12.seconds,
) {
    private val vocabulary = Vocabulary.squares(language)
    private val parser = SquareParser(vocabulary)
    private val mutableState = MutableStateFlow(initial)
    private val mutableStage = MutableStateFlow<Stage>(Stage.Idle)
    private val prompter = Prompter<KnightPress>(speaker, listener, clock, listenTimeout, mutableStage)

    /** The quiz as it is now, for the user interface. */
    val state: StateFlow<KnightQuiz> = mutableState.asStateFlow()

    /** What the session is doing right now, for the user interface. */
    val stage: StateFlow<Stage> = mutableStage.asStateFlow()

    /**
     * Repeat or skip was pressed. Like [tap], it answers while a question or the feedback
     * within a position is spoken or listened to; at other times it has no effect.
     */
    fun press(command: Command) {
        prompter.press(KnightPress.Button(command))
    }

    /** A square was tapped on the board: an answer like a spoken square. */
    fun tap(square: Square) {
        prompter.press(KnightPress.Tap(square))
    }

    /** Plays until the game is over, then compares and saves the highscore. */
    suspend fun run(): KnightResult {
        try {
            // The feedback to the last answer while its position goes on; spoken before listening.
            var followUp: String? = null
            while (true) {
                val quiz = mutableState.value
                val knight = quiz.currentKnight ?: break
                val next = quiz.evaluate(ask(knight, followUp))
                mutableState.value = next
                val feedback = phrases.feedback(next)
                if (!next.isFinished && next.position == quiz.position) {
                    followUp = feedback
                } else {
                    followUp = null
                    mutableStage.value = Stage.Feedback
                    speaker.speak(feedback)
                }
            }
            val quiz = mutableState.value
            val previousBest = highscores.best()
            val newHighscore = quiz.isNewHighscore(previousBest)
            if (newHighscore) highscores.save(quiz.score)
            mutableStage.value = Stage.Closing
            speaker.speak(phrases.finished(quiz, newHighscore))
            return KnightResult(quiz, previousBest, newHighscore)
        } finally {
            mutableStage.value = Stage.Idle
        }
    }

    /**
     * Speaks [followUp] (or the question) and listens until there is a reply; "repeat" asks the
     * question again without counting as an attempt.
     */
    private suspend fun ask(knight: Square, followUp: String?): KnightReply {
        var feedback = followUp
        while (true) {
            val answer = if (feedback != null) {
                prompter.ask(feedback, knight, vocabulary, speaking = Stage.Feedback, earlyPressTimesFromStart = true)
            } else {
                prompter.ask(phrases.question(mutableState.value), knight, vocabulary)
            }
            feedback = null
            val responseTime: Duration
            val said: SquareAnswer
            when (answer) {
                Answer.Silence -> return KnightReply.Silence
                Answer.Failed -> return KnightReply.Failed
                is Answer.Spoken -> {
                    said = parser.parse(answer.candidates) ?: return KnightReply.Unrecognized
                    responseTime = answer.responseTime
                }
                is Answer.Pressed -> {
                    said = when (val press = answer.button) {
                        is KnightPress.Button -> SquareAnswer.Said(press.command)
                        is KnightPress.Tap -> SquareAnswer.Squares(listOf(press.square))
                    }
                    responseTime = answer.responseTime
                }
            }
            when (said) {
                is SquareAnswer.Squares -> return KnightReply.Squares(said.squares, responseTime)
                is SquareAnswer.Said -> when (said.command) {
                    Command.REPEAT -> continue
                    Command.SKIP -> return KnightReply.Skip
                    // No colours in this quiz; a stray colour button is no answer.
                    Command.WHITE, Command.BLACK -> continue
                }
            }
        }
    }
}
