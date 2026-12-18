package com.x8bit.bitwarden.data.autofill.accessibility.model

/**
 * A model representing a supported browser.
 *
 * @property packageName The browser's package name.
 * @property possibleUrlFieldIds View IDs of the browser's URL field. These are checked first.
 * @property possibleUrlSemanticIds Compose test tags of the browser's URL field, used when none of
 * the [possibleUrlFieldIds] are found. These are only searched for inside the views listed in
 * [possibleToolbarContainerIds].
 * @property possibleToolbarContainerIds View IDs of the toolbar containers that hold the URL
 * field. If this is empty, or none of these views are found, [possibleUrlSemanticIds] are never
 * matched.
 * @property urlExtractor Extracts the URL from the URL field's text or content description,
 * returning `null` if it contains no URL.
 */
data class Browser(
    val packageName: String,
    val possibleUrlFieldIds: List<String>,
    val possibleUrlSemanticIds: List<String> = emptyList(),
    val possibleToolbarContainerIds: List<String> = emptyList(),
    val urlExtractor: (String) -> String? = { it },
) {
    constructor(
        packageName: String,
        urlFieldId: String,
        urlExtractor: (String) -> String? = { it },
    ) : this(
        packageName = packageName,
        possibleUrlFieldIds = listOf(urlFieldId),
        possibleUrlSemanticIds = emptyList(),
        urlExtractor = urlExtractor,
    )
}
