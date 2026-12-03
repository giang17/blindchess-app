package org.lcarsng.blindchess.core

import kotlinx.coroutines.delay
import kotlin.time.Duration

/**
 * Monotonic time in milliseconds. The quiz measures answer times with it, and the [Listener]
 * reports the first sound in the same time base.
 *
 * On Android use `SystemClock.elapsedRealtime()` for both.
 *
 * @see org.lcarsng.blindchess.core.speech.Listener
 */
fun interface Clock {
    fun nowMillis(): Long

    /**
     * Lets [duration] pass, for a pause the player needs (the time to memorize a piece). Never
     * to synchronise speaking and listening: those follow each other as suspending calls
     * (CLAUDE.md rule 4). Tests run it on virtual time.
     */
    suspend fun sleep(duration: Duration) = delay(duration)

    companion object {
        /** JVM monotonic clock. */
        val MONOTONIC: Clock = Clock { System.nanoTime() / 1_000_000 }
    }
}

/** Keeps the best score of one quiz. Implemented with DataStore in the apps. */
interface HighscoreStore {
    /** The best score so far; 0 if there is none. */
    suspend fun best(): Int

    suspend fun save(score: Int)
}
