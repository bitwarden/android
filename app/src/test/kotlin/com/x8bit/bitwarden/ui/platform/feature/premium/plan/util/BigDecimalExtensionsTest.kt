package com.x8bit.bitwarden.ui.platform.feature.premium.plan.util

import com.bitwarden.ui.platform.resource.BitwardenString
import com.bitwarden.ui.util.asText
import com.x8bit.bitwarden.data.billing.repository.model.PlanCadence
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Locale

class BigDecimalExtensionsTest {
    private val currencyFormatter: NumberFormat = createCurrencyFormatter()

    @Test
    fun `toBillingAmountText returns the per-year rate for an annual cadence`() {
        assertEquals(
            BitwardenString.billing_rate_per_year.asText("$10.00"),
            BigDecimal("10").toBillingAmountText(PlanCadence.ANNUALLY, currencyFormatter),
        )
    }

    @Test
    fun `toBillingAmountText returns the per-month rate for a monthly cadence`() {
        assertEquals(
            BitwardenString.billing_rate_per_month.asText("$10.00"),
            BigDecimal("10").toBillingAmountText(PlanCadence.MONTHLY, currencyFormatter),
        )
    }

    @Test
    fun `createCurrencyFormatter formats US dollars when the device uses another locale`() {
        val defaultLocale = Locale.getDefault()
        Locale.setDefault(Locale.GERMANY)
        try {
            assertEquals("$1,234.50", createCurrencyFormatter().format(BigDecimal("1234.5")))
        } finally {
            Locale.setDefault(defaultLocale)
        }
    }

    @Test
    fun `toMonthlyMoneyText formats a twelfth of the yearly price rounded to the cent`() {
        assertEquals("$1.65", BigDecimal("19.80").toMonthlyMoneyText(currencyFormatter))
        assertEquals("$0.83", BigDecimal("10").toMonthlyMoneyText(currencyFormatter))
    }

    @Test
    fun `toRequiredMoneyText coerces null to a formatted zero`() {
        assertEquals("$0.00", null.toRequiredMoneyText(currencyFormatter))
    }

    @Test
    fun `toRequiredMoneyText formats zero and positive amounts`() {
        assertEquals("$0.00", BigDecimal.ZERO.toRequiredMoneyText(currencyFormatter))
        assertEquals("$10.00", BigDecimal("10").toRequiredMoneyText(currencyFormatter))
    }

    @Test
    fun `toPresentMoneyText returns null only when the amount is null`() {
        assertNull(null.toPresentMoneyText(currencyFormatter))
    }

    @Test
    fun `toPresentMoneyText renders zero and positive amounts`() {
        assertEquals("$0.00", BigDecimal.ZERO.toPresentMoneyText(currencyFormatter))
        assertEquals("$10.00", BigDecimal("10").toPresentMoneyText(currencyFormatter))
    }

    @Test
    fun `toDiscountMoneyText returns null when the amount is null or non-positive`() {
        assertNull(null.toDiscountMoneyText(currencyFormatter))
        assertNull(BigDecimal.ZERO.toDiscountMoneyText(currencyFormatter))
        assertNull(BigDecimal("-5").toDiscountMoneyText(currencyFormatter))
    }

    @Test
    fun `toDiscountMoneyText formats a positive amount as a negative money string`() {
        assertEquals("\u2212$5.00", BigDecimal("5").toDiscountMoneyText(currencyFormatter))
    }
}
