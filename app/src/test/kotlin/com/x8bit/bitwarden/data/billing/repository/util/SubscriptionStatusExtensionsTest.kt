package com.x8bit.bitwarden.data.billing.repository.util

import com.x8bit.bitwarden.data.billing.repository.model.PremiumSubscriptionStatus
import com.x8bit.bitwarden.data.billing.repository.model.SubscriptionStatusState
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SubscriptionStatusExtensionsTest {

    @Test
    fun `isPremiumViewEligible should be true for every status except ACTIVE`() {
        PremiumSubscriptionStatus.entries.forEach { status ->
            if (status == PremiumSubscriptionStatus.ACTIVE) {
                assertFalse(status.isPremiumViewEligible())
            } else {
                assertTrue(status.isPremiumViewEligible(), "Expected $status to be eligible")
            }
        }
    }

    @Test
    fun `isPremiumViewEligible should be true for an Available state with a lapsed status`() {
        assertTrue(
            SubscriptionStatusState
                .Available(status = PremiumSubscriptionStatus.EXPIRED)
                .isPremiumViewEligible(),
        )
    }

    @Test
    fun `isPremiumViewEligible should be false for an Available state with ACTIVE status`() {
        assertFalse(
            SubscriptionStatusState
                .Available(status = PremiumSubscriptionStatus.ACTIVE)
                .isPremiumViewEligible(),
        )
    }

    @Test
    fun `isPremiumViewEligible should be false for states without a subscription`() {
        assertFalse(SubscriptionStatusState.Loading.isPremiumViewEligible())
        assertFalse(SubscriptionStatusState.NoSubscription.isPremiumViewEligible())
        assertFalse(
            SubscriptionStatusState.Error(throwable = Throwable()).isPremiumViewEligible(),
        )
    }
}
