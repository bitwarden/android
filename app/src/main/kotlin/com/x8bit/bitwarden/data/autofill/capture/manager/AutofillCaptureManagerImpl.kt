package com.x8bit.bitwarden.data.autofill.capture.manager

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.app.assist.AssistStructure
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.service.autofill.FillRequest
import androidx.compose.ui.graphics.Color
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.bitwarden.core.data.manager.BuildInfoManager
import com.bitwarden.core.data.manager.dispatcher.DispatcherManager
import com.bitwarden.core.data.manager.model.FlagKey
import com.bitwarden.core.util.isBuildVersionAtLeast
import com.bitwarden.core.util.toPendingIntentMutabilityFlag
import com.bitwarden.ui.platform.resource.BitwardenDrawable
import com.bitwarden.ui.platform.resource.BitwardenString
import com.x8bit.bitwarden.data.autofill.capture.model.AutofillCapture
import com.x8bit.bitwarden.data.autofill.capture.model.AutofillCaptureMetadata
import com.x8bit.bitwarden.data.autofill.capture.model.AutofillCaptureType
import com.x8bit.bitwarden.data.autofill.capture.model.CapturedFillAssist
import com.x8bit.bitwarden.data.autofill.capture.receiver.AutofillCaptureNotificationReceiver
import com.x8bit.bitwarden.data.autofill.capture.util.firstWebDomainOrNull
import com.x8bit.bitwarden.data.autofill.capture.util.toCaptureFileName
import com.x8bit.bitwarden.data.autofill.capture.util.toCapturedParserResult
import com.x8bit.bitwarden.data.autofill.capture.util.toCapturedStructure
import com.x8bit.bitwarden.data.autofill.capture.util.toWebHostOrNull
import com.x8bit.bitwarden.data.autofill.model.AutofillAppInfo
import com.x8bit.bitwarden.data.autofill.manager.FillAssistManager
import com.x8bit.bitwarden.data.autofill.model.AutofillRequest
import com.x8bit.bitwarden.data.platform.manager.FeatureFlagManager
import com.x8bit.bitwarden.data.platform.repository.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import timber.log.Timber
import java.io.File
import java.io.IOException
import java.time.Clock

/**
 * The name of the marker file, inside the app's internal files directory, that turns capturing on.
 * The debug menu switch creates and deletes it. It can also be changed with `run-as`, which only
 * works on debuggable builds:
 *
 * ```
 * adb shell run-as <applicationId> touch files/autofill-capture-enabled
 * adb shell run-as <applicationId> rm files/autofill-capture-enabled
 * ```
 */
private const val CAPTURE_ENABLED_FILE_NAME: String = "autofill-capture-enabled"

/**
 * The name of the folder, inside the app's external files directory, that captures are written
 * to. The app creates this folder itself: a folder created by adb is not writable by the app.
 */
private const val CAPTURE_DIRECTORY_NAME: String = "autofill-captures"

/**
 * The current version of the [AutofillCapture] format.
 */
private const val CAPTURE_SCHEMA_VERSION: Int = 1

/**
 * The feature flags that change what the autofill parser returns.
 */
private val PARSER_FEATURE_FLAGS: List<FlagKey<Boolean>> = listOf(
    FlagKey.IdentityAutofill,
    FlagKey.FillAssistTargetingRules,
    FlagKey.AutofillImprovements,
)

/**
 * The notification channel and id for the "capture is on" notification.
 */
private const val NOTIFICATION_CHANNEL_ID: String = "autofill_capture_notification_channel"
private const val NOTIFICATION_ID: Int = 2_6121_101
private const val TURN_OFF_REQUEST_CODE: Int = 20261211
private const val DISMISSED_REQUEST_CODE: Int = 20261212

/**
 * The default implementation of [AutofillCaptureManager].
 *
 * Capturing is off unless this is a debug build *and* the marker file exists, so normal debug use
 * never writes anything. While it is on, an ongoing notification with a "Turn off" button is shown.
 */
@Suppress("LongParameterList")
class AutofillCaptureManagerImpl(
    private val context: Context,
    private val buildInfoManager: BuildInfoManager,
    private val featureFlagManager: FeatureFlagManager,
    private val settingsRepository: SettingsRepository,
    private val fillAssistManager: FillAssistManager,
    private val clock: Clock,
    json: Json,
    dispatcherManager: DispatcherManager,
) : AutofillCaptureManager {

    private val ioScope: CoroutineScope = CoroutineScope(dispatcherManager.io)

    private val prettyJson: Json = Json(from = json) {
        prettyPrint = true
    }

    private val captureEnabledFile: File
        get() = File(context.filesDir, CAPTURE_ENABLED_FILE_NAME)

    private val mutableIsCaptureEnabledStateFlow: MutableStateFlow<Boolean> =
        MutableStateFlow(value = false)

    init {
        // The marker file is read on the IO dispatcher to keep disk access off the main thread.
        ioScope.launch { readIsCaptureEnabled() }
    }

    override val isCaptureSupported: Boolean
        get() = buildInfoManager.isDevBuild

    override val isCaptureEnabledStateFlow: StateFlow<Boolean>
        get() = mutableIsCaptureEnabledStateFlow.asStateFlow()

    override fun setCaptureEnabled(isEnabled: Boolean) {
        if (!isCaptureSupported) return
        ioScope.launch {
            try {
                if (isEnabled) {
                    captureEnabledFile.createNewFile()
                    // Create the output folder now, so it is owned by the app and ready to pull.
                    context.getExternalFilesDir(CAPTURE_DIRECTORY_NAME)
                } else {
                    captureEnabledFile.delete()
                }
            } catch (e: IOException) {
                Timber.e(e, "Autofill capture failed to update the enabled state")
            }
            readIsCaptureEnabled()
        }
    }

    override fun refreshCaptureState() {
        ioScope.launch { readIsCaptureEnabled(isNotificationRefresh = true) }
    }

    /**
     * Reads whether capturing is on from disk and publishes it. The marker file can also be
     * changed with adb, so disk is always the source of truth. The notification is only updated
     * when the state changes, or always when [isNotificationRefresh] is true.
     */
    private fun readIsCaptureEnabled(isNotificationRefresh: Boolean = false): Boolean {
        val isEnabled = isCaptureSupported && captureEnabledFile.exists()
        val wasEnabled = mutableIsCaptureEnabledStateFlow.getAndUpdate { isEnabled }
        if (isEnabled != wasEnabled || isNotificationRefresh) {
            updateNotification(isEnabled = isEnabled)
        }
        return isEnabled
    }

    /**
     * Shows the ongoing "capture is on" notification while capturing, and removes it otherwise.
     * Nothing is shown if the app cannot post notifications.
     */
    @SuppressLint("MissingPermission")
    private fun updateNotification(isEnabled: Boolean) {
        val notificationManager = NotificationManagerCompat.from(context)
        if (!isEnabled) {
            notificationManager.cancel(NOTIFICATION_ID)
            return
        }
        notificationManager.createNotificationChannel(
            NotificationChannelCompat
                .Builder(NOTIFICATION_CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_LOW)
                .setName(context.getString(BitwardenString.autofill_capture))
                .build(),
        )
        if (!notificationManager.areNotificationsEnabled()) return
        val notification = NotificationCompat.Builder(context, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(BitwardenDrawable.ic_notification)
            .setColor(Color.White.value.toInt())
            .setContentTitle(context.getString(BitwardenString.autofill_capture_is_on))
            .setContentText(
                context.getString(BitwardenString.autofill_requests_are_being_saved_as_json),
            )
            // Ongoing notifications can still be swiped away on Android 14 and up, so the delete
            // intent shows it again for as long as capturing is on.
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setDeleteIntent(
                createReceiverPendingIntent(
                    action = AutofillCaptureNotificationReceiver.ACTION_NOTIFICATION_DISMISSED,
                    requestCode = DISMISSED_REQUEST_CODE,
                ),
            )
            .addAction(
                0,
                context.getString(BitwardenString.turn_off),
                createReceiverPendingIntent(
                    action = AutofillCaptureNotificationReceiver.ACTION_TURN_OFF,
                    requestCode = TURN_OFF_REQUEST_CODE,
                ),
            )
            .build()
        notificationManager.notify(NOTIFICATION_ID, notification)
    }

    private fun createReceiverPendingIntent(action: String, requestCode: Int): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            requestCode,
            Intent(context, AutofillCaptureNotificationReceiver::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT.toPendingIntentMutabilityFlag(),
        )

    override fun captureFillRequest(
        autofillAppInfo: AutofillAppInfo,
        fillRequest: FillRequest,
        autofillRequest: AutofillRequest,
    ) {
        val captureDirectory = getCaptureDirectoryOrNull() ?: return
        val assistStructure = fillRequest.fillContexts.lastOrNull()?.structure ?: return
        capture(
            captureDirectory = captureDirectory,
            type = AutofillCaptureType.FILL,
            autofillAppInfo = autofillAppInfo,
            assistStructure = assistStructure,
            autofillRequest = autofillRequest,
        )
    }

    override fun captureSaveRequest(
        autofillAppInfo: AutofillAppInfo,
        assistStructure: AssistStructure,
        autofillRequest: AutofillRequest,
    ) {
        val captureDirectory = getCaptureDirectoryOrNull() ?: return
        capture(
            captureDirectory = captureDirectory,
            type = AutofillCaptureType.SAVE,
            autofillAppInfo = autofillAppInfo,
            assistStructure = assistStructure,
            autofillRequest = autofillRequest,
        )
    }

    /**
     * Returns the capture folder if capturing is enabled, creating it if needed.
     */
    private fun getCaptureDirectoryOrNull(): File? {
        if (!readIsCaptureEnabled()) return null
        return context.getExternalFilesDir(CAPTURE_DIRECTORY_NAME)
    }

    private fun capture(
        captureDirectory: File,
        type: AutofillCaptureType,
        autofillAppInfo: AutofillAppInfo,
        assistStructure: AssistStructure,
        autofillRequest: AutofillRequest,
    ) {
        // The structure must be read now, while the request is still active. Only the file
        // write is moved off this thread.
        val capturedStructure = assistStructure.toCapturedStructure()
        val packageName = (autofillRequest as? AutofillRequest.Fillable)?.packageName
            ?: capturedStructure.windows.firstOrNull()?.title?.substringBefore('/')
        val website = (autofillRequest as? AutofillRequest.Fillable)?.uri?.toWebHostOrNull()
            ?: capturedStructure.windows.firstWebDomainOrNull()
        val capturedAt = clock.instant()
        val capture = AutofillCapture(
            schemaVersion = CAPTURE_SCHEMA_VERSION,
            metadata = AutofillCaptureMetadata(
                requestType = type,
                capturedAt = capturedAt.toString(),
                packageName = packageName,
                packageVersion = packageName?.let { getPackageVersionOrNull(it) },
                website = website,
                sdkInt = autofillAppInfo.sdkInt,
                deviceManufacturer = Build.MANUFACTURER,
                deviceModel = Build.MODEL,
                bitwardenVersion = buildInfoManager.versionData,
                featureFlags = PARSER_FEATURE_FLAGS.associate {
                    it.keyName to featureFlagManager.getFeatureFlag(it)
                },
                fillAssist = getFillAssistState(website = website),
            ),
            windows = capturedStructure.windows,
            recordedResult = autofillRequest.toCapturedParserResult(
                nodeIdsByAutofillId = capturedStructure.nodeIdsByAutofillId,
            ),
        )
        val fileName = toCaptureFileName(
            name = website ?: packageName,
            type = type,
            epochMillis = capturedAt.toEpochMilli(),
        )

        ioScope.launch {
            writeCapture(file = File(captureDirectory, fileName), capture = capture)
        }
    }

    /**
     * Mirrors the parser's Fill Assist checks, so a capture records whether its result could have
     * come from targeting rules.
     */
    private fun getFillAssistState(website: String?): CapturedFillAssist {
        val isEnabled = featureFlagManager.getFeatureFlag(FlagKey.FillAssistTargetingRules) &&
            settingsRepository.isFillAssistEnabled
        val hasHostRules = isEnabled &&
            website != null &&
            fillAssistManager
                .getFillAssistRules()
                ?.hostRules
                ?.containsKey(website.removePrefix("www.")) == true
        return CapturedFillAssist(isEnabled = isEnabled, hasHostRules = hasHostRules)
    }

    private fun writeCapture(file: File, capture: AutofillCapture) {
        try {
            file.writeText(prettyJson.encodeToString(AutofillCapture.serializer(), capture))
            Timber.d("Autofill capture written: ${file.name}")
        } catch (e: IOException) {
            Timber.e(e, "Autofill capture failed to write")
        } catch (e: SerializationException) {
            Timber.e(e, "Autofill capture failed to serialize")
        }
    }

    private fun getPackageVersionOrNull(packageName: String): String? =
        try {
            val packageManager = context.packageManager
            if (isBuildVersionAtLeast(Build.VERSION_CODES.TIRAMISU)) {
                packageManager.getPackageInfo(
                    packageName,
                    PackageManager.PackageInfoFlags.of(0),
                )
            } else {
                @Suppress("DEPRECATION")
                packageManager.getPackageInfo(packageName, 0)
            }
                .versionName
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }
}
