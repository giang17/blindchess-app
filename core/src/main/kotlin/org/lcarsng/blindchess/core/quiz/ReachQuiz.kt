package org.lcarsng.blindchess.core.quiz

import org.lcarsng.blindchess.core.Piece
import org.lcarsng.blindchess.core.PieceColor
import org.lcarsng.blindchess.core.PieceKind
import org.lcarsng.blindchess.core.PlacedPiece
import org.lcarsng.blindchess.core.Square
import org.lcarsng.blindchess.core.targets
import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * The piece of a [ReachQuiz], alone on the board, and what a position asks of it.
 *
 * @property kind the piece
 * @property quiz the quiz it is played in, for its highscore
 * @property toFind how many of its squares a position asks for; null: all of them
 * @property review how long the board of a finished position stays on screen after its feedback
 *   is said, showing the squares not named; zero: the next question follows at once
 */
enum class ReachPiece(
    val kind: PieceKind,
    val quiz: QuizKind,
    private val toFind: Int?,
    val review: Duration,
) {
    /** Knight quiz (user 02.12.2026): all 2 to 8 squares, the missed ones are said. */
    KNIGHT(PieceKind.KNIGHT, QuizKind.KNIGHT, toFind = null, review = Duration.ZERO),

    /**
     * Bishop quiz (user 13.12.2026): 6 of its 7 to 13 squares, which ones the player likes. The
     * others are shown, not said: up to 7 squares would take too long. They stay 10 s (user
     * 13.12.2026 after playing: 3 s were too short to take them in).
     */
    BISHOP(PieceKind.BISHOP, QuizKind.BISHOP, toFind = 6, review = 10.seconds);

    /** The rules of its quiz: those of the knight quiz for both. */
    val rules: QuizRules get() = QuizRules.KNIGHT

    /** The squares this piece reaches from [square] on an empty board, in board order. */
    fun targets(square: Square): List<Square> =
        PlacedPiece(Piece(PieceColor.WHITE, kind), square).targets(emptyList())

    /** How many of [targets] squares a position asks for. */
    fun required(targets: Int): Int = toFind?.let { minOf(it, targets) } ?: targets

    /** True if a position asks for all squares the piece reaches, as the knight quiz does. */
    val asksAll: Boolean get() = toFind == null
}

/**
 * Verdict on one reply in the reach quiz, with the position as it was after the reply (also
 * when the reply finished it), so the feedback can name what was found and what was missed.
 *
 * @property square where the piece stands
 * @property named the squares of an [SquaresOutcome.ANSWERED] reply, in the order they were
 *   said; squares named after the position was solved or the game was lost are not evaluated
 * @property points points of this reply (without time bonus)
 * @property responseTime only for [SquaresOutcome.ANSWERED]
 * @property targets all squares the piece reaches
 * @property required how many of [targets] solve the position
 * @property found the targets found in this position so far
 * @property wrong the wrong squares named in this position so far
 * @property positionDone true if the reply finished the position (solved or skipped); a game
 *   lost in the middle of a position does not finish it
 * @property attemptsLeft for [SquaresOutcome.NOT_UNDERSTOOD], [SquaresOutcome.NO_ANSWER] and
 *   [SquaresOutcome.LISTEN_FAILED]: how many unusable answers in a row are still allowed
 *   before the position is skipped
 * @property skipReason only for [SquaresOutcome.SKIPPED]
 */
data class ReachVerdict(
    val piece: ReachPiece,
    val square: Square,
    val outcome: SquaresOutcome,
    val targets: List<Square>,
    val required: Int,
    val found: Set<Square>,
    val wrong: Set<Square>,
    val named: List<NamedSquare> = emptyList(),
    val points: Int = 0,
    val responseTime: Duration? = null,
    val positionDone: Boolean = false,
    val attemptsLeft: Int = 0,
    val skipReason: SkipReason? = null,
) {
    /** True if [required] targets have been found. */
    val solved: Boolean get() = found.size >= required

    /** How many squares are still to be found. */
    val left: Int get() = (required - found.size).coerceAtLeast(0)

    /** The targets not found, in board order (a1, a2, ..., h8). */
    val missed: List<Square> get() = targets.filter { it !in found }

    fun named(outcome: SquareOutcome): List<Square> = named.filter { it.outcome == outcome }.map { it.square }
}

/**
 * State of the reach quiz ("The knight is on e4: name all squares it reaches"; "The bishop is on
 * c1: name 6 squares it reaches") as an immutable value, like [PositionQuiz].
 *
 * Rules ([ReachPiece.rules], user 02.12.2026, as in the first version of the app plus a time
 * bonus): every position has to be solved by naming [ReachPiece.required] squares the piece
 * reaches, in any order and as many at a time as the player likes. Each new square found gives
 * [QuizRules.pointsCorrect]; a square the piece does not reach costs [QuizRules.pointsWrong]
 * and counts as a mistake (also when it was named before); a square found before costs
 * nothing. After [QuizRules.maxMistakes] mistakes in the whole game it is over. "Skip" gives
 * up the position; so do [QuizRules.attemptsPerSquare] unusable answers in a row (not
 * understood, nothing heard or listening failed). A solved or skipped position counts for its round.
 *
 * The time bonus is added at the end, from the average time of the answers that found or
 * missed a square, but only if the game was played to the end.
 */
@ConsistentCopyVisibility
data class ReachQuiz private constructor(
    val piece: ReachPiece,
    val rules: QuizRules,
    /** The squares of the piece in this game in the order they are asked. */
    val squares: List<Square>,
    /** Index of the current square in [squares]. */
    val position: Int = 0,
    /** Targets of the current square found so far. */
    val found: Set<Square> = emptySet(),
    /** Wrong squares named for the current square so far. */
    val wrong: Set<Square> = emptySet(),
    /** Unusable answers in a row for the current square. */
    val failedAttempts: Int = 0,
    /** Points of all answers, without the time bonus. */
    val points: Int = 0,
    /** Squares found in the whole game. */
    val foundTotal: Int = 0,
    val mistakes: Int = 0,
    /** Skipped positions. */
    val skipped: Int = 0,
    /** Answers with a response time: those that found a new square or named a wrong one. */
    val answered: Int = 0,
    val answerTimeTotal: Duration = Duration.ZERO,
    /** Verdict on the last reply; null before the first one. */
    val lastVerdict: ReachVerdict? = null,
) {
    val endedByMistakes: Boolean get() = mistakes >= rules.maxMistakes

    val isFinished: Boolean get() = endedByMistakes || position >= squares.size

    /** Where the piece stands now; null when the game is over. */
    val currentSquare: Square? get() = if (isFinished) null else squares[position]

    /** The squares the piece reaches now; empty when the game is over. */
    val targets: List<Square> get() = currentSquare?.let(piece::targets).orEmpty()

    /** How many of [targets] solve the current position; 0 when the game is over. */
    val required: Int get() = piece.required(targets.size)

    /** Current round, 1-based (the last round once the game is over). */
    val round: Int get() = minOf(position, squares.size - 1) / rules.squaresPerRound + 1

    /**
     * The round of [lastVerdict], 1-based: while its feedback and board are on screen this is the
     * round to show, since [round] is already the next one once a verdict ended its round.
     */
    val verdictRound: Int get() = if (lastVerdict?.positionDone == true) (position - 1) / rules.squaresPerRound + 1 else round

    /** Number of the current position within its round, 1-based. */
    val positionInRound: Int get() = minOf(position, squares.size - 1) % rules.squaresPerRound + 1

    /** True right after the reply that finished a round (also the last one). */
    val roundJustCompleted: Boolean
        get() = lastVerdict?.positionDone == true && position % rules.squaresPerRound == 0

    /** Average response time of the timed answers; null if there were none. */
    val averageAnswerTime: Duration? get() = if (answered == 0) null else answerTimeTotal / answered

    /** Time bonus; 0 until all rounds are played, and 0 after a game over by mistakes. */
    val timeBonus: Int
        get() = if (isFinished && !endedByMistakes) rules.bonusFor(averageAnswerTime) else 0

    /** Points including the time bonus. */
    val score: Int get() = points + timeBonus

    /** True if the finished game beats [previousBest]. */
    fun isNewHighscore(previousBest: Int): Boolean = isFinished && score > previousBest

    /** Evaluates [reply] for the current square and returns the next state. */
    fun evaluate(reply: SquaresReply): ReachQuiz {
        val square = checkNotNull(currentSquare) { "the quiz is over" }
        return when (reply) {
            is SquaresReply.Squares -> answer(square, reply)
            SquaresReply.Skip -> skip(square, SkipReason.PLAYER)
            SquaresReply.Unrecognized -> retryOrSkip(square, SquaresOutcome.NOT_UNDERSTOOD, SkipReason.NOT_UNDERSTOOD)
            SquaresReply.Silence -> retryOrSkip(square, SquaresOutcome.NO_ANSWER, SkipReason.NO_ANSWER)
            SquaresReply.Failed -> retryOrSkip(square, SquaresOutcome.LISTEN_FAILED, SkipReason.LISTEN_FAILED)
        }
    }

    private fun answer(square: Square, reply: SquaresReply.Squares): ReachQuiz {
        val targets = targets
        val required = required
        var found = found
        var wrong = wrong
        var mistakes = mistakes
        var gained = 0
        val named = mutableListOf<NamedSquare>()
        for (said in reply.squares.distinct()) {
            if (found.size >= required || mistakes >= rules.maxMistakes) break
            val outcome = when (said) {
                in found -> SquareOutcome.ALREADY_FOUND
                in targets -> {
                    found = found + said
                    gained += rules.pointsCorrect
                    SquareOutcome.FOUND
                }
                else -> {
                    wrong = wrong + said
                    mistakes++
                    gained += rules.pointsWrong
                    SquareOutcome.WRONG
                }
            }
            named += NamedSquare(said, outcome)
        }
        val timed = named.any { it.outcome != SquareOutcome.ALREADY_FOUND }
        val done = found.size >= required
        return copy(
            position = if (done) position + 1 else position,
            found = if (done) emptySet() else found,
            wrong = if (done) emptySet() else wrong,
            failedAttempts = 0,
            points = points + gained,
            foundTotal = foundTotal + named.count { it.outcome == SquareOutcome.FOUND },
            mistakes = mistakes,
            answered = answered + if (timed) 1 else 0,
            answerTimeTotal = if (timed) answerTimeTotal + reply.responseTime else answerTimeTotal,
            lastVerdict = verdict(square, SquaresOutcome.ANSWERED, found, wrong).copy(
                named = named,
                points = gained,
                responseTime = reply.responseTime,
                positionDone = done,
            ),
        )
    }

    private fun retryOrSkip(square: Square, outcome: SquaresOutcome, reason: SkipReason): ReachQuiz {
        val attempts = failedAttempts + 1
        if (attempts >= rules.attemptsPerSquare) return skip(square, reason)
        return copy(
            failedAttempts = attempts,
            lastVerdict = verdict(square, outcome, found, wrong).copy(attemptsLeft = rules.attemptsPerSquare - attempts),
        )
    }

    private fun skip(square: Square, reason: SkipReason) = copy(
        position = position + 1,
        found = emptySet(),
        wrong = emptySet(),
        failedAttempts = 0,
        points = points + rules.pointsSkipped,
        skipped = skipped + 1,
        lastVerdict = verdict(square, SquaresOutcome.SKIPPED, found, wrong).copy(
            points = rules.pointsSkipped,
            positionDone = true,
            skipReason = reason,
        ),
    )

    private fun verdict(square: Square, outcome: SquaresOutcome, found: Set<Square>, wrong: Set<Square>) = ReachVerdict(
        piece = piece,
        square = square,
        outcome = outcome,
        targets = targets,
        required = required,
        found = found,
        wrong = wrong,
    )

    companion object {
        /** A new game of [piece]; [random] draws its squares, no square twice in one game. */
        fun start(piece: ReachPiece, rules: QuizRules = piece.rules, random: Random = Random.Default): ReachQuiz =
            ReachQuiz(piece, rules, Square.all.shuffled(random).take(rules.totalSquares))

        /** A game with fixed squares of [piece] (for tests and replays). */
        fun withSquares(piece: ReachPiece, squares: List<Square>, rules: QuizRules = piece.rules): ReachQuiz {
            require(squares.size == rules.totalSquares) {
                "need ${rules.totalSquares} squares, got ${squares.size}"
            }
            return ReachQuiz(piece, rules, squares)
        }
    }
}
