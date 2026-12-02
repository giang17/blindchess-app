package org.lcarsng.blindchess.core.quiz

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.lcarsng.blindchess.core.Square
import org.lcarsng.blindchess.core.SquareColor
import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class PositionQuizTest {

    // e4 white, d4 black, a1 black, h1 white, d5 white, e5 black, a8 white, h8 black, c3 black
    private val squares = listOf("e4", "d4", "a1", "h1", "d5", "e5", "a8", "h8", "c3").map { Square.parse(it)!! }

    private fun quiz(rules: QuizRules = QuizRules()) = PositionQuiz.withSquares(squares, rules)

    private fun right(quiz: PositionQuiz, time: Duration = 3.seconds) =
        quiz.evaluate(Reply.Color(quiz.currentSquare!!.color, time))

    private fun wrong(quiz: PositionQuiz, time: Duration = 3.seconds) =
        quiz.evaluate(Reply.Color(opposite(quiz.currentSquare!!.color), time))

    private fun opposite(c: SquareColor) = if (c == SquareColor.WHITE) SquareColor.BLACK else SquareColor.WHITE

    private fun PositionQuiz.repeat(n: Int, step: (PositionQuiz) -> PositionQuiz) =
        (1..n).fold(this) { q, _ -> step(q) }

    @Test
    fun startDrawsDistinctSquaresFromTheInjectedRandom() {
        val a = PositionQuiz.start(QuizRules(), Random(7))
        val b = PositionQuiz.start(QuizRules(), Random(7))
        assertEquals(a, b)
        assertEquals(9, a.squares.size)
        assertEquals(9, a.squares.toSet().size)
        assertEquals(30, PositionQuiz.start(QuizRules(rounds = 5, squaresPerRound = 6), Random(1)).squares.toSet().size)
    }

    @Test
    fun correctGivesTenPoints() {
        val q = right(quiz())
        assertEquals(10, q.points)
        assertEquals(1, q.correct)
        assertEquals(0, q.mistakes)
        assertEquals(Outcome.CORRECT, q.lastVerdict!!.outcome)
        assertEquals(squares[1], q.currentSquare)
    }

    @Test
    fun wrongCostsFivePointsAndCountsAsMistake() {
        val q = wrong(quiz())
        assertEquals(-5, q.points)
        assertEquals(1, q.mistakes)
        assertEquals(Outcome.WRONG, q.lastVerdict!!.outcome)
        assertEquals(squares[1], q.currentSquare)
    }

    @Test
    fun threeMistakesEndTheGameMidRound() {
        val q = quiz().repeat(3, ::wrong)
        assertTrue(q.isFinished)
        assertTrue(q.endedByMistakes)
        assertNull(q.currentSquare)
        assertThrows(IllegalStateException::class.java) { q.evaluate(Reply.Skip) }
    }

    @Test
    fun notUnderstoodAndSilenceAreNoMistakesAndAskTheSameSquareAgain() {
        val q1 = quiz().evaluate(Reply.Unrecognized)
        assertEquals(Outcome.NOT_UNDERSTOOD, q1.lastVerdict!!.outcome)
        assertEquals(2, q1.lastVerdict.attemptsLeft)
        assertEquals(squares[0], q1.currentSquare)
        val q2 = q1.evaluate(Reply.Silence)
        assertEquals(Outcome.NO_ANSWER, q2.lastVerdict!!.outcome)
        assertEquals(1, q2.lastVerdict.attemptsLeft)
        assertEquals(squares[0], q2.currentSquare)
        assertEquals(0, q2.mistakes)
        assertEquals(0, q2.points)
    }

    @Test
    fun thirdFailedAttemptSkipsTheSquare() {
        val q = quiz().evaluate(Reply.Silence).evaluate(Reply.Unrecognized).evaluate(Reply.Silence)
        val v = q.lastVerdict!!
        assertEquals(Outcome.SKIPPED, v.outcome)
        assertEquals(SkipReason.NO_ANSWER, v.skipReason)
        assertEquals(squares[0], v.square)
        assertEquals(squares[1], q.currentSquare)
        assertEquals(0, q.failedAttempts)
        assertEquals(1, q.skipped)
        assertEquals(0, q.mistakes)
    }

    @Test
    fun aFailedRecognizerUsesAnAttemptWithItsOwnOutcome() {
        val q1 = quiz().evaluate(Reply.Failed)
        assertEquals(Outcome.LISTEN_FAILED, q1.lastVerdict!!.outcome)
        assertEquals(2, q1.lastVerdict.attemptsLeft)
        val q3 = q1.evaluate(Reply.Silence).evaluate(Reply.Failed)
        assertEquals(SkipReason.LISTEN_FAILED, q3.lastVerdict!!.skipReason)
        assertEquals(0, q3.mistakes)
    }

    @Test
    fun timeUpInEnglish() {
        val q1 = quiz().evaluate(Reply.Silence)
        assertEquals("Time's up. 2 tries left.", EnglishPhrases.feedback(q1))
        assertEquals("Time's up. One try left.", EnglishPhrases.feedback(q1.evaluate(Reply.Silence)))
        assertEquals("Time's up. e4 is white.", EnglishPhrases.feedback(q1.evaluate(Reply.Silence).evaluate(Reply.Silence)))
        assertEquals("I couldn't listen.", EnglishPhrases.feedback(quiz().evaluate(Reply.Failed)))
    }

    @Test
    fun aCorrectAnswerResetsTheAttempts() {
        val q = right(quiz().evaluate(Reply.Silence).evaluate(Reply.Silence))
        assertEquals(0, q.failedAttempts)
        val r = q.evaluate(Reply.Silence).evaluate(Reply.Silence)
        assertEquals(squares[1], r.currentSquare)
    }

    @Test
    fun skipGivesNoPointsAndCountsForTheRound() {
        val q = quiz().evaluate(Reply.Skip).evaluate(Reply.Skip).evaluate(Reply.Skip)
        assertEquals(0, q.points)
        assertEquals(0, q.mistakes)
        assertEquals(3, q.skipped)
        assertEquals(SkipReason.PLAYER, q.lastVerdict!!.skipReason)
        assertTrue(q.roundJustCompleted)
        assertEquals(2, q.round)
        assertEquals(1, q.squareInRound)
    }

    @Test
    fun skippingEverythingEndsTheGameAfterAllSquares() {
        val q = quiz().repeat(9) { it.evaluate(Reply.Skip) }
        assertTrue(q.isFinished)
        assertFalse(q.endedByMistakes)
        assertEquals(0, q.score)
        assertNull(q.averageAnswerTime)
        assertEquals(0, q.timeBonus)
    }

    @Test
    fun roundsAndSquareNumbers() {
        var q = quiz()
        val seen = mutableListOf<Pair<Int, Int>>()
        while (!q.isFinished) {
            seen += q.round to q.squareInRound
            q = right(q)
        }
        assertEquals(listOf(1 to 1, 1 to 2, 1 to 3, 2 to 1, 2 to 2, 2 to 3, 3 to 1, 3 to 2, 3 to 3), seen)
        assertEquals(3, q.round)
        assertTrue(q.roundJustCompleted)
    }

    @Test
    fun roundJustCompletedOnlyAfterTheThirdSquare() {
        val q2 = right(right(quiz()))
        assertFalse(q2.roundJustCompleted)
        val q3 = right(q2)
        assertTrue(q3.roundJustCompleted)
        assertFalse(q3.evaluate(Reply.Silence).roundJustCompleted)
        assertFalse(right(q3).roundJustCompleted)
    }

    @Test
    fun perfectFastGame() {
        val q = quiz().repeat(9) { right(it, 1.seconds) }
        assertTrue(q.isFinished)
        assertEquals(90, q.points)
        assertEquals(1.seconds, q.averageAnswerTime)
        assertEquals(30, q.timeBonus)
        assertEquals(120, q.score)
    }

    @Test
    fun bonusTiersAtTheirLimits() {
        fun bonus(avg: Duration) = quiz().repeat(9) { right(it, avg) }.timeBonus
        assertEquals(30, bonus(1999.milliseconds))
        assertEquals(20, bonus(2.seconds))
        assertEquals(20, bonus(2999.milliseconds))
        assertEquals(10, bonus(3.seconds))
        assertEquals(10, bonus(3999.milliseconds))
        assertEquals(0, bonus(4.seconds))
    }

    @Test
    fun bonusIsOnlyGivenAtTheEnd() {
        val q = quiz().repeat(8) { right(it, 1.seconds) }
        assertFalse(q.isFinished)
        assertEquals(0, q.timeBonus)
        assertEquals(80, q.score)
    }

    @Test
    fun averageCountsOnlyAnsweredSquares() {
        // 2 skips (no time), then 7 answers: six of 1 s and one slow 4.5 s -> 10.5 / 7 = 1.5 s
        var q = quiz().evaluate(Reply.Skip).evaluate(Reply.Silence).evaluate(Reply.Silence).evaluate(Reply.Silence)
        repeat(6) { q = right(q, 1.seconds) }
        q = wrong(q, 4500.milliseconds)
        assertTrue(q.isFinished)
        assertEquals(1500.milliseconds, q.averageAnswerTime)
        assertEquals(30, q.timeBonus)
        assertEquals(60 - 5 + 30, q.score)
    }

    @Test
    fun gameOverByMistakesGetsNoBonus() {
        val q = quiz().repeat(3) { wrong(it, 2.seconds) }
        assertTrue(q.endedByMistakes)
        assertEquals(2.seconds, q.averageAnswerTime)
        assertEquals(0, q.timeBonus)
        assertEquals(-15, q.score)
    }

    @Test
    fun mistakesBelowTheLimitKeepTheBonus() {
        val q = quiz().repeat(2) { wrong(it, 1.seconds) }.repeat(7) { right(it, 1.seconds) }
        assertTrue(q.isFinished)
        assertFalse(q.endedByMistakes)
        assertEquals(30, q.timeBonus)
        assertEquals(70 - 10 + 30, q.score)
    }

    @Test
    fun highscoreComparison() {
        val done = quiz().repeat(9) { right(it, 10.seconds) }
        assertEquals(90, done.score)
        assertTrue(done.isNewHighscore(89))
        assertFalse(done.isNewHighscore(90))
        assertFalse(right(quiz()).isNewHighscore(0))
    }

    @Test
    fun rulesAreParameters() {
        val rules = QuizRules(
            rounds = 1, squaresPerRound = 2, maxMistakes = 2, attemptsPerSquare = 1,
            pointsCorrect = 3, pointsWrong = -1, pointsSkipped = -2,
            timeBonus = listOf(TimeBonus(5.seconds, 7)),
        )
        val q = PositionQuiz.withSquares(squares.take(2), rules)
        val skipped = q.evaluate(Reply.Silence)
        assertEquals(Outcome.SKIPPED, skipped.lastVerdict!!.outcome)
        assertEquals(-2, skipped.points)
        val over = wrong(skipped, 1.seconds)
        assertTrue(over.isFinished)
        assertFalse(over.endedByMistakes)
        assertEquals(-3 + 7, over.score)
        val strict = PositionQuiz.withSquares(squares.take(2), rules.copy(maxMistakes = 1))
        val gameOver = wrong(strict, 1.seconds)
        assertTrue(gameOver.endedByMistakes)
        assertEquals(-1, gameOver.score)
    }

    @Test
    fun invalidRulesAreRejected() {
        assertThrows(IllegalArgumentException::class.java) { QuizRules(rounds = 0) }
        assertThrows(IllegalArgumentException::class.java) { QuizRules(rounds = 9, squaresPerRound = 8) }
        assertThrows(IllegalArgumentException::class.java) {
            QuizRules(timeBonus = listOf(TimeBonus(9.seconds, 20), TimeBonus(7.seconds, 30)))
        }
        assertThrows(IllegalArgumentException::class.java) { PositionQuiz.withSquares(squares.take(3)) }
    }
}
