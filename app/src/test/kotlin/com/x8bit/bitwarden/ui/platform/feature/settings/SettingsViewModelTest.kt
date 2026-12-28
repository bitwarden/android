package com.x8bit.bitwarden.ui.platform.feature.settings

import app.cash.turbine.test
import com.bitwarden.ui.platform.base.BaseViewModelTest
import com.bitwarden.ui.platform.resource.BitwardenPlurals
import com.bitwarden.ui.platform.resource.BitwardenString
import com.bitwarden.ui.util.asPluralsText
import com.bitwarden.ui.util.asText
import com.x8bit.bitwarden.data.auth.repository.AuthRepository
import com.x8bit.bitwarden.data.auth.repository.model.UserState
import com.x8bit.bitwarden.data.billing.manager.PremiumStateManager
import com.x8bit.bitwarden.data.billing.manager.PremiumTrialManager
import com.x8bit.bitwarden.data.billing.model.PremiumTrialRowState
import com.x8bit.bitwarden.data.billing.repository.model.PremiumSubscriptionStatus
import com.x8bit.bitwarden.data.billing.repository.model.PremiumTrialState
import com.x8bit.bitwarden.data.billing.repository.model.SubscriptionStatusState
import com.x8bit.bitwarden.data.platform.manager.FirstTimeActionManager
import com.x8bit.bitwarden.data.platform.manager.SpecialCircumstanceManager
import com.x8bit.bitwarden.data.platform.manager.model.SpecialCircumstance
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.Instant

@Suppress("LargeClass")
class SettingsViewModelTest : BaseViewModelTest() {

    private val mutableAutofillBadgeCountFlow = MutableStateFlow(0)
    private val mutableVaultBadgeCountFlow = MutableStateFlow(0)
    private val mutableSecurityBadgeCountFlow = MutableStateFlow(0)

    private val firstTimeManager = mockk<FirstTimeActionManager> {
        every { allSecuritySettingsBadgeCountFlow } returns mutableSecurityBadgeCountFlow
        every { allAutofillSettingsBadgeCountFlow } returns mutableAutofillBadgeCountFlow
        every { allVaultSettingsBadgeCountFlow } returns mutableVaultBadgeCountFlow
    }
    private val specialCircumstanceManager: SpecialCircumstanceManager = mockk {
        every { specialCircumstance } returns null
    }

    private val mutablePlanRowEligibleFlow = MutableStateFlow(false)
    private val mutableUpgradedToPremiumCardEligibleFlow = MutableStateFlow(false)
    private val mutableIsSelfHostedFlow = MutableStateFlow(false)
    private val mutableShouldShowPlanBadgeFlow = MutableStateFlow(false)
    private val mutablePremiumTrialStateFlow =
        MutableStateFlow<PremiumTrialState>(PremiumTrialState.None)
    private val mutablePremiumTrialRowStateFlow =
        MutableStateFlow<PremiumTrialRowState>(PremiumTrialRowState.None)
    private val mutableIsInAppUpgradeAvailableFlow = MutableStateFlow(false)
    private val mutableSubscriptionStatusStateFlow = MutableStateFlow<SubscriptionStatusState>(
        SubscriptionStatusState.NoSubscription,
    )
    private val mutableUserStateFlow = MutableStateFlow<UserState?>(
        createUserState(isPremium = false),
    )
    private val authRepository: AuthRepository = mockk {
        every { userStateFlow } returns mutableUserStateFlow
    }
    private val premiumStateManager: PremiumStateManager = mockk(relaxed = true) {
        every { isPlanRowEligibleFlow } returns mutablePlanRowEligibleFlow
        every {
            isUpgradedToPremiumCardEligibleFlow
        } returns mutableUpgradedToPremiumCardEligibleFlow
        every { isSelfHostedFlow } returns mutableIsSelfHostedFlow
        every { shouldShowPlanBadgeFlow } returns mutableShouldShowPlanBadgeFlow
        every { isInAppUpgradeAvailableFlow } returns mutableIsInAppUpgradeAvailableFlow
        every { subscriptionStatusStateFlow } returns mutableSubscriptionStatusStateFlow
        every { webVaultUpgradeToPremiumUrl } returns WEB_VAULT_UPGRADE_URL
    }
    private val premiumTrialManager: PremiumTrialManager = mockk {
        every { premiumTrialStateFlow } returns mutablePremiumTrialStateFlow
        every { premiumTrialRowStateFlow } returns mutablePremiumTrialRowStateFlow
    }

    @Test
    fun `on CloseClick should emit NavigateBack`() = runTest {
        val viewModel = createViewModel()
        viewModel.eventFlow.test {
            viewModel.trySendAction(SettingsAction.CloseClick)
            assertEquals(SettingsEvent.NavigateBack, awaitItem())
        }
    }

    @Test
    fun `on SettingsClick with ABOUT should emit NavigateAbout`() = runTest {
        val viewModel = createViewModel()
        viewModel.eventFlow.test {
            viewModel.trySendAction(SettingsAction.SettingsClick(Settings.ABOUT))
            assertEquals(SettingsEvent.NavigateAbout, awaitItem())
        }
    }

    @Test
    fun `on SettingsClick with ACCOUNT_SECURITY should emit NavigateAccountSecurity`() = runTest {
        val viewModel = createViewModel()
        viewModel.eventFlow.test {
            viewModel.trySendAction(SettingsAction.SettingsClick(Settings.ACCOUNT_SECURITY))
            assertEquals(SettingsEvent.NavigateAccountSecurity, awaitItem())
        }
    }

    @Test
    fun `on SettingsClick with APPEARANCE should emit NavigateAppearance`() = runTest {
        val viewModel = createViewModel()
        viewModel.eventFlow.test {
            viewModel.trySendAction(SettingsAction.SettingsClick(Settings.APPEARANCE))
            assertEquals(SettingsEvent.NavigateAppearance, awaitItem())
        }
    }

    @Test
    fun `on SettingsClick with AUTO_FILL should emit NavigateAutoFill`() = runTest {
        val viewModel = createViewModel()
        viewModel.eventFlow.test {
            viewModel.trySendAction(SettingsAction.SettingsClick(Settings.AUTO_FILL))
            assertEquals(SettingsEvent.NavigateAutoFill, awaitItem())
        }
    }

    @Test
    fun `on SettingsClick with OTHER should emit NavigateOther`() = runTest {
        val viewModel = createViewModel()
        viewModel.eventFlow.test {
            viewModel.trySendAction(SettingsAction.SettingsClick(Settings.OTHER))
            assertEquals(SettingsEvent.NavigateOther, awaitItem())
        }
    }

    @Test
    fun `on SettingsClick with VAULT should emit NavigateVault`() = runTest {
        val viewModel = createViewModel()
        viewModel.eventFlow.test {
            viewModel.trySendAction(SettingsAction.SettingsClick(Settings.VAULT))
            assertEquals(SettingsEvent.NavigateVault, awaitItem())
        }
    }

    @Test
    fun `on SettingsClick with PLAN for Premium user should emit NavigatePlan`() = runTest {
        mutableUserStateFlow.value = createUserState(isPremium = true)
        every { premiumStateManager.isInAppUpgradeAvailable() } returns false
        val viewModel = createViewModel()
        viewModel.eventFlow.test {
            viewModel.trySendAction(SettingsAction.SettingsClick(Settings.PLAN))
            assertEquals(SettingsEvent.NavigatePlan, awaitItem())
        }
        verify(exactly = 0) { premiumStateManager.dismissPlanBadge() }
    }

    @Test
    fun `on SettingsClick with PLAN for trial user without in-app upgrade emits NavigatePlan`() =
        runTest {
            mutableUserStateFlow.value = createUserState(
                isPremium = true,
                isPremiumTrialActive = true,
            )
            mutablePremiumTrialStateFlow.value = ACTIVE_TRIAL
            every { premiumStateManager.isInAppUpgradeAvailable() } returns false
            val viewModel = createViewModel()
            viewModel.eventFlow.test {
                viewModel.trySendAction(SettingsAction.SettingsClick(Settings.PLAN))
                assertEquals(SettingsEvent.NavigatePlan, awaitItem())
            }
            verify(exactly = 0) { premiumStateManager.dismissPlanBadge() }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `on SettingsClick with PLAN while trial ended row shows without in-app upgrade emits NavigatePlan`() =
        runTest {
            mutablePremiumTrialRowStateFlow.value = PremiumTrialRowState.Ended
            every { premiumStateManager.isInAppUpgradeAvailable() } returns false
            val viewModel = createViewModel()
            viewModel.eventFlow.test {
                viewModel.trySendAction(SettingsAction.SettingsClick(Settings.PLAN))
                assertEquals(SettingsEvent.NavigatePlan, awaitItem())
            }
            verify(exactly = 0) { premiumStateManager.dismissPlanBadge() }
        }

    @Test
    fun `on SettingsClick with PLAN for lapsed subscriber should emit NavigatePlan`() = runTest {
        mutableSubscriptionStatusStateFlow.value = SubscriptionStatusState.Available(
            status = PremiumSubscriptionStatus.EXPIRED,
        )
        every { premiumStateManager.isInAppUpgradeAvailable() } returns false
        val viewModel = createViewModel()
        viewModel.eventFlow.test {
            viewModel.trySendAction(SettingsAction.SettingsClick(Settings.PLAN))
            assertEquals(SettingsEvent.NavigatePlan, awaitItem())
        }
        verify(exactly = 0) { premiumStateManager.dismissPlanBadge() }
    }

    @Test
    fun `on SettingsClick with PLAN for non-Premium ACTIVE subscriber should emit NavigateToUrl`() =
        runTest {
            mutableSubscriptionStatusStateFlow.value = SubscriptionStatusState.Available(
                status = PremiumSubscriptionStatus.ACTIVE,
            )
            every { premiumStateManager.isInAppUpgradeAvailable() } returns false
            val viewModel = createViewModel()
            viewModel.eventFlow.test {
                viewModel.trySendAction(SettingsAction.SettingsClick(Settings.PLAN))
                assertEquals(
                    SettingsEvent.NavigateToUrl(
                        url = WEB_VAULT_UPGRADE_URL,
                    ),
                    awaitItem(),
                )
            }
        }

    @Test
    fun `on SettingsClick with PLAN for trial user with trial flag off should open web vault`() =
        runTest {
            mutableUserStateFlow.value = createUserState(
                isPremium = true,
                isPremiumTrialActive = true,
            )
            every { premiumStateManager.isInAppUpgradeAvailable() } returns false
            val viewModel = createViewModel()
            viewModel.eventFlow.test {
                viewModel.trySendAction(SettingsAction.SettingsClick(Settings.PLAN))
                assertEquals(
                    SettingsEvent.NavigateToUrl(
                        url = WEB_VAULT_UPGRADE_URL,
                    ),
                    awaitItem(),
                )
            }
        }

    @Test
    fun `on SettingsClick with PLAN with in-app upgrade available should emit NavigatePlan`() =
        runTest {
            every { premiumStateManager.isInAppUpgradeAvailable() } returns true
            val viewModel = createViewModel()
            viewModel.eventFlow.test {
                viewModel.trySendAction(SettingsAction.SettingsClick(Settings.PLAN))
                assertEquals(SettingsEvent.NavigatePlan, awaitItem())
            }
            verify(exactly = 0) { premiumStateManager.dismissPlanBadge() }
        }

    @Test
    fun `on SettingsClick with PLAN without in-app upgrade should emit NavigateToUrl`() =
        runTest {
            every { premiumStateManager.isInAppUpgradeAvailable() } returns false
            val viewModel = createViewModel()
            viewModel.eventFlow.test {
                viewModel.trySendAction(SettingsAction.SettingsClick(Settings.PLAN))
                assertEquals(
                    SettingsEvent.NavigateToUrl(
                        url = WEB_VAULT_UPGRADE_URL,
                    ),
                    awaitItem(),
                )
            }
            verify(exactly = 1) { premiumStateManager.dismissPlanBadge() }
        }

    @Test
    fun `initial state reflects the current state of the repository`() {
        mutableAutofillBadgeCountFlow.update { 1 }
        mutableSecurityBadgeCountFlow.update { 2 }
        mutableVaultBadgeCountFlow.update { 3 }
        mutableShouldShowPlanBadgeFlow.update { true }
        val viewModel = createViewModel()
        assertEquals(
            DEFAULT_STATE.copy(
                autoFillCount = 1,
                securityCount = 2,
                vaultCount = 3,
                showPlanBadge = true,
            ),
            viewModel.stateFlow.value,
        )
    }

    @Test
    fun `State updates when repository emits new values for badge counts`() = runTest {
        val viewModel = createViewModel()
        viewModel.stateFlow.test {
            assertEquals(
                DEFAULT_STATE.copy(
                    autoFillCount = 0,
                    securityCount = 0,
                    vaultCount = 0,
                ),
                awaitItem(),
            )

            mutableSecurityBadgeCountFlow.update { 2 }
            assertEquals(
                DEFAULT_STATE.copy(
                    autoFillCount = 0,
                    securityCount = 2,
                    vaultCount = 0,
                ),
                awaitItem(),
            )

            mutableAutofillBadgeCountFlow.update { 1 }
            assertEquals(
                DEFAULT_STATE.copy(
                    autoFillCount = 1,
                    securityCount = 2,
                    vaultCount = 0,
                ),
                awaitItem(),
            )

            mutableVaultBadgeCountFlow.update { 3 }
            assertEquals(
                DEFAULT_STATE.copy(
                    autoFillCount = 1,
                    securityCount = 2,
                    vaultCount = 3,
                ),
                awaitItem(),
            )

            mutableShouldShowPlanBadgeFlow.update { true }
            assertEquals(
                DEFAULT_STATE.copy(
                    autoFillCount = 1,
                    securityCount = 2,
                    vaultCount = 3,
                    showPlanBadge = true,
                ),
                awaitItem(),
            )
        }
    }

    @Test
    fun `notificationBadgeCountMap should show a PLAN count of 1 when the plan badge is shown`() {
        mutableShouldShowPlanBadgeFlow.value = true
        val viewModel = createViewModel()
        assertEquals(
            1,
            viewModel.stateFlow.value.notificationBadgeCountMap[Settings.PLAN],
        )
    }

    @Test
    fun `notificationBadgeCountMap should show a PLAN count of 0 when the plan badge is hidden`() {
        mutableShouldShowPlanBadgeFlow.value = false
        val viewModel = createViewModel()
        assertEquals(
            0,
            viewModel.stateFlow.value.notificationBadgeCountMap[Settings.PLAN],
        )
    }

    @Test
    @Suppress("MaxLineLength")
    fun `init should send NavigateAccountSecurityShortcut when special circumstance is AccountSecurityShortcut`() =
        runTest {
            every {
                specialCircumstanceManager.specialCircumstance
            } returns SpecialCircumstance.AccountSecurityShortcut
            every { specialCircumstanceManager.specialCircumstance = null } just runs
            createViewModel().eventFlow.test {
                assertEquals(
                    SettingsEvent.NavigateAccountSecurityShortcut, awaitItem(),
                )
            }
            verify { specialCircumstanceManager.specialCircumstance = null }
        }

    @Test
    fun `Plan row should appear when plan row eligibility is true and not preAuth`() {
        mutablePlanRowEligibleFlow.value = true
        val viewModel = createViewModel()
        assertTrue(
            viewModel.stateFlow.value.settingRows
                .contains(Settings.PLAN),
        )
    }

    @Test
    fun `Plan row should be hidden when plan row eligibility is false`() {
        mutablePlanRowEligibleFlow.value = false
        val viewModel = createViewModel()
        assertFalse(
            viewModel.stateFlow.value.settingRows
                .contains(Settings.PLAN),
        )
    }

    @Test
    fun `Plan row should be hidden in preAuth mode`() {
        mutablePlanRowEligibleFlow.value = true
        val viewModel = createViewModel(isPreAuth = true)
        assertFalse(
            viewModel.stateFlow.value.settingRows
                .contains(Settings.PLAN),
        )
    }

    @Test
    fun `Plan row should appear between Appearance and Other in settings rows`() {
        mutablePlanRowEligibleFlow.value = true
        val viewModel = createViewModel()
        val rows = viewModel.stateFlow.value.settingRows
        val planIndex = rows.indexOf(Settings.PLAN)
        val appearanceIndex = rows.indexOf(Settings.APPEARANCE)
        val otherIndex = rows.indexOf(Settings.OTHER)
        assertTrue(planIndex > appearanceIndex)
        assertTrue(planIndex < otherIndex)
    }

    @Test
    fun `Plan row should update when plan row eligibility changes to true`() =
        runTest {
            mutablePlanRowEligibleFlow.value = false
            val viewModel = createViewModel()
            assertFalse(
                viewModel.stateFlow.value.settingRows
                    .contains(Settings.PLAN),
            )

            mutablePlanRowEligibleFlow.value = true
            viewModel.stateFlow.test {
                assertTrue(
                    awaitItem().settingRows.contains(Settings.PLAN),
                )
            }
        }

    @Test
    fun `Upgraded to Premium card eligibility flow updates state`() = runTest {
        val viewModel = createViewModel()
        viewModel.stateFlow.test {
            assertEquals(DEFAULT_STATE, awaitItem())
            mutableUpgradedToPremiumCardEligibleFlow.value = true
            assertEquals(
                DEFAULT_STATE.copy(isUpgradedToPremiumCardEligible = true),
                awaitItem(),
            )
        }
    }

    @Test
    fun `shouldShowUpgradedToPremiumCard is false in pre-auth even when eligible`() = runTest {
        mutableUpgradedToPremiumCardEligibleFlow.value = true
        val viewModel = createViewModel(isPreAuth = true)
        assertFalse(viewModel.stateFlow.value.shouldShowUpgradedToPremiumCard)
    }

    @Test
    fun `shouldShowUpgradedToPremiumCard is true post-auth when eligible`() = runTest {
        mutableUpgradedToPremiumCardEligibleFlow.value = true
        val viewModel = createViewModel(isPreAuth = false)
        assertTrue(viewModel.stateFlow.value.shouldShowUpgradedToPremiumCard)
    }

    @Test
    fun `UpgradedToPremiumCardClick dismisses card and emits NavigateToUrl`() = runTest {
        val viewModel = createViewModel()
        viewModel.eventFlow.test {
            viewModel.trySendAction(SettingsAction.UpgradedToPremiumCardClick)
            assertEquals(
                SettingsEvent.NavigateToUrl(
                    url = "https://bitwarden.com/help/password-manager-plans/",
                ),
                awaitItem(),
            )
        }
        verify(exactly = 1) {
            premiumStateManager.dismissUpgradedToPremiumCard()
        }
    }

    @Test
    fun `UpgradedToPremiumCardDismiss dismisses card without navigating`() = runTest {
        val viewModel = createViewModel()
        viewModel.trySendAction(SettingsAction.UpgradedToPremiumCardDismiss)
        verify(exactly = 1) {
            premiumStateManager.dismissUpgradedToPremiumCard()
        }
    }

    @Test
    fun `Plan row should be hidden when self-hosted status flow emits true`() {
        mutablePlanRowEligibleFlow.value = true
        mutableIsSelfHostedFlow.value = true
        val viewModel = createViewModel()
        assertFalse(
            viewModel.stateFlow.value.settingRows
                .contains(Settings.PLAN),
        )
    }

    @Test
    fun `Plan row should update when self-hosted status flow flips to true`() = runTest {
        mutablePlanRowEligibleFlow.value = true
        val viewModel = createViewModel()
        assertTrue(
            viewModel.stateFlow.value.settingRows
                .contains(Settings.PLAN),
        )

        mutableIsSelfHostedFlow.value = true
        viewModel.stateFlow.test {
            assertFalse(
                awaitItem().settingRows.contains(Settings.PLAN),
            )
        }
    }

    @Test
    fun `Plan row should re-appear when self-hosted status flow flips back to false`() = runTest {
        // Simulates the debug-disable flag being toggled on while self-hosted: the flow emits
        // false even though the environment is still self-hosted.
        mutablePlanRowEligibleFlow.value = true
        mutableIsSelfHostedFlow.value = true
        val viewModel = createViewModel()
        assertFalse(
            viewModel.stateFlow.value.settingRows
                .contains(Settings.PLAN),
        )

        mutableIsSelfHostedFlow.value = false
        viewModel.stateFlow.test {
            assertTrue(
                awaitItem().settingRows.contains(Settings.PLAN),
            )
        }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `US Plan row should keep its title and show the trial days left while the trial is active`() =
        runTest {
            mutablePlanRowEligibleFlow.value = true
            mutableIsInAppUpgradeAvailableFlow.value = true
            mutablePremiumTrialStateFlow.value = ACTIVE_TRIAL
            val state = createViewModel().stateFlow.value

            assertEquals(
                DEFAULT_STATE.copy(
                    isPlanRowEligible = true,
                    premiumTrialDaysRemaining = 30,
                    isInAppUpgradeAvailable = true,
                ),
                state,
            )
            assertTrue(state.settingRows.contains(Settings.PLAN))
            assertEquals(BitwardenString.plan.asText(), state.planRowText)
            assertEquals(
                BitwardenPlurals.premium_trial_dot_x_days_left.asPluralsText(quantity = 30, 30),
                state.planRowDescription,
            )
        }

    @Test
    fun `Non-US Plan row should become the Premium trial row while the trial is active`() =
        runTest {
            mutablePlanRowEligibleFlow.value = true
            mutableIsInAppUpgradeAvailableFlow.value = false
            mutablePremiumTrialStateFlow.value = ACTIVE_TRIAL
            val state = createViewModel().stateFlow.value

            assertEquals(
                DEFAULT_STATE.copy(
                    isPlanRowEligible = true,
                    premiumTrialDaysRemaining = 30,
                    isInAppUpgradeAvailable = false,
                ),
                state,
            )
            assertTrue(state.settingRows.contains(Settings.PLAN))
            assertEquals(BitwardenString.premium_trial.asText(), state.planRowText)
            assertEquals(
                BitwardenPlurals.x_days_left.asPluralsText(quantity = 30, 30),
                state.planRowDescription,
            )
        }

    @Test
    fun `Plan row should say the trial ended while the vault row does`() = runTest {
        mutablePlanRowEligibleFlow.value = true
        mutablePremiumTrialStateFlow.value = PremiumTrialState.Ended(endDate = TRIAL_END_DATE)
        mutablePremiumTrialRowStateFlow.value = PremiumTrialRowState.Ended

        mutableIsInAppUpgradeAvailableFlow.value = true
        val usState = createViewModel().stateFlow.value
        assertEquals(
            DEFAULT_STATE.copy(
                isPlanRowEligible = true,
                isPremiumTrialEnded = true,
                isInAppUpgradeAvailable = true,
            ),
            usState,
        )
        assertFalse(usState.isPlanRowDescriptionAccented)
        assertEquals(BitwardenString.plan.asText(), usState.planRowText)
        assertEquals(
            BitwardenString.trial_ended_dot_free_plan.asText(),
            usState.planRowDescription,
        )

        mutableIsInAppUpgradeAvailableFlow.value = false
        val nonUsState = createViewModel().stateFlow.value
        assertEquals(
            DEFAULT_STATE.copy(
                isPlanRowEligible = true,
                isPremiumTrialEnded = true,
            ),
            nonUsState,
        )
        assertEquals(BitwardenString.premium_trial.asText(), nonUsState.planRowText)
        assertEquals(
            BitwardenString.trial_ended_dot_free_plan.asText(),
            nonUsState.planRowDescription,
        )
    }

    @Test
    fun `Plan row should be unchanged once the vault row is gone after the trial`() = runTest {
        mutablePlanRowEligibleFlow.value = true
        mutablePremiumTrialStateFlow.value = PremiumTrialState.Ended(endDate = TRIAL_END_DATE)
        listOf(true, false).forEach { isInAppUpgradeAvailable ->
            mutableIsInAppUpgradeAvailableFlow.value = isInAppUpgradeAvailable
            val state = createViewModel().stateFlow.value

            assertEquals(
                DEFAULT_STATE.copy(
                    isPlanRowEligible = true,
                    isInAppUpgradeAvailable = isInAppUpgradeAvailable,
                ),
                state,
            )
            assertEquals(BitwardenString.plan.asText(), state.planRowText)
            assertNull(state.planRowDescription)
        }
    }

    @Test
    fun `Plan row should be unchanged when there is no trial`() = runTest {
        mutablePlanRowEligibleFlow.value = true
        listOf(true, false).forEach { isInAppUpgradeAvailable ->
            mutableIsInAppUpgradeAvailableFlow.value = isInAppUpgradeAvailable
            val state = createViewModel().stateFlow.value

            assertEquals(
                DEFAULT_STATE.copy(
                    isPlanRowEligible = true,
                    isInAppUpgradeAvailable = isInAppUpgradeAvailable,
                ),
                state,
            )
            assertEquals(BitwardenString.plan.asText(), state.planRowText)
            assertNull(state.planRowDescription)
        }
    }

    @Test
    fun `premium trial and in-app upgrade updates should update state`() = runTest {
        val viewModel = createViewModel()
        viewModel.stateFlow.test {
            assertEquals(DEFAULT_STATE, awaitItem())

            mutablePremiumTrialStateFlow.value = ACTIVE_TRIAL
            assertEquals(DEFAULT_STATE.copy(premiumTrialDaysRemaining = 30), awaitItem())

            mutablePremiumTrialStateFlow.value = ACTIVE_TRIAL.copy(daysRemaining = 1)
            val oneDayLeft = awaitItem()
            assertEquals(DEFAULT_STATE.copy(premiumTrialDaysRemaining = 1), oneDayLeft)
            assertEquals(
                BitwardenPlurals.x_days_left.asPluralsText(quantity = 1, 1),
                oneDayLeft.planRowDescription,
            )

            mutableIsInAppUpgradeAvailableFlow.value = true
            assertEquals(
                DEFAULT_STATE.copy(premiumTrialDaysRemaining = 1, isInAppUpgradeAvailable = true),
                awaitItem(),
            )

            mutablePremiumTrialStateFlow.value = PremiumTrialState.Ended(endDate = TRIAL_END_DATE)
            assertEquals(DEFAULT_STATE.copy(isInAppUpgradeAvailable = true), awaitItem())
        }
    }

    private fun createViewModel(isPreAuth: Boolean = false) = SettingsViewModel(
        isPreAuth = isPreAuth,
        firstTimeActionManager = firstTimeManager,
        specialCircumstanceManager = specialCircumstanceManager,
        authRepository = authRepository,
        premiumStateManager = premiumStateManager,
        premiumTrialManager = premiumTrialManager,
    )
}

private fun createUserState(
    isPremium: Boolean,
    isPremiumTrialActive: Boolean = false,
): UserState = mockk {
    every { activeAccount.isPremium } returns isPremium
    every { activeAccount.hasPremiumBeyondTrial } returns (isPremium && !isPremiumTrialActive)
}

private val DEFAULT_STATE = SettingsState(
    isPreAuth = false,
    autoFillCount = 0,
    securityCount = 0,
    vaultCount = 0,
    showPlanBadge = false,
    isPlanRowEligible = false,
    premiumTrialDaysRemaining = null,
    isPremiumTrialEnded = false,
    isInAppUpgradeAvailable = false,
)

private val TRIAL_END_DATE: Instant = Instant.parse("2027-01-02T12:00:00Z")
private val ACTIVE_TRIAL = PremiumTrialState.Active(
    endDate = TRIAL_END_DATE,
    daysRemaining = 30,
)

private const val WEB_VAULT_UPGRADE_URL: String =
    "https://vault.bitwarden.com/#/settings/subscription/premium?callToAction=upgradeToPremium"
