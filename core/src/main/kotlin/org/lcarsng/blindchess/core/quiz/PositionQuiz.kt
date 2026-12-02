package org.lcarsng.blindchess.core.quiz

import org.lcarsng.blindchess.core.Square
import kotlin.random.Random
import kotlin.time.Duration

/**
 * State of the position quiz ("Which colour has the square e4?") as an immutable value.
 *
 * [evaluate] returns the next state; nothing else changes it. All squares of a game are drawn
 * in [start], so evaluating is free of randomness and a state can be kept, compared and resumed.
 *
 * Rules: a correct or wrong answer and a skip finish the square, and every finished square
 * counts for its round. Not understood / no answer / listening failed ask the same square
 * again, up to [QuizRules.attemptsPerSquare] times; then the square counts as skipped. The
 * game ends after all rounds or after [QuizRules.maxMistakes] wrong answers. The time bonus is added at the
 * end, from the average answer time of the correct and wrong answers, but only if the game was
 * played to the end: a game over by mistakes gets no bonus.
 */
@ConsistentCopyVisibility
data class PositionQuiz private constructor(
    val rules: QuizRules,
    /** The squares of this game in the order they are asked. */
    val squares: List<Square>,
    /** Index of the current square in [squares]. */
    val position: Int = 0,
    /** Attempts on the current square that ended in not understood or no answer. */
    val failedAttempts: Int = 0,
    /** Points of all answers, without the time bonus. */
    val points: Int = 0,
    val correct: Int = 0,
    val mistakes: Int = 0,
    val skipped: Int = 0,
    /** Sum of the response times of the correct and wrong answers. */
    val answerTimeTotal: Duration = Duration.ZERO,
    /** Verdict on the last reply; null before the first one. */
    val lastVerdict: Verdict? = null,
) {
    /** Number of correct and wrong answers (the ones with a response time). */
    val answered: Int get() = correct + mistakes

    val endedByMistakes: Boolean get() = mistakes >= rules.maxMistakes

    val isFinished: Boolean get() = endedByMistakes || position >= squares.size

    /** The square to ask now; null when the game is over. */
    val currentSquare: Square? get() = if (isFinished) null else squares[position]

    /** Current round, 1-based (the last round once the game is over). */
    val round: Int get() = minOf(position, squares.size - 1) / rules.squaresPerRound + 1

    /** Number of the current square within its round, 1-based. */
    val squareInRound: Int get() = minOf(position, squares.size - 1) % rules.squaresPerRound + 1

    /** True right after the reply that finished a round (also the last one). */
    val roundJustCompleted: Boolean
        get() = lastVerdict?.outcome?.isFinal == true && position % rules.squaresPerRound == 0

    /** Average response time of the correct and wrong answers; null if there were none. */
    val averageAnswerTime: Duration? get() = if (answered == 0) null else answerTimeTotal / answered

    /** Time bonus; 0 until all rounds are played, and 0 after a game over by mistakes. */
    val timeBonus: Int
        get() = if (isFinished && !endedByMistakes) rules.bonusFor(averageAnswerTime) else 0

    /** Points including the time bonus. */
    val score: Int get() = points + timeBonus

    /** True if the finished game beats [previousBest]. */
    fun isNewHighscore(previousBest: Int): Boolean = isFinished && score > previousBest

    /** Evaluates [reply] to the current square and returns the next state. */
    fun evaluate(reply: Reply): PositionQuiz {
        val square = checkNotNull(currentSquare) { "the quiz is over" }
        return when (reply) {
            is Reply.Color -> {
                val right = reply.color == square.color
                val gained = if (right) rules.pointsCorrect else rules.pointsWrong
                copy(
                    position = position + 1,
                    failedAttempts = 0,
                    points = points + gained,
                    correct = correct + if (right) 1 else 0,
                    mistakes = mistakes + if (right) 0 else 1,
                    answerTimeTotal = answerTimeTotal + reply.responseTime,
                    lastVerdict = Verdict(
                        square = square,
                        outcome = if (right) Outcome.CORRECT else Outcome.WRONG,
                        points = gained,
                        responseTime = reply.responseTime,
                    ),
                )
            }
            Reply.Skip -> skip(square, SkipReason.PLAYER)
            Reply.Unrecognized -> retryOrSkip(square, Outcome.NOT_UNDERSTOOD, SkipReason.NOT_UNDERSTOOD)
            Reply.Silence -> retryOrSkip(square, Outcome.NO_ANSWER, SkipReason.NO_ANSWER)
            Reply.Failed -> retryOrSkip(square, Outcome.LISTEN_FAILED, SkipReason.LISTEN_FAILED)
        }
    }

    private fun retryOrSkip(square: Square, outcome: Outcome, reason: SkipReason): PositionQuiz {
        val attempts = failedAttempts + 1
        if (attempts >= rules.attemptsPerSquare) return skip(square, reason)
        return copy(
            failedAttempts = attempts,
            lastVerdict = Verdict(square, outcome, attemptsLeft = rules.attemptsPerSquare - attempts),
        )
    }

    private fun skip(square: Square, reason: SkipReason) = copy(
        position = position + 1,
        failedAttempts = 0,
        points = points + rules.pointsSkipped,
        skipped = skipped + 1,
        lastVerdict = Verdict(square, Outcome.SKIPPED, points = rules.pointsSkipped, skipReason = reason),
    )

    companion object {
        /** A new game; [random] draws the squares, no square twice in one game. */
        fun start(rules: QuizRules = QuizRules(), random: Random = Random.Default): PositionQuiz =
            PositionQuiz(rules, Square.all.shuffled(random).take(rules.totalSquares))

        /** A game with fixed squares (for tests and replays). */
        fun withSquares(squares: List<Square>, rules: QuizRules = QuizRules()): PositionQuiz {
            require(squares.size == rules.totalSquares) {
                "need ${rules.totalSquares} squares, got ${squares.size}"
            }
            return PositionQuiz(rules, squares)
        }
    }
}
