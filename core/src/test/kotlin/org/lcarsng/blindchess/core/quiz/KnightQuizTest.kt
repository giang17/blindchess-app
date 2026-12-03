package org.lcarsng.blindchess.core.quiz

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.lcarsng.blindchess.core.Square
import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class KnightQuizTest {

    private fun sq(name: String) = Square.parse(name)!!
    private fun sqs(vararg names: String) = names.map(::sq)

    // a1: b3 c2 (2 targets); h8: f7 g6 (2); b1: a3 c3 d2 (3)
    private val corners = sqs("a1", "h8", "b1", "a1", "h8", "b1", "a1", "h8", "b1")

    private fun quiz(knights: List<Square> = corners, rules: QuizRules = QuizRules.KNIGHT) =
        KnightQuiz.withKnights(knights, rules)

    private fun KnightQuiz.say(vararg names: String, time: Duration = 3.seconds) =
        evaluate(SquaresReply.Squares(sqs(*names), time))

    /** Names all targets of the current knight, one answer each. */
    private fun KnightQuiz.solve(time: Duration = 3.seconds) =
        targets.fold(this) { q, t -> q.evaluate(SquaresReply.Squares(listOf(t), time)) }

    @Test
    fun knightMoves() {
        assertEquals(sqs("b3", "c2"), sq("a1").knightMoves())
        assertEquals(sqs("c3", "c5", "d2", "d6", "f2", "f6", "g3", "g5"), sq("e4").knightMoves())
        assertEquals(sqs("f7", "g6"), sq("h8").knightMoves())
        assertEquals(sqs("a3", "c3", "d2"), sq("b1").knightMoves())
        // every square reaches 2 to 8 squares, 336 moves in all
        assertEquals(336, Square.all.sumOf { it.knightMoves().size })
        assertTrue(Square.all.all { it.knightMoves().size in 2..8 })
    }

    @Test
    fun startDrawsDistinctKnightsFromTheInjectedRandom() {
        val a = KnightQuiz.start(QuizRules.KNIGHT, Random(7))
        assertEquals(a, KnightQuiz.start(QuizRules.KNIGHT, Random(7)))
        assertEquals(9, a.knights.size)
        assertEquals(9, a.knights.toSet().size)
        assertEquals(a.knights[0], a.currentKnight)
        assertThrows(IllegalArgumentException::class.java) { KnightQuiz.withKnights(sqs("a1")) }
    }

    @Test
    fun rulesOfTheKnightQuiz() {
        val rules = QuizRules.KNIGHT
        assertEquals(3, rules.rounds)
        assertEquals(3, rules.squaresPerRound)
        assertEquals(3, rules.maxMistakes)
        assertEquals(15, rules.pointsCorrect)
        assertEquals(-3, rules.pointsWrong)
        assertEquals(0, rules.pointsSkipped)
    }

    @Test
    fun foundSquaresScoreAndSolveThePosition() {
        val q1 = quiz().say("b3")
        val v1 = q1.lastVerdict!!
        assertEquals(SquaresOutcome.ANSWERED, v1.outcome)
        assertEquals(listOf(NamedSquare(sq("b3"), SquareOutcome.FOUND)), v1.named)
        assertEquals(15, v1.points)
        assertEquals(sqs("c2"), v1.missed)
        assertFalse(v1.positionDone)
        assertEquals(0, q1.position)
        assertEquals(setOf(sq("b3")), q1.found)

        val q2 = q1.say("c2")
        val v2 = q2.lastVerdict!!
        assertTrue(v2.allFound)
        assertTrue(v2.positionDone)
        assertEquals(1, q2.position)
        assertEquals(sq("h8"), q2.currentKnight)
        assertEquals(emptySet<Square>(), q2.found)
        assertEquals(30, q2.points)
        assertEquals(2, q2.foundTotal)
    }

    @Test
    fun wrongSquaresCostAndCountAsMistakes() {
        val q = quiz().say("a2")
        assertEquals(-3, q.points)
        assertEquals(1, q.mistakes)
        assertEquals(setOf(sq("a2")), q.wrong)
        assertEquals(SquareOutcome.WRONG, q.lastVerdict!!.named.single().outcome)
        // the knight's own square is wrong as well; the same wrong square again counts again
        val again = q.say("a1").say("a2")
        assertEquals(3, again.mistakes)
        assertTrue(again.endedByMistakes)
        assertTrue(again.isFinished)
        assertNull(again.currentKnight)
    }

    @Test
    fun aSquareFoundBeforeCostsNothing() {
        val q = quiz().say("b3").say("b3", time = 1.seconds)
        val v = q.lastVerdict!!
        assertEquals(SquareOutcome.ALREADY_FOUND, v.named.single().outcome)
        assertEquals(0, v.points)
        assertEquals(15, q.points)
        assertEquals(0, q.mistakes)
        // an answer of found squares only is not timed
        assertEquals(1, q.answered)
        assertEquals(3.seconds, q.averageAnswerTime)
    }

    @Test
    fun severalSquaresInOneAnswer() {
        val q = quiz().say("c2", "a2", "b3")
        val v = q.lastVerdict!!
        assertEquals(
            listOf(SquareOutcome.FOUND, SquareOutcome.WRONG, SquareOutcome.FOUND),
            v.named.map { it.outcome },
        )
        assertEquals(27, v.points)
        assertTrue(v.positionDone)
        assertEquals(1, q.position)
        assertEquals(1, q.answered)
    }

    @Test
    fun squaresAfterTheSolutionAreNotEvaluated() {
        val v = quiz().say("b3", "c2", "a2").lastVerdict!!
        assertEquals(sqs("b3", "c2"), v.named.map { it.square })
        assertEquals(30, v.points)
    }

    @Test
    fun squaresAfterTheThirdMistakeAreNotEvaluated() {
        val q = quiz().say("a2", "a3", "a4", "b3")
        assertEquals(3, q.mistakes)
        assertEquals(sqs("a2", "a3", "a4"), q.lastVerdict!!.named.map { it.square })
        assertFalse(q.lastVerdict!!.positionDone)
        assertEquals(-9, q.points)
    }

    @Test
    fun mistakesCountOverTheWholeGame() {
        val q = quiz().say("a2").solve().say("a1").solve().say("b2")
        assertTrue(q.endedByMistakes)
        assertEquals(2, q.position)
    }

    @Test
    fun skipGivesUpThePositionAndListsTheMissedSquares() {
        val q = quiz().say("b3").evaluate(SquaresReply.Skip)
        val v = q.lastVerdict!!
        assertEquals(SquaresOutcome.SKIPPED, v.outcome)
        assertEquals(SkipReason.PLAYER, v.skipReason)
        assertEquals(sqs("c2"), v.missed)
        assertTrue(v.positionDone)
        assertEquals(1, q.skipped)
        assertEquals(1, q.position)
        assertEquals(15, q.points)
    }

    @Test
    fun unusableAnswersInARowSkipThePosition() {
        val q1 = quiz().evaluate(SquaresReply.Silence)
        assertEquals(SquaresOutcome.NO_ANSWER, q1.lastVerdict!!.outcome)
        assertEquals(2, q1.lastVerdict!!.attemptsLeft)
        val q2 = q1.evaluate(SquaresReply.Unrecognized)
        assertEquals(SquaresOutcome.NOT_UNDERSTOOD, q2.lastVerdict!!.outcome)
        assertEquals(0, q2.position)
        val q3 = q2.evaluate(SquaresReply.Silence)
        assertEquals(SquaresOutcome.SKIPPED, q3.lastVerdict!!.outcome)
        assertEquals(SkipReason.NO_ANSWER, q3.lastVerdict!!.skipReason)
        assertEquals(1, q3.position)
        assertEquals(0, q3.failedAttempts)
    }

    @Test
    fun aFailedRecognizerUsesAnAttemptWithItsOwnOutcome() {
        val q1 = quiz().evaluate(SquaresReply.Failed)
        assertEquals(SquaresOutcome.LISTEN_FAILED, q1.lastVerdict!!.outcome)
        assertEquals(2, q1.lastVerdict!!.attemptsLeft)
        assertEquals("Ich konnte nicht zuhören.", GermanKnightPhrases.feedback(q1))
        val q3 = q1.evaluate(SquaresReply.Failed).evaluate(SquaresReply.Failed)
        assertEquals(SkipReason.LISTEN_FAILED, q3.lastVerdict!!.skipReason)
    }

    @Test
    fun anAnswerResetsTheUnusableAttempts() {
        val q = quiz().evaluate(SquaresReply.Silence).evaluate(SquaresReply.Silence).say("b3")
            .evaluate(SquaresReply.Silence).evaluate(SquaresReply.Silence)
        assertEquals(0, q.position)
        assertEquals(2, q.failedAttempts)
    }

    @Test
    fun roundsAndRoundCompletion() {
        var q = quiz()
        assertEquals(1, q.round)
        assertEquals(1, q.positionInRound)
        q = q.solve().solve()
        assertFalse(q.roundJustCompleted)
        assertEquals(3, q.positionInRound)
        q = q.solve()
        assertTrue(q.roundJustCompleted)
        assertEquals(2, q.round)
        q = q.say("a2") // the next answer does not finish a round
        assertFalse(q.roundJustCompleted)
    }

    @Test
    fun perfectGameWithTimeBonus() {
        var q = quiz()
        repeat(9) { q = q.solve(time = 2500.milliseconds) }
        assertTrue(q.isFinished)
        assertFalse(q.endedByMistakes)
        assertEquals(21, q.foundTotal) // 3 × (2 + 2 + 3)
        assertEquals(315, q.points)
        assertEquals(2500.milliseconds, q.averageAnswerTime)
        assertEquals(30, q.timeBonus)
        assertEquals(345, q.score)
        assertTrue(q.isNewHighscore(344))
        assertFalse(q.isNewHighscore(345))
    }

    @Test
    fun noTimeBonusBeforeTheEndOrAfterAGameOver() {
        val running = quiz().solve(time = 1.seconds)
        assertEquals(0, running.timeBonus)
        assertFalse(running.isNewHighscore(0))
        val lost = quiz().say("a2", "a3", "a4", time = 1.seconds)
        assertEquals(0, lost.timeBonus)
        assertTrue(lost.isNewHighscore(-10))
    }

    @Test
    fun timeBonusTiers() {
        val rules = QuizRules.KNIGHT
        assertEquals(30, rules.bonusFor(2999.milliseconds))
        assertEquals(20, rules.bonusFor(3.seconds))
        assertEquals(10, rules.bonusFor(4500.milliseconds))
        assertEquals(0, rules.bonusFor(5.seconds))
    }

    @Test
    fun evaluatingAfterTheEndFails() {
        val lost = quiz().say("a2", "a3", "a4")
        assertThrows(IllegalStateException::class.java) { lost.evaluate(SquaresReply.Skip) }
    }
}
