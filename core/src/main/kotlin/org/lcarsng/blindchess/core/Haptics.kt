package org.lcarsng.blindchess.core

/** A vibration the player feels at a moment of the game, without looking at the screen. */
enum class Pulse {
    /** Listening has begun: the question has been said, now is the time to answer. */
    LISTENING,

    /** The answer was right (in the knight and moves quiz: a new square found). */
    CORRECT,

    /** The answer was wrong (a wrong square named); a mistake. */
    WRONG,

    /** The game is over; the result follows. */
    FINISHED,
}

/**
 * Vibrates. Implemented on Android with the Vibrator (module `shared`).
 *
 * [pulse] starts the vibration and returns at once: the vibration runs on its own and nothing
 * waits for it. It is one step in the flow of a move like speaking, at a fixed place
 * (CLAUDE.md rule 4), not a reaction to a state.
 */
fun interface Haptics {
    fun pulse(pulse: Pulse)

    companion object {
        /** No vibration: tests, and devices without a vibrator. */
        val NONE: Haptics = Haptics {}
    }
}
