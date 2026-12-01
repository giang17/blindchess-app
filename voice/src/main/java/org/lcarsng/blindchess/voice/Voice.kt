package org.lcarsng.blindchess.voice

import android.os.SystemClock
import android.util.Log
import org.json.JSONObject
import org.lcarsng.blindchess.core.Clock

/** Speech output or recognition is not usable (no engine, language missing, engine refused). */
class VoiceException(message: String) : Exception(message)

/** The clock for [org.lcarsng.blindchess.core.quiz.QuizSession] on Android. */
object ElapsedRealtimeClock : Clock {
    override fun nowMillis(): Long = SystemClock.elapsedRealtime()
}

/** Logcat tag of the timing lines written when `trace` is on. */
const val VOICE_TAG = "BlindChessVoice"

/** One JSON line per measurement, like the probe. Only called when tracing. */
internal fun trace(kind: String, data: JSONObject) {
    Log.i(VOICE_TAG, data.put("kind", kind).toString())
}
