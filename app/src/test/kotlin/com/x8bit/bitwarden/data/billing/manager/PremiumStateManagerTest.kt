package com.x8bit.bitwarden.data.billing.manager

import app.cash.turbine.test
import com.bitwarden.core.data.manager.dispatcher.FakeDispatcherManager
import com.bitwarden.core.data.manager.model.FlagKey
import com.bitwarden.core.data.repository.model.DataState
import com.bitwarden.data.datasource.disk.model.EnvironmentUrlDataJson
import com.bitwarden.data.repository.model.Environment
import com.bitwarden.vault.DecryptCipherListResult
import com.x8bit.bitwarden.data.auth.datasource.disk.model.AccountJson
import com.x8bit.bitwarden.data.auth.datasource.disk.model.UserStateJson
import com.x8bit.bitwarden.data.auth.datasource.disk.util.FakeAuthDiskSource
import com.x8bit.bitwarden.data.billing.model.PremiumCard
import com.x8bit.bitwarden.data.billing.model.PremiumTrialRowState
import com.x8bit.bitwarden.data.billing.repository.BillingRepository
import com.x8bit.bitwarden.data.billing.repository.model.PlanCadence
import com.x8bit.bitwarden.data.billing.repository.model.PremiumSubscriptionStatus
import com.x8bit.bitwarden.data.billing.repository.model.PremiumTrialState
import com.x8bit.bitwarden.data.billing.repository.model.SubscriptionInfo
import com.x8bit.bitwarden.data.billing.repository.model.SubscriptionResult
import com.x8bit.bitwarden.data.billing.repository.model.SubscriptionStatusState
import com.x8bit.bitwarden.data.billing.repository.model.UpgradeLifecycleState
import com.x8bit.bitwarden.data.platform.datasource.disk.util.FakeSettingsDiskSource
import com.x8bit.bitwarden.data.platform.manager.FeatureFlagManager
import com.x8bit.bitwarden.data.platform.manager.PushManager
import com.x8bit.bitwarden.data.platform.manager.model.PremiumStatusChangedData
import com.x8bit.bitwarden.data.platform.repository.util.FakeEnvironmentRepository
import com.x8bit.bitwarden.data.vault.datasource.sdk.model.createMockCipherListView
import com.x8bit.bitwarden.data.vault.repository.VaultRepository
import com.x8bit.bitwarden.data.vault.repository.model.VaultData
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset

@Suppress("LargeClass")
class PremiumStateManagerTest {

    private val fixedClock: Clock = Clock.fixed(
        Instant.parse(FIXED_DATETIME),
        ZoneOffset.UTC,
    )

    private val fakeAuthDiskSource = FakeAuthDiskSource().apply {
        userState = DEFAULT_USER_STATE_JSON
    }

    private val mutableIsInAppBillingSupportedFlow = MutableStateFlow(true)
    private val mutableSubscriptionResultFlow = MutableSharedFlow<SubscriptionResult>(
        extraBufferCapacity = 1,
    )
    private val billingRepository: BillingRepository = mockk {
        every { isInAppBillingSupportedFlow } returns mutableIsInAppBillingSupportedFlow
        coEvery { getSubscription() } returns SubscriptionResult.NotFound
        every { getSubscriptionFlow() } returns mutableSubscriptionResultFlow
    }

    private val fakeSettingsDiskSource = FakeSettingsDiskSource()

    private val mutableVaultDataStateFlow =
        MutableStateFlow<DataState<VaultData>>(
            DataState.Loaded(createVaultDataWithItemCount(count = 5)),
        )
    private val vaultRepository: VaultRepository = mockk {
        every { vaultDataStateFlow } returns mutableVaultDataStateFlow
    }

    private val mutableDebugDisableSelfHostPremiumCheckFlagFlow = MutableStateFlow(false)
    private val mutableReversePremiumTrialFlagFlow = MutableStateFlow(true)
    private val featureFlagManager: FeatureFlagManager = mockk {
        every {
            getFeatureFlag(FlagKey.DebugDisableSelfHostPremiumCheck)
        } answers { mutableDebugDisableSelfHostPremiumCheckFlagFlow.value }
        every {
            getFeatureFlagFlow(FlagKey.DebugDisableSelfHostPremiumCheck)
        } returns mutableDebugDisableSelfHostPremiumCheckFlagFlow
        every {
            getFeatureFlag(FlagKey.ReversePremiumTrial)
        } answers { mutableReversePremiumTrialFlagFlow.value }
        every {
            getFeatureFlagFlow(FlagKey.ReversePremiumTrial)
        } returns mutableReversePremiumTrialFlagFlow
    }

    private val fakeEnvironmentRepository = FakeEnvironmentRepository()

    private val dispatcherManager = FakeDispatcherManager()

    private val mutablePremiumStatusChangedFlow =
        MutableSharedFlow<PremiumStatusChangedData>(replay = 0, extraBufferCapacity = 1)
    private val pushManager: PushManager = mockk(relaxed = true) {
        every { premiumStatusChangedFlow } returns mutablePremiumStatusChangedFlow
    }

    private fun createManager(
        clock: Clock = fixedClock,
        dispatcherManager: FakeDispatcherManager = this.dispatcherManager,
    ): PremiumStateManagerImpl = PremiumStateManagerImpl(
        authDiskSource = fakeAuthDiskSource,
        billingRepository = billingRepository,
        settingsDiskSource = fakeSettingsDiskSource,
        vaultRepository = vaultRepository,
        featureFlagManager = featureFlagManager,
        environmentRepository = fakeEnvironmentRepository,
        pushManager = pushManager,
        clock = clock,
        dispatcherManager = dispatcherManager,
    )

    @Test
    fun `eligible when all conditions met should emit UPGRADE`() = runTest {
        val manager = createManager()
        manager.premiumCardStateFlow.test {
            assertEquals(PremiumCard.UPGRADE, awaitItem())
        }
    }

    @Test
    fun `ineligible when user is Premium should emit NONE`() = runTest {
        fakeAuthDiskSource.userState = userStateJsonWith(
            account = createAccountJson(hasPremiumPersonally = true),
        )
        val manager = createManager()
        manager.premiumCardStateFlow.test {
            assertEquals(PremiumCard.NONE, awaitItem())
        }
    }

    @Test
    fun `ineligible when in-app billing is not supported should emit NONE`() =
        runTest {
            mutableIsInAppBillingSupportedFlow.value = false
            val manager = createManager()
            manager.premiumCardStateFlow.test {
                assertEquals(PremiumCard.NONE, awaitItem())
            }
        }

    @Test
    fun `ineligible when banner is dismissed should emit NONE`() = runTest {
        fakeSettingsDiskSource.storePremiumUpgradeBannerDismissed(
            userId = ACTIVE_USER_ID,
            isDismissed = true,
        )
        val manager = createManager()
        manager.premiumCardStateFlow.test {
            assertEquals(PremiumCard.NONE, awaitItem())
        }
    }

    @Test
    fun `ineligible when account is too new should emit NONE`() = runTest {
        fakeAuthDiskSource.userState = userStateJsonWith(
            account = createAccountJson(
                creationDate = Instant.parse("2023-10-25T12:00:00Z"),
            ),
        )
        val manager = createManager()
        manager.premiumCardStateFlow.test {
            assertEquals(PremiumCard.NONE, awaitItem())
        }
    }

    @Test
    fun `ineligible when creation date is null should emit NONE`() = runTest {
        fakeAuthDiskSource.userState = userStateJsonWith(
            account = createAccountJson(creationDate = null),
        )
        val manager = createManager()
        manager.premiumCardStateFlow.test {
            assertEquals(PremiumCard.NONE, awaitItem())
        }
    }

    @Test
    fun `ineligible when vault has fewer than 5 items should emit NONE`() = runTest {
        mutableVaultDataStateFlow.value = DataState.Loaded(
            createVaultDataWithItemCount(count = 4),
        )
        val manager = createManager()
        manager.premiumCardStateFlow.test {
            assertEquals(PremiumCard.NONE, awaitItem())
        }
    }

    @Test
    fun `ineligible when userState is null should emit NONE`() = runTest {
        fakeAuthDiskSource.userState = null
        val manager = createManager()
        manager.premiumCardStateFlow.test {
            assertEquals(PremiumCard.NONE, awaitItem())
        }
    }

    @Test
    fun `vault data Loading should emit NONE`() = runTest {
        mutableVaultDataStateFlow.value = DataState.Loading
        val manager = createManager()
        manager.premiumCardStateFlow.test {
            assertEquals(PremiumCard.NONE, awaitItem())
        }
    }

    @Test
    fun `vault data Pending with enough items should emit UPGRADE`() = runTest {
        mutableVaultDataStateFlow.value = DataState.Pending(
            createVaultDataWithItemCount(count = 5),
        )
        val manager = createManager()
        manager.premiumCardStateFlow.test {
            assertEquals(PremiumCard.UPGRADE, awaitItem())
        }
    }

    @Test
    fun `vault data NoNetwork with enough items should emit UPGRADE`() = runTest {
        mutableVaultDataStateFlow.value = DataState.NoNetwork(
            createVaultDataWithItemCount(count = 5),
        )
        val manager = createManager()
        manager.premiumCardStateFlow.test {
            assertEquals(PremiumCard.UPGRADE, awaitItem())
        }
    }

    @Test
    fun `vault data Error with enough items should emit UPGRADE`() = runTest {
        mutableVaultDataStateFlow.value = DataState.Error(
            error = IllegalStateException("test"),
            data = createVaultDataWithItemCount(count = 5),
        )
        val manager = createManager()
        manager.premiumCardStateFlow.test {
            assertEquals(PremiumCard.UPGRADE, awaitItem())
        }
    }

    @Test
    fun `vault data NoNetwork without data should emit NONE`() = runTest {
        mutableVaultDataStateFlow.value = DataState.NoNetwork(data = null)
        val manager = createManager()
        manager.premiumCardStateFlow.test {
            assertEquals(PremiumCard.NONE, awaitItem())
        }
    }

    @Test
    fun `vault data Error without data should emit NONE`() = runTest {
        mutableVaultDataStateFlow.value = DataState.Error(
            error = IllegalStateException("test"),
            data = null,
        )
        val manager = createManager()
        manager.premiumCardStateFlow.test {
            assertEquals(PremiumCard.NONE, awaitItem())
        }
    }

    @Test
    fun `deleted items should not be counted toward vault item threshold`() =
        runTest {
            val ciphers = (1..4).map {
                createMockCipherListView(number = it)
            } + createMockCipherListView(number = 5, isDeleted = true)
            mutableVaultDataStateFlow.value = DataState.Loaded(
                VaultData(
                    decryptCipherListResult = DecryptCipherListResult(
                        successes = ciphers,
                        failures = emptyList(),
                    ),
                    collectionViewList = emptyList(),
                    folderViewList = emptyList(),
                    sendViewList = emptyList(),
                ),
            )
            val manager = createManager()
            manager.premiumCardStateFlow.test {
                assertEquals(PremiumCard.NONE, awaitItem())
            }
        }

    @Test
    fun `archived items should not be counted toward vault item threshold`() =
        runTest {
            val ciphers = (1..4).map {
                createMockCipherListView(number = it)
            } + createMockCipherListView(number = 5, isArchived = true)
            mutableVaultDataStateFlow.value = DataState.Loaded(
                VaultData(
                    decryptCipherListResult = DecryptCipherListResult(
                        successes = ciphers,
                        failures = emptyList(),
                    ),
                    collectionViewList = emptyList(),
                    folderViewList = emptyList(),
                    sendViewList = emptyList(),
                ),
            )
            val manager = createManager()
            manager.premiumCardStateFlow.test {
                assertEquals(PremiumCard.NONE, awaitItem())
            }
        }

    @Test
    fun `eligible when account age is exactly 7 days should emit UPGRADE`() =
        runTest {
            fakeAuthDiskSource.userState = userStateJsonWith(
                account = createAccountJson(
                    creationDate = Instant.parse("2023-10-20T12:00:00Z"),
                ),
            )
            val manager = createManager()
            manager.premiumCardStateFlow.test {
                assertEquals(PremiumCard.UPGRADE, awaitItem())
            }
        }

    @Test
    fun `eligible when vault items exactly 5 should emit UPGRADE`() = runTest {
        mutableVaultDataStateFlow.value = DataState.Loaded(
            createVaultDataWithItemCount(count = 5),
        )
        val manager = createManager()
        manager.premiumCardStateFlow.test {
            assertEquals(PremiumCard.UPGRADE, awaitItem())
        }
    }

    @Test
    fun `eligibility should update when upstream flows change`() = runTest {
        val manager = createManager()
        manager.premiumCardStateFlow.test {
            assertEquals(PremiumCard.UPGRADE, awaitItem())

            mutableIsInAppBillingSupportedFlow.value = false
            assertEquals(PremiumCard.NONE, awaitItem())

            mutableIsInAppBillingSupportedFlow.value = true
            assertEquals(PremiumCard.UPGRADE, awaitItem())
        }
    }

    @Test
    fun `isInAppUpgradeAvailable should return true when billing is supported`() {
        val manager = createManager()
        assertTrue(manager.isInAppUpgradeAvailable())
    }

    @Test
    fun `isInAppUpgradeAvailable should return false when billing not supported`() {
        mutableIsInAppBillingSupportedFlow.value = false
        val manager = createManager()
        assertFalse(manager.isInAppUpgradeAvailable())
    }

    @Test
    fun `isSelfHosted should return false on cloud environment regardless of flag`() {
        fakeEnvironmentRepository.environment = Environment.Prod.Us
        val manager = createManager()
        mutableDebugDisableSelfHostPremiumCheckFlagFlow.value = false
        assertFalse(manager.isSelfHosted)
        mutableDebugDisableSelfHostPremiumCheckFlagFlow.value = true
        assertFalse(manager.isSelfHosted)
    }

    @Test
    fun `isSelfHosted should return true on self-hosted environment when flag is disabled`() {
        fakeEnvironmentRepository.environment = Environment.SelfHosted(
            environmentUrlData = EnvironmentUrlDataJson.DEFAULT_US,
        )
        mutableDebugDisableSelfHostPremiumCheckFlagFlow.value = false
        val manager = createManager()
        assertTrue(manager.isSelfHosted)
    }

    @Test
    fun `isSelfHosted should return false on self-hosted environment when flag is enabled`() {
        fakeEnvironmentRepository.environment = Environment.SelfHosted(
            environmentUrlData = EnvironmentUrlDataJson.DEFAULT_US,
        )
        mutableDebugDisableSelfHostPremiumCheckFlagFlow.value = true
        val manager = createManager()
        assertFalse(manager.isSelfHosted)
    }

    @Test
    fun `isSelfHostedFlow should emit false on cloud environment regardless of flag`() = runTest {
        fakeEnvironmentRepository.environment = Environment.Prod.Us
        val manager = createManager()
        manager.isSelfHostedFlow.test {
            assertFalse(awaitItem())
            mutableDebugDisableSelfHostPremiumCheckFlagFlow.value = true
            expectNoEvents()
        }
    }

    @Test
    fun `isSelfHostedFlow should emit true on self-hosted environment when flag is disabled`() =
        runTest {
            fakeEnvironmentRepository.environment = Environment.SelfHosted(
                environmentUrlData = EnvironmentUrlDataJson.DEFAULT_US,
            )
            val manager = createManager()
            manager.isSelfHostedFlow.test {
                assertTrue(awaitItem())
            }
        }

    @Test
    fun `isSelfHostedFlow should re-emit when debug-disable flag toggles on self-hosted env`() =
        runTest {
            fakeEnvironmentRepository.environment = Environment.SelfHosted(
                environmentUrlData = EnvironmentUrlDataJson.DEFAULT_US,
            )
            val manager = createManager()
            manager.isSelfHostedFlow.test {
                assertTrue(awaitItem())
                mutableDebugDisableSelfHostPremiumCheckFlagFlow.value = true
                assertFalse(awaitItem())
                mutableDebugDisableSelfHostPremiumCheckFlagFlow.value = false
                assertTrue(awaitItem())
            }
        }

    @Test
    fun `dismissPremiumUpgradeBanner should store dismissed state for active user`() {
        val manager = createManager()
        manager.dismissPremiumUpgradeBanner()
        fakeSettingsDiskSource.assertPremiumUpgradeBannerDismissed(
            userId = ACTIVE_USER_ID,
            expected = true,
        )
    }

    @Test
    fun `dismissPremiumUpgradeBanner should do nothing when no active user`() {
        fakeAuthDiskSource.userState = null
        val manager = createManager()
        manager.dismissPremiumUpgradeBanner()
        fakeSettingsDiskSource.assertPremiumUpgradeBannerDismissed(
            userId = ACTIVE_USER_ID,
            expected = null,
        )
    }

    @Test
    fun `isPlanRowEligibleFlow emits false while the subscription is loading`() = runTest {
        fakeAuthDiskSource.userState = userStateJsonWith(
            account = createAccountJson(hasPremiumPersonally = true),
        )
        val subscriptionResult = CompletableDeferred<SubscriptionResult>()
        coEvery { billingRepository.getSubscription() } coAnswers { subscriptionResult.await() }
        val manager = createManager()
        manager.isPlanRowEligibleFlow.test {
            assertFalse(awaitItem())
            subscriptionResult.complete(
                SubscriptionResult.Success(
                    subscription = createSubscriptionInfo(
                        status = PremiumSubscriptionStatus.ACTIVE,
                    ),
                ),
            )
            assertTrue(awaitItem())
        }
    }

    @Test
    fun `isPlanRowEligibleFlow emits true when user is a free user with a subscription`() =
        runTest {
            fakeAuthDiskSource.userState = userStateJsonWith(account = createAccountJson())
            coEvery {
                billingRepository.getSubscription()
            } returns SubscriptionResult.Success(
                subscription = createSubscriptionInfo(status = PremiumSubscriptionStatus.EXPIRED),
            )
            val manager = createManager()
            manager.isPlanRowEligibleFlow.test {
                assertTrue(awaitItem())
            }
        }

    @Test
    fun `isPlanRowEligibleFlow emits true for a personal Premium user`() = runTest {
        fakeAuthDiskSource.userState = userStateJsonWith(
            account = createAccountJson(hasPremiumPersonally = true),
        )
        coEvery {
            billingRepository.getSubscription()
        } returns SubscriptionResult.Success(
            subscription = createSubscriptionInfo(status = PremiumSubscriptionStatus.ACTIVE),
        )
        val manager = createManager()
        manager.isPlanRowEligibleFlow.test {
            assertTrue(awaitItem())
        }
    }

    @Test
    fun `isPlanRowEligibleFlow emits false for a Premium user when the fetch fails`() =
        runTest {
            fakeAuthDiskSource.userState = userStateJsonWith(
                account = createAccountJson(hasPremiumPersonally = true),
            )
            coEvery {
                billingRepository.getSubscription()
            } returns SubscriptionResult.Error(error = IllegalStateException("Fail"))
            val manager = createManager()
            manager.isPlanRowEligibleFlow.test {
                assertFalse(awaitItem())
            }
        }

    @Test
    fun `isPlanRowEligibleFlow emits true for a free user when the fetch fails`() =
        runTest {
            fakeAuthDiskSource.userState = userStateJsonWith(account = createAccountJson())
            coEvery {
                billingRepository.getSubscription()
            } returns SubscriptionResult.Error(error = IllegalStateException("Fail"))
            val manager = createManager()
            manager.isPlanRowEligibleFlow.test {
                assertTrue(awaitItem())
            }
        }

    @Test
    fun `isPlanRowEligibleFlow emits false for a Premium user with no subscription`() =
        runTest {
            fakeAuthDiskSource.userState = userStateJsonWith(
                account = createAccountJson(hasPremiumPersonally = true),
            )
            coEvery { billingRepository.getSubscription() } returns SubscriptionResult.NotFound
            val manager = createManager()
            manager.isPlanRowEligibleFlow.test {
                assertFalse(awaitItem())
            }
        }

    @Test
    fun `isPlanRowEligibleFlow emits true for a free user with no subscription`() =
        runTest {
            fakeAuthDiskSource.userState = userStateJsonWith(account = createAccountJson())
            coEvery { billingRepository.getSubscription() } returns SubscriptionResult.NotFound
            val manager = createManager()
            manager.isPlanRowEligibleFlow.test {
                assertTrue(awaitItem())
            }
        }

    @Test
    fun `isPlanRowEligibleFlow does not trigger an additional subscription fetch`() = runTest {
        val manager = createManager()
        manager.isPlanRowEligibleFlow.test {
            assertTrue(awaitItem())
        }
        coVerify(exactly = 1) { billingRepository.getSubscription() }
    }

    @Test
    fun `isPlanRowEligibleFlow emits false for org-only Premium with a subscription`() =
        runTest {
            fakeAuthDiskSource.userState = userStateJsonWith(
                account = createAccountJson(hasPremiumFromOrganization = true),
            )
            coEvery {
                billingRepository.getSubscription()
            } returns SubscriptionResult.Success(
                subscription = createSubscriptionInfo(status = PremiumSubscriptionStatus.ACTIVE),
            )
            val manager = createManager()
            manager.isPlanRowEligibleFlow.test {
                assertFalse(awaitItem())
            }
        }

    @Test
    fun `isPlanRowEligibleFlow emits true for personal and org Premium with a subscription`() =
        runTest {
            fakeAuthDiskSource.userState = userStateJsonWith(
                account = createAccountJson(
                    hasPremiumPersonally = true,
                    hasPremiumFromOrganization = true,
                ),
            )
            coEvery {
                billingRepository.getSubscription()
            } returns SubscriptionResult.Success(
                subscription = createSubscriptionInfo(status = PremiumSubscriptionStatus.ACTIVE),
            )
            val manager = createManager()
            manager.isPlanRowEligibleFlow.test {
                assertTrue(awaitItem())
            }
        }

    @Test
    fun `isPlanRowEligibleFlow emits false for org-granted Premium with no subscription`() =
        runTest {
            fakeAuthDiskSource.userState = userStateJsonWith(
                account = createAccountJson(hasPremiumFromOrganization = true),
            )
            coEvery { billingRepository.getSubscription() } returns SubscriptionResult.NotFound
            val manager = createManager()
            manager.isPlanRowEligibleFlow.test {
                assertFalse(awaitItem())
            }
        }

    @Test
    fun `isPlanRowEligibleFlow emits false when userState is null`() = runTest {
        fakeAuthDiskSource.userState = null
        coEvery {
            billingRepository.getSubscription()
        } returns SubscriptionResult.Success(
            subscription = createSubscriptionInfo(status = PremiumSubscriptionStatus.ACTIVE),
        )
        val manager = createManager()
        manager.isPlanRowEligibleFlow.test {
            assertFalse(awaitItem())
        }
    }

    @Test
    fun `isPlanRowEligibleFlow updates as the subscription result changes`() = runTest {
        fakeAuthDiskSource.userState = userStateJsonWith(
            account = createAccountJson(hasPremiumPersonally = true),
        )
        coEvery {
            billingRepository.getSubscription()
        } returns SubscriptionResult.Success(
            subscription = createSubscriptionInfo(status = PremiumSubscriptionStatus.ACTIVE),
        )
        val manager = createManager()
        manager.isPlanRowEligibleFlow.test {
            assertTrue(awaitItem())
            // A getSubscription() call from elsewhere re-emits through the shared flow.
            mutableSubscriptionResultFlow.emit(SubscriptionResult.NotFound)
            assertFalse(awaitItem())
            mutableSubscriptionResultFlow.emit(
                SubscriptionResult.Success(
                    subscription = createSubscriptionInfo(
                        status = PremiumSubscriptionStatus.ACTIVE,
                    ),
                ),
            )
            assertTrue(awaitItem())
        }
    }

    @Test
    fun `isPlanRowEligibleFlow updates when the active user changes`() = runTest {
        fakeAuthDiskSource.userState = userStateJsonWith(
            account = createAccountJson(hasPremiumPersonally = true),
        )
        coEvery {
            billingRepository.getSubscription()
        } returns SubscriptionResult.Success(
            subscription = createSubscriptionInfo(status = PremiumSubscriptionStatus.ACTIVE),
        ) andThen SubscriptionResult.NotFound
        val manager = createManager()
        manager.isPlanRowEligibleFlow.test {
            assertTrue(awaitItem())
            fakeAuthDiskSource.userState = userStateJsonWith(
                account = createAccountJson(userId = "otherUserId", hasPremiumPersonally = true),
            )
            assertFalse(awaitItem())
        }
        coVerify(exactly = 2) { billingRepository.getSubscription() }
    }

    @Test
    fun `isPlanRowEligibleFlow updates as a user with no subscription gains and loses Premium`() =
        runTest {
            fakeAuthDiskSource.userState = userStateJsonWith(account = createAccountJson())
            coEvery { billingRepository.getSubscription() } returns SubscriptionResult.NotFound
            val manager = createManager()
            manager.isPlanRowEligibleFlow.test {
                assertTrue(awaitItem())
                fakeAuthDiskSource.userState = userStateJsonWith(
                    account = createAccountJson(hasPremiumFromOrganization = true),
                )
                assertFalse(awaitItem())
                fakeAuthDiskSource.userState = userStateJsonWith(account = createAccountJson())
                assertTrue(awaitItem())
            }
        }

    @Test
    fun `isUpgradedToPremiumCardEligibleFlow emits false when nothing has been observed`() =
        runTest {
            val manager = createManager()
            manager.isUpgradedToPremiumCardEligibleFlow.test {
                assertFalse(awaitItem())
            }
        }

    @Test
    fun `premium-status push with isPremium=true marks the card pending and emits true`() =
        runTest {
            // Sync has caught up to the upgrade by the time the push lands — the active user
            // already holds personal Premium.
            fakeAuthDiskSource.userState = userStateJsonWith(
                account = createAccountJson(hasPremiumPersonally = true),
            )
            val manager = createManager()
            manager.isUpgradedToPremiumCardEligibleFlow.test {
                assertFalse(awaitItem())
                mutablePremiumStatusChangedFlow.tryEmit(
                    PremiumStatusChangedData(
                        userId = ACTIVE_USER_ID,
                        isPremium = true,
                    ),
                )
                assertTrue(awaitItem())
                fakeSettingsDiskSource.assertUpgradedToPremiumCardPending(
                    userId = ACTIVE_USER_ID,
                    expected = true,
                )
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `isUpgradedToPremiumCardEligibleFlow emits false when pending is set but the active user lacks personal Premium`() =
        runTest {
            // Simulates the debug-menu trigger (or a stray PREMIUM_STATUS_CHANGED push routed to
            // an organization-granted user): pending is written directly to disk, but the active
            // user has no personal subscription. The read-side gate must withhold the card.
            fakeAuthDiskSource.userState = userStateJsonWith(
                account = createAccountJson(hasPremiumFromOrganization = true),
            )
            fakeSettingsDiskSource.storeUpgradedToPremiumCardPending(
                userId = ACTIVE_USER_ID,
                isPending = true,
            )
            val manager = createManager()
            manager.isUpgradedToPremiumCardEligibleFlow.test {
                assertFalse(awaitItem())
                expectNoEvents()
            }
        }

    @Test
    fun `premium-status push with isPremium=false should not mark the card pending`() =
        runTest {
            val manager = createManager()
            manager.isUpgradedToPremiumCardEligibleFlow.test {
                assertFalse(awaitItem())
                mutablePremiumStatusChangedFlow.tryEmit(
                    PremiumStatusChangedData(
                        userId = ACTIVE_USER_ID,
                        isPremium = false,
                    ),
                )
                expectNoEvents()
                fakeSettingsDiskSource.assertUpgradedToPremiumCardPending(
                    userId = ACTIVE_USER_ID,
                    expected = null,
                )
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `userState transition from non-Premium to personal Premium for the same user marks card pending`() =
        runTest {
            // Start as Free.
            fakeAuthDiskSource.userState = userStateJsonWith(account = createAccountJson())
            val manager = createManager()
            manager.isUpgradedToPremiumCardEligibleFlow.test {
                assertFalse(awaitItem())
                // Transition to personal Premium for the same user.
                fakeAuthDiskSource.userState = userStateJsonWith(
                    account = createAccountJson(hasPremiumPersonally = true),
                )
                assertTrue(awaitItem())
                fakeSettingsDiskSource.assertUpgradedToPremiumCardPending(
                    userId = ACTIVE_USER_ID,
                    expected = true,
                )
            }
        }

    @Test
    fun `userState transition that only flips org-granted Premium should not mark card pending`() =
        runTest {
            fakeAuthDiskSource.userState = userStateJsonWith(account = createAccountJson())
            val manager = createManager()
            manager.isUpgradedToPremiumCardEligibleFlow.test {
                assertFalse(awaitItem())
                // Aggregate isPremium becomes true via the user's organization, but personal
                // premium stays false — the card must not arm.
                fakeAuthDiskSource.userState = userStateJsonWith(
                    account = createAccountJson(hasPremiumFromOrganization = true),
                )
                expectNoEvents()
                fakeSettingsDiskSource.assertUpgradedToPremiumCardPending(
                    userId = ACTIVE_USER_ID,
                    expected = null,
                )
            }
        }

    @Test
    fun `Premium account that signs in for the first time should not mark the card pending`() =
        runTest {
            // Initial userState is null, then becomes a Premium account in one step.
            fakeAuthDiskSource.userState = null
            val manager = createManager()
            manager.isUpgradedToPremiumCardEligibleFlow.test {
                assertFalse(awaitItem())
                fakeAuthDiskSource.userState = userStateJsonWith(
                    account = createAccountJson(hasPremiumPersonally = true),
                )
                expectNoEvents()
                fakeSettingsDiskSource.assertUpgradedToPremiumCardPending(
                    userId = ACTIVE_USER_ID,
                    expected = null,
                )
            }
        }

    @Test
    fun `card not re-armed once consumed for the user`() = runTest {
        fakeSettingsDiskSource.storeUpgradedToPremiumCardConsumed(
            userId = ACTIVE_USER_ID,
            isConsumed = true,
        )
        val manager = createManager()
        manager.isUpgradedToPremiumCardEligibleFlow.test {
            assertFalse(awaitItem())
            mutablePremiumStatusChangedFlow.tryEmit(
                PremiumStatusChangedData(
                    userId = ACTIVE_USER_ID,
                    isPremium = true,
                ),
            )
            expectNoEvents()
            fakeSettingsDiskSource.assertUpgradedToPremiumCardPending(
                userId = ACTIVE_USER_ID,
                expected = null,
            )
        }
    }

    @Test
    fun `dismissUpgradedToPremiumCard marks the card consumed and clears pending`() {
        fakeSettingsDiskSource.storeUpgradedToPremiumCardPending(
            userId = ACTIVE_USER_ID,
            isPending = true,
        )
        val manager = createManager()
        manager.dismissUpgradedToPremiumCard()
        fakeSettingsDiskSource.assertUpgradedToPremiumCardConsumed(
            userId = ACTIVE_USER_ID,
            expected = true,
        )
        fakeSettingsDiskSource.assertUpgradedToPremiumCardPending(
            userId = ACTIVE_USER_ID,
            expected = false,
        )
    }

    @Test
    fun `dismissUpgradedToPremiumCard with no active user is a no-op`() {
        fakeAuthDiskSource.userState = null
        val manager = createManager()
        manager.dismissUpgradedToPremiumCard()
        fakeSettingsDiskSource.assertUpgradedToPremiumCardConsumed(
            userId = ACTIVE_USER_ID,
            expected = null,
        )
        fakeSettingsDiskSource.assertUpgradedToPremiumCardPending(
            userId = ACTIVE_USER_ID,
            expected = null,
        )
    }

    @Test
    fun `shouldShowPlanBadgeFlow emits true for a free user when nothing has been stored`() =
        runTest {
            val manager = createManager()
            manager.shouldShowPlanBadgeFlow.test {
                assertTrue(awaitItem())
            }
        }

    @Test
    fun `shouldShowPlanBadgeFlow emits false when there is no active user`() = runTest {
        fakeAuthDiskSource.userState = null
        val manager = createManager()
        manager.shouldShowPlanBadgeFlow.test {
            assertFalse(awaitItem())
        }
    }

    @Test
    fun `shouldShowPlanBadgeFlow emits false when the badge has been dismissed`() = runTest {
        fakeSettingsDiskSource.storeShouldShowPlanBadge(
            userId = ACTIVE_USER_ID,
            shouldShow = false,
        )
        val manager = createManager()
        manager.shouldShowPlanBadgeFlow.test {
            assertFalse(awaitItem())
        }
    }

    @Test
    fun `shouldShowPlanBadgeFlow emits false for a personal Premium user`() = runTest {
        fakeAuthDiskSource.userState = userStateJsonWith(
            account = createAccountJson(hasPremiumPersonally = true),
        )
        val manager = createManager()
        manager.shouldShowPlanBadgeFlow.test {
            assertFalse(awaitItem())
        }
    }

    @Test
    fun `shouldShowPlanBadgeFlow emits false for an organization Premium user`() = runTest {
        fakeAuthDiskSource.userState = userStateJsonWith(
            account = createAccountJson(hasPremiumFromOrganization = true),
        )
        val manager = createManager()
        manager.shouldShowPlanBadgeFlow.test {
            assertFalse(awaitItem())
        }
    }

    @Test
    fun `shouldShowPlanBadgeFlow emits false for a free user with a subscription`() = runTest {
        coEvery {
            billingRepository.getSubscription()
        } returns SubscriptionResult.Success(
            subscription = createSubscriptionInfo(status = PremiumSubscriptionStatus.EXPIRED),
        )
        val manager = createManager()
        manager.shouldShowPlanBadgeFlow.test {
            assertFalse(awaitItem())
        }
    }

    @Test
    fun `shouldShowPlanBadgeFlow emits true for a free user when the fetch fails`() = runTest {
        coEvery {
            billingRepository.getSubscription()
        } returns SubscriptionResult.Error(error = IllegalStateException("Fail"))
        val manager = createManager()
        manager.shouldShowPlanBadgeFlow.test {
            assertTrue(awaitItem())
        }
    }

    @Test
    fun `shouldShowPlanBadgeFlow emits false once a subscription loads for a free user`() =
        runTest {
            val subscriptionResult = CompletableDeferred<SubscriptionResult>()
            coEvery {
                billingRepository.getSubscription()
            } coAnswers { subscriptionResult.await() }
            val manager = createManager()
            manager.shouldShowPlanBadgeFlow.test {
                assertTrue(awaitItem())
                subscriptionResult.complete(
                    SubscriptionResult.Success(
                        subscription = createSubscriptionInfo(
                            status = PremiumSubscriptionStatus.EXPIRED,
                        ),
                    ),
                )
                assertFalse(awaitItem())
            }
        }

    @Test
    fun `shouldShowPlanBadgeFlow emits false when the active user upgrades to Premium`() =
        runTest {
            val manager = createManager()
            manager.shouldShowPlanBadgeFlow.test {
                assertTrue(awaitItem())
                fakeAuthDiskSource.userState = userStateJsonWith(
                    account = createAccountJson(hasPremiumPersonally = true),
                )
                assertFalse(awaitItem())
            }
        }

    @Test
    fun `dismissPlanBadge stores false and updates shouldShowPlanBadgeFlow`() = runTest {
        val manager = createManager()
        manager.shouldShowPlanBadgeFlow.test {
            assertTrue(awaitItem())
            manager.dismissPlanBadge()
            assertFalse(awaitItem())
        }
        fakeSettingsDiskSource.assertShouldShowPlanBadge(
            userId = ACTIVE_USER_ID,
            expected = false,
        )
    }

    @Test
    fun `dismissPlanBadge with no active user is a no-op`() {
        fakeAuthDiskSource.userState = null
        val manager = createManager()
        manager.dismissPlanBadge()
        fakeSettingsDiskSource.assertShouldShowPlanBadge(
            userId = ACTIVE_USER_ID,
            expected = null,
        )
    }

    @Test
    fun `upgradeLifecycleStateFlow emits Free when nothing has been observed`() = runTest {
        val manager = createManager()
        manager.upgradeLifecycleStateFlow.test {
            assertEquals(UpgradeLifecycleState.Free, awaitItem())
        }
    }

    @Test
    fun `upgradeLifecycleStateFlow emits Free when there is no active user`() = runTest {
        fakeAuthDiskSource.userState = null
        val manager = createManager()
        manager.upgradeLifecycleStateFlow.test {
            assertEquals(UpgradeLifecycleState.Free, awaitItem())
        }
    }

    @Test
    fun `markPremiumUpgradePending transitions upgradeLifecycleStateFlow to UpgradePending`() =
        runTest {
            val manager = createManager()
            manager.upgradeLifecycleStateFlow.test {
                assertEquals(UpgradeLifecycleState.Free, awaitItem())
                manager.markPremiumUpgradePending(userId = ACTIVE_USER_ID)
                assertEquals(UpgradeLifecycleState.UpgradePending, awaitItem())
                fakeSettingsDiskSource.assertPremiumUpgradePending(
                    userId = ACTIVE_USER_ID,
                    expected = true,
                )
            }
        }

    @Test
    fun `upgradeLifecycleStateFlow emits Premium when the active user holds personal Premium`() =
        runTest {
            fakeAuthDiskSource.userState = userStateJsonWith(
                account = createAccountJson(hasPremiumPersonally = true),
            )
            val manager = createManager()
            manager.upgradeLifecycleStateFlow.test {
                assertEquals(
                    UpgradeLifecycleState.Premium(
                        subscriptionStatus = SubscriptionStatusState.NoSubscription,
                    ),
                    awaitItem(),
                )
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `upgradeLifecycleStateFlow re-keys on active user change and only reflects the active user's flag`() =
        runTest {
            val otherUserId = "otherUserId"
            fakeSettingsDiskSource.storePremiumUpgradePending(
                userId = ACTIVE_USER_ID,
                isPending = true,
            )
            val manager = createManager()
            manager.upgradeLifecycleStateFlow.test {
                assertEquals(UpgradeLifecycleState.UpgradePending, awaitItem())
                // Switching active user — the other user has no pending flag set.
                fakeAuthDiskSource.userState = userStateJsonWith(
                    account = createAccountJson(userId = otherUserId),
                )
                assertEquals(UpgradeLifecycleState.Free, awaitItem())
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `userState transition from non-Premium to personal Premium transitions upgradeLifecycleStateFlow to Premium and clears the pending flag`() =
        runTest {
            // Free user with a pending upgrade in flight.
            fakeAuthDiskSource.userState = userStateJsonWith(account = createAccountJson())
            fakeSettingsDiskSource.storePremiumUpgradePending(
                userId = ACTIVE_USER_ID,
                isPending = true,
            )
            val manager = createManager()
            manager.upgradeLifecycleStateFlow.test {
                assertEquals(UpgradeLifecycleState.UpgradePending, awaitItem())
                // Server flips personal Premium on — lifecycle transitions to Premium, the
                // disk-backed pending flag auto-clears via the manager's init block.
                fakeAuthDiskSource.userState = userStateJsonWith(
                    account = createAccountJson(hasPremiumPersonally = true),
                )
                assertEquals(
                    UpgradeLifecycleState.Premium(
                        subscriptionStatus = SubscriptionStatusState.NoSubscription,
                    ),
                    awaitItem(),
                )
                fakeSettingsDiskSource.assertPremiumUpgradePending(
                    userId = ACTIVE_USER_ID,
                    expected = null,
                )
            }
        }

    @Test
    fun `banner is ineligible while the active user has a pending Premium upgrade`() = runTest {
        // Baseline: banner is eligible (the default DEFAULT_USER_STATE_JSON satisfies all gates).
        fakeSettingsDiskSource.storePremiumUpgradePending(
            userId = ACTIVE_USER_ID,
            isPending = true,
        )
        val manager = createManager()
        manager.premiumCardStateFlow.test {
            assertEquals(PremiumCard.NONE, awaitItem())
            // Clearing pending re-enables the banner.
            fakeSettingsDiskSource.storePremiumUpgradePending(
                userId = ACTIVE_USER_ID,
                isPending = false,
            )
            assertEquals(PremiumCard.UPGRADE, awaitItem())
        }
    }

    @Test
    fun `subscriptionStatusStateFlow emits NoSubscription when there is no active user`() =
        runTest {
            fakeAuthDiskSource.userState = null
            val manager = createManager()
            manager.subscriptionStatusStateFlow.test {
                assertEquals(SubscriptionStatusState.NoSubscription, awaitItem())
            }
        }

    @Test
    fun `subscriptionStatusStateFlow emits NoSubscription on 404 for a free active user`() =
        runTest {
            // Default mock returns SubscriptionResult.NotFound; the fetch runs even when
            // isPremium is false so users with canceled / expired subscriptions are routed
            // through the Premium view rather than the Free view.
            val manager = createManager()
            manager.subscriptionStatusStateFlow.test {
                assertEquals(SubscriptionStatusState.NoSubscription, awaitItem())
            }
            coVerify(exactly = 1) { billingRepository.getSubscription() }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `subscriptionStatusStateFlow emits Available when free active user has a canceled subscription`() =
        runTest {
            coEvery {
                billingRepository.getSubscription()
            } returns SubscriptionResult.Success(
                subscription = createSubscriptionInfo(
                    status = PremiumSubscriptionStatus.CANCELED,
                ),
            )
            val manager = createManager()
            manager.subscriptionStatusStateFlow.test {
                assertEquals(
                    SubscriptionStatusState.Available(
                        status = PremiumSubscriptionStatus.CANCELED,
                    ),
                    awaitItem(),
                )
            }
        }

    @Test
    fun `subscriptionStatusStateFlow emits NoSubscription on 404 from BillingRepository`() =
        runTest {
            fakeAuthDiskSource.userState = userStateJsonWith(
                account = createAccountJson(hasPremiumPersonally = true),
            )
            coEvery { billingRepository.getSubscription() } returns SubscriptionResult.NotFound
            val manager = createManager()
            manager.subscriptionStatusStateFlow.test {
                assertEquals(SubscriptionStatusState.NoSubscription, awaitItem())
            }
        }

    @Test
    fun `subscriptionStatusStateFlow emits Available with status on Success`() = runTest {
        fakeAuthDiskSource.userState = userStateJsonWith(
            account = createAccountJson(hasPremiumPersonally = true),
        )
        coEvery {
            billingRepository.getSubscription()
        } returns SubscriptionResult.Success(
            subscription = createSubscriptionInfo(
                status = PremiumSubscriptionStatus.CANCELED,
            ),
        )
        val manager = createManager()
        manager.subscriptionStatusStateFlow.test {
            assertEquals(
                SubscriptionStatusState.Available(
                    status = PremiumSubscriptionStatus.CANCELED,
                ),
                awaitItem(),
            )
        }
    }

    @Test
    fun `subscriptionStatusStateFlow emits Error on non-404 failure`() = runTest {
        fakeAuthDiskSource.userState = userStateJsonWith(
            account = createAccountJson(hasPremiumPersonally = true),
        )
        val exception = IllegalStateException("boom")
        coEvery {
            billingRepository.getSubscription()
        } returns SubscriptionResult.Error(error = exception)
        val manager = createManager()
        manager.subscriptionStatusStateFlow.test {
            assertEquals(SubscriptionStatusState.Error(throwable = exception), awaitItem())
        }
    }

    @Test
    fun `subscriptionStatusStateFlow refetches when active user changes`() = runTest {
        coEvery {
            billingRepository.getSubscription()
        } returns SubscriptionResult.Success(
            subscription = createSubscriptionInfo(
                status = PremiumSubscriptionStatus.ACTIVE,
            ),
        ) andThen SubscriptionResult.Success(
            subscription = createSubscriptionInfo(
                status = PremiumSubscriptionStatus.CANCELED,
            ),
        )
        val manager = createManager()
        manager.subscriptionStatusStateFlow.test {
            assertEquals(
                SubscriptionStatusState.Available(
                    status = PremiumSubscriptionStatus.ACTIVE,
                ),
                awaitItem(),
            )
            val otherUserId = "otherUserId"
            fakeAuthDiskSource.userState = userStateJsonWith(
                account = createAccountJson(userId = otherUserId),
            )
            assertEquals(
                SubscriptionStatusState.Available(
                    status = PremiumSubscriptionStatus.CANCELED,
                ),
                awaitItem(),
            )
        }
        coVerify(exactly = 2) { billingRepository.getSubscription() }
    }

    @Test
    fun `subscriptionStatusStateFlow refetches on push when active user is premium`() =
        runTest {
            fakeAuthDiskSource.userState = userStateJsonWith(
                account = createAccountJson(hasPremiumPersonally = true),
            )
            coEvery {
                billingRepository.getSubscription()
            } returns SubscriptionResult.Success(
                subscription = createSubscriptionInfo(
                    status = PremiumSubscriptionStatus.ACTIVE,
                ),
            ) andThen SubscriptionResult.Success(
                subscription = createSubscriptionInfo(
                    status = PremiumSubscriptionStatus.PAST_DUE,
                ),
            )
            val manager = createManager()
            manager.subscriptionStatusStateFlow.test {
                assertEquals(
                    SubscriptionStatusState.Available(
                        status = PremiumSubscriptionStatus.ACTIVE,
                    ),
                    awaitItem(),
                )
                mutablePremiumStatusChangedFlow.tryEmit(
                    PremiumStatusChangedData(
                        userId = ACTIVE_USER_ID,
                        isPremium = true,
                    ),
                )
                assertEquals(
                    SubscriptionStatusState.Available(
                        status = PremiumSubscriptionStatus.PAST_DUE,
                    ),
                    awaitItem(),
                )
            }
        }

    @Test
    fun `subscriptionStatusStateFlow updates when BillingRepository getSubscriptionFlow emits`() =
        runTest {
            fakeAuthDiskSource.userState = userStateJsonWith(
                account = createAccountJson(hasPremiumPersonally = true),
            )
            coEvery {
                billingRepository.getSubscription()
            } returns SubscriptionResult.Success(
                subscription = createSubscriptionInfo(
                    status = PremiumSubscriptionStatus.ACTIVE,
                ),
            )
            val manager = createManager()
            manager.subscriptionStatusStateFlow.test {
                assertEquals(
                    SubscriptionStatusState.Available(status = PremiumSubscriptionStatus.ACTIVE),
                    awaitItem(),
                )
                // A getSubscription() call from elsewhere re-emits through the shared flow.
                mutableSubscriptionResultFlow.emit(
                    SubscriptionResult.Success(
                        subscription = createSubscriptionInfo(
                            status = PremiumSubscriptionStatus.PAST_DUE,
                        ),
                    ),
                )
                assertEquals(
                    SubscriptionStatusState.Available(status = PremiumSubscriptionStatus.PAST_DUE),
                    awaitItem(),
                )
            }
        }

    @Test
    fun `banner ineligible when account is premium and status is ACTIVE`() = runTest {
        fakeAuthDiskSource.userState = userStateJsonWith(
            account = createAccountJson(hasPremiumPersonally = true),
        )
        coEvery {
            billingRepository.getSubscription()
        } returns SubscriptionResult.Success(
            subscription = createSubscriptionInfo(status = PremiumSubscriptionStatus.ACTIVE),
        )
        val manager = createManager()
        manager.premiumCardStateFlow.test {
            assertEquals(PremiumCard.NONE, awaitItem())
        }
    }

    @Test
    fun `premium account with an EXPIRED or PAUSED status should emit UPGRADE`() = runTest {
        listOf(
            PremiumSubscriptionStatus.EXPIRED,
            PremiumSubscriptionStatus.PAUSED,
        ).forEach { status ->
            fakeAuthDiskSource.userState = userStateJsonWith(
                account = createAccountJson(hasPremiumPersonally = true),
            )
            coEvery {
                billingRepository.getSubscription()
            } returns SubscriptionResult.Success(
                subscription = createSubscriptionInfo(status = status),
            )
            val manager = createManager()
            manager.premiumCardStateFlow.test {
                assertEquals(
                    PremiumCard.UPGRADE,
                    awaitItem(),
                    "Expected UPGRADE for status=$status",
                )
            }
        }
    }

    @Test
    fun `premium account with a payment-trouble status should emit NEEDS_ATTENTION`() = runTest {
        listOf(
            PremiumSubscriptionStatus.PAST_DUE,
            PremiumSubscriptionStatus.UPDATE_PAYMENT,
        ).forEach { status ->
            fakeAuthDiskSource.userState = userStateJsonWith(
                account = createAccountJson(hasPremiumPersonally = true),
            )
            coEvery {
                billingRepository.getSubscription()
            } returns SubscriptionResult.Success(
                subscription = createSubscriptionInfo(status = status),
            )
            val manager = createManager()
            manager.premiumCardStateFlow.test {
                assertEquals(
                    PremiumCard.NEEDS_ATTENTION,
                    awaitItem(),
                    "Expected NEEDS_ATTENTION for status=$status",
                )
            }
        }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `premium account with a payment-trouble status emits NEEDS_ATTENTION when billing unsupported`() =
        runTest {
            // The NEEDS_ATTENTION card is not gated on in-app billing support (unlike the UPGRADE
            // card) — the user must resolve the payment issue regardless of platform billing.
            mutableIsInAppBillingSupportedFlow.value = false
            listOf(
                PremiumSubscriptionStatus.PAST_DUE,
                PremiumSubscriptionStatus.UPDATE_PAYMENT,
            ).forEach { status ->
                fakeAuthDiskSource.userState = userStateJsonWith(
                    account = createAccountJson(hasPremiumPersonally = true),
                )
                coEvery {
                    billingRepository.getSubscription()
                } returns SubscriptionResult.Success(
                    subscription = createSubscriptionInfo(status = status),
                )
                val manager = createManager()
                manager.premiumCardStateFlow.test {
                    assertEquals(
                        PremiumCard.NEEDS_ATTENTION,
                        awaitItem(),
                        "Expected NEEDS_ATTENTION for status=$status",
                    )
                }
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `premium account with an ACTIVE, CANCELED, or PENDING_CANCELLATION status should emit NONE`() =
        runTest {
            listOf(
                PremiumSubscriptionStatus.ACTIVE,
                PremiumSubscriptionStatus.CANCELED,
                PremiumSubscriptionStatus.PENDING_CANCELLATION,
            ).forEach { status ->
                fakeAuthDiskSource.userState = userStateJsonWith(
                    account = createAccountJson(hasPremiumPersonally = true),
                )
                coEvery {
                    billingRepository.getSubscription()
                } returns SubscriptionResult.Success(
                    subscription = createSubscriptionInfo(status = status),
                )
                val manager = createManager()
                manager.premiumCardStateFlow.test {
                    assertEquals(PremiumCard.NONE, awaitItem(), "Expected NONE for status=$status")
                }
            }
        }

    @Test
    fun `banner ineligible when account is premium and substate is still loading`() = runTest {
        fakeAuthDiskSource.userState = userStateJsonWith(
            account = createAccountJson(hasPremiumPersonally = true),
        )
        coEvery {
            billingRepository.getSubscription()
        } coAnswers {
            kotlinx.coroutines.awaitCancellation()
        }
        val manager = createManager()
        manager.premiumCardStateFlow.test {
            // Loading is not treated as a trouble state so a premium user is still effectively
            // premium during the initial fetch.
            assertEquals(PremiumCard.NONE, awaitItem())
        }
    }
    @Test
    fun `premiumTrialStateFlow should emit None when the user has no trial`() = runTest {
        val manager = createManager()
        manager.premiumTrialStateFlow.test {
            assertEquals(PremiumTrialState.None, awaitItem())
        }
    }

    @Test
    fun `premiumTrialStateFlow should follow the reverse Premium trial feature flag`() = runTest {
        val trialEndDate = fixedClock.instant().plus(Duration.ofDays(10))
        mutableReversePremiumTrialFlagFlow.value = false
        fakeAuthDiskSource.userState = userStateJsonWith(
            account = createAccountJson(premiumTrialEndDate = trialEndDate),
        )
        val manager = createManager()
        manager.premiumTrialStateFlow.test {
            // Off from the start: the stored end date is ignored.
            assertEquals(PremiumTrialState.None, awaitItem())

            // Turning it on takes effect without a sync, since the stored date was kept.
            mutableReversePremiumTrialFlagFlow.value = true
            assertEquals(
                PremiumTrialState.Active(endDate = trialEndDate, daysRemaining = 10),
                awaitItem(),
            )

            // Turning it off again takes the trial away.
            mutableReversePremiumTrialFlagFlow.value = false
            assertEquals(PremiumTrialState.None, awaitItem())
        }
    }

    @Test
    fun `premiumTrialStateFlow should emit Active with the days remaining rounded up`() =
        runTest {
            val now = fixedClock.instant()
            val manager = createManager()
            manager.premiumTrialStateFlow.test {
                assertEquals(PremiumTrialState.None, awaitItem())

                val startedLastDay = now.plus(Duration.ofDays(29)).plusSeconds(1)
                fakeAuthDiskSource.userState = userStateJsonWith(
                    account = createAccountJson(premiumTrialEndDate = startedLastDay),
                )
                assertEquals(
                    PremiumTrialState.Active(endDate = startedLastDay, daysRemaining = 30),
                    awaitItem(),
                )

                val fiveDaysExactly = now.plus(Duration.ofDays(5))
                fakeAuthDiskSource.userState = userStateJsonWith(
                    account = createAccountJson(premiumTrialEndDate = fiveDaysExactly),
                )
                assertEquals(
                    PremiumTrialState.Active(endDate = fiveDaysExactly, daysRemaining = 5),
                    awaitItem(),
                )

                val oneSecondLeft = now.plusSeconds(1)
                fakeAuthDiskSource.userState = userStateJsonWith(
                    account = createAccountJson(premiumTrialEndDate = oneSecondLeft),
                )
                assertEquals(
                    PremiumTrialState.Active(endDate = oneSecondLeft, daysRemaining = 1),
                    awaitItem(),
                )
            }
        }

    @Test
    fun `premiumTrialStateFlow should emit Ended once the end date has been reached`() = runTest {
        val trialEndDate = fixedClock.instant()
        fakeAuthDiskSource.userState = userStateJsonWith(
            account = createAccountJson(premiumTrialEndDate = trialEndDate),
        )
        val manager = createManager()
        manager.premiumTrialStateFlow.test {
            assertEquals(PremiumTrialState.Ended(endDate = trialEndDate), awaitItem())
        }
    }

    @Test
    fun `premiumTrialStateFlow should emit None when the user has bought Premium`() = runTest {
        fakeAuthDiskSource.userState = userStateJsonWith(
            account = createAccountJson(
                hasPremiumPersonally = true,
                premiumTrialEndDate = fixedClock.instant().plus(Duration.ofDays(10)),
            ),
        )
        val manager = createManager()
        manager.premiumTrialStateFlow.test {
            assertEquals(PremiumTrialState.None, awaitItem())
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `premiumTrialStateFlow should count down and end as time passes`() = runTest {
        var now = fixedClock.instant()
        val movingClock = mockk<Clock> {
            every { instant() } answers { now }
        }
        val trialEndDate = now.plus(Duration.ofHours(36))
        fakeAuthDiskSource.userState = userStateJsonWith(
            account = createAccountJson(premiumTrialEndDate = trialEndDate),
        )
        val manager = PremiumStateManagerImpl(
            authDiskSource = fakeAuthDiskSource,
            billingRepository = billingRepository,
            settingsDiskSource = fakeSettingsDiskSource,
            vaultRepository = vaultRepository,
            featureFlagManager = featureFlagManager,
            environmentRepository = fakeEnvironmentRepository,
            pushManager = pushManager,
            clock = movingClock,
            dispatcherManager = FakeDispatcherManager(
                unconfined = UnconfinedTestDispatcher(testScheduler),
            ),
        )
        assertEquals(
            PremiumTrialState.Active(endDate = trialEndDate, daysRemaining = 2),
            manager.premiumTrialStateFlow.value,
        )

        // 12 hours in, a full day is left.
        now = now.plus(Duration.ofHours(12)).plusMillis(1)
        testScheduler.advanceTimeBy(delayTimeMillis = Duration.ofHours(12).toMillis() + 1L)
        testScheduler.runCurrent()
        assertEquals(
            PremiumTrialState.Active(endDate = trialEndDate, daysRemaining = 1),
            manager.premiumTrialStateFlow.value,
        )

        now = trialEndDate.plusMillis(1)
        testScheduler.advanceTimeBy(delayTimeMillis = Duration.ofHours(24).toMillis() + 1L)
        testScheduler.runCurrent()
        assertEquals(
            PremiumTrialState.Ended(endDate = trialEndDate),
            manager.premiumTrialStateFlow.value,
        )
    }

    @Suppress("MaxLineLength")
    @Test
    fun `shouldShowPremiumTrialWelcomeFlow should emit true only for an active trial not yet welcomed`() =
        runTest {
            val manager = createManager()
            manager.shouldShowPremiumTrialWelcomeFlow.test {
                // No trial.
                assertFalse(awaitItem())

                fakeAuthDiskSource.userState = userStateJsonWith(
                    account = createAccountJson(
                        premiumTrialEndDate = fixedClock.instant().plus(Duration.ofDays(10)),
                    ),
                )
                assertTrue(awaitItem())

                manager.markPremiumTrialWelcomeShown()
                assertFalse(awaitItem())
                fakeSettingsDiskSource.assertPremiumTrialWelcomeShown(
                    userId = ACTIVE_USER_ID,
                    expected = true,
                )
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `shouldShowPremiumTrialWelcomeFlow should emit false with 5 days or fewer remaining`() =
        runTest {
            val now = fixedClock.instant()
            fakeAuthDiskSource.userState = userStateJsonWith(
                account = createAccountJson(premiumTrialEndDate = now.plus(Duration.ofDays(5))),
            )
            val manager = createManager()
            manager.shouldShowPremiumTrialWelcomeFlow.test {
                assertFalse(awaitItem())

                // A sixth day has started, so the welcome is still worth showing.
                fakeAuthDiskSource.userState = userStateJsonWith(
                    account = createAccountJson(
                        premiumTrialEndDate = now.plus(Duration.ofDays(5)).plusSeconds(1),
                    ),
                )
                assertTrue(awaitItem())
            }
        }

    @Test
    fun `shouldShowPremiumTrialWelcomeFlow should emit false once the trial has ended`() =
        runTest {
            fakeAuthDiskSource.userState = userStateJsonWith(
                account = createAccountJson(premiumTrialEndDate = fixedClock.instant()),
            )
            val manager = createManager()
            manager.shouldShowPremiumTrialWelcomeFlow.test {
                assertFalse(awaitItem())
            }
        }

    @Test
    fun `upgradeLifecycleStateFlow should stay Free for a user in a reverse Premium trial`() =
        runTest {
            fakeAuthDiskSource.userState = userStateJsonWith(
                account = createAccountJson(
                    premiumTrialEndDate = fixedClock.instant().plus(Duration.ofDays(10)),
                ),
            )
            val manager = createManager()
            manager.upgradeLifecycleStateFlow.test {
                assertEquals(UpgradeLifecycleState.Free, awaitItem())
            }
        }

    @Test
    fun `premiumTrialRowStateFlow should emit None when the user has no trial`() = runTest {
        val manager = createManager()
        manager.premiumTrialRowStateFlow.test {
            assertEquals(PremiumTrialRowState.None, awaitItem())
        }
    }

    @Suppress("MaxLineLength")
    @Test
    fun `premiumTrialRowStateFlow should emit Active with the days remaining for a Free user in an active trial`() =
        runTest {
            // Neither the item count nor in-app billing support affects the row.
            mutableVaultDataStateFlow.value = DataState.Loaded(
                createVaultDataWithItemCount(count = 0),
            )
            mutableIsInAppBillingSupportedFlow.value = false
            fakeAuthDiskSource.userState = userStateJsonWith(
                account = createAccountJson(
                    premiumTrialEndDate = fixedClock.instant().plus(Duration.ofDays(30)),
                ),
            )
            val manager = createManager()
            manager.premiumTrialRowStateFlow.test {
                assertEquals(PremiumTrialRowState.Active(daysRemaining = 30), awaitItem())
            }
        }

    @Test
    fun `premiumTrialRowStateFlow should emit EndingSoon with 5 days or fewer remaining`() =
        runTest {
            val now = fixedClock.instant()
            fakeAuthDiskSource.userState = userStateJsonWith(
                account = createAccountJson(premiumTrialEndDate = now.plus(Duration.ofDays(6))),
            )
            val manager = createManager()
            manager.premiumTrialRowStateFlow.test {
                assertEquals(PremiumTrialRowState.Active(daysRemaining = 6), awaitItem())

                fakeAuthDiskSource.userState = userStateJsonWith(
                    account = createAccountJson(premiumTrialEndDate = now.plus(Duration.ofDays(5))),
                )
                assertEquals(PremiumTrialRowState.EndingSoon(daysRemaining = 5), awaitItem())

                fakeAuthDiskSource.userState = userStateJsonWith(
                    account = createAccountJson(premiumTrialEndDate = now.plusSeconds(1)),
                )
                assertEquals(PremiumTrialRowState.EndingSoon(daysRemaining = 1), awaitItem())
            }
        }

    @Test
    fun `premiumTrialRowStateFlow should emit Ended once the trial has ended`() = runTest {
        fakeAuthDiskSource.userState = userStateJsonWith(
            account = createAccountJson(premiumTrialEndDate = fixedClock.instant()),
        )
        val manager = createManager()
        manager.premiumTrialRowStateFlow.test {
            assertEquals(PremiumTrialRowState.Ended, awaitItem())
        }
    }

    @Test
    fun `premiumTrialRowStateFlow should emit None 7 days after the trial has ended`() = runTest {
        fakeAuthDiskSource.userState = userStateJsonWith(
            account = createAccountJson(
                premiumTrialEndDate = fixedClock.instant().minus(Duration.ofDays(7)),
            ),
        )
        val manager = createManager()
        manager.premiumTrialRowStateFlow.test {
            assertEquals(PremiumTrialRowState.None, awaitItem())
        }
    }

    @Test
    fun `premiumTrialRowStateFlow should emit None once the end of the trial is acknowledged`() =
        runTest {
            fakeAuthDiskSource.userState = userStateJsonWith(
                account = createAccountJson(premiumTrialEndDate = fixedClock.instant()),
            )
            val manager = createManager()
            manager.premiumTrialRowStateFlow.test {
                assertEquals(PremiumTrialRowState.Ended, awaitItem())

                manager.acknowledgePremiumTrialEnd()
                assertEquals(PremiumTrialRowState.None, awaitItem())
                fakeSettingsDiskSource.assertPremiumTrialEndAcknowledged(
                    userId = ACTIVE_USER_ID,
                    expected = true,
                )
            }
        }

    @Test
    fun `premiumTrialRowStateFlow should emit None while an upgrade is pending`() = runTest {
        fakeAuthDiskSource.userState = userStateJsonWith(
            account = createAccountJson(
                premiumTrialEndDate = fixedClock.instant().plus(Duration.ofDays(30)),
            ),
        )
        val manager = createManager()
        manager.premiumTrialRowStateFlow.test {
            assertEquals(PremiumTrialRowState.Active(daysRemaining = 30), awaitItem())

            fakeSettingsDiskSource.storePremiumUpgradePending(
                userId = ACTIVE_USER_ID,
                isPending = true,
            )
            assertEquals(PremiumTrialRowState.None, awaitItem())
        }
    }

    @Test
    fun `premiumTrialRowStateFlow should emit None for a user with Premium from an organization`() =
        runTest {
            fakeAuthDiskSource.userState = userStateJsonWith(
                account = createAccountJson(
                    hasPremiumFromOrganization = true,
                    premiumTrialEndDate = fixedClock.instant().plus(Duration.ofDays(30)),
                ),
            )
            val manager = createManager()
            manager.premiumTrialRowStateFlow.test {
                assertEquals(PremiumTrialRowState.None, awaitItem())
            }
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `premiumTrialRowStateFlow should count down, end and disappear as time passes`() =
        runTest {
            var now = fixedClock.instant()
            val movingClock = mockk<Clock> {
                every { instant() } answers { now }
            }
            val trialEndDate = now.plus(Duration.ofHours(36))
            fakeAuthDiskSource.userState = userStateJsonWith(
                account = createAccountJson(premiumTrialEndDate = trialEndDate),
            )
            val manager = createManager(
                clock = movingClock,
                dispatcherManager = FakeDispatcherManager(
                    unconfined = UnconfinedTestDispatcher(testScheduler),
                ),
            )
            assertEquals(
                PremiumTrialRowState.EndingSoon(daysRemaining = 2),
                manager.premiumTrialRowStateFlow.value,
            )

            now = now.plus(Duration.ofHours(12)).plusMillis(1)
            testScheduler.advanceTimeBy(delayTimeMillis = Duration.ofHours(12).toMillis() + 1L)
            testScheduler.runCurrent()
            assertEquals(
                PremiumTrialRowState.EndingSoon(daysRemaining = 1),
                manager.premiumTrialRowStateFlow.value,
            )

            now = trialEndDate.plusMillis(1)
            testScheduler.advanceTimeBy(delayTimeMillis = Duration.ofHours(24).toMillis() + 1L)
            testScheduler.runCurrent()
            assertEquals(PremiumTrialRowState.Ended, manager.premiumTrialRowStateFlow.value)

            // The ended row goes away 7 days after the trial ended, without a sync.
            now = trialEndDate.plus(Duration.ofDays(7)).plusMillis(1)
            testScheduler.advanceTimeBy(delayTimeMillis = Duration.ofDays(7).toMillis())
            testScheduler.runCurrent()
            assertEquals(PremiumTrialRowState.None, manager.premiumTrialRowStateFlow.value)
        }

    @Test
    fun `premiumCardStateFlow should emit NONE, not UPGRADE, while the trial row is shown`() =
        runTest {
            fakeAuthDiskSource.userState = userStateJsonWith(
                account = createAccountJson(
                    premiumTrialEndDate = fixedClock.instant().plus(Duration.ofDays(30)),
                ),
            )
            val manager = createManager()
            manager.premiumCardStateFlow.test {
                assertEquals(PremiumCard.NONE, awaitItem())

                fakeAuthDiskSource.userState = userStateJsonWith(
                    account = createAccountJson(
                        premiumTrialEndDate = fixedClock.instant().plus(Duration.ofDays(2)),
                    ),
                )
                fakeAuthDiskSource.userState = userStateJsonWith(
                    account = createAccountJson(premiumTrialEndDate = fixedClock.instant()),
                )
                expectNoEvents()
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `premiumCardStateFlow should emit UPGRADE once the end of the trial is acknowledged`() =
        runTest {
            fakeAuthDiskSource.userState = userStateJsonWith(
                account = createAccountJson(premiumTrialEndDate = fixedClock.instant()),
            )
            val manager = createManager()
            manager.premiumCardStateFlow.test {
                assertEquals(PremiumCard.NONE, awaitItem())

                manager.acknowledgePremiumTrialEnd()
                assertEquals(PremiumCard.UPGRADE, awaitItem())
            }
        }

    @Test
    fun `premiumCardStateFlow should emit UPGRADE 7 days after the trial has ended`() = runTest {
        fakeAuthDiskSource.userState = userStateJsonWith(
            account = createAccountJson(
                premiumTrialEndDate = fixedClock.instant().minus(Duration.ofDays(8)),
            ),
        )
        val manager = createManager()
        manager.premiumCardStateFlow.test {
            assertEquals(PremiumCard.UPGRADE, awaitItem())
        }
    }

    @Test
    fun `isPremiumTrialEndAcknowledgedFlow should follow acknowledgePremiumTrialEnd`() = runTest {
        val manager = createManager()
        manager.isPremiumTrialEndAcknowledgedFlow.test {
            assertFalse(awaitItem())

            manager.acknowledgePremiumTrialEnd()
            assertTrue(awaitItem())
        }
    }

    @Test
    fun `isPremiumTrialEndAcknowledgedFlow should start from the stored value`() {
        fakeSettingsDiskSource.storePremiumTrialEndAcknowledged(
            userId = ACTIVE_USER_ID,
            isAcknowledged = true,
        )
        val manager = createManager()
        assertTrue(manager.isPremiumTrialEndAcknowledgedFlow.value)
    }

    @Suppress("MaxLineLength")
    @Test
    fun `shouldShowPremiumTrialFreePlanDialogFlow should emit true once the end is acknowledged until the dialog is shown`() =
        runTest {
            fakeAuthDiskSource.userState = userStateJsonWith(
                account = createAccountJson(premiumTrialEndDate = fixedClock.instant()),
            )
            val manager = createManager()
            manager.shouldShowPremiumTrialFreePlanDialogFlow.test {
                assertFalse(awaitItem())

                manager.acknowledgePremiumTrialEnd()
                assertTrue(awaitItem())

                manager.markPremiumTrialFreePlanDialogShown()
                assertFalse(awaitItem())
                fakeSettingsDiskSource.assertPremiumTrialFreePlanDialogShown(
                    userId = ACTIVE_USER_ID,
                    expected = true,
                )
            }
        }

    @Test
    fun `shouldShowPremiumTrialFreePlanDialogFlow should emit false with no active user`() =
        runTest {
            fakeAuthDiskSource.userState = null
            val manager = createManager()
            manager.shouldShowPremiumTrialFreePlanDialogFlow.test {
                assertFalse(awaitItem())
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `shouldShowPremiumTrialLastDayDialogFlow should emit true only on the last day until it is shown`() =
        runTest {
            val now = fixedClock.instant()
            val manager = createManager()
            manager.shouldShowPremiumTrialLastDayDialogFlow.test {
                // No trial.
                assertFalse(awaitItem())

                // 2 days left.
                fakeAuthDiskSource.userState = userStateJsonWith(
                    account = createAccountJson(premiumTrialEndDate = now.plus(Duration.ofDays(2))),
                )
                expectNoEvents()

                // 1 day left.
                fakeAuthDiskSource.userState = userStateJsonWith(
                    account = createAccountJson(premiumTrialEndDate = now.plus(Duration.ofDays(1))),
                )
                assertTrue(awaitItem())

                manager.markPremiumTrialLastDayDialogShown()
                assertFalse(awaitItem())
                fakeSettingsDiskSource.assertPremiumTrialLastDayDialogShown(
                    userId = ACTIVE_USER_ID,
                    expected = true,
                )
            }
        }

    @Test
    fun `shouldShowPremiumTrialLastDayDialogFlow should emit false once the trial has ended`() =
        runTest {
            fakeAuthDiskSource.userState = userStateJsonWith(
                account = createAccountJson(premiumTrialEndDate = fixedClock.instant()),
            )
            val manager = createManager()
            manager.shouldShowPremiumTrialLastDayDialogFlow.test {
                assertFalse(awaitItem())
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `shouldShowPremiumTrialLastDayDialogFlow should emit false while an upgrade is pending and once Premium is bought`() =
        runTest {
            val lastDay = fixedClock.instant().plus(Duration.ofHours(12))
            fakeAuthDiskSource.userState = userStateJsonWith(
                account = createAccountJson(premiumTrialEndDate = lastDay),
            )
            val manager = createManager()
            manager.shouldShowPremiumTrialLastDayDialogFlow.test {
                assertTrue(awaitItem())

                manager.markPremiumUpgradePending(userId = ACTIVE_USER_ID)
                assertFalse(awaitItem())

                fakeAuthDiskSource.userState = userStateJsonWith(
                    account = createAccountJson(
                        hasPremiumPersonally = true,
                        premiumTrialEndDate = lastDay,
                    ),
                )
                expectNoEvents()
            }
        }

    @Test
    fun `shouldShowPremiumTrialLastDayDialogFlow should emit false with no active user`() =
        runTest {
            fakeAuthDiskSource.userState = null
            val manager = createManager()
            manager.shouldShowPremiumTrialLastDayDialogFlow.test {
                assertFalse(awaitItem())
            }
        }

    @Test
    fun `markPremiumTrialLastDayDialogShown with no active user is a no-op`() {
        fakeAuthDiskSource.userState = null
        val manager = createManager()
        manager.markPremiumTrialLastDayDialogShown()
        fakeSettingsDiskSource.assertPremiumTrialLastDayDialogShown(
            userId = ACTIVE_USER_ID,
            expected = null,
        )
    }

    @Test
    fun `acknowledgePremiumTrialEnd with no active user is a no-op`() {
        fakeAuthDiskSource.userState = null
        val manager = createManager()
        manager.acknowledgePremiumTrialEnd()
        fakeSettingsDiskSource.assertPremiumTrialEndAcknowledged(
            userId = ACTIVE_USER_ID,
            expected = null,
        )
    }

    @Test
    fun `markPremiumTrialFreePlanDialogShown with no active user is a no-op`() {
        fakeAuthDiskSource.userState = null
        val manager = createManager()
        manager.markPremiumTrialFreePlanDialogShown()
        fakeSettingsDiskSource.assertPremiumTrialFreePlanDialogShown(
            userId = ACTIVE_USER_ID,
            expected = null,
        )
    }

    @Test
    fun `isInAppUpgradeAvailableFlow should follow in-app billing support`() = runTest {
        val manager = createManager()
        manager.isInAppUpgradeAvailableFlow.test {
            assertTrue(awaitItem())
            mutableIsInAppBillingSupportedFlow.value = false
            assertFalse(awaitItem())
        }
    }
}

private fun createSubscriptionInfo(
    status: PremiumSubscriptionStatus,
): SubscriptionInfo = SubscriptionInfo(
    status = status,
    cadence = PlanCadence.ANNUALLY,
    seatsCost = java.math.BigDecimal("19.80"),
    storageCost = null,
    discountAmount = null,
    estimatedTax = java.math.BigDecimal.ZERO,
    nextChargeTotal = java.math.BigDecimal("19.80"),
    nextCharge = null,
    cancelAt = null,
    canceledDate = null,
    suspensionDate = null,
    gracePeriodDays = null,
)

/**
 * Creates [VaultData] with the given number of non-deleted cipher items.
 */
private fun createVaultDataWithItemCount(count: Int): VaultData = VaultData(
    decryptCipherListResult = DecryptCipherListResult(
        successes = (1..count).map { createMockCipherListView(number = it) },
        failures = emptyList(),
    ),
    collectionViewList = emptyList(),
    folderViewList = emptyList(),
    sendViewList = emptyList(),
)

private const val ACTIVE_USER_ID = "activeUserId"
private const val FIXED_DATETIME = "2023-10-27T12:00:00Z"
private val DEFAULT_CREATION_DATE: Instant = Instant.parse("2023-10-01T12:00:00Z")

/**
 * Builds an [AccountJson] for tests, defaulting to a non-premium account whose creation date is
 * old enough to satisfy the banner's account-age gate.
 */
private fun createAccountJson(
    userId: String = ACTIVE_USER_ID,
    hasPremiumPersonally: Boolean = false,
    hasPremiumFromOrganization: Boolean = false,
    creationDate: Instant? = DEFAULT_CREATION_DATE,
    premiumTrialEndDate: Instant? = null,
): AccountJson = AccountJson(
    profile = AccountJson.Profile(
        userId = userId,
        email = "active@bitwarden.com",
        isEmailVerified = true,
        isTwoFactorEnabled = false,
        name = "Active User",
        stamp = null,
        organizationId = null,
        avatarColorHex = "#aa00aa",
        hasPremiumPersonally = hasPremiumPersonally,
        hasPremiumFromOrganization = hasPremiumFromOrganization,
        forcePasswordResetReason = null,
        kdfType = null,
        kdfIterations = null,
        kdfMemory = null,
        kdfParallelism = null,
        userDecryptionOptions = null,
        creationDate = creationDate,
        premiumTrialEndDate = premiumTrialEndDate,
    ),
    settings = AccountJson.Settings(environmentUrlData = EnvironmentUrlDataJson.DEFAULT_US),
)

/**
 * Builds a [UserStateJson] whose active account is [account], keyed by `userId`.
 */
private fun userStateJsonWith(account: AccountJson): UserStateJson = UserStateJson(
    activeUserId = account.profile.userId,
    accounts = mapOf(account.profile.userId to account),
)

private val DEFAULT_ACTIVE_ACCOUNT_JSON: AccountJson = createAccountJson()
private val DEFAULT_USER_STATE_JSON: UserStateJson =
    userStateJsonWith(account = DEFAULT_ACTIVE_ACCOUNT_JSON)
