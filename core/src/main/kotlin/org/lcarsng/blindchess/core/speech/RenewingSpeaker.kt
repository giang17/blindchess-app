package org.lcarsng.blindchess.core.speech

import kotlinx.coroutines.CancellationException

/**
 * Speaks with a speaker made by [create] and replaces it when it fails: an engine that died or
 * never started stays broken, so every later text would fail with it until the app is started anew.
 *
 * A text that fails is spoken once more from its start with a new speaker. If that fails too the
 * failure goes to the caller, and the next text begins with another new one.
 *
 * Call it from one thread; one [speak] at a time.
 */
class RenewingSpeaker<S>(private val create: () -> S) : Speaker where S : Speaker, S : AutoCloseable {
    private var current: S? = null

    private fun current(): S = current ?: create().also { current = it }

    private fun drop(broken: S) {
        if (current === broken) current = null
        broken.close()
    }

    /** Prepares the speaker. A failure replaces nothing: a text that cuts it off is no defect. */
    override suspend fun prepare() = current().prepare()

    override suspend fun speak(text: String) = try {
        speakOrDrop(text)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        speakOrDrop(text)
    }

    private suspend fun speakOrDrop(text: String) {
        val speaker = current()
        try {
            speaker.speak(text)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            drop(speaker)
            throw e
        }
    }
}
