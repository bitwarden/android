package com.x8bit.bitwarden.e2e

import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import com.x8bit.bitwarden.e2e.util.shell
import org.junit.After

/**
 * Base class for cross-app end-to-end tests, which drive Bitwarden and other apps with UiAutomator
 * instead of the Compose rule, on top of the seeding and cleanup from [SeededE2eTest]. Device
 * settings changed through [changeSecureSetting] are restored after each test.
 */
abstract class UiAutomatorE2eTest : SeededE2eTest() {
    /**
     * Drives the device across apps.
     */
    protected val device: UiDevice =
        UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())

    /**
     * The package of the Bitwarden build under test.
     */
    protected val appPackage: String =
        InstrumentationRegistry.getInstrumentation().targetContext.packageName

    private val originalSettings = mutableMapOf<String, String>()

    /**
     * Restores the secure settings this test changed.
     */
    @After
    fun restoreSecureSettings() {
        originalSettings.forEach { (key, value) -> setSecureSetting(key, value) }
    }

    /**
     * Sets the secure setting [key] to [value], or deletes it when [value] is empty. The original
     * value is restored after the test.
     */
    protected fun changeSecureSetting(key: String, value: String) {
        originalSettings.getOrPut(key) {
            shell("settings get secure $key").trim().takeUnless { it == "null" }.orEmpty()
        }
        setSecureSetting(key, value)
    }

    private fun setSecureSetting(key: String, value: String) {
        if (value.isEmpty()) {
            shell("settings delete secure $key")
        } else {
            shell("settings put secure $key $value")
        }
        val actual = shell("settings get secure $key").trim().takeUnless { it == "null" }.orEmpty()
        check(actual == value) { "Secure setting $key is '$actual', expected '$value'" }
    }
}
