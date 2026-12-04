package org.lcarsng.blindchess.core.quiz

import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.selects.select
import org.lcarsng.blindchess.core.Clock
import org.lcarsng.blindchess.core.Haptics
import org.lcarsng.blindchess.core.Pulse
import org.lcarsng.blindchess.core.Square
import org.lcarsng.blindchess.core.speech.Command
import org.lcarsng.blindchess.core.speech.Heard
import org.lcarsng.blindchess.core.speech.Listener
import org.lcarsng.blindchess.core.speech.Speaker
import org.lcarsng.blindchess.core.speech.Vocabulary
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

/** What came back to one question, before a quiz makes sense of it. */
internal sealed interface Answer<out B> {
    /**
     * Speech; [candidates] in the order of the recognizer. [responseTime] runs from the end of
     * the spoken text to the first sound.
     */
    data class Spoken(val candidates: List<String>, val responseTime: Duration) : Answer<Nothing>

    /** A button or a tap on the board. */
    data class Pressed<B>(val button: B, val responseTime: Duration) : Answer<B>

    /** Nothing was heard before the timeout. */
    data object Silence : Answer<Nothing>

    /** The recognizer failed (no network, no microphone, an error of the engine). */
    data object Failed : Answer<Nothing>
}

/** A press in a quiz that asks for squares (knight, memory): a button, or a square tapped on the board. */
internal sealed interface SquarePress {
    /** Repeat or skip; the colours have no meaning there and are ignored. */
    data class Button(val command: Command) : SquarePress

    /** A tapped square is an answer like a spoken one. */
    data class Tap(val square: Square) : SquarePress
}

/**
 * The flow every quiz shares: speak a text, listen, and take a button press instead if one
 * comes first. One [ask] is one sequence of suspending calls, so speaking and listening never
 * overlap (CLAUDE.md rule 4). What the answer means is up to the quiz.
 *
 * A press answers the text that is being spoken or listened to right now, also while it is
 * still being spoken, and stops speaking and listening. A press from before [ask] is dropped.
 *
 * [stage] is written here while asking; the session owns it and writes the other stages.
 *
 * When listening begins, [haptics] gives a [Pulse.LISTENING]: the player feels that it is their
 * turn without looking at the screen.
 *
 * @param B what a button press carries (a [org.lcarsng.blindchess.core.speech.Command], a square)
 */
internal class Prompter<B>(
    private val speaker: Speaker,
    private val listener: Listener,
    private val clock: Clock,
    private val listenTimeout: Duration,
    private val stage: MutableStateFlow<Stage>,
    private val haptics: Haptics,
) {
    /** The latest press that no question has taken yet. */
    private val buttons = Channel<B>(Channel.CONFLATED)

    fun press(button: B) {
        buttons.trySend(button)
    }

    /** Where the first answer came from, before the response time is known. */
    private sealed interface Raw<out B> {
        data class Voice(val heard: Heard) : Raw<Nothing>
        data class Button<B>(val button: B, val atMillis: Long) : Raw<B>
    }

    /**
     * Speaks [text], then listens for [vocabulary]; returns the first answer by voice or press.
     *
     * @param square what the answer is about, for [Stage.Listening]
     * @param speaking the stage while [text] is spoken: [Stage.Asking] for a question, or
     *   [Stage.Feedback] when the text is the feedback to the last answer and the player goes
     *   on answering after it (knight quiz)
     * @param earlyPressTimesFromStart how a press while [text] is still spoken is timed: false,
     *   it took no time (the player knew the answer before the question ended); true, the time
     *   counts from the start of [text] (the text is feedback and the player is already thinking
     *   of the next square)
     */
    suspend fun ask(
        text: String,
        square: Square,
        vocabulary: Vocabulary,
        speaking: Stage = Stage.Asking(square),
        earlyPressTimesFromStart: Boolean = false,
    ): Answer<B> {
        // A press from before this question does not answer it: take it out.
        buttons.tryReceive()

        val startedAt = clock.nowMillis()
        var askedAt: Long? = null // end of the text; null while it is still being spoken
        stage.value = speaking
        val raw = coroutineScope {
            val voice = async {
                speaker.speak(text)
                askedAt = clock.nowMillis().also {
                    stage.value = Stage.Listening(square, it, listenTimeout)
                }
                haptics.pulse(Pulse.LISTENING)
                listener.listen(vocabulary, listenTimeout)
            }
            val first = select {
                voice.onAwait { Raw.Voice(it) }
                buttons.onReceive { Raw.Button(it, clock.nowMillis()) }
            }
            voice.cancel() // a press stops speaking and listening
            first
        }

        return when (raw) {
            is Raw.Button -> {
                val from = askedAt ?: if (earlyPressTimesFromStart) startedAt else raw.atMillis
                Answer.Pressed(raw.button, (raw.atMillis - from).coerceAtLeast(0).milliseconds)
            }
            is Raw.Voice -> when (val heard = raw.heard) {
                Heard.Silence -> Answer.Silence
                is Heard.Failure -> Answer.Failed
                is Heard.Speech -> {
                    val firstSound = heard.speechStartMillis ?: clock.nowMillis()
                    Answer.Spoken(
                        heard.candidates.map { it.text },
                        (firstSound - checkNotNull(askedAt)).coerceAtLeast(0).milliseconds,
                    )
                }
            }
        }
    }
}
