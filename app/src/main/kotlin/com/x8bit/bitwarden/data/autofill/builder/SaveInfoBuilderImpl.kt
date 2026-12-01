package com.x8bit.bitwarden.data.autofill.builder

import android.os.Build
import android.service.autofill.FillRequest
import android.service.autofill.SaveInfo
import com.bitwarden.core.data.manager.model.FlagKey
import com.x8bit.bitwarden.data.autofill.model.AutofillPartition
import com.x8bit.bitwarden.data.platform.manager.FeatureFlagManager
import com.x8bit.bitwarden.data.platform.repository.SettingsRepository
import timber.log.Timber

/**
 * The primary implementation of [SaveInfoBuilder].This is used for converting autofill data into
 * a save info.
 */
class SaveInfoBuilderImpl(
    private val featureFlagManager: FeatureFlagManager,
    val settingsRepository: SettingsRepository,
    // The Android version, injectable so that the version specific flags can be tested.
    private val sdkInt: Int = Build.VERSION.SDK_INT,
) : SaveInfoBuilder {

    override fun build(
        autofillPartition: AutofillPartition,
        fillRequest: FillRequest,
        packageName: String?,
    ): SaveInfo? {
        Timber.d("Autofill request constructing SaveInfo -- ${fillRequest.id}")
        // Make sure that the save prompt is possible.
        val canPerformSaveRequest = autofillPartition.canPerformSaveRequest
        if (settingsRepository.isAutofillSavePromptDisabled || !canPerformSaveRequest) return null

        // A username only screen can only take part in a save request when the autofill
        // improvements are enabled and the save can be delayed until the password screen, which
        // needs Android 12. Without that Android would ask to save as soon as the username screen
        // is left, with no password to save, so there is no save info for it (as before).
        val isUsernameOnlyLogin =
            autofillPartition is AutofillPartition.Login && autofillPartition.isUsernameOnly
        val isDelayedSave = isUsernameOnlyLogin &&
            sdkInt >= Build.VERSION_CODES.S &&
            featureFlagManager.getFeatureFlag(FlagKey.AutofillImprovements)
        if (isUsernameOnlyLogin && !isDelayedSave) return null

        // Docs state that password fields cannot be reliably saved
        // in Compat mode since they show as masked values.
        val isInCompatMode = (fillRequest.flags or
            FillRequest.FLAG_COMPATIBILITY_MODE_REQUEST) == fillRequest.flags
        Timber.d("Autofill request isInCompatMode=$isInCompatMode -- ${fillRequest.id}")

        // If login and compat mode, the password might be obfuscated,
        // in which case we should skip the save request.
        return if (autofillPartition is AutofillPartition.Login && isInCompatMode) {
            null
        } else {
            SaveInfo
                .Builder(
                    autofillPartition.saveType,
                    autofillPartition.requiredSaveIds.toTypedArray(),
                )
                .apply {
                    // setOptionalIds will throw an IllegalArgumentException if the array is empty
                    autofillPartition
                        .optionalSaveIds
                        .takeUnless { it.isEmpty() }
                        ?.let { setOptionalIds(it.toTypedArray()) }
                    if (isInCompatMode) setFlags(SaveInfo.FLAG_SAVE_ON_ALL_VIEWS_INVISIBLE)
                    // setFlags replaces the flags rather than adding to them, so this has to come
                    // after the compat mode flag. The two can't both apply today, because a login
                    // in compat mode is skipped above and a username only screen is always a login.
                    if (isDelayedSave) {
                        // This is the first screen of a login that is split over more than one
                        // screen. Ask Android to delay the save so that it waits for the password
                        // screen and the username is included in the save request, instead of
                        // asking to save as soon as the username screen is left. Android only
                        // supports this flag from Android 12.
                        setFlags(SaveInfo.FLAG_DELAY_SAVE)
                    }
                }
                .build()
        }
    }
}
