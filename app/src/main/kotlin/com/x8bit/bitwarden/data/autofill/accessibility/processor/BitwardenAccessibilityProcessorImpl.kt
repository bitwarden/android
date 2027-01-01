package com.x8bit.bitwarden.data.autofill.accessibility.processor

import android.content.Context
import android.os.PowerManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import com.bitwarden.core.data.manager.toast.ToastManager
import com.bitwarden.ui.platform.resource.BitwardenString
import com.x8bit.bitwarden.data.autofill.accessibility.manager.AccessibilityAutofillManager
import com.x8bit.bitwarden.data.autofill.accessibility.manager.LauncherPackageNameManager
import com.x8bit.bitwarden.data.autofill.accessibility.model.AccessibilityAction
import com.x8bit.bitwarden.data.autofill.accessibility.model.FillableFields
import com.x8bit.bitwarden.data.autofill.accessibility.parser.AccessibilityParser
import com.x8bit.bitwarden.data.autofill.accessibility.util.fillTextField
import com.x8bit.bitwarden.data.autofill.accessibility.util.isSameOriginOrApp
import com.x8bit.bitwarden.data.autofill.accessibility.util.isSystemPackage
import com.x8bit.bitwarden.data.autofill.accessibility.util.shouldSkipPackage
import com.x8bit.bitwarden.data.autofill.model.AutofillSelectionData
import com.x8bit.bitwarden.data.autofill.util.createAutofillSelectionIntent
import timber.log.Timber

/**
 * The default implementation of the [BitwardenAccessibilityProcessor].
 */
class BitwardenAccessibilityProcessorImpl(
    private val context: Context,
    private val accessibilityParser: AccessibilityParser,
    private val accessibilityAutofillManager: AccessibilityAutofillManager,
    private val launcherPackageNameManager: LauncherPackageNameManager,
    private val powerManager: PowerManager,
    private val toastManager: ToastManager,
) : BitwardenAccessibilityProcessor {
    override fun processAccessibilityEvent(
        event: AccessibilityEvent,
        rootAccessibilityNodeInfoProvider: () -> AccessibilityNodeInfo?,
    ) {
        // Only process the event if the tile was clicked
        val accessibilityAction = accessibilityAutofillManager.accessibilityAction ?: return

        // Prevent clearing the action until we receive a processable event in case unprocessable
        // events are still being received from the device. This can happen on slower devices or if
        // screen transitions are still being performed.
        val eventNode = event
            .getValidNode(rootAccessibilityNodeInfoProvider = rootAccessibilityNodeInfoProvider)
            ?: return

        // Clear the action since we are now acting on a supported node.
        accessibilityAutofillManager.accessibilityAction = null
        when (accessibilityAction) {
            is AccessibilityAction.AttemptFill -> {
                handleAttemptFill(rootNode = eventNode, attemptFill = accessibilityAction)
            }

            AccessibilityAction.AttemptParseUri -> handleAttemptParseUri(rootNode = eventNode)
        }
    }

    private fun AccessibilityEvent.getValidNode(
        rootAccessibilityNodeInfoProvider: () -> AccessibilityNodeInfo?,
    ): AccessibilityNodeInfo? {
        val eventNode = this
            .source
            ?: run {
                Timber.w("Accessibility event source is null, attempting root node")
                // We only call for the root node once, after verifying that the there is an action
                // to be filled. This is because it is a significant performance hit.
                // Additionally, we do not use the root node if it does not have the same package
                // as the triggering event.
                rootAccessibilityNodeInfoProvider()?.takeIf { it.packageName == this.packageName }
            }
            ?: run {
                Timber.w("Root node was also null, skipping this event")
                return null
            }

        // Ignore the event when the phone is inactive.
        if (!powerManager.isInteractive) return null
        // We skip if the system package.
        if (eventNode.isSystemPackage) {
            Timber.d("Skipping autofill for system package ${eventNode.packageName}.")
            return null
        }
        // We skip any package that is explicitly blocked.
        if (eventNode.shouldSkipPackage) {
            Timber.d("Skipping autofill on block-listed package ${eventNode.packageName}.")
            return null
        }
        // We skip any package that is a launcher.
        if (launcherPackageNameManager.launcherPackages.any { it == eventNode.packageName }) {
            Timber.d("Skipping autofill on launcher package ${eventNode.packageName}.")
            return null
        }

        return eventNode
    }

    private fun handleAttemptParseUri(rootNode: AccessibilityNodeInfo) {
        val uri = accessibilityParser.parseForUriOrPackageName(rootNode = rootNode)
        val fields = uri?.let {
            accessibilityParser.parseForFillableFields(rootNode = rootNode, uri = it)
        }
        if (fields?.hasFields == true) {
            context.startActivity(
                createAutofillSelectionIntent(
                    context = context,
                    framework = AutofillSelectionData.Framework.ACCESSIBILITY,
                    type = AutofillSelectionData.Type.LOGIN,
                    uri = uri.toString(),
                ),
            )
        } else {
            showNoFieldsToast(reason = fields?.unfillableReason)
        }
    }

    private fun handleAttemptFill(
        rootNode: AccessibilityNodeInfo,
        attemptFill: AccessibilityAction.AttemptFill,
    ) {
        val loginView = attemptFill.cipherView.login ?: return
        // Only fill the website or app that the login was selected for.
        val isSameTarget = accessibilityParser
            .parseForUriOrPackageName(rootNode = rootNode)
            ?.isSameOriginOrApp(other = attemptFill.uri) == true
        if (!isSameTarget) {
            Timber.d("Skipping autofill since the current uri does not match the selected one.")
            toastManager.show(
                messageId = BitwardenString.the_website_or_app_changed_try_again,
                duration = Toast.LENGTH_LONG,
            )
            return
        }
        val fields = accessibilityParser.parseForFillableFields(
            rootNode = rootNode,
            uri = attemptFill.uri,
        )
        if (!fields.hasFields) {
            showNoFieldsToast(reason = fields.unfillableReason)
            return
        }
        fields.usernameField?.fillTextField(value = loginView.username)
        fields.passwordFields.forEach { passwordField ->
            passwordField.fillTextField(value = loginView.password)
        }
    }

    private fun showNoFieldsToast(reason: FillableFields.UnfillableReason?) {
        toastManager.show(
            messageId = when (reason) {
                FillableFields.UnfillableReason.FOCUS_REQUIRED -> {
                    BitwardenString.select_a_username_or_password_field_and_try_again
                }

                FillableFields.UnfillableReason.EMBEDDED_DOCUMENT -> {
                    BitwardenString.autofill_is_not_supported_in_embedded_forms
                }

                null -> BitwardenString.autofill_tile_uri_not_found
            },
            duration = Toast.LENGTH_LONG,
        )
    }
}
