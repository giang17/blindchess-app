package org.lcarsng.blindchess.core.quiz

import org.lcarsng.blindchess.core.Square
import kotlin.random.Random
import kotlin.time.Duration

/** What the player gave for the current knight, after the speech was parsed (or a tap). */
sealed interface KnightReply {
    /**
     * One or more squares in one answer ("e5 und f6"), in the order they were said. [responseTime]
     * runs from the end of the spoken text to the first sound (or the tap).
     */
    data class Squares(val squares: List<Square>, val responseTime: Duration) : KnightReply {
        init {
            require(squares.isNotEmpty()) { "an answer names at least one square" }
        }
    }

    /** The player asked to skip the position. */
    data object Skip : KnightReply

    /** Something was heard, but no square and no command. */
    data object Unrecognized : KnightReply

    /** Nothing was heard before the timeout: the time was up. */
    data object Silence : KnightReply

    /** The recognizer failed; not the player's doing, but it uses an attempt like silence. */
    data object Failed : KnightReply
}

/** Result of one reply in the knight quiz. */
enum class KnightOutcome {
    /** Squares were named; see [KnightVerdict.named]. */
    ANSWERED,
    NOT_UNDERSTOOD,
    NO_ANSWER,
    LISTEN_FAILED,

    /** The position was given up, by the player or after too many unusable answers. */
    SKIPPED,
}

/** What one named square was. Only [WRONG] counts as a mistake. */
enum class SquareOutcome { FOUND, ALREADY_FOUND, WRONG }

data class NamedSquare(val square: Square, val outcome: SquareOutcome)

/**
 * Verdict on one reply in the knight quiz, with the position as it was after the reply (also
 * when the reply finished it), so the feedback can name what was found and what was missed.
 *
 * @property named the squares of an [KnightOutcome.ANSWERED] reply, in the order they were
 *   said; squares named after the position was solved or the game was lost are not evaluated
 * @property points points of this reply (without time bonus)
 * @property responseTime only for [KnightOutcome.ANSWERED]
 * @property targets all squares the knight reaches
 * @property found the targets found in this position so far
 * @property wrong the wrong squares named in this position so far
 * @property positionDone true if the reply finished the position (all found or skipped); a
 *   game lost in the middle of a position does not finish it
 * @property attemptsLeft for [KnightOutcome.NOT_UNDERSTOOD], [KnightOutcome.NO_ANSWER] and
 *   [KnightOutcome.LISTEN_FAILED]: how many unusable answers in a row are still allowed
 *   before the position is skipped
 * @property skipReason only for [KnightOutcome.SKIPPED]
 */
data class KnightVerdict(
    val knight: Square,
    val outcome: KnightOutcome,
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
 * State of the knight quiz ("The knight is on e4: name all squares it reaches") as an
 * immutable value, like [PositionQuiz].
 *
 * Rules ([QuizRules.KNIGHT], user 02.12.2026, as in the first version of the app plus a time
 * bonus): every position has to be solved by naming all squares the knight reaches, in any
 * order and as many at a time as the player likes. Each new square found gives
 * [QuizRules.pointsCorrect]; a square the knight does not reach costs [QuizRules.pointsWrong]
 * and counts as a mistake (also when it was named before); a square found before costs
 * nothing. After [QuizRules.maxMistakes] mistakes in the whole game it is over. "Skip" gives
 * up the position; so do [QuizRules.attemptsPerSquare] unusable answers in a row (not
 * understood, nothing heard or listening failed). A solved or skipped position counts for its round.
 *
 * The time bonus is added at the end, from the average time of the answers that found or
 * missed a square, but only if the game was played to the end.
 */
@ConsistentCopyVisibility
data class KnightQuiz private constructor(
    val rules: QuizRules,
    /** The knight squares of this game in the order they are asked. */
    val knights: List<Square>,
    /** Index of the current knight in [knights]. */
    val position: Int = 0,
    /** Targets of the current knight found so far. */
    val found: Set<Square> = emptySet(),
    /** Wrong squares named for the current knight so far. */
    val wrong: Set<Square> = emptySet(),
    /** Unusable answers in a row for the current knight. */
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
    val lastVerdict: KnightVerdict? = null,
) {
    val endedByMistakes: Boolean get() = mistakes >= rules.maxMistakes

    val isFinished: Boolean get() = endedByMistakes || position >= knights.size

    /** Where the knight stands now; null when the game is over. */
    val currentKnight: Square? get() = if (isFinished) null else knights[position]

    /** The squares the current knight reaches; empty when the game is over. */
    val targets: List<Square> get() = currentKnight?.knightMoves().orEmpty()

    /** Current round, 1-based (the last round once the game is over). */
    val round: Int get() = minOf(position, knights.size - 1) / rules.squaresPerRound + 1

    /** Number of the current position within its round, 1-based. */
    val positionInRound: Int get() = minOf(position, knights.size - 1) % rules.squaresPerRound + 1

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

    /** Evaluates [reply] for the current knight and returns the next state. */
    fun evaluate(reply: KnightReply): KnightQuiz {
        val knight = checkNotNull(currentKnight) { "the quiz is over" }
        return when (reply) {
            is KnightReply.Squares -> answer(knight, reply)
            KnightReply.Skip -> skip(knight, SkipReason.PLAYER)
            KnightReply.Unrecognized -> retryOrSkip(knight, KnightOutcome.NOT_UNDERSTOOD, SkipReason.NOT_UNDERSTOOD)
            KnightReply.Silence -> retryOrSkip(knight, KnightOutcome.NO_ANSWER, SkipReason.NO_ANSWER)
            KnightReply.Failed -> retryOrSkip(knight, KnightOutcome.LISTEN_FAILED, SkipReason.LISTEN_FAILED)
        }
    }

    private fun answer(knight: Square, reply: KnightReply.Squares): KnightQuiz {
        val targets = knight.knightMoves()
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
            lastVerdict = KnightVerdict(
                knight = knight,
                outcome = KnightOutcome.ANSWERED,
                targets = targets,
                found = found,
                wrong = wrong,
                named = named,
                points = gained,
                responseTime = reply.responseTime,
                positionDone = done,
            ),
        )
    }

    private fun retryOrSkip(knight: Square, outcome: KnightOutcome, reason: SkipReason): KnightQuiz {
        val attempts = failedAttempts + 1
        if (attempts >= rules.attemptsPerSquare) return skip(knight, reason)
        return copy(
            failedAttempts = attempts,
            lastVerdict = KnightVerdict(
                knight = knight,
                outcome = outcome,
                targets = knight.knightMoves(),
                found = found,
                wrong = wrong,
                attemptsLeft = rules.attemptsPerSquare - attempts,
            ),
        )
    }

    private fun skip(knight: Square, reason: SkipReason) = copy(
        position = position + 1,
        found = emptySet(),
        wrong = emptySet(),
        failedAttempts = 0,
        points = points + rules.pointsSkipped,
        skipped = skipped + 1,
        lastVerdict = KnightVerdict(
            knight = knight,
            outcome = KnightOutcome.SKIPPED,
            targets = knight.knightMoves(),
            found = found,
            wrong = wrong,
            points = rules.pointsSkipped,
            positionDone = true,
            skipReason = reason,
        ),
    )

    companion object {
        /** A new game; [random] draws the knight squares, no square twice in one game. */
        fun start(rules: QuizRules = QuizRules.KNIGHT, random: Random = Random.Default): KnightQuiz =
            KnightQuiz(rules, Square.all.shuffled(random).take(rules.totalSquares))

        /** A game with fixed knight squares (for tests and replays). */
        fun withKnights(knights: List<Square>, rules: QuizRules = QuizRules.KNIGHT): KnightQuiz {
            require(knights.size == rules.totalSquares) {
                "need ${rules.totalSquares} knight squares, got ${knights.size}"
            }
            return KnightQuiz(rules, knights)
        }
    }
}
