package com.x8bit.bitwarden.e2e

import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import com.bitwarden.ui.platform.resource.BitwardenString
import com.x8bit.bitwarden.e2e.seeder.LoginItem
import com.x8bit.bitwarden.e2e.seeder.SeededAccount
import com.x8bit.bitwarden.e2e.seeder.addLoginItem
import com.x8bit.bitwarden.e2e.seeder.createFreeUser
import com.x8bit.bitwarden.e2e.util.appString
import com.x8bit.bitwarden.ui.platform.util.ScreenTags
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.util.regex.Pattern

private const val HARNESS_PACKAGE = "com.bitwarden.testharness.dev"
private const val HARNESS_ACTIVITY = "$HARNESS_PACKAGE/com.bitwarden.testharness.MainActivity"
private const val PROVIDER_SERVICE = "com.x8bit.bitwarden.Autofill.CredentialProviderService"
private val PROVIDER_SETTINGS = listOf("credential_service", "credential_service_primary")
private const val AUTOFILL_SETTING = "autofill_service"

// The system credential picker: GMS on Play images, the platform app elsewhere.
private val PICKER_PACKAGES =
    Pattern.compile("com\\.google\\.android\\.gms|com\\.android\\.credentialmanager")
private const val PASSKEY_USERNAME = "passkey-user"
private const val PASSKEY_RP_ID = "passkeys.example.com"
private const val PASSKEY_ORIGIN = "https://$PASSKEY_RP_ID"
private const val LOGIN_TIMEOUT_MS = 60_000L
private const val TIMEOUT_MS = 30_000L
private const val POLL_MS = 250L
private const val TAG = "CredentialManagerTest"
private const val LOG_CHUNK = 3_000

/**
 * QA-2937 spike: cross-app Credential Manager flows. The `:testharness` app asks for a password or
 * passkey, the system picker offers Bitwarden, and the harness shows what it received.
 *
 * Unlike [BaseE2eTest], this drives Bitwarden through UiAutomator too: a Compose test rule in
 * Bitwarden's process stops the app's other activities (here, the provider's MainActivity) from
 * drawing, so the credential flow never renders.
 */
@RunWith(AndroidJUnit4::class)
class CredentialManagerTest : SeededE2eTest() {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val device = UiDevice.getInstance(instrumentation)
    private val appPackage = instrumentation.targetContext.packageName

    /**
     * Secure settings this test changed, with their original values ("" when they were unset).
     */
    private val originalSettings = mutableMapOf<String, String>()

    /**
     * Puts back every secure setting the test changed, so the device's credential provider and
     * autofill service don't stay changed for later tests or on a developer's own device.
     */
    @After
    fun restoreSecureSettings() {
        originalSettings.forEach { (key, value) -> setSecureSetting(key, value) }
    }

    /**
     * A native app (the harness) gets a saved password from Bitwarden. No Testmo case yet.
     */
    @Test
    fun getPasswordFromHarness() {
        val account = seeder.createFreeUser()
        val item = LoginItem(
            name = "Harness-Login",
            username = "harness-user",
            password = "Harness-Password-1",
            uri = "androidapp://$HARNESS_PACKAGE",
        )
        seeder.addLoginItem(account, item)
        setBitwardenAsCredentialProvider()
        logIn(account)

        start(HARNESS_ACTIVITY, forceStop = true)
        tap(By.res("CredentialManagerCategory"))
        tap(By.res("GetPasswordRow"))
        tap(By.res("GetPaswordExecuteButton"))

        // The system picker preselects the only entry; Continue confirms it.
        waitFor(By.pkg(PICKER_PACKAGES).text(item.username))
        tap(By.pkg(PICKER_PACKAGES).text("Continue"))

        val resultText = waitFor(By.textContains(item.password)).text
        check("Username: ${item.username}" in resultText) {
            "Harness result doesn't show the seeded username:\n$resultText"
        }
    }

    /**
     * Testmo 6680682: a native app (the harness) creates a passkey that Bitwarden saves.
     */
    @Test
    fun test_6680682_createPasskey() {
        val account = seeder.createFreeUser()
        setBitwardenAsCredentialProvider()
        logIn(account)

        val resultText = createPasskeyInHarness(account)
        check("\"attestationObject\"" in resultText) {
            "Harness result has no registration response:\n$resultText"
        }
    }

    /**
     * Testmo 6680683: a native app (the harness) signs in with a passkey saved in Bitwarden.
     */
    @Test
    fun test_6680683_usePasskey() {
        val account = seeder.createFreeUser()
        setBitwardenAsCredentialProvider()
        logIn(account)
        createPasskeyInHarness(account)

        // Restarted rather than navigated back, so the create screen's state can't interfere.
        start(HARNESS_ACTIVITY, forceStop = true)
        tap(By.res("CredentialManagerCategory"))
        tap(By.res("GetPasskeyRow"))
        enterText(tag = "PasskeyRelyingPartyIdField", value = PASSKEY_RP_ID)
        enterText(tag = "PasskeyOriginField", value = PASSKEY_ORIGIN)
        tap(By.res("GetPasskeyExecuteButton"))

        waitFor(By.pkg(PICKER_PACKAGES).text(PASSKEY_USERNAME))
        tap(By.pkg(PICKER_PACKAGES).text("Continue"))
        verifyMasterPassword(account)

        val resultText = waitFor(
            By.textContains("SUCCESS: Passkey authenticated successfully"),
        ).text
        check("\"authenticatorData\"" in resultText && "\"signature\"" in resultText) {
            "Harness result has no assertion:\n$resultText"
        }
    }

    /**
     * Creates a passkey from the harness and returns the harness result text. The harness sets an
     * origin, so Bitwarden treats it as a privileged app and asks to trust it; user verification
     * is the master password (the emulator has no screen lock).
     */
    private fun createPasskeyInHarness(account: SeededAccount): String {
        start(HARNESS_ACTIVITY, forceStop = true)
        tap(By.res("CredentialManagerCategory"))
        tap(By.res("CreatePasskeyRow"))
        enterText(tag = "PasskeyUsernameField", value = PASSKEY_USERNAME)
        enterText(tag = "PasskeyRelyingPartyIdField", value = PASSKEY_RP_ID)
        enterText(tag = "PasskeyOriginField", value = PASSKEY_ORIGIN)
        tap(By.res("PasskeyExecuteButton"))

        waitFor(By.pkg(PICKER_PACKAGES).text(PASSKEY_USERNAME))
        tap(By.pkg(PICKER_PACKAGES).text("Continue"))
        // Dialog buttons carry their label on a child node.
        tap(By.res("AcceptAlertButton").hasDescendant(By.desc(appString(BitwardenString.trust))))
        tap(By.desc(appString(BitwardenString.save_passkey_as_new_login)))
        // The editor opens with a one-time "Bitwarden Autofill Service" tip on a fresh install.
        tap(By.res("AcceptAlertButton").hasDescendant(By.desc(appString(BitwardenString.okay))))
        tap(By.res("SaveButton"))
        verifyMasterPassword(account)

        return waitFor(By.textContains("SUCCESS: Passkey created successfully")).text
    }

    private fun verifyMasterPassword(account: SeededAccount) {
        enterText(tag = "AlertInputField", value = account.password, isPassword = true)
        tap(By.res("AcceptAlertButton"))
    }

    /**
     * Makes Bitwarden the credential provider and turns off any autofill service, so a Bitwarden
     * autofill setup can't add its post-login browser-autofill prompt. Both are restored after.
     */
    private fun setBitwardenAsCredentialProvider() {
        val component = "$appPackage/$PROVIDER_SERVICE"
        PROVIDER_SETTINGS.forEach { changeSecureSetting(it, component) }
        changeSecureSetting(AUTOFILL_SETTING, "")
    }

    private fun changeSecureSetting(key: String, value: String) {
        originalSettings.getOrPut(key) {
            shell("settings get secure $key").trim().takeUnless { it == "null" }.orEmpty()
        }
        setSecureSetting(key, value)
    }

    /**
     * Sets [key] to [value], or deletes it when [value] is empty, and checks the result.
     */
    private fun setSecureSetting(key: String, value: String) {
        if (value.isEmpty()) {
            shell("settings delete secure $key")
        } else {
            shell("settings put secure $key $value")
        }
        val actual = shell("settings get secure $key").trim().takeUnless { it == "null" }.orEmpty()
        check(actual == value) { "Secure setting $key is '$actual', expected '$value'" }
    }

    private fun logIn(account: SeededAccount) {
        // Not force-stopped: Bitwarden's process is this test's process.
        start("$appPackage/com.x8bit.bitwarden.MainActivity", forceStop = false)
        tap(By.desc(appString(BitwardenString.i_understand)))
        tap(By.res("ChooseLoginButton"))
        tap(By.res("RegionSelectorDropdown"))
        tap(By.text(appString(BitwardenString.self_hosted)))
        enterText(tag = "ServerUrlEntry", value = config.serverUrl)
        tap(By.res("SaveButton"))
        // Saving shows an "environment saved" snackbar that can cover Continue; a tap there would
        // hit it, so wait for it to come and go.
        val saved = By.text(appString(BitwardenString.environment_saved))
        waitFor(saved)
        check(device.wait(Until.gone(saved), TIMEOUT_MS)) { "The environment snackbar stayed up" }
        enterText(tag = "EmailAddressEntry", value = account.email)
        tap(By.res("ContinueButton"))
        enterText(tag = "MasterPasswordEntry", value = account.password, isPassword = true)
        tap(By.res("LogInWithMasterPasswordButton"))
        waitForAny(By.res(ScreenTags.VAULT), timeoutMs = LOGIN_TIMEOUT_MS)
    }

    /**
     * Types [value] into the field tagged [tag] and waits until the field holds it. Some tags sit
     * on a wrapper around the EditText. Password fields read back masked, so only their length is
     * checked.
     */
    private fun enterText(tag: String, value: String, isPassword: Boolean = false) {
        val node = waitFor(By.res(tag))
        val field = node.findObject(By.clazz("android.widget.EditText")) ?: node
        field.text = value
        if (isPassword) {
            val typed = device.wait({ field.text?.length == value.length }, TIMEOUT_MS)
            check(typed == true) {
                "Field $tag holds ${field.text?.length} of ${value.length} characters"
            }
        } else {
            waitForAny(By.res(tag).text(value), By.res(tag).hasDescendant(By.text(value)))
        }
    }

    private fun start(component: String, forceStop: Boolean) {
        // The shell isn't subject to package visibility, so the test APK needs no <queries> entry.
        val stop = if (forceStop) "-S " else ""
        // Bitwarden's MainActivity enforces its intent filter: explicit starts need MAIN/LAUNCHER.
        val output = shell(
            "am start -W $stop-a android.intent.action.MAIN -c android.intent.category.LAUNCHER " +
                "-n $component",
        )
        check("Status: ok" in output) { "Couldn't start $component:\n$output" }
    }

    private fun waitFor(selector: BySelector): UiObject2 = waitForAny(selector)

    /**
     * Waits for [selector] and clicks it. A recomposition between the lookup and the click can
     * drop the node, so a stale node is looked up again until the timeout.
     */
    private fun tap(selector: BySelector) {
        val deadline = SystemClock.uptimeMillis() + TIMEOUT_MS
        while (true) {
            try {
                waitFor(selector).click()
                return
            } catch (e: StaleObjectException) {
                if (SystemClock.uptimeMillis() > deadline) throw e
            }
        }
    }

    /**
     * Returns the first node matching any of [selectors], waiting up to [timeoutMs].
     */
    private fun waitForAny(vararg selectors: BySelector, timeoutMs: Long = TIMEOUT_MS): UiObject2 {
        val deadline = SystemClock.uptimeMillis() + timeoutMs
        while (SystemClock.uptimeMillis() < deadline) {
            selectors.firstNotNullOfOrNull { device.findObject(it) }?.let { return it }
            SystemClock.sleep(POLL_MS)
        }
        val dump = ByteArrayOutputStream().also { device.dumpWindowHierarchy(it) }.toString()
        // Logcat truncates long entries, so the hierarchy is logged in chunks.
        Log.e(TAG, "Not found: ${selectors.toList()}")
        dump.chunked(LOG_CHUNK).forEach { Log.e(TAG, it) }
        error("Timed out waiting for ${selectors.toList()}")
    }

    private fun shell(command: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(
            instrumentation.uiAutomation.executeShellCommand(command),
        ).use { it.readBytes().decodeToString() }
}
