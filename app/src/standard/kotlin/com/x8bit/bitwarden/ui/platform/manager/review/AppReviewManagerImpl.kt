package com.x8bit.bitwarden.ui.platform.manager.review

import android.app.Activity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import com.bitwarden.annotation.OmitFromCoverage
import com.google.android.play.core.review.ReviewManagerFactory
import timber.log.Timber

/**
 * Default implementation of [AppReviewManager].
 */
@OmitFromCoverage
class AppReviewManagerImpl(
    private val activity: Activity,
) : AppReviewManager {
    override fun promptForReview() {
        val manager = ReviewManagerFactory.create(activity)
        val request = manager.requestReviewFlow()
        request.addOnCompleteListener { task ->
            if (!task.isSuccessful) {
                Timber.e(task.exception, "Failed to launch review flow.")
                return@addOnCompleteListener
            }
            val isActivityResumed = (activity as? LifecycleOwner)
                ?.lifecycle
                ?.currentState
                ?.isAtLeast(Lifecycle.State.RESUMED)
                ?: true
            if (activity.isFinishing || activity.isDestroyed || !isActivityResumed) {
                return@addOnCompleteListener
            }
            val reviewInfo = task.result
            manager.launchReviewFlow(activity, reviewInfo)
        }
    }
}
