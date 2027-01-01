package com.x8bit.bitwarden.data.autofill.accessibility.util

import android.net.Uri
import androidx.core.net.toUri
import com.bitwarden.annotation.OmitFromCoverage
import java.net.URISyntaxException

/**
 * Attempts to parse a [Uri] from a string and returns null if an error occurs.
 */
@OmitFromCoverage
fun String.toUriOrNull(): Uri? =
    try {
        this.toUri()
    } catch (_: URISyntaxException) {
        null
    }

/**
 * Determines if this [Uri] and the [other] one represent the same website origin or app.
 */
fun Uri.isSameOriginOrApp(other: Uri): Boolean =
    this.scheme == other.scheme && this.authority == other.authority
