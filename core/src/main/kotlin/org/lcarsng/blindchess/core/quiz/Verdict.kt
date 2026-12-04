package org.lcarsng.blindchess.core.quiz

import org.lcarsng.blindchess.core.Pulse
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

    /** Nothing was heard before the timeout: the time was up. */
    data object Silence : Reply

    /** The recognizer failed; not the player's doing, but it uses an attempt like silence. */
    data object Failed : Reply
}

/** Result of one evaluated reply. Only [WRONG] counts as a mistake. */
enum class Outcome {
    CORRECT,
    WRONG,
    NOT_UNDERSTOOD,
    NO_ANSWER,
    LISTEN_FAILED,
    SKIPPED;

    /** True if the square is done and the quiz moves on to the next one. */
    val isFinal: Boolean get() = this == CORRECT || this == WRONG || this == SKIPPED

    /** The vibration for this outcome: only a right or a wrong answer has one. */
    val pulse: Pulse?
        get() = when (this) {
            CORRECT -> Pulse.CORRECT
            WRONG -> Pulse.WRONG
            else -> null
        }
}

/** Why a square was skipped. */
enum class SkipReason {
    /** The player said "skip". */
    PLAYER,

    /** The last attempt was not understood and no attempts were left. */
    NOT_UNDERSTOOD,

    /** The last attempt got no answer and no attempts were left. */
    NO_ANSWER,

    /** Listening failed on the last attempt and no attempts were left. */
    LISTEN_FAILED,
}

/**
 * Verdict on one reply.
 *
 * @property points points of this reply (without time bonus)
 * @property responseTime only for [Outcome.CORRECT] and [Outcome.WRONG]
 * @property attemptsLeft for [Outcome.NOT_UNDERSTOOD], [Outcome.NO_ANSWER] and
 *   [Outcome.LISTEN_FAILED]: how often the square is still asked; 0 otherwise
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
