package com.x8bit.bitwarden.data.autofill.accessibility.model

/**
 * A model representing a supported browser.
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
