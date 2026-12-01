package org.lcarsng.blindchess.core.speech

/** Languages of speech output and recognition, with their BCP 47 tag. */
enum class Language(val tag: String) {
    GERMAN("de-DE"),
    ENGLISH("en-US"),
}

/** What the player can say in the position quiz. */
enum class Command { WHITE, BLACK, REPEAT, SKIP }

/**
 * Words and phrases per [Command] for one language. The first phrase of each command is the
 * canonical one (for hints and recognizer biasing). Phrases may have several words ("noch mal").
 */
class Vocabulary(val language: Language, val phrases: Map<Command, List<String>>) {
    init {
        require(Command.entries.all { phrases[it].orEmpty().isNotEmpty() }) {
            "every command needs at least one phrase"
        }
    }

    /** The canonical word of [command], e.g. "weiß". */
    fun canonical(command: Command): String = phrases.getValue(command).first()

    /** All phrases, canonical ones first, e.g. as biasing strings or a recognizer grammar. */
    val allPhrases: List<String>
        get() = Command.entries.map(::canonical) +
            Command.entries.flatMap { phrases.getValue(it).drop(1) }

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
    }
}
