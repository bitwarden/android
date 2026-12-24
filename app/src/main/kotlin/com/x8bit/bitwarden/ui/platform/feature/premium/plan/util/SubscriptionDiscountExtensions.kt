package com.x8bit.bitwarden.ui.platform.feature.premium.plan.util

import com.bitwarden.ui.platform.resource.BitwardenPlurals
import com.bitwarden.ui.platform.resource.BitwardenString
import com.bitwarden.ui.util.Text
import com.bitwarden.ui.util.asPluralsText
import com.bitwarden.ui.util.asText
import com.x8bit.bitwarden.data.billing.repository.model.DiscountType
import com.x8bit.bitwarden.data.billing.repository.model.SubscriptionDiscount
import java.math.RoundingMode
import java.text.NumberFormat

private const val MONTHS_PER_YEAR: Int = 12

/**
 * Builds the display label for a discount row, mirroring the web cart summary.
 *
 * The coupon name ([SubscriptionDiscount.label]) is preferred when present; otherwise a label is
 * derived from the discount's type and value (e.g. "$5.00 discount" or "15% discount"). A
 * repeating coupon's [SubscriptionDiscount.durationInMonths] is appended as a qualifier (e.g.
 * "for 1 year" or "for 6 months").
 */
fun SubscriptionDiscount.toLabelText(currencyFormatter: NumberFormat): Text {
    val baseLabel = label
        ?.takeIf { it.isNotBlank() }
        ?.asText()
        ?: when (type) {
            DiscountType.AMOUNT_OFF -> {
                BitwardenString.x_discount.asText(currencyFormatter.format(value))
            }

            DiscountType.PERCENT_OFF -> {
                BitwardenString.x_percent_discount.asText(
                    value.setScale(0, RoundingMode.HALF_UP).toInt(),
                )
            }
        }
    return when (val months = durationInMonths) {
        null -> baseLabel
        MONTHS_PER_YEAR -> BitwardenString.x_for_one_year.asText(baseLabel)
        else -> BitwardenPlurals.x_for_y_months.asPluralsText(months, baseLabel, months)
    }
}
