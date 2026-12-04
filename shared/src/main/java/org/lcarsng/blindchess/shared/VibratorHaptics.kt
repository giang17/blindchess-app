package org.lcarsng.blindchess.shared

import android.content.Context
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.VibratorManager
import org.lcarsng.blindchess.core.Haptics
import org.lcarsng.blindchess.core.Pulse

/**
 * Vibrates with the default vibrator of the device (phone or watch), so the player feels the
 * moments of the game without looking: a light tick when listening begins, a click for a right
 * answer, a double click for a wrong one, a long buzz when the game is over.
 *
 * The effects are the predefined ones of the system, tuned to each device's motor; where the
 * device lacks one, the system plays a simple fallback. A device without a vibrator stays still.
 */
class VibratorHaptics(context: Context) : Haptics {
    private val vibrator = context.getSystemService(VibratorManager::class.java).defaultVibrator

    // Media usage: the documented usage for games and interactive media that is not touch
    // feedback, so the setting "touch vibration" does not turn it off.
    private val attributes = VibrationAttributes.createForUsage(VibrationAttributes.USAGE_MEDIA)

    private val effects = mapOf(
        Pulse.LISTENING to VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK),
        Pulse.CORRECT to VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK),
        Pulse.WRONG to VibrationEffect.createPredefined(VibrationEffect.EFFECT_DOUBLE_CLICK),
        Pulse.FINISHED to VibrationEffect.createOneShot(FINISHED_MILLIS, VibrationEffect.DEFAULT_AMPLITUDE),
    )

    override fun pulse(pulse: Pulse) {
        if (!vibrator.hasVibrator()) return
        vibrator.vibrate(effects.getValue(pulse), attributes)
    }

    private companion object {
        const val FINISHED_MILLIS = 400L
    }
}
