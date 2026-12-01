package org.lcarsng.blindchess.core.speech

/**
 * Sound levels reported while listening, to find out whether and when the player spoke.
 *
 * Measured 01.12.2026 on phone and watch: the recognizer's own "beginning of speech" is no use
 * for this. Offline it comes 0.4 s after every start, even in silence; online it is 0.1 to
 * 0.5 s late. And silence and an answer that was not understood end with the same error.
 *
 * The level (Android: `onRmsChanged`, about -2 to 10 dB) tells them apart. Single levels do
 * not: noise reaches 10 dB too, and the watch reports spikes of 8 to 9 dB all through silence.
 * But a word is loud without a break: in 19 spoken attempts the longest stretch at [clearFrom]
 * or above lasted 160 ms or more, in 18 silent attempts 60 ms at most. Such a stretch of at
 * least [minWordMillis] is taken as a word.
 *
 * Levels are reported on change, so a level holds until the next one.
 *
 * @param clearFrom levels from this value on are clearly loud
 * @param minWordMillis shortest unbroken clearly loud stretch that counts as a word
 * @param loudFrom the start of a word is moved back over the levels directly before it that
 *   reach this value (the rise of the first sound)
 */
class SoundLevels(
    private val clearFrom: Float = 8f,
    private val minWordMillis: Long = 100,
    private val loudFrom: Float = 6f,
) {
    private val times = ArrayList<Long>()
    private val levels = ArrayList<Float>()
    private var clearSince: Long? = null

    /** True once a word (or noise as long and loud as one) was heard. */
    var heardSound: Boolean = false
        private set

    /** Adds a level; times must not decrease. */
    fun add(timeMillis: Long, level: Float) {
        clearSince?.let { if (timeMillis - it >= minWordMillis) heardSound = true }
        if (level < clearFrom) clearSince = null else if (clearSince == null) clearSince = timeMillis
        times += timeMillis
        levels += level
    }

    /**
     * When the first word began that started before [beforeMillis] (the moment the recognizer
     * first reported text or the end of speech); null if there was none. Shorter noise before
     * the word is ignored.
     */
    fun onsetBefore(beforeMillis: Long): Long? {
        var i = 0
        while (i < times.size && times[i] < beforeMillis) {
            if (levels[i] < clearFrom) {
                i++
                continue
            }
            var last = i
            while (last + 1 < times.size && levels[last + 1] >= clearFrom && times[last + 1] < beforeMillis) last++
            val end = minOf(times.getOrElse(last + 1) { beforeMillis }, beforeMillis)
            if (end - times[i] >= minWordMillis) {
                var first = i
                while (first > 0 && levels[first - 1] >= loudFrom) first--
                return times[first]
            }
            i = last + 1
        }
        return null
    }
}
