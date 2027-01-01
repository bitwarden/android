package com.x8bit.bitwarden.data.autofill.accessibility.parser

import android.net.Uri
import android.view.accessibility.AccessibilityNodeInfo
import androidx.core.net.toUri
import com.x8bit.bitwarden.data.autofill.accessibility.manager.AccessibilityNodeInfoManager
import com.x8bit.bitwarden.data.autofill.accessibility.manager.DEFAULT_MAX_RECURSION_DEPTH
import com.x8bit.bitwarden.data.autofill.accessibility.model.FillableFields
import com.x8bit.bitwarden.data.autofill.accessibility.parser.util.logAccessibilityNodeInfo
import com.x8bit.bitwarden.data.autofill.accessibility.util.getSupportedBrowserOrNull
import com.x8bit.bitwarden.data.autofill.accessibility.util.hasChromiumRole
import com.x8bit.bitwarden.data.autofill.accessibility.util.hasWebRole
import com.x8bit.bitwarden.data.autofill.accessibility.util.isEditText
import com.x8bit.bitwarden.data.autofill.accessibility.util.isEmbeddedWebDocument
import com.x8bit.bitwarden.data.autofill.accessibility.util.isTopLevelWebDocument
import com.x8bit.bitwarden.data.autofill.accessibility.util.toUriOrNull
import com.x8bit.bitwarden.data.platform.util.hasHttpProtocol
import timber.log.Timber

/**
 * The default implementation for the [AccessibilityParser].
 */
internal class AccessibilityParserImpl(
    private val accessibilityNodeInfoManager: AccessibilityNodeInfoManager,
) : AccessibilityParser {
    override fun parseForFillableFields(
        rootNode: AccessibilityNodeInfo,
        uri: Uri,
    ): FillableFields {
        val nodes = accessibilityNodeInfoManager
            .findAccessibilityNodeInfoList(rootNode = rootNode) { it.isFillable }
        val focusedNodes = nodes.filter { it.isFocused }
        val isBrowser = rootNode.packageName?.toString()?.getSupportedBrowserOrNull() != null
        val shouldUseNativeFields = focusedNodes.isEmpty() || focusedNodes.any { !it.hasWebRole }
        if (!isBrowser && shouldUseNativeFields) {
            return buildFillableFields(uri = uri, nodes = nodes.filter { !it.hasWebRole })
        }
        val focusedNode = focusedNodes.singleOrNull()
        return when {
            focusedNode?.hasWebRole == true -> {
                parseWebDocument(focusedNode = focusedNode, uri = uri)
            }

            // Roles are not available, so only the focused field is used.
            focusedNode?.isWebField == true -> focusedNode.toFillableFields()

            isBrowser && hasFocusableFields(uri = uri, nodes = nodes) -> {
                unfillable(reason = FillableFields.UnfillableReason.FOCUS_REQUIRED)
            }

            else -> unfillable(reason = null)
        }
    }

    override fun parseForUriOrPackageName(rootNode: AccessibilityNodeInfo): Uri? {
        rootNode.logAccessibilityNodeInfo(depth = 0)
        val packageName = rootNode.packageName.toString()
        val browser = packageName
            .getSupportedBrowserOrNull()
            ?: return "androidapp://$packageName".toUri()
        return browser
            .possibleUrlFieldIds
            .flatMap { viewId ->
                rootNode.findAccessibilityNodeInfosByViewId("$packageName:id/$viewId")
            }
            .ifEmpty {
                browser
                    .possibleUrlSemanticIds
                    .flatMap { semanticId ->
                        // Semantic IDs are exposed as viewIdResourceName via testTagsAsResourceId
                        // and cannot be found via findAccessibilityNodeInfosByViewId on Firefox.
                        accessibilityNodeInfoManager.findAccessibilityNodeInfoList(rootNode) {
                            it.viewIdResourceName == semanticId
                        }
                    }
            }
            .firstNotNullOfOrNull { node ->
                val urlText = node.text?.toString()?.takeIf { it.isNotEmpty() }
                    ?: node.contentDescription?.toString()?.takeIf { it.isNotEmpty() }
                    ?: return@firstNotNullOfOrNull null
                browser
                    .urlExtractor(urlText)
                    ?.trim()
                    ?.let { rawUrl ->
                        if (rawUrl.contains(other = ".") && !rawUrl.hasHttpProtocol()) {
                            "https://$rawUrl"
                        } else {
                            rawUrl
                        }
                    }
            }
            ?.toUriOrNull()
    }

    /**
     * Parses the fields from the top-level document that contains the [focusedNode]. Embedded
     * documents are not supported.
     */
    private fun parseWebDocument(
        focusedNode: AccessibilityNodeInfo,
        uri: Uri,
    ): FillableFields {
        val ancestors = focusedNode.findWebAncestors()
        return when {
            ancestors.any { it.isEmbeddedWebDocument } -> {
                Timber.d("Skipping autofill for a field in an embedded document.")
                unfillable(reason = FillableFields.UnfillableReason.EMBEDDED_DOCUMENT)
            }

            !ancestors.hasTopLevelDocument -> {
                Timber.d("Skipping autofill for a field without a top-level document.")
                unfillable(reason = null)
            }

            !focusedNode.hasChromiumRole -> focusedNode.toFillableFields()

            else -> {
                buildFillableFields(
                    uri = uri,
                    nodes = accessibilityNodeInfoManager.findAccessibilityNodeInfoList(
                        rootNode = ancestors.last(),
                        isBoundary = { it.isEmbeddedWebDocument },
                        predicate = { it.isFillable },
                    ),
                )
            }
        }
    }

    /**
     * Whether any of the web fields in the [nodes] could be filled if the user focused it.
     */
    private fun hasFocusableFields(uri: Uri, nodes: List<AccessibilityNodeInfo>): Boolean {
        val webNodes = nodes.filter { it.isWebField }
        return webNodes.any { it.isPassword || !it.hasChromiumRole } ||
            accessibilityNodeInfoManager.findUsernameAccessibilityNodeInfo(
                uri = uri,
                allNodes = webNodes,
                passwordNodes = emptyList(),
            ) != null
    }

    private fun buildFillableFields(
        uri: Uri,
        nodes: List<AccessibilityNodeInfo>,
    ): FillableFields {
        val passwordNodes = nodes.filter { it.isPassword }
        return FillableFields(
            usernameField = accessibilityNodeInfoManager.findUsernameAccessibilityNodeInfo(
                uri = uri,
                allNodes = nodes,
                passwordNodes = passwordNodes,
            ),
            passwordFields = passwordNodes,
        )
    }
}

private val AccessibilityNodeInfo.isFillable: Boolean
    get() = this.isEditText || this.isPassword

/**
 * Whether this field of a browser is part of a page, instead of the browser itself (e.g. the URL
 * bar).
 */
private val AccessibilityNodeInfo.isWebField: Boolean
    get() = this.isPassword || this.hasWebRole || this.findWebAncestors().hasTopLevelDocument

/**
 * Whether the ancestors found by [findWebAncestors] reach the root of the top-level document.
 */
private val List<AccessibilityNodeInfo>.hasTopLevelDocument: Boolean
    get() = this.lastOrNull()?.isTopLevelWebDocument == true

/**
 * Finds the ancestors of this node, from the closest one up to and including the root of the
 * top-level document.
 */
private fun AccessibilityNodeInfo.findWebAncestors(): List<AccessibilityNodeInfo> {
    val ancestors = mutableListOf<AccessibilityNodeInfo>()
    var node = this.parent
    while (node != null && ancestors.size < DEFAULT_MAX_RECURSION_DEPTH) {
        ancestors.add(node)
        if (node.isTopLevelWebDocument) break
        node = node.parent
    }
    return ancestors
}

/**
 * Creates a [FillableFields] that only fills this node.
 */
private fun AccessibilityNodeInfo.toFillableFields(): FillableFields =
    if (this.isPassword) {
        FillableFields(usernameField = null, passwordFields = listOf(this))
    } else {
        FillableFields(usernameField = this, passwordFields = emptyList())
    }

private fun unfillable(reason: FillableFields.UnfillableReason?): FillableFields =
    FillableFields(
        usernameField = null,
        passwordFields = emptyList(),
        unfillableReason = reason,
    )
