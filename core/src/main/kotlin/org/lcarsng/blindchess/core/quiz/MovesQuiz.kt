package org.lcarsng.blindchess.core.quiz

import org.lcarsng.blindchess.core.PieceKind
import org.lcarsng.blindchess.core.PlacedPiece
import org.lcarsng.blindchess.core.Square
import org.lcarsng.blindchess.core.targets
import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Rules of the moves quiz (phase 7, user 03.12.2026): pieces are announced and shown one after
 * the other as in the memory quiz, then they vanish and the player names all squares one of
 * them can move to, as in the knight quiz.
 *
 * Decided by the user: the pieces vanish; simple move rules ([targets]); random layouts in which
 * the piece asked has [minTargets] to [maxTargets] squares and another piece changes them; the
 * length of the memory quiz: [rounds] 6 layouts with one question each, [firstPieces] 2, one
 * more after a layout without a mistake, up to [maxPieces] 5. Proposed and confirmed with it:
 * the pauses of the memory quiz, points, attempts, listening time and the end of the knight
 * quiz (+15 per square found, -3 per wrong square, game over after 3 wrong squares). The time
 * bonus tiers are PROVISIONAL, as in the knight quiz.
 *
 * @property attemptsPerQuestion unusable answers in a row (not understood, no answer, listening
 *   failed) before the question counts as skipped
 * @property review how long the board of a finished question, and of the end of the game, stays
 *   on screen after its feedback is said (user 03.12.2026: on the watch the text covers the board
 *   while it is spoken)
 */
data class MovesRules(
    val rounds: Int = 6,
    val firstPieces: Int = 2,
    val maxPieces: Int = 5,
    val maxMistakes: Int = 3,
    val attemptsPerQuestion: Int = 3,
    val pointsCorrect: Int = 15,
    val pointsWrong: Int = -3,
    val pointsSkipped: Int = 0,
    val timeBonus: List<TimeBonus> = QuizRules.KNIGHT.timeBonus,
    val memorize: Duration = 2.seconds,
    val memorizeLast: Duration = 3.seconds,
    val review: Duration = 3.seconds,
    val minTargets: Int = 2,
    val maxTargets: Int = 8,
) {
    init {
        require(rounds > 0) { "rounds must be positive" }
        require(firstPieces in 2..maxPieces) { "firstPieces must be 2..maxPieces: another piece has to matter" }
        require(maxPieces <= 12) { "a layout has each piece at most once" }
        require(maxMistakes > 0) { "maxMistakes must be positive" }
        require(attemptsPerQuestion > 0) { "attemptsPerQuestion must be positive" }
        require(!review.isNegative()) { "review must not be negative" }
        require(minTargets in 1..maxTargets) { "minTargets must be 1..maxTargets" }
        require(timeBonus.zipWithNext().all { (a, b) -> a.below < b.below }) {
            "timeBonus tiers must be sorted by ascending limit"
        }
    }

    /** All layouts a game needs: one per round and number of pieces. */
    val sizes: IntRange get() = firstPieces..maxPieces

    /** Bonus for an average answer time; 0 if there is none. */
    fun bonusFor(averageAnswerTime: Duration?): Int {
        if (averageAnswerTime == null) return 0
        return timeBonus.firstOrNull { averageAnswerTime < it.below }?.points ?: 0
    }
}

/**
 * The pieces of one question, in the order they are shown, and which of them is asked.
 *
 * The pieces keep the rules of a [MemoryLayout] (each piece once, one per square, no pawn on
 * the first or last rank, the kings apart). The rules of [MovesRules] about the piece asked are
 * checked by [suits], not here, so a test can build any layout.
 */
data class MovesLayout(val pieces: List<PlacedPiece>, val askedIndex: Int) {
    init {
        require(askedIndex in pieces.indices) { "askedIndex must name a piece" }
        MemoryLayout(pieces, pieces.indices.toList()) // checks the rules of the pieces
    }

    /** The piece asked. */
    val asked: PlacedPiece get() = pieces[askedIndex]

    /** The squares the piece asked can move to, in board order. */
    val targets: List<Square> get() = asked.targets(pieces)

    /**
     * True if the piece asked makes a good question: [MovesRules.minTargets] to
     * [MovesRules.maxTargets] squares; another piece matters (it blocks a square or a line, or it
     * can be captured), else remembering the others would be no use; and no capture of the
     * other king, which would be odd to say.
     */
    fun suits(rules: MovesRules): Boolean {
        val targets = targets
        if (targets.size !in rules.minTargets..rules.maxTargets) return false
        val others = pieces.filterIndexed { i, _ -> i != askedIndex }
        val capturable = others.filter { it.square in targets }
        if (capturable.any { it.piece.kind == PieceKind.KING }) return false
        return capturable.isNotEmpty() || targets != asked.targets(emptyList())
    }

    companion object {
        /**
         * [size] pieces on random squares with a piece asked that [suits] the rules; the piece
         * asked is one of them at random, also in the order they are shown.
         */
        fun random(size: Int, rules: MovesRules, random: Random = Random.Default): MovesLayout {
            require(size in 2..12) { "size must be 2..12" }
            repeat(MAX_DRAWS) {
                val pieces = MemoryLayout.random(size, random).pieces
                val suitable = pieces.indices.filter { MovesLayout(pieces, it).suits(rules) }
                if (suitable.isNotEmpty()) return MovesLayout(pieces, suitable.random(random))
            }
            error("no layout of $size pieces suits the rules after $MAX_DRAWS draws")
        }

        private const val MAX_DRAWS = 10_000
    }
}

/**
 * Verdict on one reply in the moves quiz, with the question as it was after the reply (also
 * when the reply finished it), so the feedback can name what was found and what was missed.
 * Like [ReachVerdict], for the piece [asked] instead of a knight.
 *
 * @property placed all pieces of the question, in the order they were shown: once the question
 *   is done the screen shows them again
 * @property positionDone true if the reply finished the question (all found or skipped); a
 *   game lost in the middle of a question does not finish it
 */
data class MovesVerdict(
    val asked: PlacedPiece,
    val placed: List<PlacedPiece>,
    val outcome: SquaresOutcome,
    val targets: List<Square>,
    val found: Set<Square>,
    val wrong: Set<Square>,
    val named: List<NamedSquare> = emptyList(),
    val points: Int = 0,
    val responseTime: Duration? = null,
    val positionDone: Boolean = false,
    val attemptsLeft: Int = 0,
    val skipReason: SkipReason? = null,
) {
    /** True if every target has been found. */
    val allFound: Boolean get() = found.containsAll(targets)

    /** The targets not found, in board order (a1, a2, ..., h8). */
    val missed: List<Square> get() = targets.filter { it !in found }

    fun named(outcome: SquareOutcome): List<Square> = named.filter { it.outcome == outcome }.map { it.square }
}

/**
 * State of the moves quiz ("White bishop c1 ... Where can the white bishop on c1 move?") as an
 * immutable value, like [MemoryQuiz] and [ReachQuiz].
 *
 * A round is one layout: first its pieces are shown (the session announces them; [afterShowing]
 * marks that done), then one of them is asked. The player names squares, as many at a time as
 * they like, until all are found: each new square gives [MovesRules.pointsCorrect]; a square the
 * piece cannot reach costs [MovesRules.pointsWrong] and counts as a mistake (also when named
 * before); a square found before costs nothing. "Skip" gives up the question; so do
 * [MovesRules.attemptsPerQuestion] unusable answers in a row. After a question solved without a
 * wrong square the next round has one piece more, up to [MovesRules.maxPieces]; otherwise it
 * keeps the number. The game ends after all rounds or [MovesRules.maxMistakes] mistakes.
 *
 * All layouts are drawn in [start], one per round and number of pieces, so evaluating stays free
 * of randomness. A game interrupted while the pieces are shown shows them again; one interrupted
 * while asking asks the same piece again, with the squares found so far.
 */
@ConsistentCopyVisibility
data class MovesQuiz private constructor(
    val rules: MovesRules,
    /** Per round, one layout per number of pieces in [MovesRules.sizes]. */
    val layouts: List<List<MovesLayout>>,
    /** Index of the current round in [layouts]. */
    val roundIndex: Int = 0,
    /** How many pieces the current round shows. */
    val pieces: Int = rules.firstPieces,
    /** True once the pieces of the current round have been shown; then one is asked. */
    val shown: Boolean = false,
    /** Targets of the current question found so far. */
    val found: Set<Square> = emptySet(),
    /** Wrong squares named for the current question so far. */
    val wrong: Set<Square> = emptySet(),
    /** Unusable answers in a row for the current question. */
    val failedAttempts: Int = 0,
    /** Points of all answers, without the time bonus. */
    val points: Int = 0,
    /** Squares found in the whole game. */
    val foundTotal: Int = 0,
    val mistakes: Int = 0,
    /** Skipped questions. */
    val skipped: Int = 0,
    /** Answers with a response time: those that found a new square or named a wrong one. */
    val answered: Int = 0,
    val answerTimeTotal: Duration = Duration.ZERO,
    /** Verdict on the last reply; null before the first one. */
    val lastVerdict: MovesVerdict? = null,
) {
    val endedByMistakes: Boolean get() = mistakes >= rules.maxMistakes

    val isFinished: Boolean get() = endedByMistakes || roundIndex >= layouts.size

    /** Current round, 1-based (the last round once all are played). */
    val round: Int get() = minOf(roundIndex, layouts.size - 1) + 1

    /**
     * The round of [lastVerdict], 1-based: while its feedback and board are on screen this is the
     * round to show, since [round] is already the next one once a verdict ended its round.
     */
    val verdictRound: Int get() = if (lastVerdict?.positionDone == true) roundIndex else round

    private val layout: MovesLayout
        get() = layouts[minOf(roundIndex, layouts.size - 1)][pieces - rules.firstPieces]

    /** The pieces of the current round, in the order they are shown. */
    val placed: List<PlacedPiece> get() = layout.pieces

    /** The piece of the current round that is asked (also while the pieces are shown). */
    val asked: PlacedPiece get() = layout.asked

    /** The squares [asked] can move to, in board order. */
    val targets: List<Square> get() = layout.targets

    /** The piece to ask now; null while the pieces are still to be shown and when the game is over. */
    val currentQuestion: PlacedPiece? get() = if (isFinished || !shown) null else asked

    /** True right after the reply that finished a round (also the last one). */
    val roundJustCompleted: Boolean get() = lastVerdict?.positionDone == true

    /** Average response time of the timed answers; null if there were none. */
    val averageAnswerTime: Duration? get() = if (answered == 0) null else answerTimeTotal / answered

    /** Time bonus; 0 until all rounds are played, and 0 after a game over by mistakes. */
    val timeBonus: Int
        get() = if (isFinished && !endedByMistakes) rules.bonusFor(averageAnswerTime) else 0

    /** Points including the time bonus. */
    val score: Int get() = points + timeBonus

    /** True if the finished game beats [previousBest]. */
    fun isNewHighscore(previousBest: Int): Boolean = isFinished && score > previousBest

    /** The pieces of the current round have been shown: from now on one of them is asked. */
    fun afterShowing(): MovesQuiz {
        check(!isFinished) { "the quiz is over" }
        return copy(shown = true)
    }

    /** Evaluates [reply] to the piece asked now and returns the next state. */
    fun evaluate(reply: SquaresReply): MovesQuiz {
        check(shown) { "the pieces have not been shown yet" }
        val asked = checkNotNull(currentQuestion) { "the quiz is over" }
        return when (reply) {
            is SquaresReply.Squares -> answer(asked, reply)
            SquaresReply.Skip -> skip(asked, SkipReason.PLAYER)
            SquaresReply.Unrecognized -> retryOrSkip(asked, SquaresOutcome.NOT_UNDERSTOOD, SkipReason.NOT_UNDERSTOOD)
            SquaresReply.Silence -> retryOrSkip(asked, SquaresOutcome.NO_ANSWER, SkipReason.NO_ANSWER)
            SquaresReply.Failed -> retryOrSkip(asked, SquaresOutcome.LISTEN_FAILED, SkipReason.LISTEN_FAILED)
        }
    }

    private fun answer(asked: PlacedPiece, reply: SquaresReply.Squares): MovesQuiz {
        val targets = targets
        var found = found
        var wrong = wrong
        var mistakes = mistakes
        var gained = 0
        val named = mutableListOf<NamedSquare>()
        for (square in reply.squares.distinct()) {
            if (found.containsAll(targets) || mistakes >= rules.maxMistakes) break
            val outcome = when (square) {
                in found -> SquareOutcome.ALREADY_FOUND
                in targets -> {
                    found = found + square
                    gained += rules.pointsCorrect
                    SquareOutcome.FOUND
                }
                else -> {
                    wrong = wrong + square
                    mistakes++
                    gained += rules.pointsWrong
                    SquareOutcome.WRONG
                }
            }
            named += NamedSquare(square, outcome)
        }
        val timed = named.any { it.outcome != SquareOutcome.ALREADY_FOUND }
        val done = found.containsAll(targets)
        val verdict = MovesVerdict(
            asked = asked,
            placed = placed,
            outcome = SquaresOutcome.ANSWERED,
            targets = targets,
            found = found,
            wrong = wrong,
            named = named,
            points = gained,
            responseTime = reply.responseTime,
            positionDone = done,
        )
        val answered = copy(
            found = found,
            wrong = wrong,
            failedAttempts = 0,
            points = points + gained,
            foundTotal = foundTotal + named.count { it.outcome == SquareOutcome.FOUND },
            mistakes = mistakes,
            answered = answered + if (timed) 1 else 0,
            answerTimeTotal = if (timed) answerTimeTotal + reply.responseTime else answerTimeTotal,
            lastVerdict = verdict,
        )
        return if (done) answered.nextRound(clean = wrong.isEmpty()) else answered
    }

    private fun retryOrSkip(asked: PlacedPiece, outcome: SquaresOutcome, reason: SkipReason): MovesQuiz {
        val attempts = failedAttempts + 1
        if (attempts >= rules.attemptsPerQuestion) return skip(asked, reason)
        return copy(
            failedAttempts = attempts,
            lastVerdict = MovesVerdict(
                asked = asked,
                placed = placed,
                outcome = outcome,
                targets = targets,
                found = found,
                wrong = wrong,
                attemptsLeft = rules.attemptsPerQuestion - attempts,
            ),
        )
    }

    private fun skip(asked: PlacedPiece, reason: SkipReason) = copy(
        points = points + rules.pointsSkipped,
        skipped = skipped + 1,
        lastVerdict = MovesVerdict(
            asked = asked,
            placed = placed,
            outcome = SquaresOutcome.SKIPPED,
            targets = targets,
            found = found,
            wrong = wrong,
            points = rules.pointsSkipped,
            positionDone = true,
            skipReason = reason,
        ),
    ).nextRound(clean = false)

    /** The question is done: on to the next round, with one piece more after a clean one. */
    private fun nextRound(clean: Boolean) = copy(
        roundIndex = roundIndex + 1,
        pieces = if (clean) minOf(pieces + 1, rules.maxPieces) else pieces,
        shown = false,
        found = emptySet(),
        wrong = emptySet(),
        failedAttempts = 0,
    )

    companion object {
        /** A new game; [random] draws the layouts. */
        fun start(rules: MovesRules = MovesRules(), random: Random = Random.Default): MovesQuiz =
            MovesQuiz(rules, List(rules.rounds) { rules.sizes.map { MovesLayout.random(it, rules, random) } })

        /**
         * A game with fixed layouts (for tests and replays): per round one layout for each number
         * of pieces in [MovesRules.sizes], the smallest first.
         */
        fun withLayouts(layouts: List<List<MovesLayout>>, rules: MovesRules = MovesRules()): MovesQuiz {
            require(layouts.size == rules.rounds) { "need ${rules.rounds} rounds of layouts, got ${layouts.size}" }
            require(layouts.all { round -> round.map { it.pieces.size } == rules.sizes.toList() }) {
                "every round needs one layout of each size ${rules.sizes}"
            }
            return MovesQuiz(rules, layouts)
        }
    }
}
