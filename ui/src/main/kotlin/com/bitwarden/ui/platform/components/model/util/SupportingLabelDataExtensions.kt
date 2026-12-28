package com.bitwarden.ui.platform.components.model.util

import com.bitwarden.ui.platform.components.model.SupportingLabelData

/**
 * Appends the text of the [supportingLabel], if there is one, to this content description.
 */
fun String.withSupportingLabel(supportingLabel: SupportingLabelData?): String =
    listOfNotNull(this, supportingLabel?.text).joinToString(separator = ", ")
