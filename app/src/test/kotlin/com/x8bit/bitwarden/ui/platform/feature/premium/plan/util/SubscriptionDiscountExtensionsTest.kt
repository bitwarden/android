package com.x8bit.bitwarden.ui.platform.feature.premium.plan.util

import com.bitwarden.ui.platform.resource.BitwardenPlurals
import com.bitwarden.ui.platform.resource.BitwardenString
import com.bitwarden.ui.util.asPluralsText
import com.bitwarden.ui.util.asText
import com.x8bit.bitwarden.data.billing.repository.model.DiscountType
import com.x8bit.bitwarden.data.billing.repository.model.SubscriptionDiscount
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Locale

class SubscriptionDiscountExtensionsTest {
    private val currencyFormatter: NumberFormat = NumberFormat.getCurrencyInstance(Locale.US)

    @Test
    fun `toLabelText uses the coupon name when present`() {
        assertEquals(
            "Welcome Coupon".asText(),
            buildDiscount(label = "Welcome Coupon").toLabelText(currencyFormatter),
        )
    }

    @Test
    fun `toLabelText derives an amount-off label when the coupon name is missing or blank`() {
        val expected = BitwardenString.x_discount.asText("$5.00")
        assertEquals(
            expected,
            buildDiscount(type = DiscountType.AMOUNT_OFF, value = BigDecimal("5"), label = null)
                .toLabelText(currencyFormatter),
        )
        assertEquals(
            expected,
            buildDiscount(type = DiscountType.AMOUNT_OFF, value = BigDecimal("5"), label = " ")
                .toLabelText(currencyFormatter),
        )
    }

    @Test
    fun `toLabelText derives a rounded percent-off label when the coupon name is missing`() {
        assertEquals(
            BitwardenString.x_percent_discount.asText(13),
            buildDiscount(type = DiscountType.PERCENT_OFF, value = BigDecimal("12.5"))
                .toLabelText(currencyFormatter),
        )
    }

    @Test
    fun `toLabelText appends a one-year qualifier for a 12-month coupon`() {
        assertEquals(
            BitwardenString.x_for_one_year.asText("Welcome Coupon".asText()),
            buildDiscount(label = "Welcome Coupon", durationInMonths = 12)
                .toLabelText(currencyFormatter),
        )
    }

    @Test
    fun `toLabelText appends a months qualifier for other repeating coupons`() {
        assertEquals(
            BitwardenPlurals.x_for_y_months.asPluralsText(3, "Welcome Coupon".asText(), 3),
            buildDiscount(label = "Welcome Coupon", durationInMonths = 3)
                .toLabelText(currencyFormatter),
        )
    }

    private fun buildDiscount(
        type: DiscountType = DiscountType.AMOUNT_OFF,
        value: BigDecimal = BigDecimal("2.10"),
        label: String? = null,
        durationInMonths: Int? = null,
    ): SubscriptionDiscount = SubscriptionDiscount(
        type = type,
        value = value,
        amount = value,
        label = label,
        durationInMonths = durationInMonths,
    )
}
