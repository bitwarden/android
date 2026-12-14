package com.bitwarden.core.data.manager.haptic

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.accessibility.AccessibilityManager
import androidx.core.content.getSystemService
import com.bitwarden.annotation.OmitFromCoverage
import com.bitwarden.core.util.isBuildVersionAtLeast

/**
 * The default implementation of the [HapticManager].
 */
@OmitFromCoverage
internal class HapticManagerImpl(
    private val context: Context,
) : HapticManager {
    override fun triggerHaptic(effectId: Int) {
        if (!isAccessibilityHapticsEnabled) {
            vibrator?.vibrate(VibrationEffect.createPredefined(effectId))
        }
    }

    private val isAccessibilityHapticsEnabled: Boolean
        get() {
            val am = context.getSystemService<AccessibilityManager>()
            return am?.isEnabled == true && am.isTouchExplorationEnabled
        }

    private val vibrator: Vibrator?
        get() {
            val defaultVibrator = if (isBuildVersionAtLeast(version = Build.VERSION_CODES.S)) {
                context.getSystemService<VibratorManager>()?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService<Vibrator>()
            }
            return defaultVibrator?.takeIf { it.hasVibrator() }
        }
}
