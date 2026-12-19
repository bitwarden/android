package com.x8bit.bitwarden.data.billing.repository.model

import java.math.BigDecimal

/**
 * Domain model for a single discount applied to a premium subscription's invoice.
 *
 * @property type The kind of discount.
 * @property value The discount's face value: a whole-number percentage (0 to 100) for
 * [DiscountType.PERCENT_OFF], or dollars off for [DiscountType.AMOUNT_OFF].
 * @property amount The applied discount amount in dollars, as computed by Stripe.
 * @property label The coupon name to display, or null if the coupon has none.
 * @property durationInMonths The number of months a repeating coupon applies for, or null for
 * one-time and forever coupons.
 */
data class SubscriptionDiscount(
    val type: DiscountType,
    val value: BigDecimal,
    val amount: BigDecimal,
    val label: String?,
    val durationInMonths: Int?,
)

/**
 * The kind of discount applied to a premium subscription.
 */
enum class DiscountType {
    AMOUNT_OFF,
    PERCENT_OFF,
}
