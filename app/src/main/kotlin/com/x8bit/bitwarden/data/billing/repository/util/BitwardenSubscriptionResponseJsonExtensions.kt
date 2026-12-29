package com.x8bit.bitwarden.data.billing.repository.util

import com.bitwarden.network.model.BitwardenSubscriptionResponseJson
import com.bitwarden.network.model.CadenceTypeJson
import com.bitwarden.network.model.DiscountTypeJson
import com.bitwarden.network.model.InvoicePreviewDiscountJson
import com.bitwarden.network.model.InvoicePreviewItemJson
import com.bitwarden.network.model.SubscriptionStatusJson
import com.x8bit.bitwarden.data.billing.repository.model.DiscountType
import com.x8bit.bitwarden.data.billing.repository.model.PlanCadence
import com.x8bit.bitwarden.data.billing.repository.model.PremiumSubscriptionStatus
import com.x8bit.bitwarden.data.billing.repository.model.SubscriptionDiscount
import com.x8bit.bitwarden.data.billing.repository.model.SubscriptionInfo
import java.math.BigDecimal

/**
 * Maps a [BitwardenSubscriptionResponseJson] into a [SubscriptionInfo] domain model.
 *
 * The invoice preview's monetary values come straight from Stripe, so the totals and discount
 * amounts pass through as-is rather than being computed client-side. Each line item's `cost` is
 * a per-unit price, so its contribution is `cost * quantity`. The `subtotal` is the sum of the
 * line items net of their item-scoped discounts, which is the base the cart-wide discounts apply
 * against. The `discountAmount` sums the applied amount of every discount: cart-wide, seats, and
 * additional storage.
 */
fun BitwardenSubscriptionResponseJson.toSubscriptionInfo(): SubscriptionInfo {
    val passwordManager = invoicePreview.passwordManager
    val seatsCost = passwordManager.seats?.lineTotal() ?: BigDecimal.ZERO
    val seatsDiscounts = passwordManager.seats?.discounts.toSubscriptionDiscounts()
    val storageCost = passwordManager.additionalStorage?.lineTotal()
    val storageDiscounts = passwordManager.additionalStorage?.discounts.toSubscriptionDiscounts()
    val cartDiscounts = invoicePreview.discounts.toSubscriptionDiscounts()
    val itemDiscountAmount = (seatsDiscounts + storageDiscounts).sumOfAmounts()
    val subtotal = seatsCost + (storageCost ?: BigDecimal.ZERO) -
        (itemDiscountAmount ?: BigDecimal.ZERO)
    val discountAmount = (cartDiscounts + seatsDiscounts + storageDiscounts).sumOfAmounts()

    return SubscriptionInfo(
        status = toPremiumSubscriptionStatus(),
        cadence = invoicePreview.cadence.toPlanCadence(),
        seatsCost = seatsCost,
        seatsDiscounts = seatsDiscounts,
        storageCost = storageCost,
        storageDiscounts = storageDiscounts,
        subtotal = subtotal,
        cartDiscounts = cartDiscounts,
        discountAmount = discountAmount,
        estimatedTax = invoicePreview.estimatedTax,
        total = invoicePreview.total,
        amountDue = invoicePreview.amountDue,
        nextCharge = invoicePreview.nextPaymentAttempt,
        cancelAt = cancelAt,
        canceledDate = canceled,
        suspensionDate = suspension,
        gracePeriodDays = gracePeriod,
    )
}

private fun BitwardenSubscriptionResponseJson.toPremiumSubscriptionStatus():
    PremiumSubscriptionStatus = when (status) {
    SubscriptionStatusJson.ACTIVE,
    SubscriptionStatusJson.TRIALING,
        -> {
        if (cancelAt != null) {
            PremiumSubscriptionStatus.PENDING_CANCELLATION
        } else {
            PremiumSubscriptionStatus.ACTIVE
        }
    }

    SubscriptionStatusJson.CANCELED -> PremiumSubscriptionStatus.CANCELED
    SubscriptionStatusJson.INCOMPLETE_EXPIRED -> PremiumSubscriptionStatus.EXPIRED
    SubscriptionStatusJson.INCOMPLETE -> PremiumSubscriptionStatus.UPDATE_PAYMENT
    SubscriptionStatusJson.UNPAID -> PremiumSubscriptionStatus.UNPAID
    SubscriptionStatusJson.PAST_DUE -> PremiumSubscriptionStatus.PAST_DUE
}

private fun InvoicePreviewItemJson.lineTotal(): BigDecimal = cost.multiply(quantity.toBigDecimal())

private fun List<InvoicePreviewDiscountJson>?.toSubscriptionDiscounts():
    List<SubscriptionDiscount> = this.orEmpty().map { it.toSubscriptionDiscount() }

private fun InvoicePreviewDiscountJson.toSubscriptionDiscount(): SubscriptionDiscount =
    SubscriptionDiscount(
        type = type.toDiscountType(),
        value = value,
        amount = amount,
        label = label,
        durationInMonths = durationInMonths,
    )

private fun List<SubscriptionDiscount>.sumOfAmounts(): BigDecimal? =
    this
        .takeIf { it.isNotEmpty() }
        ?.map { it.amount }
        ?.reduce(operation = BigDecimal::add)

private fun DiscountTypeJson.toDiscountType(): DiscountType = when (this) {
    DiscountTypeJson.AMOUNT_OFF -> DiscountType.AMOUNT_OFF
    DiscountTypeJson.PERCENT_OFF -> DiscountType.PERCENT_OFF
}

private fun CadenceTypeJson.toPlanCadence(): PlanCadence = when (this) {
    CadenceTypeJson.ANNUALLY -> PlanCadence.ANNUALLY
    CadenceTypeJson.MONTHLY -> PlanCadence.MONTHLY
}
