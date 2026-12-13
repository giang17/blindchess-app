package org.lcarsng.blindchess.core.quiz

/**
 * The quizzes of the app. [id] names a quiz in stores and in the Data Layer; it never changes,
 * or stored highscores and the last played quiz are lost.
 */
enum class QuizKind(val id: String) {
    /** Square colour: [PositionQuiz], played by [QuizSession]. */
    POSITION("position"),

    /** Knight: [ReachQuiz] of [ReachPiece.KNIGHT], played by [ReachSession]. */
    KNIGHT("knight"),

    /** Bishop: [ReachQuiz] of [ReachPiece.BISHOP], played by [ReachSession]. */
    BISHOP("bishop"),

    /** Memory of pieces: [MemoryQuiz], played by [MemorySession]. */
    MEMORY("memory"),

    /** Moves of a piece: [MovesQuiz], played by [MovesSession]. */
    MOVES("moves");

    companion object {
        /** The quiz with [id]; null for an unknown one (e.g. stored by a newer app version). */
        fun of(id: String?): QuizKind? = entries.firstOrNull { it.id == id }
    }
}

/**
 * The best score of each quiz; 0 for a quiz without one. Phone and watch exchange it, and the
 * higher score of each quiz counts on both ([max]).
 */
class Highscores private constructor(private val best: Map<QuizKind, Int>) {

    operator fun get(kind: QuizKind): Int = best[kind] ?: 0

    /** These highscores with [score] for [kind], if it is higher. */
    fun with(kind: QuizKind, score: Int): Highscores =
        if (score <= this[kind]) this else Highscores(best + (kind to score))

    /** The higher score of each quiz. */
    fun max(other: Highscores): Highscores =
        Highscores(QuizKind.entries.associateWith { maxOf(this[it], other[it]) }.filterValues { it > 0 })

    /**
     * The highscores as fields of a Data Layer item, one per quiz that has a score. The square
     * colour quiz keeps the field `best`, the only one of app versions before the knight quiz:
     * they go on reading and writing it, and ignore the other fields.
     */
    fun toFields(): Map<String, Int> = best.filterValues { it > 0 }.mapKeys { field(it.key) }

    override fun equals(other: Any?): Boolean =
        other is Highscores && QuizKind.entries.all { this[it] == other[it] }

    override fun hashCode(): Int = QuizKind.entries.map { this[it] }.hashCode()

    override fun toString(): String = QuizKind.entries.joinToString(prefix = "Highscores(", postfix = ")") { "${it.id}=${this[it]}" }

    companion object {
        val NONE = Highscores(emptyMap())

        /** A score per quiz; scores of 0 or below count as none. */
        fun of(vararg scores: Pair<QuizKind, Int>): Highscores =
            scores.fold(NONE) { highscores, (kind, score) -> highscores.with(kind, score) }

        /** The field of [kind] in a Data Layer item. */
        fun field(kind: QuizKind): String = when (kind) {
            QuizKind.POSITION -> "best"
            else -> "best_${kind.id}"
        }

        /** Highscores from the fields of a Data Layer item ([toFields]); other fields are ignored. */
        fun fromFields(fields: Map<String, Int>): Highscores =
            QuizKind.entries.fold(NONE) { highscores, kind ->
                fields[field(kind)]?.let { highscores.with(kind, it) } ?: highscores
            }
    }
}
