package org.lcarsng.blindchess.core.speech

/**
 * Sound levels reported while listening, to find when the player started to speak.
 *
 * Measured 01.12.2026 on the phone: the recognizer's own "beginning of speech" is no use for
 * this. Offline it comes 0.4 s after every start, even in silence; online it is 0.3 to 0.45 s
 * late. The level (Android: `onRmsChanged`, about -2 to 10 dB) shows the answer clearly in both
 * modes: silence stays below 3, speech reaches 8 to 10.
 *
 * Noise can be as loud as speech, so the level alone does not say that someone spoke; the
 * recognizer decides that. The level says when: [onsetBefore] gives the start of the stretch
 * of sound that led to the result. And it separates silence from an answer that was not
 * understood: in the measurement, noises of the room stayed at [clearFrom] or above for at
 * most 0.1 s in total, every spoken word for at least 0.34 s ([heardSound]).
 *
 * Levels are reported on change, so a level holds until the next one.
 *
 * @param loudFrom levels from this value on belong to a stretch of sound
 * @param maxPauseMillis quiet gaps up to this length are part of one stretch ("sch-warz")
 * @param clearFrom levels from this value on count for [heardSound]
 * @param minSoundMillis total time at [clearFrom] or above that makes [heardSound] true
 */
class SoundLevels(
    private val loudFrom: Float = 6f,
    private val maxPauseMillis: Long = 300,
    private val clearFrom: Float = 8f,
    private val minSoundMillis: Long = 200,
) {

    private val times = ArrayList<Long>()
    private val levels = ArrayList<Float>()

    private var clearMillis = 0L

    /** True once there was more sound than a short noise: a word, or long loud noise. */
    val heardSound: Boolean get() = clearMillis >= minSoundMillis

    /** Adds a level; times must not decrease. */
    fun add(timeMillis: Long, level: Float) {
        if (levels.isNotEmpty() && levels.last() >= clearFrom) clearMillis += timeMillis - times.last()
        times += timeMillis
        levels += level
    }

    /**
     * Start of the last stretch of sound that began before [beforeMillis] (the moment the
     * recognizer first reported text or the end of speech); null if there was no sound.
     * Earlier noise, separated by a longer pause, is ignored.
     */
    fun onsetBefore(beforeMillis: Long): Long? {
        var onset: Long? = null      // start of the current stretch
        var quietSince: Long? = null // end of its last loud part, while quiet
        for (i in times.indices) {
            val time = times[i]
            if (time >= beforeMillis) break
            if (levels[i] >= loudFrom) {
                val pause = quietSince?.let { time - it }
                if (onset == null || (pause != null && pause > maxPauseMillis)) onset = time
                quietSince = null
            } else if (onset != null && quietSince == null) {
                quietSince = time
            }
        }
        return onset
    }
}
