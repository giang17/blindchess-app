package org.lcarsng.blindchess.core.quiz

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.lcarsng.blindchess.core.Piece
import org.lcarsng.blindchess.core.PieceColor
import org.lcarsng.blindchess.core.PieceKind
import org.lcarsng.blindchess.core.PlacedPiece
import org.lcarsng.blindchess.core.Square
import org.lcarsng.blindchess.core.targets
import kotlin.random.Random
import kotlin.time.Duration.Companion.seconds

private fun sq(name: String) = Square.parse(name)!!

private fun white(kind: PieceKind, at: String) = PlacedPiece(Piece(PieceColor.WHITE, kind), sq(at))

private fun black(kind: PieceKind, at: String) = PlacedPiece(Piece(PieceColor.BLACK, kind), sq(at))

/**
 * White bishop c1 (asked), black pawn e3, white king h1, black king h8, white rook a3. The first
 * n of them make the layout of n pieces: the bishop reaches b2 a3 d2 e3 (4 squares) until the
 * rook comes, then b2 d2 e3.
 */
internal val movesPieces = listOf(
    white(PieceKind.BISHOP, "c1"),
    black(PieceKind.PAWN, "e3"),
    white(PieceKind.KING, "h1"),
    black(PieceKind.KING, "h8"),
    white(PieceKind.ROOK, "a3"),
)

/** One layout per size 2..5 from [movesPieces], the bishop asked. */
internal val movesRound = (2..5).map { MovesLayout(movesPieces.take(it), 0) }

class MovesQuizTest {

    private val t = 2.seconds

    private fun said(vararg names: String) = SquaresReply.Squares(names.map(::sq), t)

    private fun game(rules: MovesRules = MovesRules()) =
        MovesQuiz.withLayouts(List(rules.rounds) { movesRound }, rules).afterShowing()

    @Test
    fun theTestLayoutSuitsTheRules() {
        movesRound.forEach { assertTrue(it.suits(MovesRules())) }
        assertEquals(listOf(sq("a3"), sq("b2"), sq("d2"), sq("e3")), movesRound[0].targets)
        assertEquals(listOf(sq("b2"), sq("d2"), sq("e3")), movesRound[3].targets)
    }

    @Test
    fun aPieceNoOtherPieceTouchesDoesNotSuit() {
        val layout = MovesLayout(listOf(white(PieceKind.KNIGHT, "b1"), black(PieceKind.PAWN, "h5")), 0)
        assertFalse(layout.suits(MovesRules()))
    }

    @Test
    fun anEnemyPieceOnATargetSuitsEvenIfTheSquaresStayTheSame() {
        // The knight reaches a3 c3 d2 with or without the pawn; but the pawn can be captured.
        val layout = MovesLayout(listOf(white(PieceKind.KNIGHT, "b1"), black(PieceKind.PAWN, "c3")), 0)
        assertTrue(layout.suits(MovesRules()))
    }

    @Test
    fun capturingTheKingDoesNotSuit() {
        val layout = MovesLayout(listOf(white(PieceKind.KNIGHT, "b1"), black(PieceKind.KING, "c3")), 0)
        assertFalse(layout.suits(MovesRules()))
    }

    @Test
    fun tooManyTargetsDoNotSuit() {
        // The queen on d4 with a black pawn on d5 still reaches 21 squares.
        val layout = MovesLayout(listOf(white(PieceKind.QUEEN, "d4"), black(PieceKind.PAWN, "d5")), 0)
        assertFalse(layout.suits(MovesRules()))
    }

    @Test
    fun randomGamesDrawSuitableLayoutsOfEachSize() {
        repeat(50) { seed ->
            val quiz = MovesQuiz.start(random = Random(seed))
            assertEquals(6, quiz.layouts.size)
            quiz.layouts.forEach { round ->
                assertEquals(listOf(2, 3, 4, 5), round.map { it.pieces.size })
                round.forEach { layout ->
                    assertTrue(layout.suits(quiz.rules))
                    assertEquals(layout.asked.targets(layout.pieces), layout.targets)
                }
            }
        }
    }

    @Test
    fun noQuestionWhileThePiecesAreShown() {
        val quiz = MovesQuiz.withLayouts(List(6) { movesRound })
        assertNull(quiz.currentQuestion)
        assertEquals(2, quiz.placed.size)
        assertEquals(movesPieces[0], quiz.afterShowing().currentQuestion)
    }

    @Test
    fun allSquaresFoundWithoutMistakeGiveOnePieceMore() {
        val q1 = game().evaluate(said("d2", "e3"))
        assertEquals(30, q1.points)
        assertEquals(0, q1.roundIndex)
        assertEquals(setOf(sq("d2"), sq("e3")), q1.found)
        assertEquals(listOf(sq("a3"), sq("b2")), q1.lastVerdict!!.missed)

        val q2 = q1.evaluate(said("b2", "a3"))
        assertEquals(60, q2.points)
        assertTrue(q2.roundJustCompleted)
        assertTrue(q2.lastVerdict!!.allFound)
        assertEquals(1, q2.roundIndex)
        assertEquals(3, q2.pieces)
        assertFalse(q2.shown)
        assertTrue(q2.found.isEmpty())
        assertEquals(2, q2.answered)
    }

    @Test
    fun aWrongSquareCostsAndKeepsTheNumberOfPieces() {
        val q = game().evaluate(said("c2", "b2", "a3", "d2", "e3"))
        assertEquals(1, q.mistakes)
        assertEquals(-3 + 4 * 15, q.points)
        assertEquals(1, q.roundIndex)
        assertEquals(2, q.pieces)
    }

    @Test
    fun aSquareFoundBeforeCostsNothing() {
        val q = game().evaluate(said("b2")).evaluate(said("b2"))
        assertEquals(15, q.points)
        assertEquals(listOf(sq("b2")), q.lastVerdict!!.named(SquareOutcome.ALREADY_FOUND))
        assertEquals(1, q.answered)
    }

    @Test
    fun skippingNamesTheMissedSquaresAndKeepsTheNumberOfPieces() {
        val q = game().evaluate(said("b2")).evaluate(SquaresReply.Skip)
        val verdict = q.lastVerdict!!
        assertEquals(SquaresOutcome.SKIPPED, verdict.outcome)
        assertEquals(listOf(sq("a3"), sq("d2"), sq("e3")), verdict.missed)
        assertEquals(1, q.skipped)
        assertEquals(1, q.roundIndex)
        assertEquals(2, q.round)
        assertEquals(1, q.verdictRound)
        assertEquals(2, q.pieces)
    }

    @Test
    fun threeUnusableAnswersSkipTheQuestion() {
        val q1 = game().evaluate(SquaresReply.Unrecognized)
        assertEquals(2, q1.lastVerdict!!.attemptsLeft)
        val q3 = q1.evaluate(SquaresReply.Silence).evaluate(SquaresReply.Failed)
        assertEquals(SquaresOutcome.SKIPPED, q3.lastVerdict!!.outcome)
        assertEquals(SkipReason.LISTEN_FAILED, q3.lastVerdict!!.skipReason)
        assertEquals(1, q3.roundIndex)
    }

    @Test
    fun threeWrongSquaresEndTheGameWithoutBonus() {
        val q = game().evaluate(said("c2", "c3", "c4", "b2"))
        assertTrue(q.isFinished)
        assertTrue(q.endedByMistakes)
        // b2 comes after the third mistake and is not evaluated
        assertEquals(listOf(sq("c2"), sq("c3"), sq("c4")), q.lastVerdict!!.named.map { it.square })
        assertEquals(0, q.timeBonus)
        assertFalse(q.lastVerdict!!.positionDone)
    }

    @Test
    fun theNumberOfPiecesStopsAtFive() {
        var q = game()
        repeat(4) {
            q = q.evaluate(SquaresReply.Squares(q.targets, t))
            if (!q.isFinished) q = q.afterShowing()
        }
        assertEquals(5, q.pieces)
        q = q.evaluate(SquaresReply.Squares(q.targets, t)).afterShowing()
        assertEquals(5, q.pieces)
        assertEquals(6, q.round)
    }

    @Test
    fun aGamePlayedToTheEndGetsTheTimeBonus() {
        var q = game()
        while (!q.isFinished) {
            q = q.evaluate(SquaresReply.Squares(q.targets, t))
            if (!q.isFinished) q = q.afterShowing()
        }
        // 4 + 4 + 4 + 3 + 3 + 3 squares; answers at 2 s, below 3 s: bonus 30
        assertEquals(21 * 15, q.points)
        assertEquals(30, q.timeBonus)
        assertEquals(21 * 15 + 30, q.score)
        assertTrue(q.isNewHighscore(0))
    }

    @Test
    fun theVerdictOfTheLastRoundBelongsToIt() {
        var q = MovesQuiz.withLayouts(List(2) { movesRound }, MovesRules(rounds = 2))
        repeat(2) { q = q.afterShowing().evaluate(SquaresReply.Skip) }
        assertTrue(q.isFinished)
        assertEquals(2, q.round)
        assertEquals(2, q.verdictRound)
    }
}
