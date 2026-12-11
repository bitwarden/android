package com.x8bit.bitwarden.data.autofill.model

import android.service.autofill.SaveInfo
import android.view.autofill.AutofillId

/**
 * A partition of autofill data.
 */
sealed class AutofillPartition {

    /**
     * [AutofillId]s that are optional for save requests. For example, with cards we require a
     * phone number to trigger the save request, other card data is optional.
     */
    abstract val optionalSaveIds: List<AutofillId>

    /**
     * [AutofillId]s that are required for save requests. If there are no required fields present,
     * then save requests aren't allowed.
     */
    abstract val requiredSaveIds: List<AutofillId>

    /**
     * The autofill save associated with this [AutofillPartition].
     */
    abstract val saveType: Int

    /**
     * The views that correspond to this partition.
     */
    abstract val views: List<AutofillView>

    /**
     * Whether it is possible to perform a save request with this [AutofillPartition].
     */
    val canPerformSaveRequest: Boolean
        get() = requiredSaveIds.isNotEmpty()

    /**
     * The credit card [AutofillPartition] data.
     */
    data class Card(
        override val views: List<AutofillView.Card>,
    ) : AutofillPartition() {
        override val optionalSaveIds: List<AutofillId>
            get() = views
                .filter { it !is AutofillView.Card.Number }
                .map { it.data.autofillId }
        override val requiredSaveIds: List<AutofillId>
            get() = views
                .filterIsInstance<AutofillView.Card.Number>()
                .map { it.data.autofillId }

        override val saveType: Int
            get() = SaveInfo.SAVE_DATA_TYPE_CREDIT_CARD
    }

    /**
     * The login [AutofillPartition] data.
     */
    data class Login(
        override val views: List<AutofillView.Login>,
    ) : AutofillPartition() {
        /**
         * Whether this screen has a username (or email) field but no password field. This is the
         * first step of a login that is split over more than one screen, where the password is
         * asked for on the next screen.
         *
         * This changes [requiredSaveIds], [optionalSaveIds], [saveType] and
         * [canPerformSaveRequest] for such a screen, and is not gated by a feature flag here.
         * `SaveInfoBuilderImpl` is what gates it: it only builds save info for a username only
         * screen when `FlagKey.AutofillImprovements` is on, and returns null otherwise, as it did
         * before. Anything else that reads those values needs to do the same.
         */
        val isUsernameOnly: Boolean
            get() = views.none { it is AutofillView.Login.Password } &&
                views.any { it is AutofillView.Login.Username || it is AutofillView.Login.Email }

        override val optionalSaveIds: List<AutofillId>
            get() = if (isUsernameOnly) {
                // Every view is already required, see [requiredSaveIds].
                emptyList()
            } else {
                views
                    .filter { it !is AutofillView.Login.Password }
                    .map { it.data.autofillId }
            }
        override val requiredSaveIds: List<AutofillId>
            get() = if (isUsernameOnly) {
                // Without a password field there is nothing else to require. Requiring the
                // username lets the first screen of a split login take part in a save request.
                views
                    .filter {
                        it is AutofillView.Login.Username || it is AutofillView.Login.Email
                    }
                    .map { it.data.autofillId }
            } else {
                views
                    .filterIsInstance<AutofillView.Login.Password>()
                    .map { it.data.autofillId }
            }
        override val saveType: Int
            get() = if (isUsernameOnly) {
                SaveInfo.SAVE_DATA_TYPE_USERNAME
            } else {
                SaveInfo.SAVE_DATA_TYPE_PASSWORD
            }
    }

    /**
     * The identity [AutofillPartition] data. Save requests are never offered for this partition
     * (there are no [requiredSaveIds]) since capturing new identity data from a filled form is out
     * of scope.
     */
    data class Identity(
        override val views: List<AutofillView.Identity>,
    ) : AutofillPartition() {
        override val optionalSaveIds: List<AutofillId>
            get() = emptyList()
        override val requiredSaveIds: List<AutofillId>
            get() = emptyList()
        override val saveType: Int
            get() = SaveInfo.SAVE_DATA_TYPE_GENERIC
    }
}
