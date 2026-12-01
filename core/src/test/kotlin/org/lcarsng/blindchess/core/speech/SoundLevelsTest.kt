package org.lcarsng.blindchess.core.speech

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SoundLevelsTest {

    @Test
    fun noLevelsNoWord() {
        val levels = SoundLevels()
        assertFalse(levels.heardSound)
        assertNull(levels.onsetBefore(10_000))
    }

    @Test
    fun aWordIsAnUnbrokenLoudStretch() {
        // 150 ms at 9-10 dB
        val levels = levels("100:-2 500:1 1000:9 1020:10 1150:2 1170:-2")
        assertTrue(levels.heardSound)
        assertEquals(1000L, levels.onsetBefore(2000))
    }

    @Test
    fun spikesAreNoWordHoweverMany() {
        // ten spikes of 40 ms at 10 dB: 400 ms in total, but never 100 ms in one piece
        val spikes = (0 until 10).joinToString(" ") { "${1000 + it * 200}:10 ${1040 + it * 200}:1" }
        val levels = levels(spikes)
        assertFalse(levels.heardSound)
        assertNull(levels.onsetBefore(5000))
    }

    @Test
    fun theStartIncludesTheRiseBeforeTheWord() {
        // 6.5 and 7 dB directly before the word belong to it, the 6.2 dB spike 200 ms earlier does not
        val levels = levels("700:6.2 720:1 960:6.5 980:7 1000:9 1200:1")
        assertEquals(960L, levels.onsetBefore(2000))
    }

    @Test
    fun aLevelHoldsUntilTheNextOne() {
        // No reports between 1000 and 1900 means it stayed loud.
        val levels = levels("1000:10 1900:9 1920:1")
        assertTrue(levels.heardSound)
        assertEquals(1000L, levels.onsetBefore(2500))
    }

    @Test
    fun theFirstWordCounts() {
        val levels = levels("1000:9 1300:0 3000:10 3200:0")
        assertEquals(1000L, levels.onsetBefore(5000))
    }

    @Test
    fun soundAfterTheAnchorIsIgnored() {
        val levels = levels("1000:9 1300:0 3000:10 3200:0")
        assertNull(levels.onsetBefore(900))
        // a word that is still going on at the anchor counts as far as it got
        assertNull(levels.onsetBefore(1050))
        assertEquals(1000L, levels.onsetBefore(1100))
    }

    @Test
    fun heardSoundIsKnownWhileTheWordIsStillSpoken() {
        val levels = SoundLevels()
        levels.add(1000, 9f)
        levels.add(1050, 10f)
        assertFalse(levels.heardSound)
        levels.add(1100, 9.5f)
        assertTrue(levels.heardSound)
    }

    @Test
    fun measuredSilenceAndNoiseAreNoWord() {
        for (series in listOf(SILENCE, NOISE, WATCH_SILENCE)) {
            val levels = levels(series)
            assertFalse(levels.heardSound)
            assertNull(levels.onsetBefore(10_000))
        }
    }

    @Test
    fun measuredAnswersOnThePhone() {
        // anchor: first partial result (offline) or end of speech (online)
        assertEquals(1070L, levels(SPOKEN_OFFLINE).onsetBefore(1991))
        assertEquals(1089L, levels(SPOKEN_ONLINE).onsetBefore(2361))
        assertEquals(2123L, levels(SPOKEN_ONLINE_2).onsetBefore(3581))
        // Sound at 1.8 s that the recognizer did not turn into text, the answer at 4 s.
        assertEquals(3982L, levels(SPOKEN_OFFLINE_LATE).onsetBefore(4771))
    }

    @Test
    fun measuredAnswersOnTheWatch() {
        assertEquals(653L, levels(WATCH_SPOKEN).onsetBefore(2003))
        assertEquals(3241L, levels(WATCH_SPOKEN_AFTER_SPIKES).onsetBefore(4680))
    }

    @Test
    fun measuredAnswersAreWords() {
        val spoken = listOf(
            SPOKEN_OFFLINE, SPOKEN_OFFLINE_LATE, SPOKEN_ONLINE, SPOKEN_ONLINE_2,
            WATCH_SPOKEN, WATCH_SPOKEN_AFTER_SPIKES,
        )
        for (series in spoken) assertTrue(levels(series).heardSound)
    }
}
