package com.x8bit.bitwarden.data.autofill.builder

import android.service.autofill.FillRequest
import android.service.autofill.SaveInfo
import com.bitwarden.core.data.manager.model.FlagKey
import com.x8bit.bitwarden.data.autofill.model.AutofillPartition
import com.x8bit.bitwarden.data.autofill.util.logName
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
) : SaveInfoBuilder {

    override fun build(
        autofillPartition: AutofillPartition,
        fillRequest: FillRequest,
        packageName: String?,
    ): SaveInfo? {
        Timber.d("Autofill request constructing SaveInfo -- ${fillRequest.id}")
        // Make sure that the save prompt is possible.
        if (settingsRepository.isAutofillSavePromptDisabled) {
            Timber.d(
                "Autofill save skipped: SAVE_INFO_DISABLED " +
                    "partition=${autofillPartition.logName} -- ${fillRequest.id}",
            )
            return null
        }
        if (!autofillPartition.canPerformSaveRequest) {
            Timber.d(
                "Autofill save skipped: SAVE_INFO_NO_PASSWORD_FIELD " +
                    "partition=${autofillPartition.logName} -- ${fillRequest.id}",
            )
            return null
        }

        // A username only screen can only take part in a save request when the autofill
        // improvements are enabled and the save can be delayed until the password screen.
        // Without that Android would ask to save as soon as the username screen is left, with no
        // password to save, so there is no save info for it (as before).
        val isAutofillImprovementsEnabled = featureFlagManager
            .getFeatureFlag(FlagKey.AutofillImprovements)
        val isUsernameOnlyLogin =
            autofillPartition is AutofillPartition.Login && autofillPartition.isUsernameOnly
        val isDelayedSave = isUsernameOnlyLogin && isAutofillImprovementsEnabled
        if (isUsernameOnlyLogin && !isDelayedSave) {
            Timber.d(
                "Autofill save skipped: SAVE_INFO_NO_PASSWORD_FIELD " +
                    "partition=${autofillPartition.logName} -- ${fillRequest.id}",
            )
            return null
        }

        // Docs state that password fields cannot be reliably saved
        // in Compat mode since they show as masked values.
        val isInCompatMode = (fillRequest.flags or
            FillRequest.FLAG_COMPATIBILITY_MODE_REQUEST) == fillRequest.flags
        Timber.d("Autofill request isInCompatMode=$isInCompatMode -- ${fillRequest.id}")

        // If login and compat mode, the password might be obfuscated,
        // in which case we should skip the save request.
        return if (autofillPartition is AutofillPartition.Login && isInCompatMode) {
            Timber.d("Autofill save skipped: SAVE_INFO_COMPAT_LOGIN -- ${fillRequest.id}")
            null
        } else {
            buildSaveInfo(
                autofillPartition = autofillPartition,
                flags = saveInfoFlags(
                    isInCompatMode = isInCompatMode,
                    isAutofillImprovementsEnabled = isAutofillImprovementsEnabled,
                    isDelayedSave = isDelayedSave,
                ),
            )
        }
    }

    /**
     * Builds the [SaveInfo] for the [autofillPartition] and sets the [flags] on it, if there are
     * any.
     */
    private fun buildSaveInfo(
        autofillPartition: AutofillPartition,
        flags: Int,
    ): SaveInfo =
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

                if (flags != 0) setFlags(flags)
            }
            .build()

    /**
     * The [SaveInfo] flags to set, combined into one value.
     */
    private fun saveInfoFlags(
        isInCompatMode: Boolean,
        isAutofillImprovementsEnabled: Boolean,
        isDelayedSave: Boolean,
    ): Int {
        // setFlags replaces the flags rather than adding to them, so the flags that
        // apply are combined and set once. With the autofill improvements on, the
        // save on all views invisible flag is set for every app, so an app that never
        // signals that the login finished still gets a save prompt. Without them it
        // is only set in compat mode, as before. A username only screen outside of
        // compat mode can get both flags.
        val saveOnAllViewsInvisible = SaveInfo
            .FLAG_SAVE_ON_ALL_VIEWS_INVISIBLE
            .takeIf { isInCompatMode || isAutofillImprovementsEnabled }
            ?: 0
        val delaySave = SaveInfo
            .FLAG_DELAY_SAVE
            .takeIf {
                // This is the first screen of a login that is split over more than
                // one screen. Ask Android to delay the save so that it waits for the
                // password screen and the username is included in the save request,
                // instead of asking to save as soon as the username screen is left.
                isDelayedSave
            }
            ?: 0
        return saveOnAllViewsInvisible or delaySave
    }
}
