package org.lcarsng.blindchess.core.quiz

import org.lcarsng.blindchess.core.Pulse
import org.lcarsng.blindchess.core.Square
import kotlin.time.Duration

/**
 * What the player gave in a quiz that asks for several squares (knight and moves quiz), after the
 * speech was parsed (or a tap).
 */
sealed interface SquaresReply {
    /**
     * One or more squares in one answer ("e5 und f6"), in the order they were said. [responseTime]
     * runs from the end of the spoken text to the first sound (or the tap).
     */
    data class Squares(val squares: List<Square>, val responseTime: Duration) : SquaresReply {
        init {
            require(squares.isNotEmpty()) { "an answer names at least one square" }
        }
    }

    /** The player asked to skip the position (or question). */
    data object Skip : SquaresReply

    /** Something was heard, but no square and no command. */
    data object Unrecognized : SquaresReply

    /** Nothing was heard before the timeout: the time was up. */
    data object Silence : SquaresReply

    /** The recognizer failed; not the player's doing, but it uses an attempt like silence. */
    data object Failed : SquaresReply
}

/** Result of one reply in the knight or moves quiz. */
enum class SquaresOutcome {
    /** Squares were named; see [KnightVerdict.named] or [MovesVerdict.named]. */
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
 * The vibration for the squares of one answer: [Pulse.WRONG] if one of them was wrong (a
 * mistake outweighs what was found with it), else [Pulse.CORRECT] if one was new; none if all
 * were found before or nothing was named.
 */
internal fun pulseOf(named: List<NamedSquare>): Pulse? = when {
    named.any { it.outcome == SquareOutcome.WRONG } -> Pulse.WRONG
    named.any { it.outcome == SquareOutcome.FOUND } -> Pulse.CORRECT
    else -> null
}
