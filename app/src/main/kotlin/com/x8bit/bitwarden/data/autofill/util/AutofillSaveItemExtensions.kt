package com.x8bit.bitwarden.data.autofill.util

import com.x8bit.bitwarden.data.autofill.model.AutofillSaveItem

/**
 * Pick the [AutofillSaveItem] to save from the items of every fill context in a save request, in
 * the order the contexts were created.
 *
 * Normally the last item is the one to save. A login that is split over more than one screen is
 * the exception: the username is on an earlier screen and only the password is on the last one, so
 * the last item has no username. When that happens, use the username from the most recent earlier
 * login item for the same URI.
 */
fun List<AutofillSaveItem>.toSaveItemWithEarlierUsername(): AutofillSaveItem? {
    val last = lastOrNull() ?: return null
    if (last !is AutofillSaveItem.Login || !last.username.isNullOrBlank()) return last

    // Only a login for the same URI is used, so that a username from some other app or site is
    // never combined with this password. The URI is compared exactly, so a login split over screens
    // on different hosts (for example, accounts. and login. subdomains) is not merged.
    val earlierUsername = dropLast(1)
        .filterIsInstance<AutofillSaveItem.Login>()
        .lastOrNull { it.uri == last.uri && !it.username.isNullOrBlank() }
        ?.username
    return earlierUsername?.let { last.copy(username = it) } ?: last
}

/**
 * A constant, log-safe name for the type of this [AutofillSaveItem]. Avoids reflection, which
 * would also log obfuscated class names in builds that minify the app.
 */
val AutofillSaveItem.logName: String
    get() = when (this) {
        is AutofillSaveItem.Card -> "Card"
        is AutofillSaveItem.Login -> "Login"
    }
