package org.lcarsng.blindchess.core.speech

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SoundLevelsTest {

    @Test
    fun noLevelsNoOnset() {
        val levels = SoundLevels()
        assertFalse(levels.heardSound)
        assertNull(levels.onsetBefore(10_000))
    }

    @Test
    fun onsetIsTheFirstLoudLevelOfTheStretch() {
        val levels = levels("100:-2 500:1 1000:7 1020:10 1400:2 1420:-2")
        assertTrue(levels.heardSound)
        assertEquals(1000L, levels.onsetBefore(2000))
    }

    @Test
    fun shortPausesBelongToTheStretchLongOnesStartANewOne() {
        // 1000-1200 loud, 250 ms quiet, loud again: one word. 800 ms quiet, loud again: a new one.
        val levels = levels("1000:8 1200:1 1450:9 1600:0 2400:10 2700:-2")
        assertEquals(2400L, levels.onsetBefore(3000))
        assertEquals(1000L, levels.onsetBefore(2400))
    }

    @Test
    fun aLevelHoldsUntilTheNextOne() {
        // No reports between 1000 and 1900 means it stayed loud: no pause, one stretch.
        val levels = levels("1000:10 1900:9 1920:1")
        assertEquals(1000L, levels.onsetBefore(2500))
    }

    @Test
    fun soundAfterTheAnchorIsIgnored() {
        val levels = levels("1000:8 1300:0 3000:10 3200:0")
        assertEquals(1000L, levels.onsetBefore(2000))
        assertNull(levels.onsetBefore(900))
    }

    @Test
    fun measuredSilenceHasNoSound() {
        val levels = levels(SILENCE)
        assertFalse(levels.heardSound)
        assertNull(levels.onsetBefore(5142))
    }

    @Test
    fun aShortNoiseIsNotSound() {
        // 100 ms at 10 dB: a click. 250 ms: a word.
        assertFalse(levels("1000:10 1100:0 2000:-2").heardSound)
        assertTrue(levels("1000:10 1250:0 2000:-2").heardSound)
        // two clicks add up
        assertTrue(levels("1000:10 1100:0 2000:9 2120:0").heardSound)
    }

    @Test
    fun measuredRoomNoiseIsNotSound() {
        // Up to 10 dB, but only 0.1 s in total at 8 dB or above.
        val levels = levels(NOISE)
        assertFalse(levels.heardSound)
        assertEquals(7535L, levels.onsetBefore(8269))
    }

    @Test
    fun measuredAnswersAreSound() {
        for (series in listOf(SPOKEN_OFFLINE, SPOKEN_OFFLINE_LATE, SPOKEN_ONLINE, SPOKEN_ONLINE_2)) {
            assertTrue(levels(series).heardSound)
        }
    }

    @Test
    fun measuredAnswers() {
        // anchor: first partial result (offline) or end of speech (online)
        assertEquals(1009L, levels(SPOKEN_OFFLINE).onsetBefore(1991))
        assertEquals(867L, levels(SPOKEN_ONLINE).onsetBefore(2361))   // recognizer said 1322
        assertEquals(1923L, levels(SPOKEN_ONLINE_2).onsetBefore(3581)) // recognizer said 2370
    }

    @Test
    fun measuredAnswerAfterEarlierNoise() {
        // Sound at 1.8 s that the recognizer did not turn into text, the answer at 3.9 s.
        assertEquals(3941L, levels(SPOKEN_OFFLINE_LATE).onsetBefore(4771))
    }
}
