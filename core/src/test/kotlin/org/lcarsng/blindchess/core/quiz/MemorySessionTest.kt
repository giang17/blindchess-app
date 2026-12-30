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

class MemorySessionTest {

    private fun sq(name: String) = Square.parse(name)!!

    /** One round of two pieces: the white knight on e4, the black queen on d8. */
    private val oneRound = MemoryQuiz.withLayouts(listOf(fivePieces), MemoryRules(rounds = 1))

    private val shown = listOf("Merk dir 2 Figuren.", "Weißer Springer e4.", "Schwarze Dame d8.")
    private val knightQuestion = "Wo stand der weiße Springer?"
    private val queenQuestion = "Wo stand die schwarze Dame?"

    /** Speaker 2 s per text; listener answers 2 s after the text, result 1.5 s later. */
    private class Setup(scope: TestScope, val quiz: MemoryQuiz, best: Int = 0) {
        val clock = scope.virtualClock()
        val speaker = FakeSpeaker()
        val listener = FakeListener(clock)
        val highscores = FakeHighscoreStore(best)
        val haptics = FakeHaptics(speaker)
        val session = MemorySession(quiz, speaker, listener, clock, highscores, haptics = haptics)
    }

    @Test
    fun piecesAreShownThenAsked() = runTest {
        val s = Setup(this, oneRound)
        s.listener.says("e4").says("Dora acht")

        val result = s.session.run()

        assertTrue(result.quiz.isFinished)
        assertEquals(2, result.quiz.correct)
        assertEquals(40, result.quiz.score)
        assertTrue(result.newHighscore)
        assertEquals(40, s.highscores.stored)
        assertEquals(
            shown + listOf(
                knightQuestion,
                "Richtig.",
                queenQuestion,
                "Richtig.",
                "Quiz beendet. 40 Punkte, davon 20 Zeitbonus. Im Schnitt 2,0 Sekunden je Figur. Neuer Highscore!",
            ),
            s.speaker.spoken,
        )
    }

    @Test
    fun theStageShowsOnePieceMoreWithEachAndPausesToMemorize() = runTest {
        val s = Setup(this, oneRound)
        s.listener.says("e4").says("d8")

        // intro 0-2, knight 2-4, pause 4-6, queen 6-8, pause 8-11, question 11-13, listening from 13
        val job = launch { s.session.run() }
        val expected = listOf(
            1_000L to Stage.Showing(0),
            3_000L to Stage.Showing(1),
            5_000L to Stage.Showing(1, 4_000, 2.seconds),
            7_000L to Stage.Showing(2),
            10_900L to Stage.Showing(2, 8_000, 3.seconds),
            12_000L to Stage.Asking(sq("e4")),
            14_000L to Stage.Listening(sq("e4"), 13_000, 8.seconds),
        )
        var now = 0L
        for ((at, stage) in expected) {
            advanceTimeBy(at - now)
            runCurrent()
            now = at
            assertEquals("at $at ms", stage, s.session.stage.value)
        }
        assertTrue(s.session.state.value.shown)
        job.join()
    }

    @Test
    fun theCaptionShowsEachAnnouncementThroughItsPause() = runTest {
        val s = Setup(this, oneRound)
        s.listener.says("e4").says("d8")

        // intro 0-2, knight 2-4, pause 4-6, queen 6-8, pause 8-11, question 11-13, listening from 13
        val job = launch { s.session.run() }
        val expected = listOf(1_000L, 3_000L, 5_000L, 7_000L, 10_900L, 12_000L, 14_000L)
            .zip(listOf(0, 1, 1, 2, 2, 3, 3))
        var now = 0L
        for ((at, index) in expected) {
            advanceTimeBy(at - now)
            runCurrent()
            now = at
            assertEquals("at $at ms", s.speaker.started[index], s.session.caption.value)
        }
        assertEquals("Wo stand der weiße Springer?", s.speaker.started[3])
        job.join()
        assertEquals(null, s.session.caption.value)
    }

    @Test
    fun wrongAndSkippedPiecesAreNamed() = runTest {
        val s = Setup(this, oneRound)
        s.listener.says("e5").says("weiter")

        val result = s.session.run()

        assertEquals(1, result.quiz.mistakes)
        assertEquals(1, result.quiz.skipped)
        assertEquals("Falsch, er stand auf e4.", s.speaker.spoken[4])
        assertEquals("Übersprungen. Sie stand auf d8.", s.speaker.spoken[6])
    }

    @Test
    fun twoSquaresInOneAnswerAreNotUnderstood() = runTest {
        val s = Setup(this, oneRound)
        s.listener.says("e4 und e5").says("e4").says("d8")

        val result = s.session.run()

        assertEquals(2, result.quiz.correct)
        assertEquals("Nicht verstanden. Sag ein Feld wie e5, oder überspringen.", s.speaker.spoken[4])
        assertEquals(knightQuestion, s.speaker.spoken[5])
    }

    @Test
    fun whenTheTimeIsUpTheTriesLeftAreSaidThenTheSquare() = runTest {
        val s = Setup(this, oneRound)
        s.listener.silent().silent().silent().says("d8")

        s.session.run()

        assertEquals(
            listOf(
                knightQuestion, "Zeit abgelaufen. Noch 2 Versuche.",
                knightQuestion, "Zeit abgelaufen. Noch ein Versuch.",
                knightQuestion, "Zeit abgelaufen. Er stand auf e4.",
                queenQuestion,
            ),
            s.speaker.spoken.subList(3, 10),
        )
    }

    @Test
    fun repeatAsksAgain() = runTest {
        val s = Setup(this, oneRound)
        s.listener.says("noch mal").says("e4", firstSound = 1.seconds).says("d8")

        val result = s.session.run()

        assertEquals(0, result.quiz.skipped)
        assertEquals(1500.milliseconds, result.quiz.averageAnswerTime)
        assertEquals(listOf(knightQuestion, knightQuestion, "Richtig."), s.speaker.spoken.subList(3, 6))
    }

    @Test
    fun theRoundsGrowAndAreAnnounced() = runTest {
        val s = Setup(this, MemoryQuiz.withLayouts(List(3) { fivePieces }, MemoryRules(rounds = 3)))
        // round 1 all right, round 2 one wrong, round 3 again 3 pieces
        listOf("e4", "d8", "e4", "d7", "a1", "e4", "d8", "a1").forEach { s.listener.says(it) }

        val result = s.session.run()

        assertTrue(result.quiz.isFinished)
        assertEquals(1, result.quiz.mistakes)
        assertTrue("Richtig. Runde 1 geschafft, 20 Punkte." in s.speaker.spoken)
        assertTrue("Runde 2, 3 Figuren." in s.speaker.spoken)
        assertTrue("Richtig. Runde 2 geschafft, 35 Punkte." in s.speaker.spoken)
        assertTrue("Runde 3, 3 Figuren." in s.speaker.spoken)
        assertTrue("Weißer Turm a1." in s.speaker.spoken)
        assertFalse(s.speaker.spoken.any { it.startsWith("Schwarzer Bauer") })
        // 2.0 s on average: the tier below 3 s
        assertEquals(65 + 20, result.quiz.score)
    }

    @Test
    fun threeMistakesEndTheGame() = runTest {
        val s = Setup(this, MemoryQuiz.withLayouts(List(6) { fivePieces }), best = 100)
        s.listener.says("a2").says("a3").says("a4")

        val result = s.session.run()

        assertTrue(result.quiz.endedByMistakes)
        assertFalse(result.newHighscore)
        assertEquals(100, s.highscores.stored)
        assertEquals("Spiel vorbei nach 3 Fehlern. -15 Punkte. Im Schnitt 2,0 Sekunden je Figur.", s.speaker.spoken.last())
    }

    @Test
    fun cancelWhileShowingShowsThePiecesAgain() = runTest {
        val s = Setup(this, oneRound)
        s.listener.says("e4").says("d8")

        val job = launch { s.session.run() }
        advanceTimeBy(5_000) // in the pause after the knight
        runCurrent()
        job.cancel()
        runCurrent()
        assertFalse(s.session.state.value.shown)
        assertEquals(Stage.Idle, s.session.stage.value)

        val result = s.session.run()
        assertEquals(2, result.quiz.correct)
        assertEquals(shown, s.speaker.spoken.subList(2, 5))
        assertEquals(listOf("Merk dir 2 Figuren.", "Weißer Springer e4.") + shown, s.speaker.started.take(5))
    }

    @Test
    fun cancelWhileAskingAsksTheSamePieceWithoutShowingAgain() = runTest {
        val s = Setup(this, oneRound)
        s.listener.says("e4").says("d8").says("d8")

        // knight answered at 16.5 s, feedback 16.5-18.5, queen asked 18.5-20.5, listening from 20.5
        val job = launch { s.session.run() }
        advanceTimeBy(21_000)
        runCurrent()
        job.cancel()
        runCurrent()
        assertTrue(s.session.state.value.shown)

        s.session.run()
        assertEquals(queenQuestion, s.speaker.started[5])
        assertEquals(queenQuestion, s.speaker.started[6])
        assertEquals(1, s.speaker.spoken.count { it == "Merk dir 2 Figuren." })
    }

    @Test
    fun tapsAndButtonsAnswer() = runTest {
        val speaker = FakeSpeaker()
        val session = MemorySession(oneRound, speaker, NoListener, virtualClock(), FakeHighscoreStore())

        val job = launch { session.run() }
        // a tap while the pieces are shown answers nothing
        advanceTimeBy(5_000)
        runCurrent()
        session.tap(sq("e4"))
        // question 11-13, listening from 13; tap at 14
        advanceTimeBy(9_000)
        runCurrent()
        assertEquals(Stage.Listening(sq("e4"), 13_000, 8.seconds), session.stage.value)
        session.tap(sq("e4"))
        runCurrent()
        assertEquals(Outcome.CORRECT, session.state.value.lastVerdict!!.outcome)
        assertEquals(1.seconds, session.state.value.lastVerdict!!.responseTime)

        advanceTimeBy(5_000) // feedback 14-16, queen asked 16-18, listening from 18
        runCurrent()
        session.press(Command.SKIP)
        runCurrent()
        assertEquals(Outcome.SKIPPED, session.state.value.lastVerdict!!.outcome)
        advanceTimeBy(10_000)
        runCurrent()
        assertTrue(job.isCompleted)
    }

    @Test
    fun englishSession() = runTest {
        val clock = virtualClock()
        val speaker = FakeSpeaker()
        val listener = FakeListener(clock).says("e four").says("dee seven")
        val session = MemorySession(oneRound, speaker, listener, clock, FakeHighscoreStore(), Language.ENGLISH)

        session.run()

        assertEquals(
            listOf(
                "Remember 2 pieces.",
                "White knight e4.",
                "Black queen d8.",
                "Where was the white knight?",
                "Correct.",
                "Where was the black queen?",
                "Wrong, it was on d8.",
                "Quiz finished. 25 points, including a time bonus of 20. On average 2.0 seconds per piece. New high score!",
            ),
            speaker.spoken,
        )
    }

    @Test
    fun vibratesFromTheFirstQuestionOnNotWhileThePiecesAreShown() = runTest {
        val s = Setup(this, oneRound)
        s.listener.says("e4").says("a1")

        s.session.run()

        assertEquals(
            listOf(
                Pulse.LISTENING to knightQuestion,
                Pulse.CORRECT to knightQuestion,
                Pulse.LISTENING to queenQuestion,
                Pulse.WRONG to queenQuestion,
                Pulse.FINISHED to s.speaker.spoken[shown.size + 3], // after the feedback to the queen
            ),
            s.haptics.pulses,
        )
    }

    @Test
    fun cancelInTheLastFeedbackKeepsTheHighscore() = runTest {
        val s = Setup(this, oneRound)
        s.listener.says("e4").says("d8")

        // shown 0-11 s, knight asked and answered 11-16.5, feedback until 18.5, queen until 24,
        // last feedback 24-26
        val job = launch { s.session.run() }
        advanceTimeBy(25_000)
        runCurrent()
        assertEquals(Stage.Feedback, s.session.stage.value)
        job.cancel()
        runCurrent()

        assertTrue(s.session.state.value.isFinished)
        assertEquals(40, s.highscores.stored)
    }
}
