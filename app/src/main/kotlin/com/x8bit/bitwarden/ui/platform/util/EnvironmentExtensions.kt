package com.x8bit.bitwarden.ui.platform.util

import com.bitwarden.data.repository.model.Environment
import com.bitwarden.data.repository.util.baseWebVaultUrlOrDefault
import com.bitwarden.ui.platform.resource.BitwardenString
import com.bitwarden.ui.util.Text
import com.bitwarden.ui.util.asText

/**
 * Returns a human-readable display label for the given [Environment.Type].
 */
val Environment.Type.displayLabel: Text
    get() = when (this) {
        Environment.Type.US -> Environment.Prod.Us.label.asText()
        Environment.Type.EU -> Environment.Prod.Eu.label.asText()
        Environment.Type.SELF_HOSTED -> BitwardenString.self_hosted.asText()
        Environment.Type.FED_RAMP -> Environment.Prod.FedRamp.label.asText()
    }

/**
 * The web vault page where the user can upgrade to Premium.
 */
val Environment.webVaultUpgradeToPremiumUrl: String
    get() = "$baseWebVaultUrlOrDefault/#/settings/subscription/premium" +
        "?callToAction=upgradeToPremium"
