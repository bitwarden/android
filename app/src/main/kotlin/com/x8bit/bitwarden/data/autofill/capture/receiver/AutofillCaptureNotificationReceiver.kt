package com.x8bit.bitwarden.data.autofill.capture.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.bitwarden.annotation.OmitFromCoverage
import com.x8bit.bitwarden.data.autofill.capture.manager.AutofillCaptureManager
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Handles the "capture is on" notification: its "Turn off" button, and the notification being
 * dismissed while capturing is still on. Only registered in debug builds (see the debug
 * `AndroidManifest.xml`), the only builds that can capture.
 */
@OmitFromCoverage
@AndroidEntryPoint
class AutofillCaptureNotificationReceiver : BroadcastReceiver() {

    @Inject
    lateinit var autofillCaptureManager: AutofillCaptureManager

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_TURN_OFF -> autofillCaptureManager.setCaptureEnabled(isEnabled = false)
            ACTION_NOTIFICATION_DISMISSED -> autofillCaptureManager.refreshCaptureState()
        }
    }

    @Suppress("UndocumentedPublicClass")
    companion object {
        /**
         * Turns capturing off.
         */
        const val ACTION_TURN_OFF: String =
            "com.x8bit.bitwarden.autofill.capture.ACTION_TURN_OFF"

        /**
         * The notification was dismissed; it is shown again if capturing is still on.
         */
        const val ACTION_NOTIFICATION_DISMISSED: String =
            "com.x8bit.bitwarden.autofill.capture.ACTION_NOTIFICATION_DISMISSED"
    }
}
