package com.x8bit.bitwarden.data.autofill.capture.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * A single captured autofill request: the structure the OS handed to the autofill service, plus
 * what the parser decided about it at capture time.
 *
 * Captures never contain field values (`ViewNode.text` / `ViewNode.autofillValue`).
 *
 * @property schemaVersion The version of this capture format.
 * @property metadata Information about where and when the capture was taken.
 * @property windows The captured window hierarchy.
 * @property recordedResult What the parser returned for this structure at capture time. A record
 * of what happened on the device; it is never edited.
 */
@Serializable
data class AutofillCapture(
    @SerialName("schemaVersion")
    val schemaVersion: Int,

    @SerialName("metadata")
    val metadata: AutofillCaptureMetadata,

    @SerialName("windows")
    val windows: List<CapturedWindowNode>,

    @SerialName("recordedResult")
    val recordedResult: CapturedParserResult,
)

/**
 * Information about where and when an [AutofillCapture] was taken.
 *
 * @property requestType Whether this was a fill or a save request.
 * @property capturedAt The ISO-8601 time of the capture.
 * @property packageName The package that owns the captured structure.
 * @property packageVersion The version name of [packageName], if it could be read.
 * @property website The host of the website being filled, or null for native app captures.
 * @property sdkInt The Android API level of the device.
 * @property deviceManufacturer The device manufacturer.
 * @property deviceModel The device model.
 * @property bitwardenVersion The Bitwarden app version that took the capture.
 * @property featureFlags The parser-affecting feature flags in effect at capture time.
 * @property fillAssist The Fill Assist state at capture time, which can change the parser result.
 */
@Serializable
data class AutofillCaptureMetadata(
    @SerialName("requestType")
    val requestType: AutofillCaptureType,

    @SerialName("capturedAt")
    val capturedAt: String,

    @SerialName("packageName")
    val packageName: String?,

    @SerialName("packageVersion")
    val packageVersion: String?,

    @SerialName("website")
    val website: String?,

    @SerialName("sdkInt")
    val sdkInt: Int,

    @SerialName("deviceManufacturer")
    val deviceManufacturer: String,

    @SerialName("deviceModel")
    val deviceModel: String,

    @SerialName("bitwardenVersion")
    val bitwardenVersion: String,

    @SerialName("featureFlags")
    val featureFlags: Map<String, Boolean>,

    @SerialName("fillAssist")
    val fillAssist: CapturedFillAssist? = null,
)

/**
 * The Fill Assist state at capture time.
 *
 * @property isEnabled Whether Fill Assist was on (the feature flag and the user setting).
 * @property hasHostRules Whether Fill Assist had targeting rules for the captured website. When
 * true, the parser result may come from those rules rather than the parser's own heuristics.
 */
@Serializable
data class CapturedFillAssist(
    @SerialName("isEnabled")
    val isEnabled: Boolean,

    @SerialName("hasHostRules")
    val hasHostRules: Boolean,
)

/**
 * The kind of autofill request that was captured.
 */
@Serializable
enum class AutofillCaptureType {
    @SerialName("FILL")
    FILL,

    @SerialName("SAVE")
    SAVE,
}

/**
 * A captured `AssistStructure.WindowNode`.
 *
 * @property title The window title (usually `package/activity`).
 * @property displayId The display the window is on.
 * @property root The root view of the window, if present.
 */
@Serializable
data class CapturedWindowNode(
    @SerialName("title")
    val title: String?,

    @SerialName("displayId")
    val displayId: Int,

    @SerialName("root")
    val root: CapturedViewNode?,
)

/**
 * A captured `AssistStructure.ViewNode`, holding only the properties the autofill parser reads
 * plus layout bounds for labeling.
 *
 * @property nodeId A capture-local id, unique within one [AutofillCapture]. Parser results refer
 * to views by this id.
 * @property autofillId The `AutofillId.toString()` value, for debugging only.
 * @property visibility `VISIBLE`, `INVISIBLE` or `GONE`. Null in captures taken before it was
 * recorded.
 * @property alpha The view's opacity, from 0 to 1. Null in captures taken before it was recorded.
 * @property isEnabled Whether the view is enabled. Null in captures taken before it was recorded.
 * @property contentDescription The accessibility label. Some apps only label inputs this way.
 * Null when the view has none, or in captures taken before it was recorded.
 */
@Serializable
data class CapturedViewNode(
    @SerialName("nodeId")
    val nodeId: Int,

    @SerialName("autofillId")
    val autofillId: String?,

    @SerialName("className")
    val className: String?,

    @SerialName("idEntry")
    val idEntry: String?,

    @SerialName("idPackage")
    val idPackage: String?,

    @SerialName("hint")
    val hint: String?,

    @SerialName("contentDescription")
    val contentDescription: String? = null,

    @SerialName("autofillHints")
    val autofillHints: List<String>?,

    @SerialName("autofillType")
    val autofillType: Int,

    @SerialName("autofillOptions")
    val autofillOptions: List<String>?,

    @SerialName("inputType")
    val inputType: Int,

    @SerialName("isFocused")
    val isFocused: Boolean,

    @SerialName("visibility")
    val visibility: String? = null,

    @SerialName("alpha")
    val alpha: Float? = null,

    @SerialName("isEnabled")
    val isEnabled: Boolean? = null,

    @SerialName("webDomain")
    val webDomain: String?,

    @SerialName("webScheme")
    val webScheme: String?,

    @SerialName("htmlInfo")
    val htmlInfo: CapturedHtmlInfo?,

    @SerialName("bounds")
    val bounds: CapturedBounds,

    @SerialName("children")
    val children: List<CapturedViewNode>,
)

/**
 * A captured `ViewStructure.HtmlInfo`.
 *
 * @property tag The HTML tag (e.g. `input`).
 * @property attributes The HTML attributes, in order. Attributes that can hold a field value are
 * dropped at capture time.
 */
@Serializable
data class CapturedHtmlInfo(
    @SerialName("tag")
    val tag: String,

    @SerialName("attributes")
    val attributes: List<CapturedHtmlAttribute>,
)

/**
 * A single captured HTML attribute.
 */
@Serializable
data class CapturedHtmlAttribute(
    @SerialName("name")
    val name: String,

    @SerialName("value")
    val value: String?,
)

/**
 * The bounds of a view, relative to its parent.
 */
@Serializable
data class CapturedBounds(
    @SerialName("left")
    val left: Int,

    @SerialName("top")
    val top: Int,

    @SerialName("width")
    val width: Int,

    @SerialName("height")
    val height: Int,
)

/**
 * What the parser decided about a captured structure.
 */
@Serializable
sealed class CapturedParserResult {

    /**
     * The parser found nothing it could fill.
     */
    @Serializable
    @SerialName("unfillable")
    data object Unfillable : CapturedParserResult()

    /**
     * The parser found a fillable partition.
     *
     * @property partition The partition type (`Login`, `Card` or `Identity`).
     * @property packageName The package name the parser resolved.
     * @property uri The URI the parser resolved.
     * @property views The views in the partition.
     * @property ignoredNodeIds The [CapturedViewNode.nodeId]s the parser ignored.
     */
    @Serializable
    @SerialName("fillable")
    data class Fillable(
        @SerialName("partition")
        val partition: String,

        @SerialName("packageName")
        val packageName: String?,

        @SerialName("uri")
        val uri: String?,

        @SerialName("views")
        val views: List<CapturedAutofillView>,

        @SerialName("ignoredNodeIds")
        val ignoredNodeIds: List<Int>,
    ) : CapturedParserResult()
}

/**
 * A single view the parser placed in a partition.
 *
 * @property nodeId The [CapturedViewNode.nodeId] of the view, or null if it couldn't be matched.
 * @property type The view type (e.g. `Login.Username`, `Card.Number`).
 * @property isFocused Whether the parser saw this view as focused.
 * @property website The website the parser associated with this view.
 */
@Serializable
data class CapturedAutofillView(
    @SerialName("nodeId")
    val nodeId: Int?,

    @SerialName("type")
    val type: String,

    @SerialName("isFocused")
    val isFocused: Boolean,

    @SerialName("website")
    val website: String?,
)
