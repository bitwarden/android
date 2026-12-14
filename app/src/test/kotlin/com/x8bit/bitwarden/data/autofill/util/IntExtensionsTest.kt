package com.x8bit.bitwarden.data.autofill.util

import android.text.InputType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class IntExtensionsTest {
    @Test
    fun `isPasswordInputType returns false when is multiline`() {
        // Setup
        val int = InputType.TYPE_TEXT_VARIATION_PASSWORD or InputType.TYPE_TEXT_FLAG_MULTI_LINE

        // Test
        val actual = int.isPasswordInputType

        // Verify
        assertFalse(actual)
    }

    @Test
    fun `isPasswordInputType returns false when not multiline and not password`() {
        // Setup
        val int = InputType.TYPE_CLASS_PHONE

        // Test
        val actual = int.isPasswordInputType

        // Verify
        assertFalse(actual)
    }

    @Test
    fun `isPasswordInputType returns true when not multiline and TYPE_TEXT_VARIATION_PASSWORD`() {
        // Setup
        val int = InputType.TYPE_TEXT_VARIATION_PASSWORD

        // Test
        val actual = int.isPasswordInputType

        // Verify
        assertTrue(actual)
    }

    @Suppress("MaxLineLength")
    @Test
    fun `isPasswordInputType returns true when not multiline and TYPE_TEXT_VARIATION_VISIBLE_PASSWORD`() {
        // Setup
        val int = InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD

        // Test
        val actual = int.isPasswordInputType

        // Verify
        assertTrue(actual)
    }

    @Suppress("MaxLineLength")
    @Test
    fun `isPasswordInputType returns true when not multiline and TYPE_TEXT_VARIATION_WEB_PASSWORD`() {
        // Setup
        val int = InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD

        // Test
        val actual = int.isPasswordInputType

        // Verify
        assertTrue(actual)
    }

    @Test
    fun `isTextClassPasswordInputType returns true for a text class password variation`() {
        // Setup
        val int = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD

        // Test
        val actual = int.isTextClassPasswordInputType

        // Verify
        assertTrue(actual)
    }

    @Test
    fun `isTextClassPasswordInputType returns false when is multiline`() {
        // Setup
        val int = InputType.TYPE_CLASS_TEXT or
            InputType.TYPE_TEXT_VARIATION_PASSWORD or
            InputType.TYPE_TEXT_FLAG_MULTI_LINE

        // Test
        val actual = int.isTextClassPasswordInputType

        // Verify
        assertFalse(actual)
    }

    @Test
    fun `isPasswordInputType still returns true for the password variation without a text class`() {
        // Setup: the original check, which is used while the autofill improvements are off
        val int = InputType.TYPE_TEXT_VARIATION_PASSWORD

        // Test
        val actual = int.isPasswordInputType

        // Verify
        assertTrue(actual)
    }

    @Test
    fun `isTextClassPasswordInputType returns true when password variation has other flags set`() {
        // Setup: TYPE_CLASS_TEXT | TYPE_TEXT_FLAG_NO_SUGGESTIONS | TYPE_TEXT_VARIATION_PASSWORD
        val int = InputType.TYPE_CLASS_TEXT or
            InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or
            InputType.TYPE_TEXT_VARIATION_PASSWORD

        // Test
        val actual = int.isTextClassPasswordInputType

        // Verify
        assertTrue(actual)
    }

    @Test
    fun `isTextClassPasswordInputType returns false when plain TYPE_CLASS_TEXT`() {
        // Setup: the text class on its own has no variation, so it must not be a password
        val int = InputType.TYPE_CLASS_TEXT

        // Test
        val actual = int.isTextClassPasswordInputType

        // Verify
        assertFalse(actual)
    }

    @Test
    fun `isTextClassPasswordInputType returns false for the password variation with no class`() {
        // Setup: some apps report only the variation bits on a user ID field (Truist reports
        // `inputType=128`). Without TYPE_CLASS_TEXT it is not a password.
        val int = InputType.TYPE_TEXT_VARIATION_PASSWORD

        // Test
        val actual = int.isTextClassPasswordInputType

        // Verify
        assertFalse(actual)
    }

    @Test
    fun `isTextClassPasswordInputType returns false for NO_SUGGESTIONS with no class`() {
        // Setup: the common snippet for turning off suggestions on a username field. Mazda
        // Financial Services reports this as `inputType=524432`.
        val int = InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or
            InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD

        // Test
        val actual = int.isTextClassPasswordInputType

        // Verify
        assertEquals(524432, int)
        assertFalse(actual)
    }

    @Test
    fun `isTextClassPasswordInputType returns true for text class NO_SUGGESTIONS PASSWORD`() {
        // Setup: the password field in Truist and Mazda Financial Services (`inputType=524417`)
        val int = 524417

        // Test
        val actual = int.isTextClassPasswordInputType

        // Verify
        assertTrue(actual)
    }

    @Test
    fun `isUsernameInputType returns false when not TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS`() {
        // Setup
        val int = InputType.TYPE_CLASS_PHONE

        // Test
        val actual = int.isUsernameInputType

        // Verify
        assertFalse(actual)
    }

    @Test
    fun `isUsernameInputType returns true when TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS`() {
        // Setup
        val int = InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS

        // Test
        val actual = int.isUsernameInputType

        // Verify
        assertTrue(actual)
    }
}
