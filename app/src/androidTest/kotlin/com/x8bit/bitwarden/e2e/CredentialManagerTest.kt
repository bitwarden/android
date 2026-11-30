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
 * Cross-app Credential Manager tests: `:testharness` requests credentials and Bitwarden provides
 * them. Driven with UiAutomator because a Compose test rule stops Bitwarden's other activities
 * from drawing.
 */
@RunWith(AndroidJUnit4::class)
class CredentialManagerTest : SeededE2eTest() {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val device = UiDevice.getInstance(instrumentation)
    private val appPackage = instrumentation.targetContext.packageName

    private val originalSettings = mutableMapOf<String, String>()

    /**
     * Restores the secure settings this test changed.
     */
    @After
    fun restoreSecureSettings() {
        originalSettings.forEach { (key, value) -> setSecureSetting(key, value) }
    }

    /**
     * The harness gets a saved password from Bitwarden. No Testmo case yet.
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

        // The picker preselects the only entry.
        waitFor(By.pkg(PICKER_PACKAGES).text(item.username))
        tap(By.pkg(PICKER_PACKAGES).text("Continue"))

        val resultText = waitFor(By.textContains(item.password)).text
        check("Username: ${item.username}" in resultText) {
            "Harness result doesn't show the seeded username:\n$resultText"
        }
    }

    /**
     * Testmo 6680682: the harness creates a passkey that Bitwarden saves.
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
     * Testmo 6680683: the harness signs in with a passkey saved in Bitwarden.
     */
    @Test
    fun test_6680683_usePasskey() {
        val account = seeder.createFreeUser()
        setBitwardenAsCredentialProvider()
        logIn(account)
        createPasskeyInHarness(account)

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
        // The harness sets an origin, so Bitwarden asks to trust it. Labels are on a child node.
        tap(By.res("AcceptAlertButton").hasDescendant(By.desc(appString(BitwardenString.trust))))
        tap(By.desc(appString(BitwardenString.save_passkey_as_new_login)))
        // One-time autofill tip on a fresh install.
        tap(By.res("AcceptAlertButton").hasDescendant(By.desc(appString(BitwardenString.okay))))
        tap(By.res("SaveButton"))
        verifyMasterPassword(account)

        return waitFor(By.textContains("SUCCESS: Passkey created successfully")).text
    }

    private fun verifyMasterPassword(account: SeededAccount) {
        enterText(tag = "AlertInputField", value = account.password, isPassword = true)
        tap(By.res("AcceptAlertButton"))
    }

    private fun setBitwardenAsCredentialProvider() {
        val component = "$appPackage/$PROVIDER_SERVICE"
        PROVIDER_SETTINGS.forEach { changeSecureSetting(it, component) }
        // Bitwarden as autofill service adds a post-login prompt.
        changeSecureSetting(AUTOFILL_SETTING, "")
    }

    private fun changeSecureSetting(key: String, value: String) {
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

    private fun logIn(account: SeededAccount) {
        // Never force-stopped: Bitwarden's process is the test's process.
        start("$appPackage/com.x8bit.bitwarden.MainActivity", forceStop = false)
        tap(By.desc(appString(BitwardenString.i_understand)))
        tap(By.res("ChooseLoginButton"))
        tap(By.res("RegionSelectorDropdown"))
        tap(By.text(appString(BitwardenString.self_hosted)))
        enterText(tag = "ServerUrlEntry", value = config.serverUrl)
        tap(By.res("SaveButton"))
        // The "environment saved" snackbar can cover Continue.
        val saved = By.text(appString(BitwardenString.environment_saved))
        waitFor(saved)
        check(device.wait(Until.gone(saved), TIMEOUT_MS)) { "The environment snackbar stayed up" }
        enterText(tag = "EmailAddressEntry", value = account.email)
        tap(By.res("ContinueButton"))
        enterText(tag = "MasterPasswordEntry", value = account.password, isPassword = true)
        tap(By.res("LogInWithMasterPasswordButton"))
        waitForAny(By.res(ScreenTags.VAULT), timeoutMs = LOGIN_TIMEOUT_MS)
    }

    private fun enterText(tag: String, value: String, isPassword: Boolean = false) {
        val node = waitFor(By.res(tag))
        val field = node.findObject(By.clazz("android.widget.EditText")) ?: node
        field.text = value
        if (isPassword) {
            // Password fields read back masked.
            val typed = device.wait({ field.text?.length == value.length }, TIMEOUT_MS)
            check(typed == true) {
                "Field $tag holds ${field.text?.length} of ${value.length} characters"
            }
        } else {
            waitForAny(By.res(tag).text(value), By.res(tag).hasDescendant(By.text(value)))
        }
    }

    private fun start(component: String, forceStop: Boolean) {
        val stop = if (forceStop) "-S " else ""
        // Via the shell to avoid package visibility; MainActivity enforces its intent filter.
        val output = shell(
            "am start -W $stop-a android.intent.action.MAIN -c android.intent.category.LAUNCHER " +
                "-n $component",
        )
        check("Status: ok" in output) { "Couldn't start $component:\n$output" }
    }

    private fun waitFor(selector: BySelector): UiObject2 = waitForAny(selector)

    // A recomposition between lookup and click can make the node stale.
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

    private fun waitForAny(vararg selectors: BySelector, timeoutMs: Long = TIMEOUT_MS): UiObject2 {
        val deadline = SystemClock.uptimeMillis() + timeoutMs
        while (SystemClock.uptimeMillis() < deadline) {
            selectors.firstNotNullOfOrNull { device.findObject(it) }?.let { return it }
            SystemClock.sleep(POLL_MS)
        }
        val dump = ByteArrayOutputStream().also { device.dumpWindowHierarchy(it) }.toString()
        // Logcat truncates long entries.
        Log.e(TAG, "Not found: ${selectors.toList()}")
        dump.chunked(LOG_CHUNK).forEach { Log.e(TAG, it) }
        error("Timed out waiting for ${selectors.toList()}")
    }

    private fun shell(command: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(
            instrumentation.uiAutomation.executeShellCommand(command),
        ).use { it.readBytes().decodeToString() }
}
