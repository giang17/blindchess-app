package org.lcarsng.blindchess.core.quiz

import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import org.lcarsng.blindchess.core.HighscoreStore

/** How the score of a finished game compares with the best one before it. */
internal data class FinalScore(val previousBest: Int, val newHighscore: Boolean)

/**
 * Compares [score] with the best one and saves it if [beats] says so (`isNewHighscore` of the
 * quiz). The sessions call it as soon as the last answer is evaluated, before its feedback: a
 * finished game cannot be resumed, so a highscore not saved by then would be lost when the
 * player pauses or leaves during the feedback or the board after it. For the same reason a
 * cancellation does not interrupt it.
 */
internal suspend fun HighscoreStore.settle(score: Int, beats: (previousBest: Int) -> Boolean): FinalScore =
    withContext(NonCancellable) {
        val previousBest = best()
        val newHighscore = beats(previousBest)
        if (newHighscore) save(score)
        FinalScore(previousBest, newHighscore)
    }
