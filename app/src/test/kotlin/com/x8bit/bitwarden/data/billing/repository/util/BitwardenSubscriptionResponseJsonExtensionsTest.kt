package com.x8bit.bitwarden.data.billing.repository.util

import com.bitwarden.network.model.BitwardenSubscriptionResponseJson
import com.bitwarden.network.model.CadenceTypeJson
import com.bitwarden.network.model.DiscountTypeJson
import com.bitwarden.network.model.InvoicePreviewDiscountJson
import com.bitwarden.network.model.InvoicePreviewItemJson
import com.bitwarden.network.model.InvoicePreviewJson
import com.bitwarden.network.model.PasswordManagerInvoicePreviewJson
import com.bitwarden.network.model.StorageJson
import com.bitwarden.network.model.SubscriptionStatusJson
import com.x8bit.bitwarden.data.billing.repository.model.DiscountType
import com.x8bit.bitwarden.data.billing.repository.model.PlanCadence
import com.x8bit.bitwarden.data.billing.repository.model.PremiumSubscriptionStatus
import com.x8bit.bitwarden.data.billing.repository.model.SubscriptionDiscount
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.time.Instant

class BitwardenSubscriptionResponseJsonExtensionsTest {

    @Test
    fun `toSubscriptionInfo maps ACTIVE and TRIALING to ACTIVE`() {
        listOf(SubscriptionStatusJson.ACTIVE, SubscriptionStatusJson.TRIALING).forEach {
            val info = buildResponse(status = it).toSubscriptionInfo()
            assertEquals(PremiumSubscriptionStatus.ACTIVE, info.status)
        }
    }

    @Test
    fun `toSubscriptionInfo maps CANCELED to CANCELED`() {
        val info = buildResponse(status = SubscriptionStatusJson.CANCELED).toSubscriptionInfo()
        assertEquals(PremiumSubscriptionStatus.CANCELED, info.status)
    }

    @Test
    fun `toSubscriptionInfo maps INCOMPLETE_EXPIRED to EXPIRED`() {
        val info = buildResponse(
            status = SubscriptionStatusJson.INCOMPLETE_EXPIRED,
        ).toSubscriptionInfo()
        assertEquals(PremiumSubscriptionStatus.EXPIRED, info.status)
    }

    @Test
    fun `toSubscriptionInfo maps INCOMPLETE to UPDATE_PAYMENT`() {
        val info = buildResponse(status = SubscriptionStatusJson.INCOMPLETE).toSubscriptionInfo()
        assertEquals(PremiumSubscriptionStatus.UPDATE_PAYMENT, info.status)
    }

    @Test
    fun `toSubscriptionInfo maps UNPAID to UNPAID`() {
        val info = buildResponse(status = SubscriptionStatusJson.UNPAID).toSubscriptionInfo()
        assertEquals(PremiumSubscriptionStatus.UNPAID, info.status)
    }

    @Test
    fun `toSubscriptionInfo maps PAST_DUE to PAST_DUE`() {
        val info = buildResponse(
            status = SubscriptionStatusJson.PAST_DUE,
        ).toSubscriptionInfo()
        assertEquals(PremiumSubscriptionStatus.PAST_DUE, info.status)
    }

    @Test
    fun `toSubscriptionInfo maps ACTIVE with cancelAt to PENDING_CANCELLATION`() {
        val info = buildResponse(
            status = SubscriptionStatusJson.ACTIVE,
            cancelAt = Instant.parse("2026-05-01T00:00:00Z"),
        ).toSubscriptionInfo()
        assertEquals(PremiumSubscriptionStatus.PENDING_CANCELLATION, info.status)
    }

    @Test
    fun `toSubscriptionInfo maps TRIALING with cancelAt to PENDING_CANCELLATION`() {
        val info = buildResponse(
            status = SubscriptionStatusJson.TRIALING,
            cancelAt = Instant.parse("2026-05-01T00:00:00Z"),
        ).toSubscriptionInfo()
        assertEquals(PremiumSubscriptionStatus.PENDING_CANCELLATION, info.status)
    }

    @Test
    fun `toSubscriptionInfo passes cancelAt through to SubscriptionInfo`() {
        val cancelAt = Instant.parse("2026-05-01T00:00:00Z")
        val info = buildResponse(cancelAt = cancelAt).toSubscriptionInfo()
        assertEquals(cancelAt, info.cancelAt)
    }

    @Test
    fun `toSubscriptionInfo maps CANCELED with cancelAt still to CANCELED`() {
        val info = buildResponse(
            status = SubscriptionStatusJson.CANCELED,
            cancelAt = Instant.parse("2026-05-01T00:00:00Z"),
        ).toSubscriptionInfo()
        assertEquals(PremiumSubscriptionStatus.CANCELED, info.status)
    }

    @Test
    fun `toSubscriptionInfo maps cadence to PlanCadence`() {
        val annually = buildResponse(cadence = CadenceTypeJson.ANNUALLY).toSubscriptionInfo()
        assertEquals(PlanCadence.ANNUALLY, annually.cadence)

        val monthly = buildResponse(cadence = CadenceTypeJson.MONTHLY).toSubscriptionInfo()
        assertEquals(PlanCadence.MONTHLY, monthly.cadence)
    }

    @Test
    fun `toSubscriptionInfo maps seatsCost and null storageCost when not present`() {
        val info = buildResponse(seatsCost = BigDecimal("19.80")).toSubscriptionInfo()
        assertEquals(BigDecimal("19.80"), info.seatsCost)
        assertNull(info.storageCost)
    }

    @Test
    fun `toSubscriptionInfo seatsCost is zero when seats are not present`() {
        val info = buildResponse(seatsCost = null).toSubscriptionInfo()
        assertEquals(BigDecimal.ZERO, info.seatsCost)
    }

    @Test
    fun `toSubscriptionInfo maps storageCost from additionalStorage when present`() {
        val info = buildResponse(
            seatsCost = BigDecimal("19.80"),
            storageCost = BigDecimal("24.00"),
        ).toSubscriptionInfo()
        assertEquals(BigDecimal("24.00"), info.storageCost)
    }

    @Test
    fun `toSubscriptionInfo storageCost multiplies unit cost by quantity`() {
        val info = buildResponse(
            storageCost = BigDecimal("4"),
            storageQuantity = 3,
        ).toSubscriptionInfo()
        assertEquals(BigDecimal("12"), info.storageCost)
    }

    @Test
    fun `toSubscriptionInfo seatsCost multiplies unit cost by quantity`() {
        val info = buildResponse(
            seatsCost = BigDecimal("19.80"),
            seatsQuantity = 2,
        ).toSubscriptionInfo()
        assertEquals(BigDecimal("39.60"), info.seatsCost)
    }

    @Test
    fun `toSubscriptionInfo discountAmount is null when no discounts`() {
        val info = buildResponse(discounts = null).toSubscriptionInfo()
        assertNull(info.discountAmount)
    }

    @Test
    fun `toSubscriptionInfo discountAmount uses the applied amount rather than the value`() {
        val info = buildResponse(
            discounts = listOf(
                buildDiscount(
                    type = DiscountTypeJson.PERCENT_OFF,
                    value = BigDecimal("15"),
                    amount = BigDecimal("4.50"),
                ),
            ),
        ).toSubscriptionInfo()
        assertEquals(BigDecimal("4.50"), info.discountAmount)
    }

    @Test
    fun `toSubscriptionInfo discountAmount sums the amounts of all invoice discounts`() {
        val info = buildResponse(
            discounts = listOf(
                buildDiscount(
                    type = DiscountTypeJson.AMOUNT_OFF,
                    value = BigDecimal("2.00"),
                    amount = BigDecimal("2.00"),
                ),
                buildDiscount(
                    type = DiscountTypeJson.PERCENT_OFF,
                    value = BigDecimal("10"),
                    amount = BigDecimal("1.98"),
                ),
            ),
        ).toSubscriptionInfo()
        assertEquals(BigDecimal("3.98"), info.discountAmount)
    }

    @Test
    fun `toSubscriptionInfo discountAmount sums cart-wide, seats, and storage discounts`() {
        val info = buildResponse(
            storageCost = BigDecimal("4"),
            seatsDiscounts = listOf(
                buildDiscount(
                    type = DiscountTypeJson.AMOUNT_OFF,
                    value = BigDecimal("5.00"),
                    amount = BigDecimal("5.00"),
                ),
            ),
            storageDiscounts = listOf(
                buildDiscount(
                    type = DiscountTypeJson.PERCENT_OFF,
                    value = BigDecimal("25"),
                    amount = BigDecimal("1.00"),
                ),
            ),
            discounts = listOf(
                buildDiscount(
                    type = DiscountTypeJson.AMOUNT_OFF,
                    value = BigDecimal("2.10"),
                    amount = BigDecimal("2.10"),
                ),
            ),
        ).toSubscriptionInfo()
        assertEquals(BigDecimal("8.10"), info.discountAmount)
    }

    @Test
    fun `toSubscriptionInfo discountAmount includes item-level discounts alone`() {
        val info = buildResponse(
            seatsDiscounts = listOf(
                buildDiscount(
                    type = DiscountTypeJson.AMOUNT_OFF,
                    value = BigDecimal("5.00"),
                    amount = BigDecimal("5.00"),
                ),
            ),
            discounts = null,
        ).toSubscriptionInfo()
        assertEquals(BigDecimal("5.00"), info.discountAmount)
    }

    @Test
    fun `toSubscriptionInfo maps discounts into their seats, storage, and cart-wide scopes`() {
        val seatsDiscount = buildDiscount(
            type = DiscountTypeJson.PERCENT_OFF,
            value = BigDecimal("10"),
            amount = BigDecimal("1.98"),
            label = "Seat Coupon",
            durationInMonths = 12,
        )
        val storageDiscount = buildDiscount(
            type = DiscountTypeJson.AMOUNT_OFF,
            value = BigDecimal("1.00"),
            amount = BigDecimal("1.00"),
        )
        val cartDiscount = buildDiscount(
            type = DiscountTypeJson.AMOUNT_OFF,
            value = BigDecimal("2.10"),
            amount = BigDecimal("2.10"),
            label = "Welcome Coupon",
            durationInMonths = 3,
        )
        val info = buildResponse(
            storageCost = BigDecimal("4"),
            seatsDiscounts = listOf(seatsDiscount),
            storageDiscounts = listOf(storageDiscount),
            discounts = listOf(cartDiscount),
        ).toSubscriptionInfo()
        assertEquals(
            listOf(
                SubscriptionDiscount(
                    type = DiscountType.PERCENT_OFF,
                    value = BigDecimal("10"),
                    amount = BigDecimal("1.98"),
                    label = "Seat Coupon",
                    durationInMonths = 12,
                ),
            ),
            info.seatsDiscounts,
        )
        assertEquals(
            listOf(
                SubscriptionDiscount(
                    type = DiscountType.AMOUNT_OFF,
                    value = BigDecimal("1.00"),
                    amount = BigDecimal("1.00"),
                    label = null,
                    durationInMonths = null,
                ),
            ),
            info.storageDiscounts,
        )
        assertEquals(
            listOf(
                SubscriptionDiscount(
                    type = DiscountType.AMOUNT_OFF,
                    value = BigDecimal("2.10"),
                    amount = BigDecimal("2.10"),
                    label = "Welcome Coupon",
                    durationInMonths = 3,
                ),
            ),
            info.cartDiscounts,
        )
    }

    @Test
    fun `toSubscriptionInfo discount lists are empty when no discounts are present`() {
        val info = buildResponse(storageCost = BigDecimal("4")).toSubscriptionInfo()
        assertEquals(emptyList<SubscriptionDiscount>(), info.seatsDiscounts)
        assertEquals(emptyList<SubscriptionDiscount>(), info.storageDiscounts)
        assertEquals(emptyList<SubscriptionDiscount>(), info.cartDiscounts)
    }

    @Test
    fun `toSubscriptionInfo subtotal sums line items net of item-level discounts only`() {
        // 19.80 + (4 * 3) - 5.00 - 1.00 = 25.80; the cart-wide discount is not subtracted.
        val info = buildResponse(
            seatsCost = BigDecimal("19.80"),
            storageCost = BigDecimal("4"),
            storageQuantity = 3,
            seatsDiscounts = listOf(
                buildDiscount(
                    type = DiscountTypeJson.AMOUNT_OFF,
                    value = BigDecimal("5.00"),
                    amount = BigDecimal("5.00"),
                ),
            ),
            storageDiscounts = listOf(
                buildDiscount(
                    type = DiscountTypeJson.AMOUNT_OFF,
                    value = BigDecimal("1.00"),
                    amount = BigDecimal("1.00"),
                ),
            ),
            discounts = listOf(
                buildDiscount(
                    type = DiscountTypeJson.AMOUNT_OFF,
                    value = BigDecimal("2.10"),
                    amount = BigDecimal("2.10"),
                ),
            ),
        ).toSubscriptionInfo()
        assertEquals(BigDecimal("25.80"), info.subtotal)
    }

    @Test
    fun `toSubscriptionInfo passes estimatedTax through`() {
        val info = buildResponse(estimatedTax = BigDecimal("3.85")).toSubscriptionInfo()
        assertEquals(BigDecimal("3.85"), info.estimatedTax)
    }

    @Test
    fun `toSubscriptionInfo total passes the invoice total through`() {
        val info = buildResponse(
            seatsCost = BigDecimal("19.80"),
            storageCost = BigDecimal("24.00"),
            discounts = listOf(
                buildDiscount(
                    type = DiscountTypeJson.AMOUNT_OFF,
                    value = BigDecimal("2.10"),
                    amount = BigDecimal("2.10"),
                ),
            ),
            estimatedTax = BigDecimal("3.85"),
            total = BigDecimal("45.55"),
        ).toSubscriptionInfo()
        assertEquals(BigDecimal("45.55"), info.total)
    }

    @Test
    fun `toSubscriptionInfo amountDue passes the invoice amountDue through`() {
        val info = buildResponse(
            total = BigDecimal("45.55"),
            amountDue = BigDecimal("35.55"),
        ).toSubscriptionInfo()
        assertEquals(BigDecimal("45.55"), info.total)
        assertEquals(BigDecimal("35.55"), info.amountDue)
    }

    @Test
    fun `toSubscriptionInfo maps timestamps and gracePeriod`() {
        val canceled = Instant.parse("2026-01-01T00:00:00Z")
        val next = Instant.parse("2027-04-21T17:35:42Z")
        val suspension = Instant.parse("2026-05-02T00:00:00Z")
        val info = buildResponse(
            canceled = canceled,
            nextPaymentAttempt = next,
            suspension = suspension,
            gracePeriod = 14,
        ).toSubscriptionInfo()
        assertEquals(canceled, info.canceledDate)
        assertEquals(next, info.nextCharge)
        assertEquals(suspension, info.suspensionDate)
        assertEquals(14, info.gracePeriodDays)
    }

    @Test
    fun `toSubscriptionInfo has null timestamps and gracePeriod when not provided`() {
        val info = buildResponse().toSubscriptionInfo()
        assertNull(info.cancelAt)
        assertNull(info.canceledDate)
        assertNull(info.nextCharge)
        assertNull(info.suspensionDate)
        assertNull(info.gracePeriodDays)
    }

    private fun buildDiscount(
        type: DiscountTypeJson,
        value: BigDecimal,
        amount: BigDecimal,
        label: String? = null,
        durationInMonths: Int? = null,
    ): InvoicePreviewDiscountJson = InvoicePreviewDiscountJson(
        type = type,
        value = value,
        amount = amount,
        label = label,
        durationInMonths = durationInMonths,
    )

    @Suppress("LongParameterList")
    private fun buildResponse(
        status: SubscriptionStatusJson = SubscriptionStatusJson.ACTIVE,
        cadence: CadenceTypeJson = CadenceTypeJson.ANNUALLY,
        seatsCost: BigDecimal? = BigDecimal("19.80"),
        seatsQuantity: Long = 1,
        seatsDiscounts: List<InvoicePreviewDiscountJson>? = null,
        storageCost: BigDecimal? = null,
        storageQuantity: Long = 1,
        storageDiscounts: List<InvoicePreviewDiscountJson>? = null,
        discounts: List<InvoicePreviewDiscountJson>? = null,
        estimatedTax: BigDecimal = BigDecimal.ZERO,
        total: BigDecimal = BigDecimal("19.80"),
        amountDue: BigDecimal = total,
        storage: StorageJson? = null,
        cancelAt: Instant? = null,
        canceled: Instant? = null,
        nextPaymentAttempt: Instant? = null,
        suspension: Instant? = null,
        gracePeriod: Int? = null,
    ): BitwardenSubscriptionResponseJson = BitwardenSubscriptionResponseJson(
        status = status,
        invoicePreview = InvoicePreviewJson(
            passwordManager = PasswordManagerInvoicePreviewJson(
                seats = seatsCost?.let {
                    InvoicePreviewItemJson(
                        quantity = seatsQuantity,
                        cost = it,
                        discounts = seatsDiscounts,
                    )
                },
                additionalStorage = storageCost?.let {
                    InvoicePreviewItemJson(
                        quantity = storageQuantity,
                        cost = it,
                        discounts = storageDiscounts,
                    )
                },
            ),
            cadence = cadence,
            discounts = discounts,
            startingBalance = null,
            estimatedTax = estimatedTax,
            total = total,
            amountDue = amountDue,
            nextPaymentAttempt = nextPaymentAttempt,
        ),
        storage = storage,
        cancelAt = cancelAt,
        canceled = canceled,
        suspension = suspension,
        gracePeriod = gracePeriod,
    )
}
