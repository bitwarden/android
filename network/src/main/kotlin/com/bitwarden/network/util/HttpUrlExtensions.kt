package com.bitwarden.network.util

import okhttp3.HttpUrl

/**
 * Returns `true` if this [HttpUrl] has the same origin (scheme, host, and port) as the [other]
 * [HttpUrl].
 */
internal fun HttpUrl.hasSameOriginAs(other: HttpUrl): Boolean =
    scheme == other.scheme && host == other.host && port == other.port
