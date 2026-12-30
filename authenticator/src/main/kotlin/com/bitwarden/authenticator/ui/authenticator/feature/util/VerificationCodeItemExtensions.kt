package com.bitwarden.authenticator.ui.authenticator.feature.util

import com.bitwarden.authenticator.data.authenticator.manager.model.VerificationCodeItem
import com.bitwarden.authenticator.data.authenticator.repository.model.AuthenticatorItem
import com.bitwarden.authenticator.data.authenticator.repository.model.SharedVerificationCodesState
import com.bitwarden.authenticator.ui.platform.components.listitem.model.VerificationCodeDisplayItem
import com.bitwarden.ui.platform.components.icon.model.IconData
import com.bitwarden.ui.platform.resource.BitwardenDrawable

private const val NEXT_CODE_THRESHOLD_SECONDS = 10
private const val BASE_ICON_URL = "https://icons.bitwarden.net"
private val DOMAIN_REGEX = Regex("^[a-z0-9-]+(\\.[a-z0-9-]+)+$")

/**
 * Converts [VerificationCodeItem] to a [VerificationCodeDisplayItem].
 */
@Suppress("LongParameterList")
fun VerificationCodeItem.toDisplayItem(
    alertThresholdSeconds: Int,
    isShowNextCodeEnabled: Boolean,
    isIconLoadingDisabled: Boolean,
    sharedVerificationCodesState: SharedVerificationCodesState,
    showOverflow: Boolean,
): VerificationCodeDisplayItem = VerificationCodeDisplayItem(
    id = id,
    title = issuer ?: label ?: "--",
    subtitle = if (issuer != null) {
        // Only show label if it is not being used as the primary title:
        label
    } else {
        null
    },
    timeLeftSeconds = timeLeftSeconds,
    periodSeconds = periodSeconds,
    alertThresholdSeconds = alertThresholdSeconds,
    authCode = code,
    nextAuthCode = nextCode?.takeIf {
        isShowNextCodeEnabled && timeLeftSeconds < NEXT_CODE_THRESHOLD_SECONDS
    },
    startIcon = toStartIcon(isIconLoadingDisabled = isIconLoadingDisabled),
    showOverflow = showOverflow,
    favorite = (source as? AuthenticatorItem.Source.Local)?.isFavorite ?: false,
    showMoveToBitwarden = when (source) {
        // Shared items should never show "Copy to Bitwarden vault" action:
        is AuthenticatorItem.Source.Shared -> false

        // Local items should only show "Copy to Bitwarden vault" if we are successfully syncing: =
        is AuthenticatorItem.Source.Local -> when (sharedVerificationCodesState) {
            SharedVerificationCodesState.AppNotInstalled,
            SharedVerificationCodesState.Error,
            SharedVerificationCodesState.FeatureNotEnabled,
            SharedVerificationCodesState.Loading,
            SharedVerificationCodesState.OsVersionNotSupported,
            SharedVerificationCodesState.SyncNotEnabled,
                -> false

            is SharedVerificationCodesState.Success -> true
        }
    },
)

private fun VerificationCodeItem.toStartIcon(isIconLoadingDisabled: Boolean): IconData {
    val localIcon = IconData.Local(
        iconRes = BitwardenDrawable.ic_login_item,
        testTag = "BitwardenIcon",
    )
    if (isIconLoadingDisabled) return localIcon

    val host = issuer.toIconHostOrNull() ?: return localIcon
    return IconData.Network(
        uri = "$BASE_ICON_URL/$host/icon.png",
        fallbackIconRes = BitwardenDrawable.ic_login_item,
        testTag = "BitwardenIcon",
    )
}

/**
 * Derives an icon hostname from an issuer name, e.g. `Google` -> `google.com` and
 * `Battle.net` -> `battle.net`. Returns `null` when no hostname can be derived.
 */
private fun String?.toIconHostOrNull(): String? {
    val normalized = this
        ?.trim()
        ?.lowercase()
        ?.takeIf { it.isNotBlank() }
        ?: return null
    val hostCandidate = normalized
        .substringAfter("://")
        .substringBefore("/")
        .substringBefore(":")
    if (hostCandidate.contains(".")) {
        return hostCandidate.takeIf { it.matches(DOMAIN_REGEX) }
    }
    val slug = hostCandidate.filter { it.isLetterOrDigit() }
    return slug.takeIf { it.isNotBlank() }?.let { "$it.com" }
}
