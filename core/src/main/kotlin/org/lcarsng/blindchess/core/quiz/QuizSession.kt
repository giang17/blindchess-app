package org.lcarsng.blindchess.core.quiz

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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

    /** The quiz as it is now, for the user interface. */
    val state: StateFlow<PositionQuiz> = mutableState.asStateFlow()

    /** Plays until the game is over, then compares and saves the highscore. */
    suspend fun run(): SessionResult {
        while (true) {
            val quiz = mutableState.value
            val square = quiz.currentSquare ?: break
            val next = quiz.evaluate(ask(square))
            mutableState.value = next
            speaker.speak(phrases.feedback(next))
        }
        val quiz = mutableState.value
        val previousBest = highscores.best()
        val newHighscore = quiz.isNewHighscore(previousBest)
        if (newHighscore) highscores.save(quiz.score)
        speaker.speak(phrases.finished(quiz, newHighscore))
        return SessionResult(quiz, previousBest, newHighscore)
    }

    /** Asks for [square] until there is a reply; "repeat" asks again without using an attempt. */
    private suspend fun ask(square: Square): Reply {
        while (true) {
            speaker.speak(phrases.question(square))
            val askedAt = clock.nowMillis()
            return when (val heard = listener.listen(vocabulary, listenTimeout)) {
                Heard.Silence, is Heard.Failure -> Reply.Silence
                is Heard.Speech -> when (parser.parse(heard.candidates.map { it.text })) {
                    null -> Reply.Unrecognized
                    Command.REPEAT -> continue
                    Command.SKIP -> Reply.Skip
                    Command.WHITE -> Reply.Color(SquareColor.WHITE, responseTime(askedAt, heard))
                    Command.BLACK -> Reply.Color(SquareColor.BLACK, responseTime(askedAt, heard))
                }
            }
        }
    }

    private fun responseTime(askedAt: Long, heard: Heard.Speech): Duration {
        val firstSound = heard.speechStartMillis ?: clock.nowMillis()
        return (firstSound - askedAt).coerceAtLeast(0).milliseconds
    }
}
