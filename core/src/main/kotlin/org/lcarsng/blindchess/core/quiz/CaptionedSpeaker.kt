package org.lcarsng.blindchess.core.quiz

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.lcarsng.blindchess.core.speech.Speaker

/**
 * Speaks through [speaker] and publishes the text, so the screen can show what is said: the
 * question, the feedback, the round and the result (user 03.12.2026, on the phone). The text
 * stays after it has been spoken, so a question stays on screen while the player answers.
 *
 * It is only published, like [Stage]; nothing in the flow reads it (CLAUDE.md rule 4).
 */
internal class CaptionedSpeaker(private val speaker: Speaker) : Speaker {
    private val mutableCaption = MutableStateFlow<String?>(null)

    /** The text being spoken or spoken last; null before the first and after [clear]. */
    val caption: StateFlow<String?> = mutableCaption.asStateFlow()

    override suspend fun speak(text: String) {
        mutableCaption.value = text
        speaker.speak(text)
    }

    /** The game stopped (paused or over): no text from before when it goes on. */
    fun clear() {
        mutableCaption.value = null
    }
}
