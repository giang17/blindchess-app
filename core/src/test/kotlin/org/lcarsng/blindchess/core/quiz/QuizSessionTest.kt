@file:OptIn(ExperimentalCoroutinesApi::class)

package org.lcarsng.blindchess.core.quiz

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.lcarsng.blindchess.core.Square
import org.lcarsng.blindchess.core.SquareColor
import org.lcarsng.blindchess.core.speech.Language
import kotlin.random.Random
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class QuizSessionTest {

    private val de = GermanPhrases

    private fun word(square: Square) = if (square.color == SquareColor.WHITE) "weiß" else "schwarz"
    private fun wrongWord(square: Square) = if (square.color == SquareColor.WHITE) "schwarz" else "weiß"

    /** Speaker 2 s per text; listener answers 2 s after the question, result 1.5 s later. */
    private class Setup(scope: TestScope, val quiz: PositionQuiz, best: Int = 0) {
        val clock = scope.virtualClock()
        val speaker = FakeSpeaker()
        val listener = FakeListener(clock)
        val highscores = FakeHighscoreStore(best)
        val session = QuizSession(quiz, speaker, listener, clock, highscores)
    }

    @Test
    fun perfectGame() = runTest {
        val s = Setup(this, PositionQuiz.start(QuizRules(), Random(3)))
        s.quiz.squares.forEach { s.listener.says(word(it)) }

        val result = s.session.run()

        assertTrue(result.quiz.isFinished)
        assertEquals(9, result.quiz.correct)
        assertEquals(2.seconds, result.quiz.averageAnswerTime)
        assertEquals(110, result.quiz.score)
        assertTrue(result.newHighscore)
        assertEquals(110, s.highscores.stored)
        assertEquals(result.quiz, s.session.state.value)

        val first = s.quiz.squares[0]
        assertEquals(listOf(de.question(first), "Richtig."), s.speaker.spoken.take(2))
        assertTrue(s.speaker.spoken.any { it.startsWith("Richtig. Runde 1 geschafft, 30 Punkte.") })
        assertTrue(s.speaker.spoken.any { it.startsWith("Richtig. Runde 2 geschafft, 60 Punkte.") })
        assertEquals(
            "Quiz beendet. 110 Punkte, davon 20 Zeitbonus. Im Schnitt 2,0 Sekunden je Feld. Neuer Highscore!",
            s.speaker.spoken.last(),
        )
        // question + feedback per square, then the final text
        assertEquals(19, s.speaker.spoken.size)
    }

    @Test
    fun answerTimeRunsFromTheEndOfTheQuestionToTheFirstSound() = runTest {
        val rules = QuizRules(rounds = 1, squaresPerRound = 1)
        val s = Setup(this, PositionQuiz.start(rules, Random(1)))
        // first sound 1.5 s after the question; the recognizer needs 4 s more (5.5 s to the result)
        s.listener.says(word(s.quiz.squares[0]), firstSound = 1500.milliseconds, recognition = 4.seconds)

        val result = s.session.run()

        assertEquals(1500.milliseconds, result.quiz.averageAnswerTime)
        assertEquals(30, result.quiz.timeBonus)
    }

    @Test
    fun silenceAndNonsenseAreAskedAgainThenSkipped() = runTest {
        val s = Setup(this, PositionQuiz.start(QuizRules(), Random(5)))
        val first = s.quiz.squares[0]
        s.listener.silent().says("Preis", "Reis").fails()
        s.quiz.squares.drop(1).forEach { s.listener.says(word(it)) }

        val result = s.session.run()

        assertEquals(1, result.quiz.skipped)
        assertEquals(0, result.quiz.mistakes)
        assertEquals(80, result.quiz.points)
        assertEquals(11, s.listener.calls)
        assertEquals(
            listOf(
                de.question(first), "Ich habe nichts gehört.",
                de.question(first), "Nicht verstanden. Sag weiß oder schwarz.",
                de.question(first), "Ich überspringe $first. Es ist ${word(first)}.",
                de.question(s.quiz.squares[1]),
            ),
            s.speaker.spoken.take(7),
        )
    }

    @Test
    fun repeatAsksAgainWithoutUsingAnAttempt() = runTest {
        val rules = QuizRules(rounds = 1, squaresPerRound = 1, attemptsPerSquare = 1)
        val s = Setup(this, PositionQuiz.start(rules, Random(2)))
        val square = s.quiz.squares[0]
        s.listener.says("wiederholen bitte").says("noch mal").says(word(square), firstSound = 1.seconds)

        val result = s.session.run()

        assertEquals(Outcome.CORRECT, result.quiz.lastVerdict!!.outcome)
        assertEquals(1.seconds, result.quiz.averageAnswerTime)
        assertEquals(List(3) { de.question(square) } + "Richtig.", s.speaker.spoken.take(4))
    }

    @Test
    fun recognizerAlternativesAreUsed() = runTest {
        val rules = QuizRules(rounds = 1, squaresPerRound = 1)
        val s = Setup(this, PositionQuiz.start(rules, Random(4)))
        s.listener.says("Preis", word(s.quiz.squares[0]))

        assertEquals(1, s.session.run().quiz.correct)
    }

    @Test
    fun threeMistakesEndTheGame() = runTest {
        val s = Setup(this, PositionQuiz.start(QuizRules(), Random(6)), best = 500)
        s.quiz.squares.take(3).forEach { s.listener.says(wrongWord(it)) }

        val result = s.session.run()

        assertTrue(result.quiz.endedByMistakes)
        assertFalse(result.newHighscore)
        assertEquals(500, s.highscores.stored)
        assertEquals(3, s.listener.calls)
        val third = s.quiz.squares[2]
        assertEquals("Falsch, $third ist ${word(third)}.", s.speaker.spoken[s.speaker.spoken.size - 2])
        assertTrue(s.speaker.spoken.last().startsWith("Spiel vorbei nach 3 Fehlern. -15 Punkte. Im Schnitt 2,0 Sekunden"))
    }

    @Test
    fun cancelWhileSpeakingKeepsTheStateAndResumesWithTheSameSquare() = runTest {
        val s = Setup(this, PositionQuiz.start(QuizRules(), Random(8)))
        s.quiz.squares.forEach { s.listener.says(word(it)) }

        // square 1: question 0-2 s, answer 2-5.5 s, "Richtig." 5.5-7.5 s; square 2 asked from 7.5 s
        val job = launch { s.session.run() }
        advanceTimeBy(8_500)
        runCurrent()
        val before = s.session.state.value
        assertEquals(de.question(s.quiz.squares[1]), s.speaker.started.last())
        job.cancel()
        runCurrent()

        assertTrue(job.isCancelled)
        assertEquals(before, s.session.state.value)
        assertEquals(1, before.correct)
        assertEquals(s.quiz.squares[1], before.currentSquare)
        assertFalse(de.question(s.quiz.squares[1]) in s.speaker.spoken)

        val result = s.session.run()
        assertEquals(9, result.quiz.correct)
        assertEquals(de.question(s.quiz.squares[1]), s.speaker.spoken[2])
    }

    @Test
    fun cancelWhileListeningKeepsTheAttempts() = runTest {
        val s = Setup(this, PositionQuiz.start(QuizRules(), Random(9)))
        val first = s.quiz.squares[0]
        // one silence, then the attempt that gets interrupted, then the answers
        s.listener.silent().says(word(first)).says(word(first))
        s.quiz.squares.drop(1).forEach { s.listener.says(word(it)) }

        // silence: question 0-2, listen 2-10, feedback 10-12; question 12-14, listening from 14 s
        val job = launch { s.session.run() }
        advanceTimeBy(15_000)
        runCurrent()
        job.cancel()
        runCurrent()

        val state = s.session.state.value
        assertEquals(1, state.failedAttempts)
        assertEquals(first, state.currentSquare)
        assertEquals(2, s.listener.calls)

        val result = s.session.run()
        assertEquals(9, result.quiz.correct)
        assertEquals(0, result.quiz.skipped)
    }

    @Test
    fun englishSession() = runTest {
        val rules = QuizRules(rounds = 1, squaresPerRound = 1)
        val quiz = PositionQuiz.start(rules, Random(10))
        val clock = virtualClock()
        val speaker = FakeSpeaker()
        val listener = FakeListener(clock)
        val square = quiz.squares[0]
        listener.says(if (square.color == SquareColor.WHITE) "white" else "black")
        val session = QuizSession(quiz, speaker, listener, clock, FakeHighscoreStore(), Language.ENGLISH)

        session.run()

        assertEquals(
            listOf(
                "What colour is the square $square?",
                "Correct.",
                "Quiz finished. 30 points, including a time bonus of 20. On average 2.0 seconds per square. New high score!",
            ),
            speaker.spoken,
        )
    }
}
