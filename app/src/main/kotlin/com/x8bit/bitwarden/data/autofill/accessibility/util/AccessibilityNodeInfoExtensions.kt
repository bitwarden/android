package com.x8bit.bitwarden.data.autofill.accessibility.util

import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.EditText
import com.bitwarden.annotation.OmitFromCoverage
import com.x8bit.bitwarden.data.autofill.accessibility.model.KnownUsernameField

private const val PACKAGE_NAME_BITWARDEN_PREFIX: String = "com.x8bit.bitwarden"
private const val PACKAGE_NAME_SYSTEM_UI: String = "com.android.systemui"
private const val PACKAGE_NAME_LAUNCHER_PARTIAL: String = "launcher"
private val PACKAGE_NAME_BLOCK_LIST: List<String> = listOf(
    "com.google.android.googlequicksearchbox",
    "com.google.android.apps.nexuslauncher",
    "com.google.android.launcher",
    "com.computer.desktop.ui.launcher",
    "com.launcher.notelauncher",
    "com.anddoes.launcher",
    "com.actionlauncher.playstore",
    "ch.deletescape.lawnchair.plah",
    "com.microsoft.launcher",
    "com.teslacoilsw.launcher",
    "com.teslacoilsw.launcher.prime",
    "is.shortcut",
    "me.craftsapp.nlauncher",
    "com.ss.squarehome2",
    "com.treydev.pns",
)

private const val CLASS_NAME_WEB_VIEW: String = "android.webkit.WebView"

/**
 * The extras in which the browser engines expose the role of a web node. The Chromium key is used
 * by all Chromium based browsers and the system WebView, the Gecko key is used by Firefox.
 */
private const val EXTRA_CHROMIUM_ROLE: String = "AccessibilityNodeInfo.chromeRole"
private const val EXTRA_GECKO_ROLE: String = "AccessibilityNodeInfo.geckoRole"

/**
 * The role that Chromium assigns to the root of every document. This is different from "document",
 * which is the role of any element with the ARIA document role.
 */
private const val CHROMIUM_DOCUMENT_ROLE: String = "rootWebArea"
private val CHROMIUM_FRAME_ROLES: Set<String> = setOf("iframe", "iframePresentational")

/**
 * The roles that Gecko assigns to an embedding element and to the root of a document. An element
 * with the ARIA document role is a "non-native document" instead.
 */
private val GECKO_EMBEDDED_DOCUMENT_ROLES: Set<String> = setOf("internal frame", "document")

/**
 * Returns true if the event is for an unsupported package.
 */
val AccessibilityNodeInfo.shouldSkipPackage: Boolean
    get() {
        val packageName = this.packageName.takeUnless { it.isNullOrBlank() } ?: return true
        if (packageName.startsWith(prefix = PACKAGE_NAME_BITWARDEN_PREFIX)) return true
        if (packageName.contains(other = PACKAGE_NAME_LAUNCHER_PARTIAL, ignoreCase = true)) {
            return true
        }
        return PACKAGE_NAME_BLOCK_LIST.contains(packageName)
    }

/**
 * Returns true if the event is from the system UI package.
 */
val AccessibilityNodeInfo.isSystemPackage: Boolean
    get() = this.packageName == PACKAGE_NAME_SYSTEM_UI

/**
 * Fills the [AccessibilityNodeInfo] text field with the [value] provided.
 */
@OmitFromCoverage
fun AccessibilityNodeInfo.fillTextField(value: String?) {
    performAction(
        AccessibilityNodeInfo.ACTION_SET_TEXT,
        Bundle().apply {
            putString(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value)
        },
    )
}

/**
 * Determines if the [AccessibilityNodeInfo] is an instance of an EditText.
 */
val AccessibilityNodeInfo.isEditText: Boolean
    get() = className
        ?.let {
            try {
                Class.forName(it.toString())
            } catch (_: ClassNotFoundException) {
                null
            }
        }
        ?.let { EditText::class.java.isAssignableFrom(it) }
        ?: (className?.contains(other = "EditText") == true)

/**
 * Determines if the [AccessibilityNodeInfo] is web content for which the browser engine exposes
 * roles.
 */
val AccessibilityNodeInfo.hasWebRole: Boolean
    get() = this.chromiumRole != null || this.geckoRole != null

/**
 * Determines if the [AccessibilityNodeInfo] is web content from a Chromium based browser engine.
 * Filling multiple fields at once is only supported for this engine, see PM-49838.
 */
val AccessibilityNodeInfo.hasChromiumRole: Boolean
    get() = this.chromiumRole != null

/**
 * Determines if the [AccessibilityNodeInfo] is the root of a top-level web document.
 */
val AccessibilityNodeInfo.isTopLevelWebDocument: Boolean
    get() = className?.toString() == CLASS_NAME_WEB_VIEW

/**
 * Determines if the [AccessibilityNodeInfo] is the boundary of a document that is embedded in
 * another document.
 */
val AccessibilityNodeInfo.isEmbeddedWebDocument: Boolean
    get() {
        if (this.isTopLevelWebDocument) return false
        return this.chromiumRole?.let { it in CHROMIUM_FRAME_ROLES || it == CHROMIUM_DOCUMENT_ROLE }
            ?: (this.geckoRole in GECKO_EMBEDDED_DOCUMENT_ROLES)
    }

private val AccessibilityNodeInfo.chromiumRole: String?
    get() = extras?.getCharSequence(EXTRA_CHROMIUM_ROLE)?.toString()

private val AccessibilityNodeInfo.geckoRole: String?
    get() = extras?.getCharSequence(EXTRA_GECKO_ROLE)?.toString()

/**
 * Determines if the [AccessibilityNodeInfo] is a username field.
 */
fun AccessibilityNodeInfo.isUsername(
    knownUsernameField: KnownUsernameField,
    uriPath: String,
): Boolean {
    knownUsernameField.accessOptions.map { options ->
        if (options.matchingStrategy.matches(uriPath, options.matchValue)) {
            options
                .usernameViewIds
                .firstOrNull { viewId -> viewId == this@isUsername.viewIdResourceName }
                ?.let { return true }
        }
    }
    return false
}
