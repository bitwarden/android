package com.x8bit.bitwarden.data.billing.repository.model

import java.math.BigDecimal
import java.time.Instant

/**
 * Domain model containing a premium subscription's billing and lifecycle details.
 *
 * All monetary values come straight from the server's Stripe invoice preview; none are computed
 * client-side.
 *
 * @property status The UI-facing subscription status.
 * @property cadence The billing cadence (annual or monthly).
 * @property seatsCost The cost of the seat line item for the current cadence.
 * @property seatsDiscounts The discounts scoped to the seat line item.
 * @property storageCost The cost of additional storage, or null if none.
 * @property storageDiscounts The discounts scoped to the additional storage line item.
 * @property subtotal The sum of the line items, net of their item-scoped discounts.
 * @property cartDiscounts The cart-wide discounts, applied against the [subtotal].
 * @property discountAmount The sum of every applied discount amount (cart-wide, seats, and
 * storage), or null if no discount is present.
 * @property estimatedTax The estimated tax charged on the next invoice.
 * @property total The total of the next invoice, tax included, before any account credit.
 * @property amountDue What the user is actually charged on the next invoice, after any account
 * credit is applied. Less than [total] when account credit applies.
 * @property nextCharge The date of the next charge, or null if not applicable.
 * @property cancelAt The date the subscription is scheduled to cancel at (the subscription is
 * still active until this date), or null if no future cancellation is scheduled.
 * @property canceledDate The date the subscription was canceled, or null.
 * @property suspensionDate The date the subscription will be suspended, or null.
 * @property gracePeriodDays The grace period in days, or null.
 */
data class SubscriptionInfo(
    val status: PremiumSubscriptionStatus,
    val cadence: PlanCadence,
    val seatsCost: BigDecimal,
    val seatsDiscounts: List<SubscriptionDiscount>,
    val storageCost: BigDecimal?,
    val storageDiscounts: List<SubscriptionDiscount>,
    val subtotal: BigDecimal,
    val cartDiscounts: List<SubscriptionDiscount>,
    val discountAmount: BigDecimal?,
    val estimatedTax: BigDecimal,
    val total: BigDecimal,
    val amountDue: BigDecimal,
    val nextCharge: Instant?,
    val cancelAt: Instant?,
    val canceledDate: Instant?,
    val suspensionDate: Instant?,
    val gracePeriodDays: Int?,
)
