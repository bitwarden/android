package com.x8bit.bitwarden.data.autofill.capture.util

import android.app.assist.AssistStructure
import android.view.View
import android.view.ViewStructure
import android.view.autofill.AutofillId
import com.x8bit.bitwarden.data.autofill.capture.model.AutofillCaptureType
import com.x8bit.bitwarden.data.autofill.capture.model.CapturedAutofillView
import com.x8bit.bitwarden.data.autofill.capture.model.CapturedBounds
import com.x8bit.bitwarden.data.autofill.capture.model.CapturedHtmlAttribute
import com.x8bit.bitwarden.data.autofill.capture.model.CapturedHtmlInfo
import com.x8bit.bitwarden.data.autofill.capture.model.CapturedParserResult
import com.x8bit.bitwarden.data.autofill.capture.model.CapturedViewNode
import com.x8bit.bitwarden.data.autofill.capture.model.CapturedWindowNode
import com.x8bit.bitwarden.data.autofill.model.AutofillRequest
import com.x8bit.bitwarden.data.autofill.model.AutofillView
import java.net.URI
import java.net.URISyntaxException

/**
 * HTML attributes that can hold what the user typed, so they are never captured.
 */
private val VALUE_HTML_ATTRIBUTES: Set<String> = setOf("value")

/**
 * URI schemes that mean the capture came from web content.
 */
private val WEB_SCHEMES: Set<String> = setOf("http", "https")

/**
 * Characters that are not safe in a capture file name.
 */
private val UNSAFE_FILE_NAME_CHARACTERS: Regex = Regex("[^A-Za-z0-9._-]")

/**
 * The windows of a captured [AssistStructure], plus a lookup from each [AutofillId] to the
 * capture-local [CapturedViewNode.nodeId] it was given.
 */
data class CapturedStructure(
    val windows: List<CapturedWindowNode>,
    val nodeIdsByAutofillId: Map<AutofillId, Int>,
)

/**
 * Converts this [AssistStructure] into its captured form. Field values (`text` and
 * `autofillValue`) are never read.
 */
fun AssistStructure.toCapturedStructure(): CapturedStructure {
    var nextNodeId = 0
    val nodeIdsByAutofillId = mutableMapOf<AutofillId, Int>()

    fun AssistStructure.ViewNode.capture(): CapturedViewNode {
        val nodeId = nextNodeId++
        autofillId?.let { nodeIdsByAutofillId.putIfAbsent(it, nodeId) }
        return CapturedViewNode(
            nodeId = nodeId,
            autofillId = autofillId?.toString(),
            className = className,
            idEntry = idEntry,
            idPackage = idPackage,
            hint = hint,
            contentDescription = contentDescription?.toString(),
            autofillHints = autofillHints?.toList(),
            autofillType = autofillType,
            autofillOptions = autofillOptions?.map { it.toString() },
            inputType = inputType,
            isFocused = isFocused,
            visibility = visibility.toVisibilityName(),
            alpha = alpha,
            isEnabled = isEnabled,
            webDomain = webDomain,
            webScheme = webScheme,
            htmlInfo = htmlInfo?.toCapturedHtmlInfo(),
            bounds = CapturedBounds(
                left = left,
                top = top,
                width = width,
                height = height,
            ),
            children = (0 until childCount).mapNotNull { index -> getChildAt(index)?.capture() },
        )
    }

    val windows = (0 until windowNodeCount).map { index ->
        val windowNode = getWindowNodeAt(index)
        CapturedWindowNode(
            title = windowNode.title?.toString(),
            displayId = windowNode.displayId,
            root = windowNode.rootViewNode?.capture(),
        )
    }
    return CapturedStructure(
        windows = windows,
        nodeIdsByAutofillId = nodeIdsByAutofillId,
    )
}

/**
 * Converts a [View] visibility value into its name (`VISIBLE`, `INVISIBLE` or `GONE`).
 */
fun Int.toVisibilityName(): String =
    when (this) {
        View.VISIBLE -> "VISIBLE"
        View.INVISIBLE -> "INVISIBLE"
        View.GONE -> "GONE"
        else -> "UNKNOWN($this)"
    }

/**
 * Converts a visibility name from [toVisibilityName] back into its [View] value. Unknown or
 * missing names are treated as [View.VISIBLE].
 */
fun String?.toVisibilityValue(): Int =
    when (this) {
        "INVISIBLE" -> View.INVISIBLE
        "GONE" -> View.GONE
        else -> View.VISIBLE
    }

/**
 * Converts this [ViewStructure.HtmlInfo] into its captured form, dropping any attribute that can
 * hold a field value.
 */
fun ViewStructure.HtmlInfo.toCapturedHtmlInfo(): CapturedHtmlInfo =
    CapturedHtmlInfo(
        tag = tag,
        attributes = attributes
            .orEmpty()
            .filterNot { it.first.lowercase() in VALUE_HTML_ATTRIBUTES }
            .map { CapturedHtmlAttribute(name = it.first, value = it.second) },
    )

/**
 * Converts this [AutofillRequest] into its captured form, referring to views by the
 * capture-local ids in [nodeIdsByAutofillId].
 */
fun AutofillRequest.toCapturedParserResult(
    nodeIdsByAutofillId: Map<AutofillId, Int>,
): CapturedParserResult =
    when (this) {
        AutofillRequest.Unfillable -> CapturedParserResult.Unfillable
        is AutofillRequest.Fillable -> {
            CapturedParserResult.Fillable(
                partition = partition::class.java.simpleName,
                packageName = packageName,
                uri = uri,
                views = partition.views.map { view ->
                    CapturedAutofillView(
                        nodeId = nodeIdsByAutofillId[view.data.autofillId],
                        type = view.captureTypeName,
                        isFocused = view.data.isFocused,
                        website = view.data.website,
                    )
                },
                ignoredNodeIds = ignoreAutofillIds.mapNotNull { nodeIdsByAutofillId[it] },
            )
        }
    }

/**
 * A readable type name such as `Login.Username`. Relies on class names, which is only safe
 * because captures are limited to non-minified debug builds.
 */
private val AutofillView.captureTypeName: String
    get() = javaClass.name
        .substringAfter("${AutofillView::class.java.name}$")
        .replace('$', '.')

/**
 * Returns the host of this URI if it is a web (`http` or `https`) URI, otherwise null. App URIs
 * such as `androidapp://com.example` return null.
 */
fun String.toWebHostOrNull(): String? =
    try {
        URI(this)
            .takeIf { it.scheme?.lowercase() in WEB_SCHEMES }
            ?.host
            ?.takeUnless { it.isBlank() }
    } catch (_: URISyntaxException) {
        null
    }

/**
 * Returns the first non-blank `webDomain` found in these windows, searching depth first, or null
 * if there is no web content.
 */
fun List<CapturedWindowNode>.firstWebDomainOrNull(): String? {
    fun CapturedViewNode.find(): String? =
        webDomain?.takeUnless { it.isBlank() } ?: children.firstNotNullOfOrNull { it.find() }
    return firstNotNullOfOrNull { it.root?.find() }
}

/**
 * Builds a capture file name such as `example.com_fill_1765300000000.json` from the website or
 * package [name], the request [type] and the capture time.
 */
fun toCaptureFileName(
    name: String?,
    type: AutofillCaptureType,
    epochMillis: Long,
): String {
    val safeName = name
        ?.replace(UNSAFE_FILE_NAME_CHARACTERS, "_")
        ?.takeUnless { it.isBlank() }
        ?: "unknown"
    return "${safeName}_${type.name.lowercase()}_$epochMillis.json"
}
