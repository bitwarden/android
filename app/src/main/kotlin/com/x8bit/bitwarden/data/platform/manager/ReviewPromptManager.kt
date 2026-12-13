package com.x8bit.bitwarden.data.platform.manager

/**
 * Responsible for managing whether the app review prompt should be shown.
 */
interface ReviewPromptManager {
    /**
     * Register an add cipher item action.
     */
    fun registerAddCipherAction()

    /**
     * Register a generated result action.
     */
    fun registerGeneratedResultAction()

    /**
     * Register a create send action.
     */
    fun registerCreateSendAction()

    /**
     * Marks a pending in-app review prompt after the user completes a qualifying in-app action.
     */
    fun markPendingReviewPrompt()

    /**
     * Records that an in-app review prompt attempt has been initiated and clears any pending state.
     *
     * This must be called before the prompt is launched, because Google Play does not report
     * whether the review sheet was shown. An attempt therefore counts against the limit even if
     * Play's quota suppresses the sheet or the launch is skipped because the activity is no longer
     * resumed.
     */
    fun recordReviewPromptAttempt()

    /**
     * Returns a boolean value indicating whether the user should be prompted to review the app.
     */
    fun shouldPromptForAppReview(): Boolean
}
