package org.lcarsng.blindchess.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import org.json.JSONObject

/**
 * Takes the audio focus for a whole game, so music stops before the first question and gets the
 * focus back when the game ends or is interrupted.
 *
 * Measured 02.12.2026 on a watch with music playing, without this: the first question was
 * spoken over the music, then the recognizer took the focus for itself while listening, and the
 * music stayed off.
 *
 * The request is transient: the player below is told that it may resume afterwards. While the
 * game holds the focus, the recognizer takes it on top for every listening and returns it;
 * nothing needs to react to that.
 *
 * @param trace write the grant to logcat (tag [VOICE_TAG])
 */
class AudioFocus(context: Context, private val trace: Boolean = false) {

    private val audio = context.getSystemService(AudioManager::class.java)

    /** Runs [block] holding the audio focus; gives it back when [block] ends, fails or is cancelled. */
    suspend fun <T> hold(block: suspend () -> T): T {
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            )
            .setOnAudioFocusChangeListener { }
            .build()
        val result = audio.requestAudioFocus(request)
        if (trace) trace("focus", JSONObject().put("granted", result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED))
        try {
            return block()
        } finally {
            audio.abandonAudioFocusRequest(request)
            if (trace) trace("focus", JSONObject().put("released", true))
        }
    }
}
