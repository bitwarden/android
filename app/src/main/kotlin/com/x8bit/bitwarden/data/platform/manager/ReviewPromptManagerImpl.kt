package com.x8bit.bitwarden.data.platform.manager

import com.x8bit.bitwarden.data.auth.datasource.disk.AuthDiskSource
import com.x8bit.bitwarden.data.autofill.accessibility.manager.AccessibilityEnabledManager
import com.x8bit.bitwarden.data.autofill.manager.AutofillEnabledManager
import com.x8bit.bitwarden.data.platform.datasource.disk.SettingsDiskSource
import com.x8bit.bitwarden.ui.platform.util.orZero
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.temporal.ChronoUnit

private const val ADD_ACTION_REQUIREMENT = 3
private const val COPY_ACTION_REQUIREMENT = 3
private const val CREATE_ACTION_REQUIREMENT = 3
private const val MAX_REVIEW_PROMPT_ATTEMPTS = 2
private const val REVIEW_PROMPT_COOLDOWN_DAYS = 180L
private const val PENDING_REVIEW_PROMPT_TTL_MINUTES = 5L
private val PENDING_REVIEW_PROMPT_TTL: Duration =
    Duration.ofMinutes(PENDING_REVIEW_PROMPT_TTL_MINUTES)

/**
 * Default implementation of [ReviewPromptManager].
 */
class ReviewPromptManagerImpl(
    private val authDiskSource: AuthDiskSource,
    private val settingsDiskSource: SettingsDiskSource,
    private val autofillEnabledManager: AutofillEnabledManager,
    private val accessibilityEnabledManager: AccessibilityEnabledManager,
    private val clock: Clock,
) : ReviewPromptManager {
    @Volatile
    private var pendingReviewPrompt: PendingReviewPrompt? = null

    override fun registerAddCipherAction() {
        authDiskSource.userState?.activeUserId ?: return
        if (isMinimumAddActionsMet()) return
        val currentValue = settingsDiskSource.getAddCipherActionCount().orZero()
        settingsDiskSource.storeAddCipherActionCount(
            count = currentValue + 1,
        )
    }

    override fun registerGeneratedResultAction() {
        authDiskSource.userState?.activeUserId ?: return
        if (isMinimumCopyActionsMet()) return
        val currentValue = settingsDiskSource
            .getGeneratedResultActionCount()
            .orZero()
        settingsDiskSource.storeGeneratedResultActionCount(
            count = currentValue + 1,
        )
    }

    override fun registerCreateSendAction() {
        authDiskSource.userState?.activeUserId ?: return
        if (isMinimumCreateActionsMet()) return
        val currentValue = settingsDiskSource.getCreateSendActionCount().orZero()
        settingsDiskSource.storeCreateSendActionCount(
            count = currentValue + 1,
        )
    }

    override fun markPendingReviewPrompt() {
        val activeUserId = authDiskSource.userState?.activeUserId ?: return
        pendingReviewPrompt = PendingReviewPrompt(
            userId = activeUserId,
            expiresAt = clock.instant().plus(PENDING_REVIEW_PROMPT_TTL),
        )
    }

    override fun recordReviewPromptAttempt() {
        pendingReviewPrompt = null
        val currentAttempts = settingsDiskSource.reviewPromptAttemptCount.orZero()
        settingsDiskSource.reviewPromptAttemptCount = currentAttempts + 1
        settingsDiskSource.reviewPromptLastAttemptTime = clock.instant()
    }

    override fun shouldPromptForAppReview(): Boolean {
        val activeUserId = authDiskSource.userState?.activeUserId ?: return false
        if (pendingReviewPrompt?.isValidFor(activeUserId, clock.instant()) != true) {
            pendingReviewPrompt = null
            return false
        }
        if (!isWithinAttemptLimits()) return false
        val autofillEnabled = autofillEnabledManager.isAutofillEnabledStateFlow.value
        val accessibilityEnabled = accessibilityEnabledManager.isAccessibilityEnabledStateFlow.value
        val minAddActionsMet = isMinimumAddActionsMet()
        val minCopyActionsMet = isMinimumCopyActionsMet()
        val minCreateActionsMet = isMinimumCreateActionsMet()
        return (autofillEnabled || accessibilityEnabled) &&
            (minAddActionsMet || minCopyActionsMet || minCreateActionsMet)
    }

    private fun isWithinAttemptLimits(): Boolean {
        val attemptCount = settingsDiskSource.reviewPromptAttemptCount.orZero()
        if (attemptCount >= MAX_REVIEW_PROMPT_ATTEMPTS) return false
        val lastAttemptTime = settingsDiskSource.reviewPromptLastAttemptTime ?: return true
        val cooldownEnd = lastAttemptTime.plus(REVIEW_PROMPT_COOLDOWN_DAYS, ChronoUnit.DAYS)
        return !clock.instant().isBefore(cooldownEnd)
    }

    private fun isMinimumAddActionsMet(): Boolean =
        settingsDiskSource.getAddCipherActionCount().orZero() >= ADD_ACTION_REQUIREMENT

    private fun isMinimumCopyActionsMet(): Boolean =
        settingsDiskSource
            .getGeneratedResultActionCount()
            .orZero() >= COPY_ACTION_REQUIREMENT

    private fun isMinimumCreateActionsMet(): Boolean =
        settingsDiskSource.getCreateSendActionCount().orZero() >= CREATE_ACTION_REQUIREMENT
}

/**
 * A pending in-app review prompt for [userId] that is valid until [expiresAt].
 */
private data class PendingReviewPrompt(
    val userId: String,
    val expiresAt: Instant,
) {
    /**
     * Whether this prompt belongs to [activeUserId] and has not expired as of [now].
     */
    fun isValidFor(activeUserId: String, now: Instant): Boolean =
        userId == activeUserId && !now.isAfter(expiresAt)
}
