package com.x8bit.bitwarden.data.billing.util

import com.bitwarden.data.repository.model.Environment
import com.x8bit.bitwarden.data.billing.manager.PremiumStateManager
import com.x8bit.bitwarden.data.billing.model.PremiumUpgradeDestination
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class PremiumUpgradeDestinationUtilsTest {

    private val premiumStateManager: PremiumStateManager = mockk()

    @Test
    fun `getPremiumUpgradeDestination should return PlanScreen when in-app upgrade available`() {
        every { premiumStateManager.isInAppUpgradeAvailable() } returns true
        assertEquals(
            PremiumUpgradeDestination.PlanScreen,
            premiumStateManager.getPremiumUpgradeDestination(environment = Environment.Prod.Us),
        )
    }

    @Test
    fun `getPremiumUpgradeDestination should return US WebVault without in-app upgrade`() {
        every { premiumStateManager.isInAppUpgradeAvailable() } returns false
        assertEquals(
            PremiumUpgradeDestination.WebVault(
                url = "https://vault.bitwarden.com/#/settings/subscription/premium" +
                    "?callToAction=upgradeToPremium",
            ),
            premiumStateManager.getPremiumUpgradeDestination(environment = Environment.Prod.Us),
        )
    }

    @Test
    fun `getPremiumUpgradeDestination should use the environment web vault URL`() {
        every { premiumStateManager.isInAppUpgradeAvailable() } returns false
        assertEquals(
            PremiumUpgradeDestination.WebVault(
                url = "https://vault.bitwarden.eu/#/settings/subscription/premium" +
                    "?callToAction=upgradeToPremium",
            ),
            premiumStateManager.getPremiumUpgradeDestination(environment = Environment.Prod.Eu),
        )
    }
}
