package com.x8bit.bitwarden.ui.vault.feature.addedit.model

import android.os.Parcelable
import com.bitwarden.vault.UriMatchType
import com.x8bit.bitwarden.ui.vault.feature.util.DesktopAppDisplay
import kotlinx.parcelize.Parcelize

/**
 * Represents the URI item being displayed to the user.
 */
@Parcelize
data class UriItem(
    val id: String,
    val uri: String?,
    val desktopAppDisplay: DesktopAppDisplay?,
    val match: UriMatchType?,
    val checksum: String?,
) : Parcelable
