package com.x8bit.bitwarden.e2e.flows

import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.bitwarden.ui.platform.resource.BitwardenString
import com.x8bit.bitwarden.e2e.seeder.SeededAccount
import com.x8bit.bitwarden.e2e.util.UI_TIMEOUT_MS
import com.x8bit.bitwarden.e2e.util.appString
import com.x8bit.bitwarden.e2e.util.enterText
import com.x8bit.bitwarden.e2e.util.startActivity
import com.x8bit.bitwarden.e2e.util.tap
import com.x8bit.bitwarden.e2e.util.waitFor
import com.x8bit.bitwarden.e2e.util.waitForAny
import com.x8bit.bitwarden.ui.platform.util.ScreenTags

private const val LOGIN_TIMEOUT_MS = 60_000L

/**
 * Launches Bitwarden from a fresh install and logs in as [account] on [serverUrl] with
 * UiAutomator, for cross-app tests that can't use the Compose rule. Ends on the vault, or on the
 * browser autofill dialog over it.
 */
fun UiDevice.logInWithMasterPassword(serverUrl: String, account: SeededAccount) {
    val appPackage = InstrumentationRegistry.getInstrumentation().targetContext.packageName
    startActivity("$appPackage/com.x8bit.bitwarden.MainActivity", forceStop = false)
    tap(By.desc(appString(BitwardenString.i_understand)))
    tap(By.res(Tags.CHOOSE_LOGIN_BUTTON))
    tap(By.res(Tags.REGION_SELECTOR))
    tap(By.text(appString(BitwardenString.self_hosted)))
    enterText(tag = Tags.SERVER_URL_FIELD, value = serverUrl)
    tap(By.res(Tags.SAVE_BUTTON))
    // The "environment saved" snackbar can cover Continue.
    val saved = By.text(appString(BitwardenString.environment_saved))
    waitFor(saved)
    check(wait(Until.gone(saved), UI_TIMEOUT_MS)) { "The environment snackbar stayed up" }
    enterText(tag = Tags.EMAIL_FIELD, value = account.email)
    tap(By.res(Tags.CONTINUE_BUTTON))
    enterText(tag = Tags.MASTER_PASSWORD_FIELD, value = account.password, isPassword = true)
    tap(By.res(Tags.LOG_IN_BUTTON))
    // With Bitwarden as the autofill service, the vault can open behind the browser autofill
    // dialog, which hides it from UiAutomator. Callers that enable autofill dismiss the dialog.
    waitForAny(
        By.res(ScreenTags.VAULT),
        By.res(Tags.ALERT_POPUP).hasDescendant(
            By.text(appString(BitwardenString.enable_browser_autofill_to_keep_filling_passwords)),
        ),
        timeoutMs = LOGIN_TIMEOUT_MS,
    )
}

private object Tags {
    const val CHOOSE_LOGIN_BUTTON = "ChooseLoginButton"
    const val REGION_SELECTOR = "RegionSelectorDropdown"
    const val SERVER_URL_FIELD = "ServerUrlEntry"
    const val SAVE_BUTTON = "SaveButton"
    const val EMAIL_FIELD = "EmailAddressEntry"
    const val CONTINUE_BUTTON = "ContinueButton"
    const val MASTER_PASSWORD_FIELD = "MasterPasswordEntry"
    const val LOG_IN_BUTTON = "LogInWithMasterPasswordButton"
    const val ALERT_POPUP = "AlertPopup"
}
