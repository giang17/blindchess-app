package org.lcarsng.blindchess.core.quiz

import org.lcarsng.blindchess.core.Square
import org.lcarsng.blindchess.core.SquareColor
import kotlin.time.Duration

/** What the player gave for the current square, after the speech was parsed (or a button). */
sealed interface Reply {
    /** A colour. [responseTime] runs from the end of the question to the first sound. */
    data class Color(val color: SquareColor, val responseTime: Duration) : Reply

    /** The player asked to skip the square. */
    data object Skip : Reply

    /** Something was heard, but no word of the vocabulary. */
    data object Unrecognized : Reply

    /** Nothing was heard before the timeout (or the recognizer failed). */
    data object Silence : Reply
}

/** Result of one evaluated reply. Only [WRONG] counts as a mistake. */
enum class Outcome {
    CORRECT,
    WRONG,
    NOT_UNDERSTOOD,
    NO_ANSWER,
    SKIPPED;

    /** True if the square is done and the quiz moves on to the next one. */
    val isFinal: Boolean get() = this == CORRECT || this == WRONG || this == SKIPPED
}

/** Why a square was skipped. */
enum class SkipReason {
    /** The player said "skip". */
    PLAYER,

    /** The last attempt was not understood and no attempts were left. */
    NOT_UNDERSTOOD,

    /** The last attempt got no answer and no attempts were left. */
    NO_ANSWER,
}

/**
 * Verdict on one reply.
 *
 * @property points points of this reply (without time bonus)
 * @property responseTime only for [Outcome.CORRECT] and [Outcome.WRONG]
 * @property attemptsLeft for [Outcome.NOT_UNDERSTOOD] and [Outcome.NO_ANSWER]: how often the
 *   square is still asked; 0 otherwise
 * @property skipReason only for [Outcome.SKIPPED]
 */
data class Verdict(
    val square: Square,
    val outcome: Outcome,
    val points: Int = 0,
    val responseTime: Duration? = null,
    val attemptsLeft: Int = 0,
    val skipReason: SkipReason? = null,
)
