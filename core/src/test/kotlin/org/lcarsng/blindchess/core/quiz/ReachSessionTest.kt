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
import org.lcarsng.blindchess.core.Pulse
import org.lcarsng.blindchess.core.Square
import org.lcarsng.blindchess.core.speech.Command
import org.lcarsng.blindchess.core.speech.Language
import org.lcarsng.blindchess.core.speech.NoListener
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class ReachSessionTest {

    private fun sq(name: String) = Square.parse(name)!!

    /** One position: the knight on a1 reaches b3 and c2. */
    private val oneKnight = ReachQuiz.withSquares(ReachPiece.KNIGHT, listOf(sq("a1")), QuizRules.KNIGHT.copy(rounds = 1, squaresPerRound = 1))

    private val question = "Springer auf a1. Nenne alle Felder, die er erreicht."

    /** Speaker 2 s per text; listener answers 2 s after the text, result 1.5 s later. */
    private class Setup(scope: TestScope, val quiz: ReachQuiz, best: Int = 0) {
        val clock = scope.virtualClock()
        val speaker = FakeSpeaker()
        val listener = FakeListener(clock)
        val highscores = FakeHighscoreStore(best)
        val haptics = FakeHaptics(speaker)
        val session = ReachSession(quiz, speaker, listener, clock, highscores, haptics = haptics)
    }

    @Test
    fun aPositionTakesSeveralAnswers() = runTest {
        val s = Setup(this, oneKnight)
        s.listener.says("b3").says("ce zwei")

        val result = s.session.run()

        assertTrue(result.quiz.isFinished)
        assertEquals(2, result.quiz.foundTotal)
        assertEquals(2.seconds, result.quiz.averageAnswerTime)
        assertEquals(60, result.quiz.score)
        assertTrue(result.newHighscore)
        assertEquals(60, s.highscores.stored)
        assertEquals(
            listOf(
                question,
                "Richtig: b3. Noch 1.",
                "Richtig: c2. Alle 2 gefunden.",
                "Quiz beendet. 60 Punkte, davon 30 Zeitbonus. Im Schnitt 2,0 Sekunden je Antwort. Neuer Highscore!",
            ),
            s.speaker.spoken,
        )
        assertEquals(2, s.listener.calls)
    }

    @Test
    fun severalSquaresInOneAnswer() = runTest {
        val s = Setup(this, oneKnight)
        s.listener.says("c2 und a2 und b3")

        val result = s.session.run()

        assertEquals(27, result.quiz.points)
        assertEquals(1, result.quiz.mistakes)
        assertEquals("Richtig: c2, b3. Falsch: a2. Alle 2 gefunden.", s.speaker.spoken[1])
    }

    @Test
    fun wrongAndAlreadyFoundSquaresAreNamed() = runTest {
        val s = Setup(this, oneKnight)
        s.listener.says("b3").says("b3").says("d4").says("c2")

        val result = s.session.run()

        assertEquals(27, result.quiz.points)
        assertEquals(
            listOf("Richtig: b3. Noch 1.", "Schon gefunden: b3. Noch 1.", "Falsch: d4. Noch 1.", "Richtig: c2. Alle 2 gefunden."),
            s.speaker.spoken.subList(1, 5),
        )
    }

    @Test
    fun skipSaysTheMissedSquares() = runTest {
        val s = Setup(this, oneKnight)
        s.listener.says("b3").says("weiter")

        val result = s.session.run()

        assertEquals(1, result.quiz.skipped)
        assertEquals("Übersprungen. Verpasst: c2.", s.speaker.spoken[2])
    }

    @Test
    fun repeatAsksAgainWithTheSquaresFound() = runTest {
        val s = Setup(this, oneKnight)
        s.listener.says("b3").says("noch mal").says("c2", firstSound = 1.seconds)

        val result = s.session.run()

        assertEquals(0, result.quiz.skipped)
        assertEquals(1500.milliseconds, result.quiz.averageAnswerTime)
        assertEquals(
            listOf(question, "Richtig: b3. Noch 1.", "Springer auf a1. Gefunden: b3. Noch 1.", "Richtig: c2. Alle 2 gefunden."),
            s.speaker.spoken.take(4),
        )
    }

    @Test
    fun unusableAnswersSkipThePosition() = runTest {
        val s = Setup(this, oneKnight)
        s.listener.silent().says("Preis", "Reis").fails()

        val result = s.session.run()

        assertEquals(1, result.quiz.skipped)
        assertEquals(
            listOf(
                question,
                "Zeit abgelaufen. Noch 2 Versuche.",
                "Nicht verstanden. Sag ein Feld wie e5, oder überspringen.",
                "Ich überspringe den Springer auf a1. Verpasst: b3, c2.",
            ),
            s.speaker.spoken.take(4),
        )
    }

    @Test
    fun whenTheTimeIsUpTheTriesLeftAreSaidThenTheMissedSquares() = runTest {
        val s = Setup(this, oneKnight)
        s.listener.silent().silent().silent()

        s.session.run()

        assertEquals(
            listOf(
                question,
                "Zeit abgelaufen. Noch 2 Versuche.",
                "Zeit abgelaufen. Noch ein Versuch.",
                "Zeit abgelaufen. Verpasst: b3, c2.",
            ),
            s.speaker.spoken.take(4),
        )
    }

    @Test
    fun threeMistakesInTheGameEndIt() = runTest {
        val knights = listOf("a1", "h8", "b1").map(::sq)
        val quiz = ReachQuiz.withSquares(ReachPiece.KNIGHT, knights, QuizRules.KNIGHT.copy(rounds = 1))
        val s = Setup(this, quiz, best = 500)
        s.listener.says("a2").says("b3 c2").says("h7 g6 f7").says("b2")

        val result = s.session.run()

        assertTrue(result.quiz.endedByMistakes)
        assertFalse(result.newHighscore)
        assertEquals(500, s.highscores.stored)
        assertEquals(sq("b1"), result.quiz.squares[result.quiz.position])
        assertEquals(
            listOf(
                question,
                "Falsch: a2. Noch 2.",
                "Richtig: b3, c2. Alle 2 gefunden.",
                "Springer auf h8.",
                "Richtig: g6, f7. Falsch: h7. Alle 2 gefunden.",
                "Springer auf b1.",
                "Falsch: b2.",
                "Spiel vorbei nach 3 Fehlern. 51 Punkte. Im Schnitt 2,0 Sekunden je Antwort.",
            ),
            s.speaker.spoken,
        )
    }

    @Test
    fun aFullGameWithRounds() = runTest {
        val knights = listOf("a1", "h8", "b1", "a8", "h1", "g1", "b8", "a2", "e4").map(::sq)
        val s = Setup(this, ReachQuiz.withSquares(ReachPiece.KNIGHT, knights))
        // every square on its own, the time bonus tier below 3 s
        knights.forEach { k -> k.knightMoves().forEach { s.listener.says("$it") } }

        val result = s.session.run()

        assertTrue(result.quiz.isFinished)
        val total = knights.sumOf { it.knightMoves().size }
        assertEquals(total, result.quiz.foundTotal)
        assertEquals(total * 15 + 30, result.quiz.score)
        assertTrue(s.speaker.spoken.any { it.endsWith("Alle 3 gefunden. Runde 1 geschafft, 105 Punkte.") })
        assertTrue(s.speaker.spoken.any { it.contains("Runde 2 geschafft") })
        assertFalse(s.speaker.spoken.any { it.contains("Runde 3 geschafft") })
        assertTrue(s.speaker.spoken.last().startsWith("Quiz beendet. ${total * 15 + 30} Punkte, davon 30 Zeitbonus."))
    }

    @Test
    fun cancelInAPositionKeepsTheFoundSquares() = runTest {
        val s = Setup(this, oneKnight)
        s.listener.says("b3").says("c2").says("c2")

        // question 0-2 s, "b3" heard at 5.5 s, feedback 5.5-7.5 s, listening from 7.5 s
        val job = launch { s.session.run() }
        advanceTimeBy(8_000)
        runCurrent()
        job.cancel()
        runCurrent()

        val state = s.session.state.value
        assertEquals(setOf(sq("b3")), state.found)
        assertEquals(0, state.position)
        assertEquals(Stage.Idle, s.session.stage.value)

        val result = s.session.run()
        assertEquals(2, result.quiz.foundTotal)
        assertEquals("Springer auf a1. Gefunden: b3. Noch 1.", s.speaker.spoken[2])
    }

    @Test
    fun englishSession() = runTest {
        val clock = virtualClock()
        val speaker = FakeSpeaker()
        val listener = FakeListener(clock).says("bee three").says("skip")
        val session = ReachSession(oneKnight, speaker, listener, clock, FakeHighscoreStore(), Language.ENGLISH)

        session.run()

        assertEquals(
            listOf(
                "Knight on a1. Name all squares it reaches.",
                "Correct: b3. 1 to go.",
                "Skipped. Missed: c2.",
                "Quiz finished. 45 points, including a time bonus of 30. On average 2.0 seconds per answer. New high score!",
            ),
            speaker.spoken,
        )
    }

    // --- Taps and buttons ------------------------------------------------------------------

    @Test
    fun tapsAnswerLikeSpokenSquares() = runTest {
        val speaker = FakeSpeaker()
        val session = ReachSession(oneKnight, speaker, NoListener, virtualClock(), FakeHighscoreStore())

        // question 0-2 s, listening from 2 s; tap at 3 s; the feedback starts at 3 s
        val job = launch { session.run() }
        advanceTimeBy(3_000)
        runCurrent()
        session.tap(sq("b3"))
        runCurrent()
        assertEquals(Stage.Feedback, session.stage.value)
        assertEquals("Richtig: b3. Noch 1.", speaker.started.last())

        // a tap during the feedback answers at once and stops it; time from its start
        advanceTimeBy(500)
        runCurrent()
        session.tap(sq("c2"))
        runCurrent()

        val state = session.state.value
        assertTrue(state.lastVerdict!!.solved)
        assertEquals(500.milliseconds, state.lastVerdict.responseTime)
        assertFalse("Richtig: b3. Noch 1." in speaker.spoken)
        assertEquals(750.milliseconds, state.averageAnswerTime)
        advanceTimeBy(10_000)
        runCurrent()
        assertTrue(job.isCompleted)
        assertEquals(60, session.state.value.score)
    }

    @Test
    fun skipAndRepeatButtons() = runTest {
        val speaker = FakeSpeaker()
        val session = ReachSession(oneKnight, speaker, NoListener, virtualClock(), FakeHighscoreStore())

        val job = launch { session.run() }
        advanceTimeBy(3_000)
        runCurrent()
        session.press(Command.REPEAT)
        advanceTimeBy(3_000)
        runCurrent()
        assertEquals(listOf(question, question), speaker.spoken)
        session.press(Command.SKIP)
        runCurrent()

        assertEquals(SquaresOutcome.SKIPPED, session.state.value.lastVerdict!!.outcome)
        job.cancel()
    }

    @Test
    fun aTapDuringTheFeedbackOfASolvedPositionDoesNotAnswerTheNext() = runTest {
        val knights = listOf("a1", "h8").map(::sq)
        val quiz = ReachQuiz.withSquares(ReachPiece.KNIGHT, knights, QuizRules.KNIGHT.copy(rounds = 1, squaresPerRound = 2))
        val speaker = FakeSpeaker()
        val session = ReachSession(quiz, speaker, NoListener, virtualClock(), FakeHighscoreStore())

        val job = launch { session.run() }
        advanceTimeBy(3_000)
        runCurrent()
        session.tap(sq("b3"))
        runCurrent()
        session.tap(sq("c2")) // answers the feedback to b3 at once
        runCurrent()
        // the solved position's feedback is spoken on its own; a tap now is dropped
        assertEquals(1, session.state.value.position)
        assertEquals("Richtig: c2. Alle 2 gefunden.", speaker.started.last())
        session.tap(sq("g6"))
        advanceTimeBy(5_000)
        runCurrent()

        assertEquals(emptySet<Square>(), session.state.value.found)
        assertEquals("Springer auf h8.", speaker.spoken.last())
        job.cancel()
    }

    // --- Stage -----------------------------------------------------------------------------

    @Test
    fun theStageFollowsTheFlow() = runTest {
        val s = Setup(this, oneKnight)
        s.listener.says("b3").says("c2")
        val a1 = sq("a1")

        // question 0-2, listening 2-5.5, feedback 5.5-7.5, listening 7.5-11, feedback 11-13, end 13-15
        val job = launch { s.session.run() }
        advanceTimeBy(1_000)
        runCurrent()
        assertEquals(Stage.Asking(a1), s.session.stage.value)
        advanceTimeBy(2_000)
        runCurrent()
        assertEquals(Stage.Listening(a1, sinceMillis = 2_000, timeout = 12.seconds), s.session.stage.value)
        advanceTimeBy(3_000)
        runCurrent()
        assertEquals(Stage.Feedback, s.session.stage.value)
        advanceTimeBy(2_000)
        runCurrent()
        assertEquals(Stage.Listening(a1, sinceMillis = 7_500, timeout = 12.seconds), s.session.stage.value)
        advanceTimeBy(4_000)
        runCurrent()
        assertEquals(Stage.Feedback, s.session.stage.value)
        advanceTimeBy(2_000)
        runCurrent()
        assertEquals(Stage.Closing, s.session.stage.value)
        job.join()
        assertEquals(Stage.Idle, s.session.stage.value)
    }

    @Test
    fun vibratesForANewSquareAndForAWrongOneButNotForOneFoundBefore() = runTest {
        val s = Setup(this, oneKnight)
        s.listener.says("b3").says("b3").says("d4").says("c2")

        s.session.run()

        assertEquals(
            listOf(
                Pulse.LISTENING to question,
                Pulse.CORRECT to question,
                Pulse.LISTENING to "Richtig: b3. Noch 1.",
                Pulse.LISTENING to "Schon gefunden: b3. Noch 1.",
                Pulse.WRONG to "Schon gefunden: b3. Noch 1.",
                Pulse.LISTENING to "Falsch: d4. Noch 1.",
                Pulse.CORRECT to "Falsch: d4. Noch 1.",
                Pulse.FINISHED to "Richtig: c2. Alle 2 gefunden.",
            ),
            s.haptics.pulses,
        )
    }

    @Test
    fun aWrongSquareOutweighsANewOneInTheSameAnswer() = runTest {
        val s = Setup(this, oneKnight)
        s.listener.says("b3 und d4").says("c2")

        s.session.run()

        assertEquals(
            listOf(Pulse.LISTENING, Pulse.WRONG, Pulse.LISTENING, Pulse.CORRECT, Pulse.FINISHED),
            s.haptics.pulses.map { it.first },
        )
    }

    @Test
    fun cancelInTheLastKnightFeedbackKeepsTheHighscore() = runTest {
        val s = Setup(this, oneKnight)
        s.listener.says("b3 c2")

        // question 0-2 s, answer 2-5.5 s, last feedback 5.5-7.5 s
        val job = launch { s.session.run() }
        advanceTimeBy(6_000)
        runCurrent()
        assertEquals(Stage.Feedback, s.session.stage.value)
        job.cancel()
        runCurrent()

        assertTrue(s.session.state.value.isFinished)
        assertEquals(60, s.highscores.stored)
    }

    @Test
    fun aSecondTapOnAWrongSquareHasNoEffect() = runTest {
        val s = Setup(this, oneKnight)
        s.listener.says("b3 c2")

        // the second tap comes 150 ms into the feedback to the first
        val job = launch { s.session.run() }
        advanceTimeBy(1_000)
        s.session.tap(sq("d4"))
        advanceTimeBy(150)
        s.session.tap(sq("d4"))
        runCurrent()
        assertEquals(1, s.session.state.value.mistakes)
        assertEquals(listOf(question, "Falsch: d4. Noch 2."), s.speaker.started)

        // another wrong square still counts, and the feedback cut off by it is the only one
        s.session.tap(sq("e5"))
        runCurrent()
        assertEquals(2, s.session.state.value.mistakes)
        job.join()
        assertEquals(2, s.session.state.value.foundTotal)
    }

    @Test
    fun aWrongSquareSaidAgainStillCounts() = runTest {
        val s = Setup(this, oneKnight)
        s.listener.says("d4").says("d4").says("b3 c2")

        assertEquals(2, s.session.run().quiz.mistakes)
    }

    // --- Bishop ------------------------------------------------------------------------------

    /** One position: the bishop on a1 reaches b2 to h8. */
    private val oneBishop = ReachQuiz.withSquares(ReachPiece.BISHOP, listOf(sq("a1")), QuizRules.KNIGHT.copy(rounds = 1, squaresPerRound = 1))

    @Test
    fun aBishopPositionEndsAfterSixSquaresAndStaysOnScreen() = runTest {
        val s = Setup(this, oneBishop)
        s.listener.says("b2 c3 d4").says("e5 f6 g7 h8")
        val a1 = sq("a1")

        // question 0-2, listening 2-5.5, feedback 5.5-7.5, listening 7.5-11, feedback 11-13,
        // review 13-23, end 23-25
        val job = launch { s.session.run() }
        advanceTimeBy(12_000)
        runCurrent()
        assertEquals(Stage.Feedback, s.session.stage.value)
        advanceTimeBy(2_000)
        runCurrent()
        assertEquals(Stage.Review(sinceMillis = 13_000, pause = 10.seconds), s.session.stage.value)
        assertEquals(sqs(a1), listOf(s.session.state.value.lastVerdict!!.square))
        assertEquals(listOf(sq("h8")), s.session.state.value.lastVerdict!!.missed)
        advanceTimeBy(8_000)
        runCurrent()
        assertTrue(s.session.stage.value is Stage.Review)
        advanceTimeBy(2_000)
        runCurrent()
        assertEquals(Stage.Closing, s.session.stage.value)
        job.join()

        assertEquals(
            listOf(
                "Läufer auf a1. Nenne 6 Felder, die er erreicht.",
                "Richtig: b2, c3, d4. Noch 3.",
                "Richtig: e5, f6, g7. 6 gefunden.",
                "Quiz beendet. 120 Punkte, davon 30 Zeitbonus. Im Schnitt 2,0 Sekunden je Antwort. Neuer Highscore!",
            ),
            s.speaker.spoken,
        )
    }

    @Test
    fun cancelInTheLastBishopReviewKeepsTheHighscore() = runTest {
        val s = Setup(this, oneBishop)
        s.listener.says("b2 c3 d4 e5 f6 g7")

        // question 0-2 s, answer 2-5.5 s, last feedback 5.5-7.5 s, review 7.5-17.5 s
        val job = launch { s.session.run() }
        advanceTimeBy(16_000)
        runCurrent()
        assertTrue(s.session.stage.value is Stage.Review)
        job.cancel()
        runCurrent()

        assertTrue(s.session.state.value.isFinished)
        assertEquals(120, s.highscores.stored)
    }

    /** Plays [s] to the end and returns the stages it went through. */
    private suspend fun TestScope.stagesOf(s: Setup): List<Stage> {
        val stages = mutableListOf<Stage>()
        val watch = launch { s.session.stage.collect { stages += it } }
        s.session.run()
        runCurrent()
        watch.cancel()
        return stages
    }

    @Test
    fun aSkippedBishopIsReviewedButAGameLostInAPositionIsNot() = runTest {
        val skipped = Setup(this, oneBishop)
        skipped.listener.says("b2").says("weiter")
        assertEquals(1, stagesOf(skipped).count { it is Stage.Review })
        assertEquals("Übersprungen. 5 fehlten noch.", skipped.speaker.spoken[2])

        val lost = Setup(this, oneBishop)
        lost.listener.says("a2 a3 a4")
        assertTrue(stagesOf(lost).none { it is Stage.Review })
        assertTrue(lost.session.state.value.endedByMistakes)
    }

    @Test
    fun theKnightHasNoReview() = runTest {
        val s = Setup(this, oneKnight)
        s.listener.says("b3 c2")
        assertTrue(stagesOf(s).none { it is Stage.Review })
    }

    private fun sqs(vararg squares: Square) = squares.toList()
}
