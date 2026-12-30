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

class ReachQuizTest {

    private fun sq(name: String) = Square.parse(name)!!
    private fun sqs(vararg names: String) = names.map(::sq)

    // a1: b3 c2 (2 targets); h8: f7 g6 (2); b1: a3 c3 d2 (3)
    private val corners = sqs("a1", "h8", "b1", "a1", "h8", "b1", "a1", "h8", "b1")

    private fun quiz(knights: List<Square> = corners, rules: QuizRules = QuizRules.KNIGHT) =
        ReachQuiz.withSquares(ReachPiece.KNIGHT, knights, rules)

    private fun ReachQuiz.say(vararg names: String, time: Duration = 3.seconds) =
        evaluate(SquaresReply.Squares(sqs(*names), time))

    /** Names all targets of the current knight, one answer each. */
    private fun ReachQuiz.solve(time: Duration = 3.seconds) =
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
        val a = ReachQuiz.start(ReachPiece.KNIGHT, QuizRules.KNIGHT, Random(7))
        assertEquals(a, ReachQuiz.start(ReachPiece.KNIGHT, QuizRules.KNIGHT, Random(7)))
        assertEquals(9, a.squares.size)
        assertEquals(9, a.squares.toSet().size)
        assertEquals(a.squares[0], a.currentSquare)
        assertThrows(IllegalArgumentException::class.java) { ReachQuiz.withSquares(ReachPiece.KNIGHT, sqs("a1")) }
    }

    @Test
    fun rulesOfTheReachQuiz() {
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
        assertTrue(v2.solved)
        assertTrue(v2.positionDone)
        assertEquals(1, q2.position)
        assertEquals(sq("h8"), q2.currentSquare)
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
        assertNull(again.currentSquare)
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
        assertEquals("Ich konnte nicht zuhören.", GermanReachPhrases.feedback(q1))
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
        assertEquals(1, q.verdictRound) // the board of the third position still belongs to round 1
        q = q.say("a2") // the next answer does not finish a round
        assertFalse(q.roundJustCompleted)
        assertEquals(2, q.verdictRound)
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

    // --- Bishop: 6 of its squares ------------------------------------------------------------

    // a1: b2 c3 d4 e5 f6 g7 h8 (7 targets); d4: 13; h1: a8..g2 (7)
    private val bishops = sqs("a1", "d4", "h1", "a1", "d4", "h1", "a1", "d4", "h1")

    private fun bishop(squares: List<Square> = bishops) = ReachQuiz.withSquares(ReachPiece.BISHOP, squares)

    @Test
    fun bishopMoves() {
        val bishop = ReachPiece.BISHOP
        assertEquals(sqs("b2", "c3", "d4", "e5", "f6", "g7", "h8"), bishop.targets(sq("a1")))
        assertEquals(13, bishop.targets(sq("d4")).size)
        // every square reaches 7 to 13 squares, 560 moves in all: a position always asks for 6
        assertEquals(560, Square.all.sumOf { bishop.targets(it).size })
        assertTrue(Square.all.all { bishop.targets(it).size in 7..13 })
        assertTrue(Square.all.all { bishop.required(bishop.targets(it).size) == 6 })
        // the knight asks for all, as before
        assertTrue(Square.all.all { ReachPiece.KNIGHT.targets(it) == it.knightMoves() })
        assertEquals(8, ReachPiece.KNIGHT.required(8))
    }

    @Test
    fun aBishopPositionIsSolvedBySixSquares() {
        val q1 = bishop().say("b2", "c3", "d4", "e5", "f6")
        val v1 = q1.lastVerdict!!
        assertFalse(v1.solved)
        assertEquals(1, v1.left)
        assertEquals(6, q1.required)
        assertEquals(0, q1.position)
        assertEquals("Richtig: b2, c3, d4, e5, f6. Noch 1.", GermanReachPhrases.feedback(q1))

        // the 7th square in the same answer is not evaluated, not even when it is wrong
        val q2 = q1.say("g7", "a2")
        val v2 = q2.lastVerdict!!
        assertTrue(v2.solved)
        assertTrue(v2.positionDone)
        assertEquals(sqs("g7"), v2.named.map { it.square })
        assertEquals(sqs("h8"), v2.missed)
        assertEquals(0, q2.mistakes)
        assertEquals(90, q2.points)
        assertEquals(1, q2.position)
        assertEquals(sq("d4"), q2.currentSquare)
        assertEquals("Richtig: g7. 6 gefunden.", GermanReachPhrases.feedback(q2))
        assertEquals("Correct: g7. 6 found.", EnglishReachPhrases.feedback(q2))
    }

    @Test
    fun aBishopQuestionAsksForSix() {
        val q = bishop()
        assertEquals("Läufer auf a1. Nenne 6 Felder, die er erreicht.", GermanReachPhrases.question(q))
        assertEquals("Bishop on a1. Name 6 squares it reaches.", EnglishReachPhrases.question(q))
        val started = q.say("c3", "e5")
        assertEquals("Läufer auf a1. Gefunden: c3, e5. Noch 4.", GermanReachPhrases.question(started))
        assertEquals("Läufer auf d4.", GermanReachPhrases.question(q.solveSix()))
    }

    @Test
    fun aSkippedBishopSaysHowManyWereMissingNotWhich() {
        val q = bishop().say("b2", "c3").evaluate(SquaresReply.Skip)
        val v = q.lastVerdict!!
        assertEquals(4, v.left)
        assertEquals(5, v.missed.size)
        assertEquals("Übersprungen. 4 fehlten noch.", GermanReachPhrases.feedback(q))
        assertEquals("Skipped. 4 were still missing.", EnglishReachPhrases.feedback(q))
        val one = bishop().say("b2", "c3", "d4", "e5", "f6").evaluate(SquaresReply.Skip)
        assertEquals("Übersprungen. 1 fehlte noch.", GermanReachPhrases.feedback(one))
        assertEquals("Skipped. 1 was still missing.", EnglishReachPhrases.feedback(one))
        val timedOut = bishop().evaluate(SquaresReply.Silence).evaluate(SquaresReply.Silence).evaluate(SquaresReply.Silence)
        assertEquals("Zeit abgelaufen. 6 fehlten noch.", GermanReachPhrases.feedback(timedOut))
        val unheard = bishop().evaluate(SquaresReply.Failed).evaluate(SquaresReply.Failed).evaluate(SquaresReply.Failed)
        assertEquals("Ich überspringe den Läufer auf a1. 6 fehlten noch.", GermanReachPhrases.feedback(unheard))
        assertEquals("Skipping the bishop on a1. 6 were still missing.", EnglishReachPhrases.feedback(unheard))
    }

    @Test
    fun aPerfectBishopGame() {
        var q = bishop()
        repeat(9) { q = q.solveSix(time = 2500.milliseconds) }
        assertTrue(q.isFinished)
        assertEquals(54, q.foundTotal)
        assertEquals(810, q.points)
        assertEquals(840, q.score)
        assertEquals("Quiz beendet. 840 Punkte, davon 30 Zeitbonus. Im Schnitt 2,5 Sekunden je Antwort.", GermanReachPhrases.finished(q, false))
    }

    @Test
    fun startDrawsBishopSquares() {
        val q = ReachQuiz.start(ReachPiece.BISHOP, random = Random(7))
        assertEquals(ReachPiece.BISHOP, q.piece)
        assertEquals(QuizRules.KNIGHT, q.rules)
        assertEquals(9, q.squares.toSet().size)
    }

    /** Names the first 6 targets of the current bishop, one answer each. */
    private fun ReachQuiz.solveSix(time: Duration = 3.seconds) =
        targets.take(6).fold(this) { q, t -> q.evaluate(SquaresReply.Squares(listOf(t), time)) }
}
