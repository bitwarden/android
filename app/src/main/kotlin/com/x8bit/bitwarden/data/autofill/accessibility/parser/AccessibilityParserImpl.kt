package com.x8bit.bitwarden.data.autofill.accessibility.parser

import android.net.Uri
import android.view.accessibility.AccessibilityNodeInfo
import androidx.core.net.toUri
import com.x8bit.bitwarden.data.autofill.accessibility.manager.AccessibilityNodeInfoManager
import com.x8bit.bitwarden.data.autofill.accessibility.model.FillableFields
import com.x8bit.bitwarden.data.autofill.accessibility.parser.util.logAccessibilityNodeInfo
import com.x8bit.bitwarden.data.autofill.accessibility.util.getSupportedBrowserOrNull
import com.x8bit.bitwarden.data.autofill.accessibility.util.isEditText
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
            .findAccessibilityNodeInfoList(rootNode = rootNode) {
                it.isEditText || it.isPassword
            }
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
                val toolbarNodes = browser
                    .possibleToolbarContainerIds
                    .flatMap { containerId ->
                        rootNode.findAccessibilityNodeInfosByViewId("$packageName:id/$containerId")
                    }
                if (toolbarNodes.isEmpty() && browser.possibleUrlSemanticIds.isNotEmpty()) {
                    Timber.d("No toolbar container found for $packageName")
                }
                browser
                    .possibleUrlSemanticIds
                    .flatMap { semanticId ->
                        // Semantic IDs are exposed as viewIdResourceName via testTagsAsResourceId
                        // and cannot be found via findAccessibilityNodeInfosByViewId on Firefox.
                        toolbarNodes.flatMap { toolbarNode ->
                            accessibilityNodeInfoManager.findAccessibilityNodeInfoList(
                                toolbarNode,
                            ) {
                                it.viewIdResourceName == semanticId
                            }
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
}
