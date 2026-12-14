package com.x8bit.bitwarden.ui.vault.feature.util

import android.os.Parcelable
import com.bitwarden.ui.platform.resource.BitwardenString
import com.bitwarden.ui.util.Text
import com.bitwarden.ui.util.asText
import com.x8bit.bitwarden.data.platform.util.getDesktopAutotypePairingAppNameOrNull
import com.x8bit.bitwarden.data.platform.util.isDesktopAppUri
import kotlinx.parcelize.Parcelize

/**
 * The help center URL describing how to autofill from the Bitwarden desktop app.
 */
const val DESKTOP_APP_AUTOFILL_HELP_URL: String =
    "https://bitwarden.com/help/autofill-from-desktop-app/"

/**
 * Returns the [DesktopAppDisplay] to display for this login URI if it should be displayed as a
 * read-only "Desktop app" row, or `null` if it should be displayed as a website.
 *
 * Only URIs that start with the `desktopapp://` are displayed as a desktop app, matching the
 * other clients. The name is the paired app's name for a valid Desktop Autotype Pairing URI,
 * and "Invalid app pairing" for any other desktop app URI.
 */
fun String?.toDesktopAppDisplayOrNull(): DesktopAppDisplay? =
    if (this.isDesktopAppUri()) {
        this
            ?.getDesktopAutotypePairingAppNameOrNull()
            ?.asText()
            ?.let { DesktopAppDisplay(name = it, isValid = true) }
            ?: DesktopAppDisplay(
                name = BitwardenString.invalid_app_pairing.asText(),
                isValid = false,
            )
    } else {
        null
    }

/**
 * Container class for data relevant to displaying a Desktop App to the user.
 */
@Parcelize
data class DesktopAppDisplay(
    val name: Text,
    val isValid: Boolean,
) : Parcelable
