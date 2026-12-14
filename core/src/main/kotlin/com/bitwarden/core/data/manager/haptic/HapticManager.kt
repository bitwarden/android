package com.bitwarden.core.data.manager.haptic

import android.os.VibrationEffect

/**
 * Manager for triggering haptic feedback on the device.
 */
interface HapticManager {
    /**
     * Triggers the predefined haptic feedback represented by the given [effectId]. This is a
     * no-op if the device does not have a vibrator.
     *
     * @param effectId One of the predefined [VibrationEffect] IDs, such as
     * [VibrationEffect.EFFECT_CLICK].
     */
    fun triggerHaptic(effectId: Int = VibrationEffect.EFFECT_TICK)
}
