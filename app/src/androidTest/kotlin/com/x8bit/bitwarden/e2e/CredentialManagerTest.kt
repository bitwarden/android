package com.x8bit.bitwarden.e2e

import androidx.annotation.StringRes
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiDevice
import com.bitwarden.ui.platform.resource.BitwardenString
import com.x8bit.bitwarden.e2e.flows.logInWithMasterPassword
import com.x8bit.bitwarden.e2e.seeder.LoginItem
import com.x8bit.bitwarden.e2e.seeder.SeededAccount
import com.x8bit.bitwarden.e2e.seeder.addLoginItem
import com.x8bit.bitwarden.e2e.seeder.createFreeUser
import com.x8bit.bitwarden.e2e.util.appString
import com.x8bit.bitwarden.e2e.util.enterText
import com.x8bit.bitwarden.e2e.util.shell
import com.x8bit.bitwarden.e2e.util.startActivity
import com.x8bit.bitwarden.e2e.util.tap
import com.x8bit.bitwarden.e2e.util.waitFor
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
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
        device.logInWithMasterPassword(serverUrl = config.serverUrl, account = account)

        startActivity(HARNESS_ACTIVITY, forceStop = true)
        device.tap(By.res(HarnessTags.CREDENTIAL_MANAGER_CATEGORY))
        device.tap(By.res(HarnessTags.GET_PASSWORD_ROW))
        device.tap(By.res(HarnessTags.GET_PASSWORD_EXECUTE_BUTTON))

        // The picker preselects the only entry.
        device.waitFor(By.pkg(PICKER_PACKAGES).text(item.username))
        device.tap(By.pkg(PICKER_PACKAGES).text("Continue"))

        val resultText = device.waitFor(By.textContains(item.password)).text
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
        device.logInWithMasterPassword(serverUrl = config.serverUrl, account = account)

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
        device.logInWithMasterPassword(serverUrl = config.serverUrl, account = account)
        createPasskeyInHarness(account)

        startActivity(HARNESS_ACTIVITY, forceStop = true)
        device.tap(By.res(HarnessTags.CREDENTIAL_MANAGER_CATEGORY))
        device.tap(By.res(HarnessTags.GET_PASSKEY_ROW))
        device.enterText(tag = HarnessTags.PASSKEY_RP_ID_FIELD, value = PASSKEY_RP_ID)
        device.enterText(tag = HarnessTags.PASSKEY_ORIGIN_FIELD, value = PASSKEY_ORIGIN)
        device.tap(By.res(HarnessTags.GET_PASSKEY_EXECUTE_BUTTON))

        device.waitFor(By.pkg(PICKER_PACKAGES).text(PASSKEY_USERNAME))
        device.tap(By.pkg(PICKER_PACKAGES).text("Continue"))
        verifyMasterPassword(account)

        val resultText = device.waitFor(
            By.textContains("SUCCESS: Passkey authenticated successfully"),
        ).text
        check("\"authenticatorData\"" in resultText && "\"signature\"" in resultText) {
            "Harness result has no assertion:\n$resultText"
        }
    }

    private fun createPasskeyInHarness(account: SeededAccount): String {
        startActivity(HARNESS_ACTIVITY, forceStop = true)
        device.tap(By.res(HarnessTags.CREDENTIAL_MANAGER_CATEGORY))
        device.tap(By.res(HarnessTags.CREATE_PASSKEY_ROW))
        device.enterText(tag = HarnessTags.PASSKEY_USERNAME_FIELD, value = PASSKEY_USERNAME)
        device.enterText(tag = HarnessTags.PASSKEY_RP_ID_FIELD, value = PASSKEY_RP_ID)
        device.enterText(tag = HarnessTags.PASSKEY_ORIGIN_FIELD, value = PASSKEY_ORIGIN)
        device.tap(By.res(HarnessTags.CREATE_PASSKEY_EXECUTE_BUTTON))

        device.waitFor(By.pkg(PICKER_PACKAGES).text(PASSKEY_USERNAME))
        device.tap(By.pkg(PICKER_PACKAGES).text("Continue"))
        // The harness sets an origin, so Bitwarden asks to trust it.
        device.tap(acceptButton(BitwardenString.trust))
        device.tap(By.desc(appString(BitwardenString.save_passkey_as_new_login)))
        // One-time autofill tip on a fresh install.
        device.tap(acceptButton(BitwardenString.okay))
        device.tap(By.res(AppTags.SAVE_BUTTON))
        verifyMasterPassword(account)

        return device.waitFor(By.textContains("SUCCESS: Passkey created successfully")).text
    }

    private fun verifyMasterPassword(account: SeededAccount) {
        device.enterText(
            tag = AppTags.ALERT_INPUT_FIELD,
            value = account.password,
            isPassword = true,
        )
        device.tap(By.res(AppTags.ACCEPT_ALERT_BUTTON))
    }

    // Dialog buttons carry their label on a child node.
    private fun acceptButton(@StringRes label: Int): BySelector =
        By.res(AppTags.ACCEPT_ALERT_BUTTON).hasDescendant(By.desc(appString(label)))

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
}

private object HarnessTags {
    const val CREDENTIAL_MANAGER_CATEGORY = "CredentialManagerCategory"
    const val GET_PASSWORD_ROW = "GetPasswordRow"

    // Matches the harness's own (misspelled) tag.
    const val GET_PASSWORD_EXECUTE_BUTTON = "GetPaswordExecuteButton"
    const val CREATE_PASSKEY_ROW = "CreatePasskeyRow"
    const val GET_PASSKEY_ROW = "GetPasskeyRow"
    const val PASSKEY_USERNAME_FIELD = "PasskeyUsernameField"
    const val PASSKEY_RP_ID_FIELD = "PasskeyRelyingPartyIdField"
    const val PASSKEY_ORIGIN_FIELD = "PasskeyOriginField"
    const val CREATE_PASSKEY_EXECUTE_BUTTON = "PasskeyExecuteButton"
    const val GET_PASSKEY_EXECUTE_BUTTON = "GetPasskeyExecuteButton"
}

private object AppTags {
    const val ACCEPT_ALERT_BUTTON = "AcceptAlertButton"
    const val SAVE_BUTTON = "SaveButton"
    const val ALERT_INPUT_FIELD = "AlertInputField"
}
