package org.lcarsng.blindchess.core.quiz

import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** Bonus points when the average answer time per square is below [below]. */
data class TimeBonus(val below: Duration, val points: Int)

/**
 * Rules of a quiz. `QuizRules()` are the rules of the position quiz, [KNIGHT] those of the
 * knight quiz, where a "square" of a round is one position of the knight.
 *
 * Position quiz: rounds, mistake limit and points are the values of the first
 * version of the app: 3 rounds of 3 squares, game over after 3 wrong answers, +10/-5 points,
 * time bonus 30/20/10.
 *
 * The limits of the time bonus are new (2/3/4 s instead of 7/9/12 s): the answer time now runs
 * from the end of the question to the first sound, without the question and the recognizer.
 * Measured answers took 0.3 to 2.9 s.
 *
 * @property attemptsPerSquare how often a square is asked when nothing usable is heard
 *   (not understood or no answer) before it counts as skipped
 * @property timeBonus tiers, checked in order; the first tier whose limit is above the
 *   average answer time wins
 */
data class QuizRules(
    val rounds: Int = 3,
    val squaresPerRound: Int = 3,
    val maxMistakes: Int = 3,
    val attemptsPerSquare: Int = 3,
    val pointsCorrect: Int = 10,
    val pointsWrong: Int = -5,
    val pointsSkipped: Int = 0,
    val timeBonus: List<TimeBonus> = listOf(
        TimeBonus(2.seconds, 30),
        TimeBonus(3.seconds, 20),
        TimeBonus(4.seconds, 10),
    ),
) {
    init {
        require(rounds > 0) { "rounds must be positive" }
        require(squaresPerRound > 0) { "squaresPerRound must be positive" }
        require(rounds * squaresPerRound <= 64) { "a game cannot have more than 64 squares" }
        require(maxMistakes > 0) { "maxMistakes must be positive" }
        require(attemptsPerSquare > 0) { "attemptsPerSquare must be positive" }
        require(timeBonus.zipWithNext().all { (a, b) -> a.below < b.below }) {
            "timeBonus tiers must be sorted by ascending limit"
        }
    }

    /** Number of squares asked in a full game. */
    val totalSquares: Int get() = rounds * squaresPerRound

    /** Bonus for an average answer time; 0 if there is none. */
    fun bonusFor(averageAnswerTime: Duration?): Int {
        if (averageAnswerTime == null) return 0
        return timeBonus.firstOrNull { averageAnswerTime < it.below }?.points ?: 0
    }

    companion object {
        /**
         * Knight quiz, as in the first version of the app: 3 rounds of 3 knight positions, +15
         * per square found, -3 per wrong square, game over after 3 wrong squares in the game.
         * [attemptsPerSquare] counts the answers in a row that were not understood or not heard
         * for one position; then the position counts as skipped.
         *
         * The time bonus is new (user 02.12.2026). PROVISIONAL tiers (3/4/5 s, 30/20/10): the
         * average time per answer from the end of the spoken text to the first sound; to be set
         * after measuring how long players take to name a knight square.
         *
         * The bishop quiz plays by the same rules (user 13.12.2026), 6 squares per position.
         */
        val KNIGHT = QuizRules(
            pointsCorrect = 15,
            pointsWrong = -3,
            pointsSkipped = 0,
            timeBonus = listOf(
                TimeBonus(3.seconds, 30),
                TimeBonus(4.seconds, 20),
                TimeBonus(5.seconds, 10),
            ),
        )
    }
}
