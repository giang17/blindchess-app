package org.lcarsng.blindchess.core.speech

/** Languages of speech output and recognition, with their BCP 47 tag. */
enum class Language(val tag: String) {
    GERMAN("de-DE"),
    ENGLISH("en-US"),
}

/** Commands the player can say: colours in the position quiz, repeat and skip in every quiz. */
enum class Command { WHITE, BLACK, REPEAT, SKIP }

/**
 * What the recognizer should expect in one quiz, for one language: phrases per [Command] and
 * [answers] that are no command (the 64 squares in the knight quiz). The first phrase of each
 * command is the canonical one (for hints and recognizer biasing). Phrases may have several
 * words ("noch mal").
 *
 * A quiz lists only the commands it understands: the knight quiz has no colours.
 */
class Vocabulary(
    val language: Language,
    val phrases: Map<Command, List<String>>,
    val answers: List<String> = emptyList(),
) {
    init {
        require(phrases.values.all { it.isNotEmpty() }) { "every command needs at least one phrase" }
        require(phrases.isNotEmpty() || answers.isNotEmpty()) { "a vocabulary cannot be empty" }
    }

    /** The canonical word of [command], e.g. "weiß". */
    fun canonical(command: Command): String = phrases.getValue(command).first()

    private val commands: List<Command> get() = Command.entries.filter { it in phrases }

    /**
     * All phrases, e.g. as biasing strings or a recognizer grammar: the canonical command words
     * first, then the [answers], then the other command words.
     */
    val allPhrases: List<String>
        get() = commands.map(::canonical) + answers + commands.flatMap { phrases.getValue(it).drop(1) }

    companion object {
        val GERMAN = Vocabulary(
            Language.GERMAN,
            mapOf(
                Command.WHITE to listOf("weiß", "weiss", "weis", "weißes"),
                Command.BLACK to listOf("schwarz", "schwarzes"),
                Command.REPEAT to listOf("wiederholen", "wiederholung", "nochmal", "noch mal"),
                Command.SKIP to listOf("überspringen", "überspring", "weiter"),
            ),
        )

        val ENGLISH = Vocabulary(
            Language.ENGLISH,
            mapOf(
                Command.WHITE to listOf("white"),
                Command.BLACK to listOf("black"),
                Command.REPEAT to listOf("repeat", "again"),
                Command.SKIP to listOf("skip", "pass", "next"),
            ),
        )

        fun of(language: Language): Vocabulary = when (language) {
            Language.GERMAN -> GERMAN
            Language.ENGLISH -> ENGLISH
        }

        private val GERMAN_SQUARES by lazy { squaresOf(Language.GERMAN) }
        private val ENGLISH_SQUARES by lazy { squaresOf(Language.ENGLISH) }

        /**
         * The knight quiz: the squares as they are said ([SquareWords.allSpoken]; German "e fünf"
         * and "Emil fünf", 144 phrases) plus repeat and skip. Its [allPhrases] are the grammar
         * for an offline recognizer.
         */
        fun squares(language: Language): Vocabulary = when (language) {
            Language.GERMAN -> GERMAN_SQUARES
            Language.ENGLISH -> ENGLISH_SQUARES
        }

        private fun squaresOf(language: Language) = Vocabulary(
            language,
            of(language).phrases.filterKeys { it == Command.REPEAT || it == Command.SKIP },
            SquareWords.of(language).allSpoken,
        )
    }
}
