package com.x8bit.bitwarden.data.platform.util

import androidx.core.net.toUri
import com.bitwarden.core.data.util.decodeFromStringOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.util.Base64

/**
 * The prefix of every login URI that pairs the login with a desktop app.
 */
private const val DESKTOP_APP_URI_PREFIX: String = "desktopapp://"

/**
 * Everything before the query of a Desktop Autotype Pairing URI.
 */
private const val AUTOTYPE_PAIRING_URI_BASE: String = "${DESKTOP_APP_URI_PREFIX}autotype?"
private const val VERSION_PARAM: String = "version"
private const val DATA_PARAM: String = "data"
private const val SUPPORTED_SCHEMA_MAJOR_VERSION: Double = 1.0

/**
 * Only major version 1 of the pairing URI format is supported.
 */
private val SUPPORTED_VERSION_REGEX: Regex = Regex(pattern = "^1\\.\\d+\\.\\d+$")

/**
 * Matches a non-negative number in the JSON number grammar.
 */
private val NON_NEGATIVE_JSON_NUMBER_REGEX: Regex = Regex(
    pattern = "^(0|[1-9]\\d*)(\\.\\d+)?([eE][+-]?\\d+)?$",
)

/**
 * Whether this [String] is a desktop app URI. The UI only shows a URI as a desktop app when it
 * starts with the exact, lowercase [DESKTOP_APP_URI_PREFIX].
 */
fun String?.isDesktopAppUri(): Boolean = this?.startsWith(prefix = DESKTOP_APP_URI_PREFIX) == true

/**
 * Returns the name of the app this Desktop Autotype Pairing URI pairs the login with, or `null`
 * if this [String] is not a valid pairing URI of a supported version.
 *
 * A valid pairing URI has the format `desktopapp://autotype?version=<version>&data=<data>`, where
 * `version` is a 1.x.y SemVer version and `data` is unpadded base64url encoded UTF-8 JSON that
 * adheres to a 1.x.y version of the Autotype Pairing Data Schema.
 *
 * This mirrors `DesktopAutotypePairingUri.fromString` in the clients repository, which is the
 * source of truth for the format.
 *
 * The URI holds decrypted vault data (including the paired app's path), so it must never be
 * logged.
 */
fun String.getDesktopAutotypePairingAppNameOrNull(): String? {
    if (!this.startsWith(prefix = AUTOTYPE_PAIRING_URI_BASE) || this.contains(char = '#')) {
        return null
    }
    val uri = this.toUri()
    val version = uri.getQueryParameter(VERSION_PARAM) ?: return null
    if (!SUPPORTED_VERSION_REGEX.matches(input = version)) return null
    val encodedData = uri.getQueryParameter(DATA_PARAM) ?: return null
    val data = encodedData.decodeBase64UrlJsonOrNull() ?: return null
    return data.getAutotypePairingAppNameOrNull()
}

/**
 * Decodes this base64url [String] into a [JsonObject], or `null` if it is not valid base64url
 * encoded JSON.
 */
private fun String.decodeBase64UrlJsonOrNull(): JsonObject? {
    val decodedDataString = try {
        Base64.getUrlDecoder().decode(this).toString(charset = Charsets.UTF_8)
    } catch (_: IllegalArgumentException) {
        // Invalid base64url or invalid JSON (a SerializationException)
        return null
    }
    return Json.decodeFromStringOrNull<JsonObject>(string = decodedDataString)
}

/**
 * Returns the app name from this Autotype Pairing Data, or `null` if this does not adhere to a
 * 1.x.y version of the Autotype Pairing Data Schema. Unknown properties are ignored.
 */
private fun JsonObject.getAutotypePairingAppNameOrNull(): String? {
    val metadata = this["metadata"] as? JsonObject ?: return null
    val schemaVersion = metadata["schemaVersion"] as? JsonObject ?: return null
    val appData = this["appData"] as? JsonObject ?: return null
    val clientData = this["clientData"] as? JsonObject ?: return null

    val isValid =
        schemaVersion["major"].getNonNegativeIntegerOrNull() == SUPPORTED_SCHEMA_MAJOR_VERSION &&
            schemaVersion["minor"].getNonNegativeIntegerOrNull() != null &&
            schemaVersion["patch"].getNonNegativeIntegerOrNull() != null &&
            metadata["pairingTimestamp"].getNonNegativeIntegerOrNull() != null &&
            appData["normalizedPath"].getNonEmptyStringOrNull() != null &&
            clientData["packagingType"].getNonEmptyStringOrNull() != null

    return if (isValid) {
        appData["name"].getNonEmptyStringOrNull()
    } else {
        null
    }
}

/**
 * Returns the value of this [JsonElement] if it is a non-empty JSON string.
 */
private fun JsonElement?.getNonEmptyStringOrNull(): String? =
    (this as? JsonPrimitive)
        ?.takeIf { it.isString }
        ?.content
        ?.takeIf { it.isNotEmpty() }

/**
 * Returns the value of this [JsonElement] if it is a JSON number that is a non-negative integer.
 * The value is returned as a [Double] to match how JSON numbers are compared on other clients.
 */
private fun JsonElement?.getNonNegativeIntegerOrNull(): Double? =
    (this as? JsonPrimitive)
        ?.takeUnless { it.isString }
        ?.content
        ?.takeIf { NON_NEGATIVE_JSON_NUMBER_REGEX.matches(input = it) }
        ?.toDoubleOrNull()
        ?.takeIf { it.isFinite() && it % 1.0 == 0.0 }
