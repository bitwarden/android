package com.x8bit.bitwarden.e2e.util

import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Condition
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import java.io.ByteArrayOutputStream

/**
 * Default time UiAutomator helpers wait for a node.
 */
const val UI_TIMEOUT_MS: Long = 30_000L

private const val TAG = "UiAutomatorExtensions"
private const val LOG_CHUNK = 3_000

/**
 * Returns the first node matching any of [selectors], waiting up to [timeoutMs]. On timeout, logs
 * the window hierarchy and fails.
 */
fun UiDevice.waitForAny(vararg selectors: BySelector, timeoutMs: Long = UI_TIMEOUT_MS): UiObject2 =
    wait(
        Condition<UiDevice, UiObject2?> { device ->
            selectors.firstNotNullOfOrNull { device.findObject(it) }
        },
        timeoutMs,
    ) ?: failWithHierarchy(selectors.toList())

/**
 * Returns the node matching [selector], waiting up to [UI_TIMEOUT_MS].
 */
fun UiDevice.waitFor(selector: BySelector): UiObject2 = waitForAny(selector)

/**
 * Waits for [selector] and clicks it.
 */
fun UiDevice.tap(selector: BySelector) {
    val deadline = SystemClock.uptimeMillis() + UI_TIMEOUT_MS
    while (true) {
        try {
            waitFor(selector).click()
            return
        } catch (e: StaleObjectException) {
            // A recomposition between lookup and click can make the node stale.
            if (SystemClock.uptimeMillis() > deadline) throw e
        }
    }
}

/**
 * Types [value] into the field tagged [tag] and waits until the field holds it. Password fields
 * read back masked, so only their length is checked.
 */
fun UiDevice.enterText(tag: String, value: String, isPassword: Boolean = false) {
    val node = waitFor(By.res(tag))
    val field = node.findObject(By.clazz("android.widget.EditText")) ?: node
    field.text = value
    if (isPassword) {
        waitForMaskedLength(description = tag, length = value.length) {
            findObject(By.res(tag))?.let { node ->
                node.findObject(By.clazz("android.widget.EditText")) ?: node
            }
        }
    } else {
        waitForAny(By.res(tag).text(value), By.res(tag).hasDescendant(By.text(value)))
    }
}

/**
 * Waits until the masked field returned by [find] holds [length] characters. Masked fields only
 * read back their length. [find] runs on each check, so a recomposed node is looked up again.
 */
fun UiDevice.waitForMaskedLength(description: String, length: Int, find: () -> UiObject2?) {
    var lastLength: Int? = null
    val matched = wait(
        Condition<UiDevice, Boolean> {
            try {
                lastLength = find()?.text?.length
                lastLength == length
            } catch (_: StaleObjectException) {
                false
            }
        },
        UI_TIMEOUT_MS,
    )
    check(matched == true) { "Field $description holds $lastLength of $length characters" }
}

/**
 * Runs [command] in the device shell and returns its output.
 */
fun shell(command: String): String =
    ParcelFileDescriptor
        .AutoCloseInputStream(
            InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command),
        )
        .use { it.readBytes().decodeToString() }

/**
 * Starts [component]'s launcher activity, force-stopping its app first when [forceStop] is true.
 * Never force-stop the app under test: its process is the test's process.
 */
fun startActivity(component: String, forceStop: Boolean) {
    val stop = if (forceStop) "-S " else ""
    // Via the shell to avoid package visibility; MainActivity enforces its intent filter.
    val output = shell(
        "am start -W $stop-a android.intent.action.MAIN -c android.intent.category.LAUNCHER " +
            "-n $component",
    )
    check("Status: ok" in output) { "Couldn't start $component:\n$output" }
}

private fun UiDevice.failWithHierarchy(selectors: List<BySelector>): Nothing {
    val dump = ByteArrayOutputStream().also { dumpWindowHierarchy(it) }.toString()
    // Logcat truncates long entries.
    Log.e(TAG, "Not found: $selectors")
    dump.chunked(LOG_CHUNK).forEach { Log.e(TAG, it) }
    error("Timed out waiting for $selectors")
}
