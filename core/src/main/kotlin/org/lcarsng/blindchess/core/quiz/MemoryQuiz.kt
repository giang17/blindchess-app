package org.lcarsng.blindchess.core.quiz

import org.lcarsng.blindchess.core.Piece
import org.lcarsng.blindchess.core.PieceKind
import org.lcarsng.blindchess.core.PlacedPiece
import org.lcarsng.blindchess.core.Square
import kotlin.math.abs
import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Rules of the memory quiz (phase 6, user 03.12.2026): pieces are announced and shown one after
 * the other, then they vanish and the player names the square of each.
 *
 * Decided by the user: [firstPieces] 2, one more after a round without a mistake, at most
 * [maxPieces] 5; a pause of [memorize] 2 s after each piece and [memorizeLast] 3 s after the last.
 * Proposed and confirmed with it: points, attempts and the end as in the square colour quiz
 * (+10/-5, time bonus 30/20/10 below 2/3/4 s, 3 attempts, game over after 3 mistakes), [rounds] 6
 * (2, 3, 4, 5, 5, 5 pieces while there is no mistake).
 *
 * @property attemptsPerQuestion how often a piece is asked when nothing usable is heard (not
 *   understood or no answer) before it counts as skipped
 */
data class MemoryRules(
    val rounds: Int = 6,
    val firstPieces: Int = 2,
    val maxPieces: Int = 5,
    val maxMistakes: Int = 3,
    val attemptsPerQuestion: Int = 3,
    val pointsCorrect: Int = 10,
    val pointsWrong: Int = -5,
    val pointsSkipped: Int = 0,
    val timeBonus: List<TimeBonus> = QuizRules().timeBonus,
    val memorize: Duration = 2.seconds,
    val memorizeLast: Duration = 3.seconds,
) {
    init {
        require(rounds > 0) { "rounds must be positive" }
        require(firstPieces in 1..maxPieces) { "firstPieces must be 1..maxPieces" }
        require(maxPieces <= Piece.all.size) { "a round has each piece at most once" }
        require(maxMistakes > 0) { "maxMistakes must be positive" }
        require(attemptsPerQuestion > 0) { "attemptsPerQuestion must be positive" }
        require(timeBonus.zipWithNext().all { (a, b) -> a.below < b.below }) {
            "timeBonus tiers must be sorted by ascending limit"
        }
    }

    /** Bonus for an average answer time; 0 if there is none. */
    fun bonusFor(averageAnswerTime: Duration?): Int {
        if (averageAnswerTime == null) return 0
        return timeBonus.firstOrNull { averageAnswerTime < it.below }?.points ?: 0
    }
}

/**
 * The pieces of one round, drawn before the game: [pieces] for the largest round, and the
 * [order] in which they are asked. A round with fewer pieces takes the first ones of [pieces] and
 * asks them in the order of [order] without the others; any first pieces of a valid layout are
 * valid too, since every rule is about two pieces.
 *
 * Rules of a layout: each piece (colour and kind) at most once, so "where was the white
 * knight?" has one answer; no two pieces on one square; no pawn on the first or last rank; the
 * kings not next to each other.
 */
data class MemoryLayout(val pieces: List<PlacedPiece>, val order: List<Int>) {
    init {
        require(pieces.isNotEmpty()) { "a layout has at least one piece" }
        require(pieces.map { it.piece }.distinct().size == pieces.size) { "each piece at most once" }
        require(pieces.map { it.square }.distinct().size == pieces.size) { "one piece per square" }
        require(pieces.none { it.piece.kind == PieceKind.PAWN && it.square.rank in EDGE_RANKS }) {
            "no pawn on the first or last rank"
        }
        val kings = pieces.filter { it.piece.kind == PieceKind.KING }.map { it.square }
        require(kings.size < 2 || !kings[0].touches(kings[1])) { "the kings must not stand next to each other" }
        require(order.sorted() == pieces.indices.toList()) { "order must name each piece once" }
    }

    /** The first [count] pieces: those shown in a round of [count]. */
    fun shown(count: Int): List<PlacedPiece> = pieces.take(count)

    /** The first [count] pieces in the order they are asked. */
    fun asked(count: Int): List<PlacedPiece> = order.filter { it < count }.map { pieces[it] }

    companion object {
        private val EDGE_RANKS = setOf(0, 7)

        private fun Square.touches(other: Square) = abs(file - other.file) <= 1 && abs(rank - other.rank) <= 1

        /** [size] different pieces on random squares that keep the rules, asked in random order. */
        fun random(size: Int, random: Random = Random.Default): MemoryLayout {
            require(size in 1..Piece.all.size) { "size must be 1..${Piece.all.size}" }
            val placed = mutableListOf<PlacedPiece>()
            for (piece in Piece.all.shuffled(random).take(size)) {
                val free = Square.all.filter { square ->
                    placed.none { it.square == square } &&
                        (piece.kind != PieceKind.PAWN || square.rank !in EDGE_RANKS) &&
                        (piece.kind != PieceKind.KING ||
                            placed.none { it.piece.kind == PieceKind.KING && it.square.touches(square) })
                }
                placed += PlacedPiece(piece, free.random(random))
            }
            return MemoryLayout(placed, placed.indices.shuffled(random))
        }
    }
}

/** What the player gave for the piece asked, after the speech was parsed (or a tap). */
sealed interface MemoryReply {
    /** A square. [responseTime] runs from the end of the question to the first sound (or the tap). */
    data class At(val square: Square, val responseTime: Duration) : MemoryReply

    /** The player asked to skip the piece. */
    data object Skip : MemoryReply

    /** Something was heard, but not one square and no command. */
    data object Unrecognized : MemoryReply

    /** Nothing was heard before the timeout: the time was up. */
    data object Silence : MemoryReply

    /** The recognizer failed; not the player's doing, but it uses an attempt like silence. */
    data object Failed : MemoryReply
}

/**
 * Verdict on one reply in the memory quiz.
 *
 * @property asked the piece that was asked, on the square where it stood
 * @property said the square the player named; only for [Outcome.CORRECT] and [Outcome.WRONG]
 * @property points points of this reply (without time bonus)
 * @property responseTime only for [Outcome.CORRECT] and [Outcome.WRONG]
 * @property attemptsLeft for [Outcome.NOT_UNDERSTOOD], [Outcome.NO_ANSWER] and
 *   [Outcome.LISTEN_FAILED]: how often the piece is still asked; 0 otherwise
 * @property skipReason only for [Outcome.SKIPPED]
 * @property roundDone true if the reply answered the last piece of its round
 */
data class MemoryVerdict(
    val asked: PlacedPiece,
    val outcome: Outcome,
    val said: Square? = null,
    val points: Int = 0,
    val responseTime: Duration? = null,
    val attemptsLeft: Int = 0,
    val skipReason: SkipReason? = null,
    val roundDone: Boolean = false,
)

/**
 * State of the memory quiz ("White knight e4 ... Where was the white knight?") as an immutable
 * value, like [PositionQuiz]. All layouts are drawn in [start]; how many pieces of them a round
 * shows depends on the play, so evaluating stays free of randomness.
 *
 * A round first shows its pieces (the session announces them; [shown] marks that done), then
 * asks for each once. A correct or wrong answer and a skip finish a piece; not understood, no
 * answer and listening failed ask it again, up to [MemoryRules.attemptsPerQuestion] times. After a
 * round with every piece correct the next one has one piece more, up to
 * [MemoryRules.maxPieces]; otherwise it keeps the number. The game ends after all rounds or
 * after [MemoryRules.maxMistakes] wrong answers. The time bonus comes from the average answer
 * time of the correct and wrong answers, only for a game played to the end.
 *
 * A game interrupted while the pieces are shown shows them again; one interrupted while asking
 * goes on with the piece that was asked.
 */
@ConsistentCopyVisibility
data class MemoryQuiz private constructor(
    val rules: MemoryRules,
    /** One layout per round, each as large as the largest round. */
    val layouts: List<MemoryLayout>,
    /** Index of the current round in [layouts]. */
    val roundIndex: Int = 0,
    /** How many pieces the current round shows and asks. */
    val pieces: Int = rules.firstPieces,
    /** True once the pieces of the current round have been shown; then they are asked. */
    val shown: Boolean = false,
    /** Index of the piece asked now in [asked]. */
    val question: Int = 0,
    /** True while every piece of the current round so far was answered correctly. */
    val roundClean: Boolean = true,
    /** Attempts on the current piece that ended in not understood, no answer or failed listening. */
    val failedAttempts: Int = 0,
    /** Points of all answers, without the time bonus. */
    val points: Int = 0,
    val correct: Int = 0,
    val mistakes: Int = 0,
    val skipped: Int = 0,
    /** Sum of the response times of the correct and wrong answers. */
    val answerTimeTotal: Duration = Duration.ZERO,
    /** Verdict on the last reply; null before the first one. */
    val lastVerdict: MemoryVerdict? = null,
) {
    /** Number of correct and wrong answers (the ones with a response time). */
    val answered: Int get() = correct + mistakes

    val endedByMistakes: Boolean get() = mistakes >= rules.maxMistakes

    val isFinished: Boolean get() = endedByMistakes || roundIndex >= layouts.size

    /** Current round, 1-based (the last round once all are played). */
    val round: Int get() = minOf(roundIndex, layouts.size - 1) + 1

    /**
     * The round of [lastVerdict], 1-based: while its feedback and board are on screen this is the
     * round to show, since [round] is already the next one once a verdict ended its round.
     */
    val verdictRound: Int get() = if (lastVerdict?.roundDone == true) roundIndex else round

    private val layout: MemoryLayout get() = layouts[minOf(roundIndex, layouts.size - 1)]

    /** The pieces of the current round, in the order they are shown. */
    val placed: List<PlacedPiece> get() = layout.shown(pieces)

    /** The pieces of the current round, in the order they are asked. */
    val asked: List<PlacedPiece> get() = layout.asked(pieces)

    /** The piece to ask now; null while the pieces are still to be shown and when the game is over. */
    val currentQuestion: PlacedPiece? get() = if (isFinished || !shown) null else asked[question]

    /** True right after the reply that finished a round (also the last one). */
    val roundJustCompleted: Boolean get() = lastVerdict?.roundDone == true

    /** Average response time of the correct and wrong answers; null if there were none. */
    val averageAnswerTime: Duration? get() = if (answered == 0) null else answerTimeTotal / answered

    /** Time bonus; 0 until all rounds are played, and 0 after a game over by mistakes. */
    val timeBonus: Int
        get() = if (isFinished && !endedByMistakes) rules.bonusFor(averageAnswerTime) else 0

    /** Points including the time bonus. */
    val score: Int get() = points + timeBonus

    /** True if the finished game beats [previousBest]. */
    fun isNewHighscore(previousBest: Int): Boolean = isFinished && score > previousBest

    /** The pieces of the current round have been shown: from now on they are asked. */
    fun afterShowing(): MemoryQuiz {
        check(!isFinished) { "the quiz is over" }
        return copy(shown = true)
    }

    /** Evaluates [reply] to the piece asked now and returns the next state. */
    fun evaluate(reply: MemoryReply): MemoryQuiz {
        check(shown) { "the pieces have not been shown yet" }
        val asked = checkNotNull(currentQuestion) { "the quiz is over" }
        return when (reply) {
            is MemoryReply.At -> {
                val right = reply.square == asked.square
                val gained = if (right) rules.pointsCorrect else rules.pointsWrong
                copy(
                    points = points + gained,
                    correct = correct + if (right) 1 else 0,
                    mistakes = mistakes + if (right) 0 else 1,
                    answerTimeTotal = answerTimeTotal + reply.responseTime,
                ).next(
                    clean = right,
                    verdict = MemoryVerdict(
                        asked = asked,
                        outcome = if (right) Outcome.CORRECT else Outcome.WRONG,
                        said = reply.square,
                        points = gained,
                        responseTime = reply.responseTime,
                    ),
                )
            }
            MemoryReply.Skip -> skip(asked, SkipReason.PLAYER)
            MemoryReply.Unrecognized -> retryOrSkip(asked, Outcome.NOT_UNDERSTOOD, SkipReason.NOT_UNDERSTOOD)
            MemoryReply.Silence -> retryOrSkip(asked, Outcome.NO_ANSWER, SkipReason.NO_ANSWER)
            MemoryReply.Failed -> retryOrSkip(asked, Outcome.LISTEN_FAILED, SkipReason.LISTEN_FAILED)
        }
    }

    private fun retryOrSkip(asked: PlacedPiece, outcome: Outcome, reason: SkipReason): MemoryQuiz {
        val attempts = failedAttempts + 1
        if (attempts >= rules.attemptsPerQuestion) return skip(asked, reason)
        return copy(
            failedAttempts = attempts,
            lastVerdict = MemoryVerdict(asked, outcome, attemptsLeft = rules.attemptsPerQuestion - attempts),
        )
    }

    private fun skip(asked: PlacedPiece, reason: SkipReason) =
        copy(points = points + rules.pointsSkipped, skipped = skipped + 1).next(
            clean = false,
            verdict = MemoryVerdict(asked, Outcome.SKIPPED, points = rules.pointsSkipped, skipReason = reason),
        )

    /** The piece is done: on to the next piece, or to the next round after the last one. */
    private fun next(clean: Boolean, verdict: MemoryVerdict): MemoryQuiz {
        val stillClean = roundClean && clean
        if (question + 1 < asked.size) {
            return copy(question = question + 1, roundClean = stillClean, failedAttempts = 0, lastVerdict = verdict)
        }
        return copy(
            roundIndex = roundIndex + 1,
            pieces = if (stillClean) minOf(pieces + 1, rules.maxPieces) else pieces,
            shown = false,
            question = 0,
            roundClean = true,
            failedAttempts = 0,
            lastVerdict = verdict.copy(roundDone = true),
        )
    }

    companion object {
        /** A new game; [random] draws the pieces, their squares and the order of the questions. */
        fun start(rules: MemoryRules = MemoryRules(), random: Random = Random.Default): MemoryQuiz =
            MemoryQuiz(rules, List(rules.rounds) { MemoryLayout.random(rules.maxPieces, random) })

        /** A game with fixed layouts (for tests and replays), one per round. */
        fun withLayouts(layouts: List<MemoryLayout>, rules: MemoryRules = MemoryRules()): MemoryQuiz {
            require(layouts.size == rules.rounds) { "need ${rules.rounds} layouts, got ${layouts.size}" }
            require(layouts.all { it.pieces.size >= rules.maxPieces }) { "every layout needs ${rules.maxPieces} pieces" }
            return MemoryQuiz(rules, layouts)
        }
    }
}
