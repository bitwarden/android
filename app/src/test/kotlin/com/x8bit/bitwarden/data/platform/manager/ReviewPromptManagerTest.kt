package com.x8bit.bitwarden.data.platform.manager

import com.x8bit.bitwarden.data.auth.datasource.disk.model.UserStateJson
import com.x8bit.bitwarden.data.auth.datasource.disk.util.FakeAuthDiskSource
import com.x8bit.bitwarden.data.autofill.accessibility.manager.FakeAccessibilityEnabledManager
import com.x8bit.bitwarden.data.autofill.manager.AutofillEnabledManager
import com.x8bit.bitwarden.data.autofill.manager.AutofillEnabledManagerImpl
import com.x8bit.bitwarden.data.platform.datasource.disk.util.FakeSettingsDiskSource
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

class ReviewPromptManagerTest {
    private val autofillEnabledManager: AutofillEnabledManager = AutofillEnabledManagerImpl()
    private val fakeAccessibilityEnabledManager = FakeAccessibilityEnabledManager()
    private val fakeAuthDiskSource = FakeAuthDiskSource()
    private val fakeSettingsDiskSource = FakeSettingsDiskSource()
    private var currentInstant: Instant = INITIAL_INSTANT
    private val clock: Clock = object : Clock() {
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId): Clock = this
        override fun instant(): Instant = currentInstant
    }

    private val reviewPromptManager = ReviewPromptManagerImpl(
        autofillEnabledManager = autofillEnabledManager,
        accessibilityEnabledManager = fakeAccessibilityEnabledManager,
        authDiskSource = fakeAuthDiskSource,
        settingsDiskSource = fakeSettingsDiskSource,
        clock = clock,
    )

    @Test
    fun `incrementAddCipherAction increments stored value as expected`() {
        fakeAuthDiskSource.userState = MOCK_USER_STATE
        reviewPromptManager.registerAddCipherAction()
        assertEquals(
            1,
            fakeSettingsDiskSource.getAddCipherActionCount(),
        )
        reviewPromptManager.registerAddCipherAction()
        assertEquals(
            2,
            fakeSettingsDiskSource.getAddCipherActionCount(),
        )
        reviewPromptManager.registerAddCipherAction()
        assertEquals(
            3,
            fakeSettingsDiskSource.getAddCipherActionCount(),
        )
        reviewPromptManager.registerAddCipherAction()
        // Should not increment over 3.
        assertEquals(
            3,
            fakeSettingsDiskSource.getAddCipherActionCount(),
        )
    }

    @Test
    fun `incrementCopyGeneratedResultAction increments stored value as expected`() {
        fakeAuthDiskSource.userState = MOCK_USER_STATE
        reviewPromptManager.registerGeneratedResultAction()
        assertEquals(
            1,
            fakeSettingsDiskSource.getGeneratedResultActionCount(),
        )
        reviewPromptManager.registerGeneratedResultAction()
        assertEquals(
            2,
            fakeSettingsDiskSource.getGeneratedResultActionCount(),
        )
        reviewPromptManager.registerGeneratedResultAction()
        assertEquals(
            3,
            fakeSettingsDiskSource.getGeneratedResultActionCount(),
        )
        reviewPromptManager.registerGeneratedResultAction()
        assertEquals(
            3,
            fakeSettingsDiskSource.getGeneratedResultActionCount(),
        )
    }

    @Test
    fun `incrementCreateSendAction increments stored value as expected`() {
        fakeAuthDiskSource.userState = MOCK_USER_STATE
        reviewPromptManager.registerCreateSendAction()
        assertEquals(
            1,
            fakeSettingsDiskSource.getCreateSendActionCount(),
        )
        reviewPromptManager.registerCreateSendAction()
        assertEquals(
            2,
            fakeSettingsDiskSource.getCreateSendActionCount(),
        )
        reviewPromptManager.registerCreateSendAction()
        assertEquals(
            3,
            fakeSettingsDiskSource.getCreateSendActionCount(),
        )
        reviewPromptManager.registerCreateSendAction()
        assertEquals(
            3,
            fakeSettingsDiskSource.getCreateSendActionCount(),
        )
    }

    @Test
    fun `shouldPromptForAppReview should default to false if no active user`() {
        assertFalse(reviewPromptManager.shouldPromptForAppReview())
    }

    @Suppress("MaxLineLength")
    @Test
    fun `shouldPromptForAppReview should return false when no pending review prompt is marked`() {
        setEligibleUserState()
        assertFalse(reviewPromptManager.shouldPromptForAppReview())
    }

    @Suppress("MaxLineLength")
    @Test
    fun `markPendingReviewPrompt should not mark a pending prompt when there is no active user`() {
        reviewPromptManager.markPendingReviewPrompt()
        setEligibleUserState()
        assertFalse(reviewPromptManager.shouldPromptForAppReview())
    }

    @Suppress("MaxLineLength")
    @Test
    fun `shouldPromptForAppReview should return true if autofill is enabled, actions are met, and prompt is pending`() {
        setEligibleUserState()
        reviewPromptManager.markPendingReviewPrompt()
        assertTrue(reviewPromptManager.shouldPromptForAppReview())
    }

    @Suppress("MaxLineLength")
    @Test
    fun `shouldPromptForAppReview should return false if pending prompt belongs to a different user`() {
        setEligibleUserState()
        reviewPromptManager.markPendingReviewPrompt()
        fakeAuthDiskSource.userState = mockk<UserStateJson> {
            every { activeUserId } returns "other_user_id"
        }
        assertFalse(reviewPromptManager.shouldPromptForAppReview())
    }

    @Test
    fun `shouldPromptForAppReview should return false after pending prompt expires`() {
        setEligibleUserState()
        reviewPromptManager.markPendingReviewPrompt()
        currentInstant = INITIAL_INSTANT.plus(Duration.ofMinutes(6L))
        assertFalse(reviewPromptManager.shouldPromptForAppReview())
    }

    @Suppress("MaxLineLength")
    @Test
    fun `recordReviewPromptAttempt clears pending prompt and enforces cooldown and max attempts`() {
        setEligibleUserState()
        reviewPromptManager.markPendingReviewPrompt()
        assertTrue(reviewPromptManager.shouldPromptForAppReview())

        reviewPromptManager.recordReviewPromptAttempt()
        assertEquals(1, fakeSettingsDiskSource.reviewPromptAttemptCount)
        assertEquals(INITIAL_INSTANT, fakeSettingsDiskSource.reviewPromptLastAttemptTime)
        // Pending prompt is cleared after recording an attempt.
        assertFalse(reviewPromptManager.shouldPromptForAppReview())

        // Still blocked during the 180-day cooldown even when a new action completes.
        currentInstant = INITIAL_INSTANT.plus(Duration.ofDays(179L))
        reviewPromptManager.markPendingReviewPrompt()
        assertFalse(reviewPromptManager.shouldPromptForAppReview())

        // Eligible again once 180 days have elapsed.
        currentInstant = INITIAL_INSTANT.plus(Duration.ofDays(180L))
        reviewPromptManager.markPendingReviewPrompt()
        assertTrue(reviewPromptManager.shouldPromptForAppReview())

        // Recording the second attempt hits the lifetime cap.
        reviewPromptManager.recordReviewPromptAttempt()
        assertEquals(2, fakeSettingsDiskSource.reviewPromptAttemptCount)
        assertEquals(currentInstant, fakeSettingsDiskSource.reviewPromptLastAttemptTime)

        currentInstant = currentInstant.plus(Duration.ofDays(365L))
        reviewPromptManager.markPendingReviewPrompt()
        assertFalse(reviewPromptManager.shouldPromptForAppReview())
    }

    @Test
    fun `shouldPromptForAppReview should return false if no auto fill service is enabled`() {
        fakeAuthDiskSource.userState = MOCK_USER_STATE
        fakeAccessibilityEnabledManager.setAccessibilityServiceConnected(isConnected = false)
        autofillEnabledManager.isAutofillEnabled = false
        fakeSettingsDiskSource.storeGeneratedResultActionCount(count = 0)
        fakeSettingsDiskSource.storeCreateSendActionCount(count = 0)
        fakeSettingsDiskSource.storeAddCipherActionCount(count = 4)
        reviewPromptManager.markPendingReviewPrompt()
        assertFalse(reviewPromptManager.shouldPromptForAppReview())
    }

    @Test
    fun `shouldPromptForAppReview should return false if no action count is met`() {
        fakeAuthDiskSource.userState = MOCK_USER_STATE
        fakeAccessibilityEnabledManager.setAccessibilityServiceConnected(isConnected = true)
        autofillEnabledManager.isAutofillEnabled = true
        fakeSettingsDiskSource.storeGeneratedResultActionCount(count = 1)
        fakeSettingsDiskSource.storeCreateSendActionCount(count = 0)
        fakeSettingsDiskSource.storeAddCipherActionCount(count = 2)
        reviewPromptManager.markPendingReviewPrompt()
        assertFalse(reviewPromptManager.shouldPromptForAppReview())
    }

    private fun setEligibleUserState() {
        fakeAuthDiskSource.userState = MOCK_USER_STATE
        fakeAccessibilityEnabledManager.setAccessibilityServiceConnected(isConnected = true)
        autofillEnabledManager.isAutofillEnabled = false
        fakeSettingsDiskSource.storeGeneratedResultActionCount(count = 0)
        fakeSettingsDiskSource.storeCreateSendActionCount(count = 0)
        fakeSettingsDiskSource.storeAddCipherActionCount(count = 4)
    }
}

private const val USER_ID = "user_id"
private val INITIAL_INSTANT: Instant = Instant.parse("2026-01-01T00:00:00Z")
private val MOCK_USER_STATE = mockk<UserStateJson> {
    every { activeUserId } returns USER_ID
}
