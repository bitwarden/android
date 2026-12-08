package com.bitwarden.ui.platform.components.model

import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.Color

/**
 * Data for a short label displayed beneath the text of a menu or dialog row, with an optional
 * decorative icon displayed at the end of the row.
 *
 * @property text The text of the label. Screen readers read it after the row's own text.
 * @property color The color of both the label and the icon.
 * @property iconRes The resource of the decorative icon, which screen readers skip.
 */
data class SupportingLabelData(
    val text: String,
    val color: Color,
    @field:DrawableRes val iconRes: Int? = null,
)
