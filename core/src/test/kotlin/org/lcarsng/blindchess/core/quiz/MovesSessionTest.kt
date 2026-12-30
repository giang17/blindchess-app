@file:OptIn(ExperimentalCoroutinesApi::class)

package org.lcarsng.blindchess.core.quiz

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.lcarsng.blindchess.core.Pulse
import org.lcarsng.blindchess.core.Square
import org.lcarsng.blindchess.core.speech.Language
import kotlin.time.Duration.Companion.seconds

class MovesSessionTest {

    private fun sq(name: String) = Square.parse(name)!!

    private fun rounds(n: Int) = MovesQuiz.withLayouts(List(n) { movesRound }, MovesRules(rounds = n))

    private val shown = listOf("Merk dir 2 Figuren.", "Weißer Läufer c1.", "Schwarzer Bauer e3.")
    private val question = "Wohin kann der weiße Läufer auf c1 ziehen? Nenne alle Felder."

    /** Speaker 2 s per text; listener answers 2 s after the text, result 1.5 s later. */
    private class Setup(scope: TestScope, quiz: MovesQuiz, best: Int = 0, language: Language = Language.GERMAN) {
        val clock = scope.virtualClock()
        val speaker = FakeSpeaker()
        val listener = FakeListener(clock)
        val highscores = FakeHighscoreStore(best)
        val haptics = FakeHaptics(speaker)
        val session = MovesSession(quiz, speaker, listener, clock, highscores, language, haptics = haptics)
    }

    @Test
    fun piecesAreShownThenOneIsAskedUntilAllSquaresAreFound() = runTest {
        val s = Setup(this, rounds(1))
        s.listener.says("d2 und e3").says("b2 a3")

        val result = s.session.run()

        assertTrue(result.quiz.isFinished)
        assertEquals(4, result.quiz.foundTotal)
        assertEquals(90, result.quiz.score)
        assertTrue(result.newHighscore)
        assertEquals(90, s.highscores.stored)
        assertEquals(
            shown + listOf(
                question,
                "Richtig: d2, e3. Noch 2.",
                "Richtig: b2, a3. Alle 4 gefunden.",
                "Quiz beendet. 90 Punkte, davon 30 Zeitbonus. Im Schnitt 2,0 Sekunden je Antwort. Neuer Highscore!",
            ),
            s.speaker.spoken,
        )
    }

    @Test
    fun theStageShowsThePiecesThenAsksThePieceAsked() = runTest {
        val s = Setup(this, rounds(1))
        s.listener.says("a3 b2 d2 e3")

        // intro 0-2, bishop 2-4, pause 4-6, pawn 6-8, pause 8-11, question 11-13, listening from 13
        val job = launch { s.session.run() }
        val expected = listOf(
            1_000L to Stage.Showing(0),
            3_000L to Stage.Showing(1),
            5_000L to Stage.Showing(1, 4_000, 2.seconds),
            7_000L to Stage.Showing(2),
            10_900L to Stage.Showing(2, 8_000, 3.seconds),
            12_000L to Stage.Asking(sq("c1")),
            14_000L to Stage.Listening(sq("c1"), 13_000, 12.seconds),
        )
        var now = 0L
        for ((at, stage) in expected) {
            advanceTimeBy(at - now)
            runCurrent()
            now = at
            assertEquals("at $at ms", stage, s.session.stage.value)
        }
        job.join()
    }

    @Test
    fun theBoardOfAFinishedQuestionStaysAfterItsFeedbackAndAfterTheResult() = runTest {
        val s = Setup(this, rounds(1))
        s.listener.says("a3 b2 d2 e3")

        // listening from 13, result 16.5; feedback 16.5-18.5, review 3 s, result 21.5-23.5, review 3 s
        val job = launch { s.session.run() }
        val expected = listOf(
            17_000L to Stage.Feedback,
            19_000L to Stage.Review(18_500, 3.seconds),
            22_000L to Stage.Closing,
            24_000L to Stage.Review(23_500, 3.seconds),
            27_000L to Stage.Idle,
        )
        var now = 0L
        for ((at, stage) in expected) {
            advanceTimeBy(at - now)
            runCurrent()
            now = at
            assertEquals("at $at ms", stage, s.session.stage.value)
        }
        job.join()
    }

    @Test
    fun noReviewWithoutAPause() = runTest {
        val quiz = MovesQuiz.withLayouts(listOf(movesRound), MovesRules(rounds = 1, review = 0.seconds))
        val s = Setup(this, quiz)
        s.listener.says("a3 b2 d2 e3")
        val stages = mutableListOf<Stage>()
        val watch = launch { s.session.stage.collect { stages += it } }

        s.session.run()
        runCurrent()
        watch.cancel()

        assertTrue(stages.none { it is Stage.Review })
    }

    @Test
    fun repeatNamesTheSquaresFoundSoFar() = runTest {
        val s = Setup(this, rounds(1))
        s.listener.says("d2").says("noch mal").says("a3 b2 e3")

        s.session.run()

        assertEquals(
            listOf("Richtig: d2. Noch 3.", "Weißer Läufer auf c1. Gefunden: d2. Noch 3.", "Richtig: a3, b2, e3. Alle 4 gefunden."),
            s.speaker.spoken.subList(4, 7),
        )
    }

    @Test
    fun skipNamesTheMissedSquares() = runTest {
        val s = Setup(this, rounds(1))
        s.listener.says("b2").says("weiter")

        val result = s.session.run()

        assertEquals(1, result.quiz.skipped)
        assertEquals("Übersprungen. Verpasst: a3, d2, e3.", s.speaker.spoken[5])
    }

    @Test
    fun theNextRoundHasOnePieceMoreAfterACleanQuestion() = runTest {
        val s = Setup(this, rounds(2))
        s.listener.says("a3 b2 d2 e3").says("a3 b2 d2 e3")

        val result = s.session.run()

        assertEquals(8, result.quiz.foundTotal)
        assertTrue("Richtig: a3, b2, d2, e3. Alle 4 gefunden. Runde 1 geschafft, 60 Punkte." in s.speaker.spoken)
        assertTrue("Runde 2, 3 Figuren." in s.speaker.spoken)
        assertTrue("Weißer König h1." in s.speaker.spoken)
        assertTrue("Wohin kann der weiße Läufer auf c1 ziehen?" in s.speaker.spoken)
    }

    @Test
    fun threeWrongSquaresEndTheGame() = runTest {
        val s = Setup(this, rounds(6), best = 100)
        s.listener.says("c2 c3 c4")

        val result = s.session.run()

        assertTrue(result.quiz.endedByMistakes)
        assertEquals(100, s.highscores.stored)
        assertEquals(
            listOf("Falsch: c2, c3, c4.", "Spiel vorbei nach 3 Fehlern. -9 Punkte. Im Schnitt 2,0 Sekunden je Antwort."),
            s.speaker.spoken.takeLast(2),
        )
    }

    @Test
    fun englishTexts() = runTest {
        val s = Setup(this, rounds(1), language = Language.ENGLISH)
        s.listener.says("a3 b2 d2 e3")

        s.session.run()

        assertEquals(
            listOf(
                "Remember 2 pieces.", "White bishop c1.", "Black pawn e3.",
                "Where can the white bishop on c1 move? Name all its squares.",
                "Correct: a3, b2, d2, e3. All 4 found.",
            ),
            s.speaker.spoken.take(5),
        )
    }

    @Test
    fun vibratesFromTheQuestionOnForNewSquaresAndWrongOnes() = runTest {
        val s = Setup(this, rounds(1))
        s.listener.says("d2 und e3").says("b2 h8").says("a3")

        s.session.run()

        val first = "Richtig: d2, e3. Noch 2."
        val second = s.speaker.spoken[shown.size + 2] // the feedback to "b2 h8"
        assertEquals(
            listOf(
                Pulse.LISTENING to question,
                Pulse.CORRECT to question,
                Pulse.LISTENING to first,
                Pulse.WRONG to first,
                Pulse.LISTENING to second,
                Pulse.CORRECT to second,
                Pulse.FINISHED to s.speaker.spoken[shown.size + 3],
            ),
            s.haptics.pulses,
        )
    }

    @Test
    fun cancelInTheLastReviewKeepsTheHighscore() = runTest {
        val s = Setup(this, rounds(1))
        s.listener.says("a3 b2 d2 e3")

        // listening from 13 s, result 16.5; last feedback 16.5-18.5, review until 21.5
        val job = launch { s.session.run() }
        advanceTimeBy(20_000)
        runCurrent()
        assertTrue(s.session.stage.value is Stage.Review)
        job.cancel()
        runCurrent()

        assertTrue(s.session.state.value.isFinished)
        assertEquals(90, s.highscores.stored)
    }

    @Test
    fun aSecondTapOnAWrongSquareHasNoEffect() = runTest {
        val s = Setup(this, rounds(1))
        s.listener.says("a3 b2 d2 e3")

        // question 11-13 s; the second tap comes 150 ms into the feedback to the first
        val job = launch { s.session.run() }
        advanceTimeBy(12_000)
        s.session.tap(sq("h8"))
        advanceTimeBy(150)
        s.session.tap(sq("h8"))
        runCurrent()
        assertEquals(1, s.session.state.value.mistakes)
        job.join()
        assertEquals(4, s.session.state.value.foundTotal)
    }
}
