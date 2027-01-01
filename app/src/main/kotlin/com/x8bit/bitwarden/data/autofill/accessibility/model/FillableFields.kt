package com.x8bit.bitwarden.data.autofill.accessibility.model

import android.view.accessibility.AccessibilityNodeInfo

/**
 * Represents the fillable fields for accessibility based autofill.
 *
 * @property usernameField The field to fill with the username.
 * @property passwordFields The fields to fill with the password.
 * @property unfillableReason The reason that there are no fields to fill, if it is known.
 */
data class FillableFields(
    val usernameField: AccessibilityNodeInfo?,
    val passwordFields: List<AccessibilityNodeInfo>,
    val unfillableReason: UnfillableReason? = null,
) {
    val hasFields: Boolean = usernameField != null || passwordFields.isNotEmpty()

    /**
     * The reasons that the fields on the screen cannot be filled.
     */
    enum class UnfillableReason {
        /**
         * The user must focus the field to fill first.
         */
        FOCUS_REQUIRED,

        /**
         * The focused field is in a document that is embedded in another document.
         */
        EMBEDDED_DOCUMENT,
    }
}
