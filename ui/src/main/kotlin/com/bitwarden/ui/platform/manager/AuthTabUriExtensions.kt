package com.bitwarden.ui.platform.manager

import android.net.Uri
import androidx.core.net.toUri

/**
 * The path of the WebAuthn mobile connector page. Shared by whoever builds the connector url and
 * [withAuthTabParam], which matches it.
 */
const val WEB_AUTHN_MOBILE_CONNECTOR_PATH: String = "/webauthn-mobile-connector.html"
private const val AUTH_TAB_PARAM_KEY: String = "tab"
private const val AUTH_TAB_PARAM_VALUE: String = "authtab"

/**
 * Returns this [Uri] with `tab=authtab` added when it is the WebAuthn connector url, so the
 * connector page knows the app opened it in an Auth Tab. Any other [Uri] is returned unchanged.
 *
 * The path is matched with `endsWith` so self-hosted path prefixes match. An existing `tab` param
 * is replaced, never duplicated. The query is edited as text so the rest of it (including the
 * unencoded base64 `data`), its param order and any fragment stay byte-identical.
 */
internal fun Uri.withAuthTabParam(): Uri {
    if (path?.endsWith(suffix = WEB_AUTHN_MOBILE_CONNECTOR_PATH) != true) return this
    val raw = toString()
    val withoutFragment = raw.substringBefore(delimiter = '#')
    val fragment = raw.removePrefix(prefix = withoutFragment)
    val base = withoutFragment.substringBefore(delimiter = '?')
    val query = withoutFragment.substringAfter(delimiter = '?', missingDelimiterValue = "")
    val otherParams = if (query.isEmpty()) {
        emptyList()
    } else {
        query.split('&').filterNot { it.substringBefore(delimiter = '=') == AUTH_TAB_PARAM_KEY }
    }
    val params = (otherParams + "$AUTH_TAB_PARAM_KEY=$AUTH_TAB_PARAM_VALUE").joinToString("&")
    return "$base?$params$fragment".toUri()
}
