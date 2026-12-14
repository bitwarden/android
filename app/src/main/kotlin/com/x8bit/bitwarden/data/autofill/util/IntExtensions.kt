package com.x8bit.bitwarden.data.autofill.util

import android.text.InputType

/**
 * Whether this [Int] is a password [InputType].
 */
val Int.isPasswordInputType: Boolean
    get() {
        // The legacy xamarin app mentions that multi-line input types are coming through with
        // TYPE_TEXT_VARIATION_PASSWORD flags. We have no other context to this.
        val isMultiline = this.hasFlag(InputType.TYPE_TEXT_VARIATION_PASSWORD) &&
            this.hasFlag(InputType.TYPE_TEXT_FLAG_MULTI_LINE)

        val isPasswordInputType = this.hasFlag(InputType.TYPE_TEXT_VARIATION_PASSWORD) ||
            this.hasFlag(InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD) ||
            this.hasFlag(InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD)

        return !isMultiline && isPasswordInputType
    }

/**
 * Whether this [Int] is a password [InputType] that also has the text class. This is the
 * [isPasswordInputType] check with one more requirement, and is used instead of it when the
 * autofill improvements are enabled.
 *
 * The text variations are only meaningful with TYPE_CLASS_TEXT. Android itself only masks input and
 * treats a field as a password when the class is text. Some apps set only the variation bits on a
 * user ID field to turn off suggestions (for example
 * `TYPE_TEXT_FLAG_NO_SUGGESTIONS | TYPE_TEXT_VARIATION_VISIBLE_PASSWORD`, which has no class), and
 * those fields are not passwords, otherwise the password would be filled into them.
 */
val Int.isTextClassPasswordInputType: Boolean
    get() = (this and InputType.TYPE_MASK_CLASS) == InputType.TYPE_CLASS_TEXT &&
        this.isPasswordInputType

/**
 * Whether this [Int] is a username [InputType].
 */
val Int.isUsernameInputType: Boolean
    get() = this.hasFlag(InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS)

/**
 * Whether this [Int] contains [flag].
 */
private fun Int.hasFlag(flag: Int): Boolean = (this and flag) == flag
