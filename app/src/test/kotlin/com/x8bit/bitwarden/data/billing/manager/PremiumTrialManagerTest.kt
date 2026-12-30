package com.x8bit.bitwarden.data.billing.manager

import app.cash.turbine.test
import com.bitwarden.core.data.manager.dispatcher.DispatcherManager
import com.bitwarden.core.data.manager.dispatcher.FakeDispatcherManager
import com.bitwarden.core.data.manager.model.FlagKey
import com.bitwarden.data.datasource.disk.model.EnvironmentUrlDataJson
import com.bitwarden.data.manager.appstate.FakeAppStateManager
import com.bitwarden.data.manager.appstate.model.AppForegroundState
import com.x8bit.bitwarden.data.auth.datasource.disk.model.AccountJson
import com.x8bit.bitwarden.data.auth.datasource.disk.model.UserStateJson
import com.x8bit.bitwarden.data.auth.datasource.disk.util.FakeAuthDiskSource
import com.x8bit.bitwarden.data.billing.model.PremiumTrialPrompt
import com.x8bit.bitwarden.data.billing.model.PremiumTrialRowState
import com.x8bit.bitwarden.data.billing.repository.model.PremiumTrialState
import com.x8bit.bitwarden.data.billing.repository.model.SubscriptionStatusState
import com.x8bit.bitwarden.data.billing.repository.model.UpgradeLifecycleState
import com.x8bit.bitwarden.data.platform.datasource.disk.util.FakeSettingsDiskSource
import com.x8bit.bitwarden.data.platform.manager.FeatureFlagManager
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

@Suppress("LargeClass")
class PremiumTrialManagerTest {

    private val fixedClock: Clock = Clock.fixed(Instant.parse(FIXED_DATETIME), ZoneOffset.UTC)

    private val fakeAuthDiskSource = FakeAuthDiskSource().apply {
        userState = userStateJsonWith(account = createAccountJson())
    }

    private val fakeSettingsDiskSource = FakeSettingsDiskSource()

    private val mutableReversePremiumTrialFlagFlow = MutableStateFlow(true)
    private val featureFlagManager: FeatureFlagManager = mockk {
        every {
            getFeatureFlag(FlagKey.ReversePremiumTrial)
        } answers { mutableReversePremiumTrialFlagFlow.value }
        every {
            getFeatureFlagFlow(FlagKey.ReversePremiumTrial)
        } returns mutableReversePremiumTrialFlagFlow
    }

    private val mutableUpgradeLifecycleStateFlow =
        MutableStateFlow<UpgradeLifecycleState>(UpgradeLifecycleState.Free)
    private val premiumStateManager: PremiumStateManager = mockk {
        every { upgradeLifecycleStateFlow } returns mutableUpgradeLifecycleStateFlow
    }

    private val fakeAppStateManager = FakeAppStateManager()

    private val dispatcherManager = FakeDispatcherManager()

    private fun createManager(
        clock: Clock = fixedClock,
        dispatcherManager: DispatcherManager = this.dispatcherManager,
    ): PremiumTrialManagerImpl = PremiumTrialManagerImpl(
        authDiskSource = fakeAuthDiskSource,
        settingsDiskSource = fakeSettingsDiskSource,
        featureFlagManager = featureFlagManager,
        premiumStateManager = premiumStateManager,
        appStateManager = fakeAppStateManager,
        clock = clock,
        dispatcherManager = dispatcherManager,
    )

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

            // Turning it on takes effect without a sync.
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
    fun `premiumTrialStateFlow should count a 25 hour day as one day when daylight saving ends`() {
        // Clocks in New York go back an hour on 2023-11-05.
        val clock = Clock.fixed(Instant.parse("2023-11-04T16:00:00Z"), NEW_YORK)
        val sameTimeNextDay = Instant.parse("2023-11-05T17:00:00Z")
        fakeAuthDiskSource.userState = userStateJsonWith(
            account = createAccountJson(premiumTrialEndDate = sameTimeNextDay),
        )

        assertEquals(
            PremiumTrialState.Active(endDate = sameTimeNextDay, daysRemaining = 1),
            createManager(clock = clock).premiumTrialStateFlow.value,
        )
    }

    @Test
    fun `premiumTrialStateFlow should count past a 23 hour day when daylight saving starts`() {
        // Clocks in New York go forward an hour on 2024-03-10.
        val clock = Clock.fixed(Instant.parse("2024-03-09T17:00:00Z"), NEW_YORK)
        val halfAnHourIntoSecondDay = Instant.parse("2024-03-10T16:30:00Z")
        fakeAuthDiskSource.userState = userStateJsonWith(
            account = createAccountJson(premiumTrialEndDate = halfAnHourIntoSecondDay),
        )

        assertEquals(
            PremiumTrialState.Active(endDate = halfAnHourIntoSecondDay, daysRemaining = 2),
            createManager(clock = clock).premiumTrialStateFlow.value,
        )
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

    @Test
    fun `premiumTrialStateFlow should emit None when the user has Premium from an organization`() =
        runTest {
            fakeAuthDiskSource.userState = userStateJsonWith(
                account = createAccountJson(
                    hasPremiumFromOrganization = true,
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
            every { zone } returns ZoneOffset.UTC
        }
        val trialEndDate = now.plus(Duration.ofHours(36))
        fakeAuthDiskSource.userState = userStateJsonWith(
            account = createAccountJson(premiumTrialEndDate = trialEndDate),
        )
        val manager = PremiumTrialManagerImpl(
            authDiskSource = fakeAuthDiskSource,
            settingsDiskSource = fakeSettingsDiskSource,
            featureFlagManager = featureFlagManager,
            premiumStateManager = premiumStateManager,
            appStateManager = fakeAppStateManager,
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

    @Test
    fun `premiumTrialLengthDaysFlow should emit the days from creation to trial end`() =
        runTest {
            val manager = createManager()
            manager.premiumTrialLengthDaysFlow.test {
                // No trial.
                assertNull(awaitItem())

                fakeAuthDiskSource.userState = userStateJsonWith(
                    account = createAccountJson(
                        premiumTrialEndDate = DEFAULT_CREATION_DATE.plus(Duration.ofDays(14)),
                    ),
                )
                assertEquals(14, awaitItem())

                // A few hours either way still counts as the nearest whole day.
                fakeAuthDiskSource.userState = userStateJsonWith(
                    account = createAccountJson(
                        premiumTrialEndDate = DEFAULT_CREATION_DATE
                            .plus(Duration.ofDays(45))
                            .minus(Duration.ofHours(3)),
                    ),
                )
                assertEquals(45, awaitItem())
            }
        }

    @Test
    fun `premiumTrialLengthDaysFlow should emit null and hide the welcome when it is unknown`() =
        runTest {
            fakeAuthDiskSource.userState = userStateJsonWith(
                account = createAccountJson(
                    creationDate = null,
                    premiumTrialEndDate = fixedClock.instant().plus(Duration.ofDays(10)),
                ),
            )
            val manager = createManager()
            assertNull(manager.premiumTrialLengthDaysFlow.value)
            assertEquals(PremiumTrialPrompt.NONE, manager.premiumTrialPromptStateFlow.value)

            // An end date at or before the creation date is not a usable length.
            fakeAuthDiskSource.userState = userStateJsonWith(
                account = createAccountJson(premiumTrialEndDate = DEFAULT_CREATION_DATE),
            )
            assertNull(manager.premiumTrialLengthDaysFlow.value)
        }

    @Suppress("MaxLineLength")
    @Test
    fun `premiumTrialPromptStateFlow should emit WELCOME only for an active trial not yet welcomed`() =
        runTest {
            val manager = createManager()
            manager.premiumTrialPromptStateFlow.test {
                // No trial.
                assertEquals(PremiumTrialPrompt.NONE, awaitItem())

                fakeAuthDiskSource.userState = userStateJsonWith(
                    account = createAccountJson(
                        premiumTrialEndDate = fixedClock.instant().plus(Duration.ofDays(10)),
                    ),
                )
                assertEquals(PremiumTrialPrompt.WELCOME, awaitItem())

                manager.markPremiumTrialWelcomeShown()
                assertEquals(PremiumTrialPrompt.NONE, awaitItem())
                fakeSettingsDiskSource.assertPremiumTrialWelcomeShown(
                    userId = ACTIVE_USER_ID,
                    expected = true,
                )
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `premiumTrialPromptStateFlow should emit NONE when the welcome was already shown before the manager was created`() =
        runTest {
            fakeSettingsDiskSource.storePremiumTrialWelcomeShown(
                userId = ACTIVE_USER_ID,
                isShown = true,
            )
            fakeAuthDiskSource.userState = userStateJsonWith(
                account = createAccountJson(
                    premiumTrialEndDate = fixedClock.instant().plus(Duration.ofDays(10)),
                ),
            )
            val manager = createManager()
            manager.premiumTrialPromptStateFlow.test {
                assertEquals(PremiumTrialPrompt.NONE, awaitItem())
                expectNoEvents()
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `premiumTrialPromptStateFlow should emit WELCOME for the active account and mark only that account`() =
        runTest {
            val trialEndDate = fixedClock.instant().plus(Duration.ofDays(10))
            val accountA = createAccountJson(
                userId = USER_ID_A,
                premiumTrialEndDate = trialEndDate,
            )
            val accountB = createAccountJson(
                userId = USER_ID_B,
                premiumTrialEndDate = trialEndDate,
            )
            fun userStateWithActive(userId: String) = UserStateJson(
                activeUserId = userId,
                accounts = mapOf(USER_ID_A to accountA, USER_ID_B to accountB),
            )
            fakeSettingsDiskSource.storePremiumTrialWelcomeShown(
                userId = USER_ID_A,
                isShown = true,
            )
            fakeAuthDiskSource.userState = userStateWithActive(userId = USER_ID_A)
            val manager = createManager()
            manager.premiumTrialPromptStateFlow.test {
                // A was already welcomed.
                assertEquals(PremiumTrialPrompt.NONE, awaitItem())

                fakeAuthDiskSource.userState = userStateWithActive(userId = USER_ID_B)
                assertEquals(PremiumTrialPrompt.WELCOME, awaitItem())

                fakeAuthDiskSource.userState = userStateWithActive(userId = USER_ID_A)
                assertEquals(PremiumTrialPrompt.NONE, awaitItem())

                fakeAuthDiskSource.userState = userStateWithActive(userId = USER_ID_B)
                assertEquals(PremiumTrialPrompt.WELCOME, awaitItem())

                manager.markPremiumTrialWelcomeShown()
                assertEquals(PremiumTrialPrompt.NONE, awaitItem())
            }
            fakeSettingsDiskSource.assertPremiumTrialWelcomeShown(
                userId = USER_ID_A,
                expected = true,
            )
            fakeSettingsDiskSource.assertPremiumTrialWelcomeShown(
                userId = USER_ID_B,
                expected = true,
            )
        }

    @Test
    fun `premiumTrialPromptStateFlow should emit WELCOME only with more than 5 days remaining`() =
        runTest {
            val now = fixedClock.instant()
            fakeAuthDiskSource.userState = userStateJsonWith(
                account = createAccountJson(premiumTrialEndDate = now.plus(Duration.ofDays(5))),
            )
            val manager = createManager()
            manager.premiumTrialPromptStateFlow.test {
                assertEquals(PremiumTrialPrompt.NONE, awaitItem())

                // A sixth day has started.
                fakeAuthDiskSource.userState = userStateJsonWith(
                    account = createAccountJson(
                        premiumTrialEndDate = now.plus(Duration.ofDays(5)).plusSeconds(1),
                    ),
                )
                assertEquals(PremiumTrialPrompt.WELCOME, awaitItem())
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

            mutableUpgradeLifecycleStateFlow.value = UpgradeLifecycleState.UpgradePending
            assertEquals(PremiumTrialRowState.None, awaitItem())
        }
    }

    @Test
    fun `premiumTrialRowStateFlow should emit None for a user with Premium from an organization`() =
        runTest {
            fakeAuthDiskSource.userState = userStateJsonWith(
                account = createAccountJson(
                    premiumTrialEndDate = fixedClock.instant().plus(Duration.ofDays(30)),
                    hasPremiumFromOrganization = true,
                ),
            )
            mutableUpgradeLifecycleStateFlow.value = UpgradeLifecycleState.Premium(
                subscriptionStatus = SubscriptionStatusState.NoSubscription,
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
                every { zone } returns ZoneOffset.UTC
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

    @OptIn(ExperimentalCoroutinesApi::class)
    @Suppress("MaxLineLength")
    @Test
    fun `premiumTrialRowStateFlow should emit None when the app returns to the foreground 7 days after the trial has ended`() =
        runTest {
            var now = fixedClock.instant()
            val movingClock = mockk<Clock> {
                every { instant() } answers { now }
                every { zone } returns ZoneOffset.UTC
            }
            val trialEndDate = now
            fakeAuthDiskSource.userState = userStateJsonWith(
                account = createAccountJson(premiumTrialEndDate = trialEndDate),
            )
            fakeAppStateManager.appForegroundState = AppForegroundState.BACKGROUNDED
            val manager = createManager(
                clock = movingClock,
                dispatcherManager = FakeDispatcherManager(
                    unconfined = UnconfinedTestDispatcher(testScheduler),
                ),
            )
            assertEquals(PremiumTrialRowState.Ended, manager.premiumTrialRowStateFlow.value)

            // The clock moves on without the test scheduler advancing, as when asleep.
            now = trialEndDate.plus(Duration.ofDays(7))
            fakeAppStateManager.appForegroundState = AppForegroundState.FOREGROUNDED

            assertEquals(PremiumTrialRowState.None, manager.premiumTrialRowStateFlow.value)
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Suppress("MaxLineLength")
    @Test
    fun `premiumTrialRowStateFlow should emit None when the 7 days end partway through a millisecond`() =
        runTest {
            val schedulerClock = mockk<Clock> {
                every { instant() } answers {
                    fixedClock.instant().plusMillis(testScheduler.currentTime)
                }
                every { zone } returns ZoneOffset.UTC
            }
            val rowEndDate = fixedClock.instant().plusNanos(1_500_000)
            fakeAuthDiskSource.userState = userStateJsonWith(
                account = createAccountJson(
                    premiumTrialEndDate = rowEndDate.minus(Duration.ofDays(7)),
                ),
            )
            val manager = createManager(
                clock = schedulerClock,
                dispatcherManager = FakeDispatcherManager(
                    unconfined = UnconfinedTestDispatcher(testScheduler),
                ),
            )
            assertEquals(PremiumTrialRowState.Ended, manager.premiumTrialRowStateFlow.value)

            testScheduler.advanceTimeBy(delayTimeMillis = 2L)
            testScheduler.runCurrent()

            assertEquals(PremiumTrialRowState.None, manager.premiumTrialRowStateFlow.value)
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
    fun `premiumTrialPromptStateFlow should emit FREE_PLAN once the end is acknowledged until the dialog is shown`() =
        runTest {
            fakeAuthDiskSource.userState = userStateJsonWith(
                account = createAccountJson(premiumTrialEndDate = fixedClock.instant()),
            )
            val manager = createManager()
            manager.premiumTrialPromptStateFlow.test {
                assertEquals(PremiumTrialPrompt.NONE, awaitItem())

                manager.acknowledgePremiumTrialEnd()
                assertEquals(PremiumTrialPrompt.FREE_PLAN, awaitItem())

                manager.markPremiumTrialFreePlanDialogShown()
                assertEquals(PremiumTrialPrompt.NONE, awaitItem())
                fakeSettingsDiskSource.assertPremiumTrialFreePlanDialogShown(
                    userId = ACTIVE_USER_ID,
                    expected = true,
                )
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `premiumTrialPromptStateFlow should replace FREE_PLAN with NONE while an upgrade is pending and once Premium is bought`() =
        runTest {
            fakeAuthDiskSource.userState = userStateJsonWith(
                account = createAccountJson(premiumTrialEndDate = fixedClock.instant()),
            )
            fakeSettingsDiskSource.storePremiumTrialEndAcknowledged(
                userId = ACTIVE_USER_ID,
                isAcknowledged = true,
            )
            val manager = createManager()
            manager.premiumTrialPromptStateFlow.test {
                assertEquals(PremiumTrialPrompt.FREE_PLAN, awaitItem())

                mutableUpgradeLifecycleStateFlow.value = UpgradeLifecycleState.UpgradePending
                assertEquals(PremiumTrialPrompt.NONE, awaitItem())

                mutableUpgradeLifecycleStateFlow.value = UpgradeLifecycleState.Premium(
                    subscriptionStatus = SubscriptionStatusState.NoSubscription,
                )
                expectNoEvents()
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `premiumTrialPromptStateFlow should emit NONE when the trial is extended after its end was acknowledged`() =
        runTest {
            val now = fixedClock.instant()
            fakeAuthDiskSource.userState = userStateJsonWith(
                account = createAccountJson(premiumTrialEndDate = now),
            )
            fakeSettingsDiskSource.storePremiumTrialEndAcknowledged(
                userId = ACTIVE_USER_ID,
                isAcknowledged = true,
            )
            val manager = createManager()
            manager.premiumTrialPromptStateFlow.test {
                assertEquals(PremiumTrialPrompt.FREE_PLAN, awaitItem())

                fakeAuthDiskSource.userState = userStateJsonWith(
                    account = createAccountJson(premiumTrialEndDate = now.plus(Duration.ofDays(3))),
                )
                assertEquals(PremiumTrialPrompt.NONE, awaitItem())
            }
        }

    @Test
    fun `premiumTrialPromptStateFlow should emit NONE with no active user`() =
        runTest {
            fakeAuthDiskSource.userState = null
            val manager = createManager()
            manager.premiumTrialPromptStateFlow.test {
                assertEquals(PremiumTrialPrompt.NONE, awaitItem())
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `premiumTrialPromptStateFlow should emit LAST_DAY only on the last day until it is shown`() =
        runTest {
            val now = fixedClock.instant()
            val manager = createManager()
            manager.premiumTrialPromptStateFlow.test {
                // No trial.
                assertEquals(PremiumTrialPrompt.NONE, awaitItem())

                // 2 days left.
                fakeAuthDiskSource.userState = userStateJsonWith(
                    account = createAccountJson(premiumTrialEndDate = now.plus(Duration.ofDays(2))),
                )
                expectNoEvents()

                // 1 day left.
                fakeAuthDiskSource.userState = userStateJsonWith(
                    account = createAccountJson(premiumTrialEndDate = now.plus(Duration.ofDays(1))),
                )
                assertEquals(PremiumTrialPrompt.LAST_DAY, awaitItem())

                manager.markPremiumTrialLastDayDialogShown()
                assertEquals(PremiumTrialPrompt.NONE, awaitItem())
                fakeSettingsDiskSource.assertPremiumTrialLastDayDialogShown(
                    userId = ACTIVE_USER_ID,
                    expected = true,
                )
            }
        }

    @Test
    fun `premiumTrialPromptStateFlow should emit NONE for an ended trial not yet acknowledged`() =
        runTest {
            fakeAuthDiskSource.userState = userStateJsonWith(
                account = createAccountJson(premiumTrialEndDate = fixedClock.instant()),
            )
            val manager = createManager()
            manager.premiumTrialPromptStateFlow.test {
                assertEquals(PremiumTrialPrompt.NONE, awaitItem())
            }
        }

    @Suppress("MaxLineLength")
    @Test
    fun `premiumTrialPromptStateFlow should replace LAST_DAY with NONE while an upgrade is pending and once Premium is bought`() =
        runTest {
            val lastDay = fixedClock.instant().plus(Duration.ofHours(12))
            fakeAuthDiskSource.userState = userStateJsonWith(
                account = createAccountJson(premiumTrialEndDate = lastDay),
            )
            val manager = createManager()
            manager.premiumTrialPromptStateFlow.test {
                assertEquals(PremiumTrialPrompt.LAST_DAY, awaitItem())

                mutableUpgradeLifecycleStateFlow.value = UpgradeLifecycleState.UpgradePending
                assertEquals(PremiumTrialPrompt.NONE, awaitItem())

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

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `premiumTrialStateFlow should recompute when the app returns to the foreground`() =
        runTest {
            var now = fixedClock.instant()
            val movingClock = mockk<Clock> {
                every { instant() } answers { now }
                every { zone } returns ZoneOffset.UTC
            }
            val trialEndDate = now.plus(Duration.ofHours(36))
            fakeAuthDiskSource.userState = userStateJsonWith(
                account = createAccountJson(premiumTrialEndDate = trialEndDate),
            )
            fakeAppStateManager.appForegroundState = AppForegroundState.BACKGROUNDED
            val manager = PremiumTrialManagerImpl(
                authDiskSource = fakeAuthDiskSource,
                settingsDiskSource = fakeSettingsDiskSource,
                featureFlagManager = featureFlagManager,
                premiumStateManager = premiumStateManager,
                appStateManager = fakeAppStateManager,
                clock = movingClock,
                dispatcherManager = FakeDispatcherManager(
                    unconfined = UnconfinedTestDispatcher(testScheduler),
                ),
            )
            assertEquals(
                PremiumTrialState.Active(endDate = trialEndDate, daysRemaining = 2),
                manager.premiumTrialStateFlow.value,
            )

            // The clock moves past the end without the test scheduler advancing, as when asleep.
            now = trialEndDate.plusSeconds(1)
            fakeAppStateManager.appForegroundState = AppForegroundState.FOREGROUNDED

            assertEquals(
                PremiumTrialState.Ended(endDate = trialEndDate),
                manager.premiumTrialStateFlow.value,
            )
        }
}

private const val ACTIVE_USER_ID = "activeUserId"
private const val USER_ID_A = "userIdA"
private const val USER_ID_B = "userIdB"
private const val FIXED_DATETIME = "2023-10-27T12:00:00Z"
private val NEW_YORK: ZoneId = ZoneId.of("America/New_York")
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
