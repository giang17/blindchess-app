package org.lcarsng.blindchess.core.quiz

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.lcarsng.blindchess.core.Piece
import org.lcarsng.blindchess.core.PieceColor
import org.lcarsng.blindchess.core.PieceKind
import org.lcarsng.blindchess.core.PlacedPiece
import org.lcarsng.blindchess.core.Square
import kotlin.math.abs
import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** A piece on a square, e.g. `at(WHITE, KNIGHT, "e4")`. */
internal fun at(color: PieceColor, kind: PieceKind, square: String) = PlacedPiece(Piece(color, kind), Square.parse(square)!!)

/** White knight e4, black queen d8, white rook a1, black pawn c5, white king g1; asked in this order. */
internal val fivePieces = MemoryLayout(
    listOf(
        at(PieceColor.WHITE, PieceKind.KNIGHT, "e4"),
        at(PieceColor.BLACK, PieceKind.QUEEN, "d8"),
        at(PieceColor.WHITE, PieceKind.ROOK, "a1"),
        at(PieceColor.BLACK, PieceKind.PAWN, "c5"),
        at(PieceColor.WHITE, PieceKind.KING, "g1"),
    ),
    listOf(0, 1, 2, 3, 4),
)

class MemoryQuizTest {

    private fun sq(name: String) = Square.parse(name)!!

    private fun quiz(rules: MemoryRules = MemoryRules()) = MemoryQuiz.withLayouts(List(rules.rounds) { fivePieces }, rules)

    private fun MemoryQuiz.say(square: String, time: Duration = 1.seconds) = evaluate(MemoryReply.At(sq(square), time))

    /** Answers every piece of the round correctly (showing it first if needed). */
    private fun MemoryQuiz.solveRound(time: Duration = 1.seconds): MemoryQuiz {
        var q = if (shown) this else afterShowing()
        val round = q.roundIndex
        while (!q.isFinished && q.roundIndex == round) q = q.evaluate(MemoryReply.At(q.currentQuestion!!.square, time))
        return q
    }

    // --- Layouts -----------------------------------------------------------------------------

    @Test
    fun randomLayoutsKeepTheRules() {
        repeat(3000) { seed ->
            // all 12 pieces at once: both kings in every layout
            val layout = MemoryLayout.random(12, Random(seed))
            assertEquals(12, layout.pieces.map { it.piece }.toSet().size)
            assertEquals(12, layout.pieces.map { it.square }.toSet().size)
            assertTrue(layout.pieces.none { it.piece.kind == PieceKind.PAWN && (it.square.rank == 0 || it.square.rank == 7) })
            val (k1, k2) = layout.pieces.filter { it.piece.kind == PieceKind.KING }.map { it.square }
            assertFalse(abs(k1.file - k2.file) <= 1 && abs(k1.rank - k2.rank) <= 1)
            assertEquals((0 until 12).toList(), layout.order.sorted())
        }
    }

    @Test
    fun randomLayoutsVary() {
        val layouts = (0 until 50).map { MemoryLayout.random(5, Random(it)) }
        assertTrue(layouts.map { it.pieces }.toSet().size > 45)
        assertTrue(layouts.flatMap { it.pieces.map { p -> p.piece } }.toSet().size == 12)
        assertTrue(layouts.map { it.order }.toSet().size > 10)
    }

    @Test
    fun layoutsAgainstTheRulesAreRejected() {
        val knight = at(PieceColor.WHITE, PieceKind.KNIGHT, "e4")
        assertThrows(IllegalArgumentException::class.java) {
            MemoryLayout(listOf(knight, at(PieceColor.WHITE, PieceKind.KNIGHT, "e5")), listOf(0, 1))
        }
        assertThrows(IllegalArgumentException::class.java) {
            MemoryLayout(listOf(knight, at(PieceColor.BLACK, PieceKind.KNIGHT, "e4")), listOf(0, 1))
        }
        assertThrows(IllegalArgumentException::class.java) {
            MemoryLayout(listOf(at(PieceColor.BLACK, PieceKind.PAWN, "c1")), listOf(0))
        }
        assertThrows(IllegalArgumentException::class.java) {
            MemoryLayout(listOf(at(PieceColor.WHITE, PieceKind.PAWN, "h8")), listOf(0))
        }
        assertThrows(IllegalArgumentException::class.java) {
            MemoryLayout(
                listOf(at(PieceColor.WHITE, PieceKind.KING, "e4"), at(PieceColor.BLACK, PieceKind.KING, "f5")),
                listOf(0, 1),
            )
        }
        assertThrows(IllegalArgumentException::class.java) { MemoryLayout(listOf(knight), listOf(1)) }
        // kings two squares apart are fine
        MemoryLayout(listOf(at(PieceColor.WHITE, PieceKind.KING, "e4"), at(PieceColor.BLACK, PieceKind.KING, "g4")), listOf(1, 0))
    }

    @Test
    fun aSmallerRoundTakesTheFirstPiecesInTheOrderOfTheLayout() {
        val layout = fivePieces.copy(order = listOf(3, 1, 4, 0, 2))
        assertEquals(fivePieces.pieces.take(2), layout.shown(2))
        assertEquals(listOf(fivePieces.pieces[1], fivePieces.pieces[0]), layout.asked(2))
        assertEquals(listOf(fivePieces.pieces[1], fivePieces.pieces[0], fivePieces.pieces[2]), layout.asked(3))
        assertEquals(listOf(3, 1, 4, 0, 2).map { fivePieces.pieces[it] }, layout.asked(5))
    }

    // --- The game ----------------------------------------------------------------------------

    @Test
    fun aRoundShowsItsPiecesBeforeAsking() {
        val q = quiz()
        assertEquals(1, q.round)
        assertEquals(2, q.pieces)
        assertEquals(fivePieces.pieces.take(2), q.placed)
        assertNull(q.currentQuestion)
        assertThrows(IllegalStateException::class.java) { q.say("e4") }

        val shown = q.afterShowing()
        assertEquals(fivePieces.pieces[0], shown.currentQuestion)
    }

    @Test
    fun aCorrectAnswer() {
        val q = quiz().afterShowing().say("e4", 1500.toDuration())
        val verdict = q.lastVerdict!!
        assertEquals(Outcome.CORRECT, verdict.outcome)
        assertEquals(sq("e4"), verdict.said)
        assertEquals(10, verdict.points)
        assertFalse(verdict.roundDone)
        assertEquals(10, q.points)
        assertEquals(fivePieces.pieces[1], q.currentQuestion)
    }

    @Test
    fun aWrongAnswerNamesWhereThePieceStood() {
        val q = quiz().afterShowing().say("e5")
        val verdict = q.lastVerdict!!
        assertEquals(Outcome.WRONG, verdict.outcome)
        assertEquals(sq("e5"), verdict.said)
        assertEquals(sq("e4"), verdict.asked.square)
        assertEquals(-5, q.points)
        assertEquals(1, q.mistakes)
    }

    @Test
    fun aRoundWithoutMistakesAddsAPiece() {
        val q = quiz().solveRound()
        assertTrue(q.roundJustCompleted)
        assertTrue(q.lastVerdict!!.roundDone)
        assertEquals(2, q.round)
        assertEquals(1, q.verdictRound)
        assertEquals(3, q.pieces)
        assertFalse(q.shown)
        assertNull(q.currentQuestion)
    }

    @Test
    fun aMistakeOrASkipKeepsTheNumberOfPieces() {
        val wrong = quiz().afterShowing().say("a2").say("d8")
        assertEquals(2, wrong.round)
        assertEquals(2, wrong.pieces)

        val skipped = quiz().afterShowing().evaluate(MemoryReply.Skip).say("d8")
        assertEquals(2, skipped.round)
        assertEquals(2, skipped.pieces)
        assertEquals(1, skipped.skipped)
        assertEquals(0, skipped.mistakes)

        // the round after counts again
        assertEquals(3, skipped.solveRound().pieces)
    }

    @Test
    fun aFullGameGrowsToFivePieces() {
        var q = quiz()
        val counts = mutableListOf<Int>()
        while (!q.isFinished) {
            counts += q.pieces
            q = q.solveRound()
        }
        assertEquals(listOf(2, 3, 4, 5, 5, 5), counts)
        assertEquals(24, q.correct)
        assertEquals(240, q.points)
        assertEquals(1.seconds, q.averageAnswerTime)
        assertEquals(30, q.timeBonus)
        assertEquals(270, q.score)
        assertEquals(6, q.round)
        assertTrue(q.isNewHighscore(269))
        assertFalse(q.isNewHighscore(270))
        assertThrows(IllegalStateException::class.java) { q.afterShowing() }
    }

    @Test
    fun unusableAnswersAskAgainThenSkip() {
        var q = quiz().afterShowing().evaluate(MemoryReply.Silence)
        assertEquals(Outcome.NO_ANSWER, q.lastVerdict!!.outcome)
        assertEquals(2, q.lastVerdict!!.attemptsLeft)
        assertEquals(fivePieces.pieces[0], q.currentQuestion)

        q = q.evaluate(MemoryReply.Unrecognized)
        assertEquals(Outcome.NOT_UNDERSTOOD, q.lastVerdict!!.outcome)
        assertEquals(1, q.lastVerdict!!.attemptsLeft)

        q = q.evaluate(MemoryReply.Failed)
        assertEquals(Outcome.SKIPPED, q.lastVerdict!!.outcome)
        assertEquals(SkipReason.LISTEN_FAILED, q.lastVerdict!!.skipReason)
        assertEquals(fivePieces.pieces[1], q.currentQuestion)
        assertEquals(0, q.failedAttempts)
        assertEquals(0, q.points)
    }

    @Test
    fun threeMistakesEndTheGameWithoutBonus() {
        var q = quiz().afterShowing().say("a2").say("a3") // round 1: two mistakes
        assertEquals(2, q.pieces)
        q = q.afterShowing().say("e4").say("a4")
        assertTrue(q.endedByMistakes)
        assertTrue(q.isFinished)
        assertNull(q.currentQuestion)
        assertEquals(0, q.timeBonus)
        assertEquals(-5, q.score)
    }

    @Test
    fun theRulesOfTheUser() {
        val rules = MemoryRules()
        assertEquals(6, rules.rounds)
        assertEquals(2, rules.firstPieces)
        assertEquals(5, rules.maxPieces)
        assertEquals(3, rules.maxMistakes)
        assertEquals(2.seconds, rules.memorize)
        assertEquals(3.seconds, rules.memorizeLast)
        assertEquals(30, rules.bonusFor(1.9.seconds))
        assertEquals(10, rules.bonusFor(3.9.seconds))
        assertEquals(0, rules.bonusFor(4.seconds))
    }

    @Test
    fun aStartedGameHasALayoutPerRound() {
        val q = MemoryQuiz.start(random = Random(7))
        assertEquals(6, q.layouts.size)
        assertTrue(q.layouts.all { it.pieces.size == 5 })
    }

    private fun Int.toDuration() = (this / 1000.0).seconds
}
