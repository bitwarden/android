package com.bitwarden.ui.platform.components.model

import androidx.compose.ui.graphics.Color

/**
 * Data for a short label displayed beneath the text of a menu or dialog row.
 *
 * @property text The text of the label. Screen readers read it after the row's own text.
 * @property color The color of the label.
 */
data class SupportingLabelData(
    val text: String,
    val color: Color,
)
