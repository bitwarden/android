package com.x8bit.bitwarden.ui.platform.util

import com.bitwarden.data.repository.model.Environment
import com.bitwarden.ui.platform.resource.BitwardenString
import com.bitwarden.ui.util.asText
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class EnvironmentExtensionsTest {
    @Test
    fun `displayLabel for US type should return the correct value`() {
        assertEquals(
            "bitwarden.com".asText(),
            Environment.Type.US.displayLabel,
        )
    }

    @Test
    fun `displayLabel for EU type should return the correct value`() {
        assertEquals(
            "bitwarden.eu".asText(),
            Environment.Type.EU.displayLabel,
        )
    }

    @Test
    fun `displayLabel for FED_RAMP type should return the correct value`() {
        assertEquals(
            "bitwarden-gov.com".asText(),
            Environment.Type.FED_RAMP.displayLabel,
        )
    }

    @Test
    fun `displayLabel for SELF_HOSTED type should return the correct value`() {
        assertEquals(
            BitwardenString.self_hosted.asText(),
            Environment.Type.SELF_HOSTED.displayLabel,
        )
    }

    @Test
    fun `webVaultUpgradeToPremiumUrl for US should return the US web vault URL`() {
        assertEquals(
            "https://vault.bitwarden.com/#/settings/subscription/premium" +
                "?callToAction=upgradeToPremium",
            Environment.Prod.Us.webVaultUpgradeToPremiumUrl,
        )
    }

    @Test
    fun `webVaultUpgradeToPremiumUrl for EU should return the EU web vault URL`() {
        assertEquals(
            "https://vault.bitwarden.eu/#/settings/subscription/premium" +
                "?callToAction=upgradeToPremium",
            Environment.Prod.Eu.webVaultUpgradeToPremiumUrl,
        )
    }
}
