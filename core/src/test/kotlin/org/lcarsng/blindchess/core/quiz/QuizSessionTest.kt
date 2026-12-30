@file:OptIn(ExperimentalCoroutinesApi::class)

package org.lcarsng.blindchess.core.quiz

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.lcarsng.blindchess.core.HighscoreStore
import org.lcarsng.blindchess.core.Pulse
import org.lcarsng.blindchess.core.Square
import org.lcarsng.blindchess.core.SquareColor
import org.lcarsng.blindchess.core.speech.Command
import org.lcarsng.blindchess.core.speech.Language
import org.lcarsng.blindchess.core.speech.NoListener
import org.lcarsng.blindchess.core.speech.SilentSpeaker
import org.lcarsng.blindchess.core.speech.TimedNoListener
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
        val haptics = FakeHaptics(speaker)
        val session = QuizSession(quiz, speaker, listener, clock, highscores, haptics = haptics)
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
                de.question(first), "Zeit abgelaufen. Noch 2 Versuche.",
                de.question(first), "Nicht verstanden. Sag weiß oder schwarz.",
                de.question(first), "Ich überspringe $first. Es ist ${word(first)}.",
                de.question(s.quiz.squares[1]),
            ),
            s.speaker.spoken.take(7),
        )
    }

    @Test
    fun whenTheTimeIsUpTheTriesLeftAreSaid() = runTest {
        val s = Setup(this, PositionQuiz.start(QuizRules(), Random(5)))
        val first = s.quiz.squares[0]
        s.listener.silent().silent().silent()
        s.quiz.squares.drop(1).forEach { s.listener.says(word(it)) }

        val result = s.session.run()

        assertEquals(1, result.quiz.skipped)
        assertEquals(0, result.quiz.mistakes)
        assertEquals(
            listOf(
                de.question(first), "Zeit abgelaufen. Noch 2 Versuche.",
                de.question(first), "Zeit abgelaufen. Noch ein Versuch.",
                de.question(first), "Zeit abgelaufen. $first ist ${word(first)}.",
                de.question(s.quiz.squares[1]),
            ),
            s.speaker.spoken.take(7),
        )
    }

    @Test
    fun aFailedRecognizerIsNotCalledTimeUp() = runTest {
        val s = Setup(this, PositionQuiz.start(QuizRules(), Random(5)))
        val first = s.quiz.squares[0]
        s.listener.fails().says(word(first))
        s.quiz.squares.drop(1).forEach { s.listener.says(word(it)) }

        val result = s.session.run()

        assertEquals(0, result.quiz.skipped)
        assertEquals(listOf(de.question(first), "Ich konnte nicht zuhören.", de.question(first), "Richtig."), s.speaker.spoken.take(4))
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
    fun cancelInTheLastFeedbackKeepsTheHighscore() = runTest {
        val s = Setup(this, PositionQuiz.start(QuizRules(rounds = 1, squaresPerRound = 1), Random(1)))
        s.listener.says(word(s.quiz.squares[0]))

        // question 0-2 s, answer 2-5.5 s, last feedback 5.5-7.5 s
        val job = launch { s.session.run() }
        advanceTimeBy(6_000)
        runCurrent()
        assertEquals(Stage.Feedback, s.session.stage.value)
        job.cancel()
        runCurrent()

        assertTrue(s.session.state.value.isFinished)
        assertEquals(s.session.state.value.score, s.highscores.stored)
    }

    /** The store of the apps suspends (DataStore): leaving while it writes must not stop it. */
    @Test
    fun cancelWhileTheHighscoreIsSavedStillSavesIt() = runTest {
        val clock = virtualClock()
        val quiz = PositionQuiz.start(QuizRules(rounds = 1, squaresPerRound = 1), Random(1))
        val listener = FakeListener(clock).says(word(quiz.squares[0]))
        val highscores = object : HighscoreStore {
            var stored = 0
            override suspend fun best(): Int {
                delay(100)
                return stored
            }

            override suspend fun save(score: Int) {
                delay(100)
                stored = score
            }
        }
        val session = QuizSession(quiz, FakeSpeaker(), listener, clock, highscores)

        // answered at 5.5 s, best read until 5.6 s, saved until 5.7 s
        val job = launch { session.run() }
        advanceTimeBy(5_550)
        runCurrent()
        assertEquals(0, highscores.stored)
        job.cancel()
        job.join()

        assertTrue(job.isCancelled)
        assertEquals(session.state.value.score, highscores.stored)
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

    // --- Buttons ---------------------------------------------------------------------------

    private fun command(square: Square) = if (square.color == SquareColor.WHITE) Command.WHITE else Command.BLACK

    @Test
    fun aButtonAnswersWhileListening() = runTest {
        val s = Setup(this, PositionQuiz.start(QuizRules(), Random(11)))
        s.listener.silent().silent()
        val first = s.quiz.squares[0]

        // question 0-2 s, listening from 2 s; the press comes 1.5 s into listening
        val job = launch { s.session.run() }
        advanceTimeBy(3_500)
        runCurrent()
        s.session.press(command(first))
        runCurrent()

        val state = s.session.state.value
        assertEquals(Outcome.CORRECT, state.lastVerdict!!.outcome)
        assertEquals(1500.milliseconds, state.lastVerdict.responseTime)
        assertEquals(listOf(de.question(first)), s.speaker.spoken)
        assertEquals("Richtig.", s.speaker.started.last())
        job.cancel()
    }

    @Test
    fun aButtonAnswersWhileTheQuestionIsSpokenAndStopsIt() = runTest {
        val s = Setup(this, PositionQuiz.start(QuizRules(), Random(12)))
        val first = s.quiz.squares[0]

        val job = launch { s.session.run() }
        advanceTimeBy(1_000)
        runCurrent()
        s.session.press(command(first))
        runCurrent()

        val verdict = s.session.state.value.lastVerdict!!
        assertEquals(Outcome.CORRECT, verdict.outcome)
        assertEquals(0.milliseconds, verdict.responseTime)
        assertFalse(de.question(first) in s.speaker.spoken)
        assertEquals(0, s.listener.calls)
        job.cancel()
    }

    @Test
    fun repeatAndSkipButtons() = runTest {
        val s = Setup(this, PositionQuiz.start(QuizRules(), Random(13)))
        s.listener.silent().silent().silent()
        val (first, second) = s.quiz.squares

        val job = launch { s.session.run() }
        advanceTimeBy(3_000)
        runCurrent()
        s.session.press(Command.REPEAT)
        advanceTimeBy(3_000) // the question again 3-5 s, listening from 5 s
        runCurrent()
        assertEquals(listOf(de.question(first), de.question(first)), s.speaker.spoken)
        assertEquals(0, s.session.state.value.failedAttempts)

        s.session.press(Command.SKIP)
        runCurrent()
        val state = s.session.state.value
        assertEquals(Outcome.SKIPPED, state.lastVerdict!!.outcome)
        assertEquals(SkipReason.PLAYER, state.lastVerdict.skipReason)
        assertEquals(second, state.currentSquare)
        job.cancel()
    }

    @Test
    fun aPressDuringTheFeedbackDoesNotAnswerTheNextQuestion() = runTest {
        val s = Setup(this, PositionQuiz.start(QuizRules(), Random(14)))
        val (first, second) = s.quiz.squares
        s.listener.says(word(first)).silent()

        // question 0-2 s, answer heard at 5.5 s, "Richtig." 5.5-7.5 s
        val job = launch { s.session.run() }
        advanceTimeBy(6_000)
        runCurrent()
        s.session.press(command(second))
        advanceTimeBy(4_000) // next question 7.5-9.5 s, then listening
        runCurrent()

        val state = s.session.state.value
        assertEquals(1, state.correct)
        assertEquals(second, state.currentSquare)
        assertEquals(de.question(second), s.speaker.spoken.last())
        job.cancel()
    }

    @Test
    fun byButtonsOnlyAGameWithoutAnswersEndsByTheTimeLimit() = runTest {
        val quiz = PositionQuiz.start(QuizRules(), Random(15))
        val session = QuizSession(quiz, SilentSpeaker(), TimedNoListener, virtualClock(), FakeHighscoreStore())

        val result = session.run()

        assertTrue(result.quiz.isFinished)
        assertEquals(0, result.quiz.correct)
    }

    @Test
    fun byButtonsOnlyRepeatStartsTheTimeAgain() = runTest {
        val quiz = PositionQuiz.start(QuizRules(), Random(15))
        val silent = SilentSpeaker()
        val session = QuizSession(quiz, silent, TimedNoListener, virtualClock(), FakeHighscoreStore())
        val asked = silent.readingTime(de.question(quiz.squares[0])).inWholeMilliseconds

        val job = launch { session.run() }
        advanceTimeBy(asked + 5_000)
        runCurrent()
        assertEquals(Stage.Listening(quiz.squares[0], asked, 8.seconds), session.stage.value)
        session.press(Command.REPEAT)
        advanceTimeBy(asked + 1_000)
        runCurrent()
        // asked again: listening anew, 8 s from the end of the repeated question, no try used
        assertEquals(Stage.Listening(quiz.squares[0], 2 * asked + 5_000, 8.seconds), session.stage.value)
        assertEquals(quiz, session.state.value)
        job.cancel()
    }

    @Test
    fun aGameByButtonsOnly() = runTest {
        val quiz = PositionQuiz.start(QuizRules(), Random(15))
        val speaker = FakeSpeaker()
        val session = QuizSession(quiz, speaker, NoListener, virtualClock(), FakeHighscoreStore())

        val job = launch { session.run() }
        for (square in quiz.squares) {
            // question 2 s, then one second to think; the feedback takes 2 s
            advanceTimeBy(3_000)
            runCurrent()
            session.press(command(square))
            advanceTimeBy(2_000)
            runCurrent()
        }
        advanceTimeBy(60_000)
        runCurrent()

        assertTrue(job.isCompleted)
        val state = session.state.value
        assertTrue(state.isFinished)
        assertEquals(9, state.correct)
        assertEquals(1.seconds, state.averageAnswerTime)
        assertEquals(120, state.score)
    }

    @Test
    fun theSilentSpeakerTakesAsLongAsReading() {
        val silent = SilentSpeaker()
        assertEquals(1.seconds, silent.readingTime("Richtig."))
        assertEquals(3.seconds, silent.readingTime("Falsch, e4 ist weiß. Runde 2 geschafft, 20 Punkte."))
    }

    @Test
    fun withoutAVoiceTheFeedbackStaysForItsReadingTime() = runTest {
        val quiz = PositionQuiz.start(QuizRules(), Random(15))
        val silent = SilentSpeaker()
        val session = QuizSession(quiz, silent, NoListener, virtualClock(), FakeHighscoreStore())
        val first = quiz.squares[0]
        val question = de.question(first)
        val wrong = "Falsch, $first ist ${word(first)}."

        val job = launch { session.run() }
        runCurrent()
        assertEquals(question, session.caption.value)
        // the question is "spoken" for its reading time, then the session waits for a button
        advanceTimeBy(silent.readingTime(question).inWholeMilliseconds + 500)
        runCurrent()
        assertTrue(session.stage.value is Stage.Listening)
        session.press(if (first.color == SquareColor.WHITE) Command.BLACK else Command.WHITE)
        runCurrent()
        assertEquals(Stage.Feedback, session.stage.value)
        assertEquals(wrong, session.caption.value)
        // still there just before its reading time is up, the next question right after
        advanceTimeBy(silent.readingTime(wrong).inWholeMilliseconds - 100)
        runCurrent()
        assertEquals(wrong, session.caption.value)
        advanceTimeBy(200)
        runCurrent()
        assertEquals(de.question(quiz.squares[1]), session.caption.value)
        job.cancel()
    }

    // --- Stage -----------------------------------------------------------------------------

    @Test
    fun theStageFollowsTheFlow() = runTest {
        val rules = QuizRules(rounds = 1, squaresPerRound = 1)
        val s = Setup(this, PositionQuiz.start(rules, Random(16)))
        val square = s.quiz.squares[0]
        s.listener.says(word(square))
        assertEquals(Stage.Idle, s.session.stage.value)

        // question 0-2 s, listening 2-5.5 s, feedback 5.5-7.5 s, result from 7.5 s
        val job = launch { s.session.run() }
        advanceTimeBy(1_000)
        runCurrent()
        assertEquals(Stage.Asking(square), s.session.stage.value)
        advanceTimeBy(2_000)
        runCurrent()
        assertEquals(Stage.Listening(square, sinceMillis = 2_000, timeout = 8.seconds), s.session.stage.value)
        advanceTimeBy(3_000)
        runCurrent()
        assertEquals(Stage.Feedback, s.session.stage.value)
        advanceTimeBy(2_000)
        runCurrent()
        assertEquals(Stage.Closing, s.session.stage.value)
        job.join()
        assertEquals(Stage.Idle, s.session.stage.value)
    }

    @Test
    fun theCaptionIsWhatIsSpokenAndStaysWhileListening() = runTest {
        val rules = QuizRules(rounds = 1, squaresPerRound = 1)
        val s = Setup(this, PositionQuiz.start(rules, Random(16)))
        val square = s.quiz.squares[0]
        s.listener.says(word(square))
        assertEquals(null, s.session.caption.value)

        // question 0-2 s, listening 2-5.5 s, feedback 5.5-7.5 s, result from 7.5 s
        val job = launch { s.session.run() }
        advanceTimeBy(1_000)
        runCurrent()
        assertEquals(de.question(square), s.session.caption.value)
        advanceTimeBy(2_000)
        runCurrent()
        assertTrue(s.session.stage.value is Stage.Listening)
        assertEquals(de.question(square), s.session.caption.value)
        advanceTimeBy(3_000)
        runCurrent()
        assertEquals("Richtig.", s.session.caption.value)
        advanceTimeBy(2_000)
        runCurrent()
        assertEquals(s.speaker.started.last(), s.session.caption.value)
        assertTrue(s.session.caption.value!!.startsWith("Quiz beendet."))
        job.join()
        assertEquals(null, s.session.caption.value)
    }

    @Test
    fun theCaptionIsGoneAfterACancel() = runTest {
        val s = Setup(this, PositionQuiz.start(QuizRules(), Random(17)))
        s.listener.silent()
        val job = launch { s.session.run() }
        advanceTimeBy(3_000)
        runCurrent()
        assertEquals(de.question(s.quiz.squares[0]), s.session.caption.value)
        job.cancel()
        runCurrent()
        assertEquals(null, s.session.caption.value)
    }

    @Test
    fun theStageIsIdleAfterACancel() = runTest {
        val s = Setup(this, PositionQuiz.start(QuizRules(), Random(17)))
        s.listener.silent()
        val job = launch { s.session.run() }
        advanceTimeBy(3_000)
        runCurrent()
        assertTrue(s.session.stage.value is Stage.Listening)
        job.cancel()
        runCurrent()
        assertEquals(Stage.Idle, s.session.stage.value)
    }

    @Test
    fun vibratesWhenListeningBeginsAfterARightOrWrongAnswerAndAtTheEnd() = runTest {
        val s = Setup(this, PositionQuiz.start(QuizRules(rounds = 1, squaresPerRound = 2), Random(1)))
        val (first, second) = s.quiz.squares
        s.listener.says(word(first)).says(wrongWord(second))

        s.session.run()

        val q1 = de.question(first)
        val q2 = de.question(second)
        assertEquals(
            listOf(
                Pulse.LISTENING to q1,
                Pulse.CORRECT to q1,
                Pulse.LISTENING to q2,
                Pulse.WRONG to q2,
                Pulse.FINISHED to s.speaker.spoken[3], // after the feedback to the second answer
            ),
            s.haptics.pulses,
        )
    }

    @Test
    fun noAnswerAsksAgainWithoutAVibrationOfItsOwn() = runTest {
        val s = Setup(this, PositionQuiz.start(QuizRules(rounds = 1, squaresPerRound = 1), Random(1)))
        s.listener.silent().says("Preis").says(word(s.quiz.squares[0]))

        s.session.run()

        assertEquals(
            listOf(Pulse.LISTENING, Pulse.LISTENING, Pulse.LISTENING, Pulse.CORRECT, Pulse.FINISHED),
            s.haptics.pulses.map { it.first },
        )
    }

    @Test
    fun aButtonWhileTheQuestionIsSpokenGivesNoListeningPulse() = runTest {
        val s = Setup(this, PositionQuiz.start(QuizRules(), Random(12)))

        val job = launch { s.session.run() }
        advanceTimeBy(1_000)
        runCurrent()
        s.session.press(command(s.quiz.squares[0]))
        runCurrent()

        assertEquals(listOf(Pulse.CORRECT to null), s.haptics.pulses)
        job.cancel()
    }
}
