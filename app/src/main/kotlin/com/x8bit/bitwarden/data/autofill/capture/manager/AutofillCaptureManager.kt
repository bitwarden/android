package com.x8bit.bitwarden.data.autofill.capture.manager

import android.app.assist.AssistStructure
import android.service.autofill.FillRequest
import com.x8bit.bitwarden.data.autofill.model.AutofillAppInfo
import com.x8bit.bitwarden.data.autofill.model.AutofillRequest
import kotlinx.coroutines.flow.StateFlow

/**
 * Records autofill requests so they can be replayed as test fixtures. Recording only happens in
 * builds where [isCaptureSupported] is true, and only while capturing is turned on.
 */
interface AutofillCaptureManager {

    /**
     * Whether this build can capture autofill requests at all.
     */
    val isCaptureSupported: Boolean

    /**
     * Whether capturing is currently turned on. Always false when [isCaptureSupported] is false.
     */
    val isCaptureEnabledStateFlow: StateFlow<Boolean>

    /**
     * Turns capturing on or off. Does nothing when [isCaptureSupported] is false. Turning it off
     * keeps any captures already saved.
     */
    fun setCaptureEnabled(isEnabled: Boolean)

    /**
     * Re-reads whether capturing is on and shows the "capture is on" notification again if it is.
     * Used when that notification is dismissed, so it stays visible while capturing.
     */
    fun refreshCaptureState()

    /**
     * Records the structure from [fillRequest] and the [autofillRequest] the parser produced for
     * it, if capturing is enabled. Never throws, and returns without waiting for the recording to
     * be written.
     */
    fun captureFillRequest(
        autofillAppInfo: AutofillAppInfo,
        fillRequest: FillRequest,
        autofillRequest: AutofillRequest,
    )

    /**
     * Records the [assistStructure] from a save request and the [autofillRequest] the parser
     * produced for it, if capturing is enabled. Never throws, and returns without waiting for the
     * recording to be written.
     */
    fun captureSaveRequest(
        autofillAppInfo: AutofillAppInfo,
        assistStructure: AssistStructure,
        autofillRequest: AutofillRequest,
    )
}
