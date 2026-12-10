package com.x8bit.bitwarden.e2e

import android.os.Build
import android.widget.EditText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiDevice
import com.bitwarden.ui.platform.resource.BitwardenString
import com.x8bit.bitwarden.e2e.flows.logInWithMasterPassword
import com.x8bit.bitwarden.e2e.seeder.LoginItem
import com.x8bit.bitwarden.e2e.seeder.addLoginItem
import com.x8bit.bitwarden.e2e.seeder.createFreeUser
import com.x8bit.bitwarden.e2e.util.appString
import com.x8bit.bitwarden.e2e.util.startActivity
import com.x8bit.bitwarden.e2e.util.tap
import com.x8bit.bitwarden.e2e.util.waitFor
import com.x8bit.bitwarden.e2e.util.waitForMaskedLength
import org.junit.Test
import org.junit.runner.RunWith

private const val AUTOFILL_SERVICE = "com.x8bit.bitwarden.Autofill.AutofillService"

/**
 * Cross-app Autofill Framework tests: Bitwarden fills the `:testharness` login forms. Suggestions
 * are switched to the popup style because the keyboard's inline chips aren't in the accessibility
 * tree.
 */
@RunWith(AndroidJUnit4::class)
class AutofillTest : UiAutomatorE2eTest() {
    private val item = LoginItem(
        name = "Harness-Autofill-Login",
        username = "autofill-user",
        password = "Autofill-Password-1",
        uri = "androidapp://$HARNESS_PACKAGE",
    )

    /**
     * Bitwarden fills the harness's Compose login form. No Testmo case yet.
     */
    @Test
    fun fillComposeLoginForm() {
        setUpBitwardenAutofill()
        openHarnessAutofillScreen()

        device.fillFromBitwarden(
            username = { By.res(AutofillHarnessTags.USERNAME_FIELD) },
            password = { By.res(AutofillHarnessTags.PASSWORD_FIELD) },
            item = item,
        )
    }

    /**
     * Bitwarden fills the harness's View-based login form. No Testmo case yet.
     */
    @Test
    fun fillViewLoginForm() {
        setUpBitwardenAutofill()
        openHarnessAutofillScreen()
        device.tap(By.res(AutofillHarnessTags.OPEN_VIEW_FORM_BUTTON))

        device.fillFromBitwarden(
            username = { viewField(hint = AutofillHarnessTags.VIEW_USERNAME_HINT) },
            password = { viewField(hint = AutofillHarnessTags.VIEW_PASSWORD_HINT) },
            item = item,
        )
    }

    private fun setUpBitwardenAutofill() {
        val account = seeder.createFreeUser()
        seeder.addLoginItem(account, item)
        // Set before Bitwarden opens: set while it's open, the app kept reporting autofill as off,
        // even after a trip to the background.
        changeSecureSetting(AUTOFILL_SETTING, "$appPackage/$AUTOFILL_SERVICE")
        device.logInWithMasterPassword(serverUrl = config.serverUrl, account = account)

        // Inline suggestions need API 30. Below that the selector is hidden and popup is the only
        // style.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        device.tap(By.res(AutofillAppTags.SETTINGS_TAB))
        device.tap(By.res(AutofillAppTags.AUTOFILL_SETTINGS_BUTTON))
        device.tap(By.res(AutofillAppTags.AUTOFILL_STYLE_SELECTOR))
        device.tap(By.text(appString(BitwardenString.autofill_suggestions_popup)))
        device.waitFor(
            By.res(AutofillAppTags.AUTOFILL_STYLE_SELECTOR).hasDescendant(
                By.descStartsWith(appString(BitwardenString.autofill_suggestions_popup)),
            ),
        )
    }

    private fun openHarnessAutofillScreen() {
        startActivity(HARNESS_ACTIVITY, forceStop = true)
        device.tap(By.res(AutofillHarnessTags.AUTOFILL_CATEGORY))
    }
}

/**
 * Focuses the [username] field, picks [item] from Bitwarden's popup, and checks both fields were
 * filled. Password fields read back masked, so only their length is checked; the seeded username
 * and password differ in length, so a swapped fill still fails. The selectors are factories
 * because refining a [BySelector] mutates it.
 */
private fun UiDevice.fillFromBitwarden(
    username: () -> BySelector,
    password: () -> BySelector,
    item: LoginItem,
) {
    // Wait for the form, then confirm neither field already holds the seeded values.
    val usernameField = waitFor(username())
    val passwordField = waitFor(password())
    check(usernameField.text != item.username) {
        "The username field already holds the seeded username before autofill"
    }
    check(passwordField.text?.length != item.password.length) {
        "The password field already holds ${item.password.length} characters before autofill"
    }
    tap(username())
    tap(By.text(item.name))

    waitFor(username().text(item.username))
    waitForMaskedLength(description = "password", length = item.password.length) {
        findObject(password())
    }
}

// The harness's test tags sit on the AndroidView wrappers and don't reach these EditTexts' nodes,
// so they're found by hint.
private fun viewField(hint: String): BySelector = By.clazz(EditText::class.java).hint(hint)

private object AutofillHarnessTags {
    const val AUTOFILL_CATEGORY = "AutofillCategory"
    const val USERNAME_FIELD = "AutofillUsernameField"
    const val PASSWORD_FIELD = "AutofillPasswordField"
    const val OPEN_VIEW_FORM_BUTTON = "AutofillOpenViewFormButton"
    const val VIEW_USERNAME_HINT = "Username"
    const val VIEW_PASSWORD_HINT = "Password"
}

private object AutofillAppTags {
    const val SETTINGS_TAB = "SettingsTab"
    const val AUTOFILL_SETTINGS_BUTTON = "AutofillSettingsButton"
    const val AUTOFILL_STYLE_SELECTOR = "InlineAutofillSelector"
}
