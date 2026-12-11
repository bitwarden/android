package com.x8bit.bitwarden.data.billing.repository

import app.cash.turbine.test
import com.bitwarden.core.data.util.asFailure
import com.bitwarden.core.data.util.asSuccess
import com.bitwarden.network.model.BitwardenSubscriptionResponseJson
import com.bitwarden.network.model.CadenceTypeJson
import com.bitwarden.network.model.CheckoutSessionResponseJson
import com.bitwarden.network.model.GetSubscriptionResponse
import com.bitwarden.network.model.InvoicePreviewItemJson
import com.bitwarden.network.model.InvoicePreviewJson
import com.bitwarden.network.model.PasswordManagerInvoicePreviewJson
import com.bitwarden.network.model.PortalUrlResponseJson
import com.bitwarden.network.model.PremiumPlanResponseJson
import com.bitwarden.network.model.SubscriptionStatusJson
import com.bitwarden.network.service.BillingService
import com.x8bit.bitwarden.data.billing.manager.PlayBillingManager
import com.x8bit.bitwarden.data.billing.repository.model.CheckoutSessionResult
import com.x8bit.bitwarden.data.billing.repository.model.CustomerPortalResult
import com.x8bit.bitwarden.data.billing.repository.model.PlanCadence
import com.x8bit.bitwarden.data.billing.repository.model.PremiumPlanPricingResult
import com.x8bit.bitwarden.data.billing.repository.model.PremiumSubscriptionStatus
import com.x8bit.bitwarden.data.billing.repository.model.SubscriptionInfo
import com.x8bit.bitwarden.data.billing.repository.model.SubscriptionResult
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.math.BigDecimal

class BillingRepositoryTest {

    private val mutableIsInAppBillingSupportedFlow = MutableStateFlow(false)
    private val playBillingManager = mockk<PlayBillingManager> {
        every {
            isInAppBillingSupportedFlow
        } returns mutableIsInAppBillingSupportedFlow
    }
    private val billingService = mockk<BillingService>()
    private val repository = BillingRepositoryImpl(
        playBillingManager = playBillingManager,
        billingService = billingService,
    )

    @Test
    fun `isInAppBillingSupportedFlow should delegate to PlayBillingManager`() =
        runTest {
            assertFalse(repository.isInAppBillingSupportedFlow.value)

            mutableIsInAppBillingSupportedFlow.value = true

            assertTrue(repository.isInAppBillingSupportedFlow.value)
        }

    @Test
    fun `getCheckoutSessionUrl when service returns success should return Success`() =
        runTest {
            val expectedUrl =
                "https://checkout.stripe.com/c/pay/test_session_123"
            coEvery {
                billingService.createCheckoutSession()
            } returns CheckoutSessionResponseJson(checkoutSessionUrl = expectedUrl).asSuccess()

            val result = repository.getCheckoutSessionUrl()

            assertEquals(CheckoutSessionResult.Success(url = expectedUrl), result)
        }

    @Test
    fun `getCheckoutSessionUrl when service returns failure should return Error`() =
        runTest {
            val exception = RuntimeException("Network error")
            coEvery {
                billingService.createCheckoutSession()
            } returns exception.asFailure()

            val result = repository.getCheckoutSessionUrl()

            assertEquals(
                CheckoutSessionResult.Error(error = exception),
                result,
            )
        }

    @Test
    fun `getPortalUrl when service returns success should return Success`() =
        runTest {
            val expectedUrl =
                "https://billing.stripe.com/p/session/test_portal_456"
            coEvery {
                billingService.getPortalUrl()
            } returns PortalUrlResponseJson(url = expectedUrl).asSuccess()

            val result = repository.getPortalUrl()

            assertEquals(CustomerPortalResult.Success(url = expectedUrl), result)
        }

    @Test
    fun `getPortalUrl when service returns failure should return Error`() =
        runTest {
            val exception = RuntimeException("Network error")
            coEvery {
                billingService.getPortalUrl()
            } returns exception.asFailure()

            val result = repository.getPortalUrl()

            assertEquals(
                CustomerPortalResult.Error(error = exception),
                result,
            )
        }

    @Test
    fun `getPremiumPlanPricing when service returns success should return formatted pricing`() =
        runTest {
            coEvery {
                billingService.getPremiumPlan()
            } returns PremiumPlanResponseJson(
                name = "Premium",
                legacyYear = null,
                isAvailable = true,
                seat = PremiumPlanResponseJson.PurchasableJson(
                    stripePriceId = "premium-annually-2026",
                    price = BigDecimal("19.99"),
                    provided = 0,
                ),
                storage = PremiumPlanResponseJson.PurchasableJson(
                    stripePriceId = "personal-storage-gb-annually",
                    price = BigDecimal("4.00"),
                    provided = 5,
                ),
            ).asSuccess()

            val result = repository.getPremiumPlanPricing()

            assertEquals(
                PremiumPlanPricingResult.Success(
                    annualPrice = BigDecimal("19.99"),
                ),
                result,
            )
        }

    @Test
    fun `getPremiumPlanPricing when service returns failure should return Error`() =
        runTest {
            val exception = RuntimeException("Network error")
            coEvery {
                billingService.getPremiumPlan()
            } returns exception.asFailure()

            val result = repository.getPremiumPlanPricing()

            assertEquals(
                PremiumPlanPricingResult.Error(error = exception),
                result,
            )
        }

    @Test
    fun `getSubscription when service returns Success should return Success`() =
        runTest {
            coEvery {
                billingService.getSubscription()
            } returns GetSubscriptionResponse.Success(
                subscription = ACTIVE_SUBSCRIPTION_RESPONSE,
            ).asSuccess()

            val result = repository.getSubscription()

            assertEquals(
                SubscriptionResult.Success(
                    subscription = SubscriptionInfo(
                        status = PremiumSubscriptionStatus.ACTIVE,
                        cadence = PlanCadence.ANNUALLY,
                        seatsCost = BigDecimal("19.80"),
                        seatsDiscounts = emptyList(),
                        storageCost = null,
                        storageDiscounts = emptyList(),
                        subtotal = BigDecimal("19.80"),
                        cartDiscounts = emptyList(),
                        discountAmount = null,
                        estimatedTax = BigDecimal.ZERO,
                        total = BigDecimal("19.80"),
                        amountDue = BigDecimal("19.80"),
                        nextCharge = null,
                        cancelAt = null,
                        canceledDate = null,
                        suspensionDate = null,
                        gracePeriodDays = null,
                    ),
                ),
                result,
            )
        }

    @Test
    fun `getSubscription when service returns NotFound should return NotFound`() = runTest {
        coEvery {
            billingService.getSubscription()
        } returns GetSubscriptionResponse.NotFound.asSuccess()

        val result = repository.getSubscription()

        assertEquals(SubscriptionResult.NotFound, result)
    }

    @Test
    fun `getSubscription when service returns failure should return Error`() =
        runTest {
            val exception = RuntimeException("Network error")
            coEvery {
                billingService.getSubscription()
            } returns exception.asFailure()

            val result = repository.getSubscription()

            assertEquals(
                SubscriptionResult.Error(error = exception),
                result,
            )
        }

    @Test
    fun `getSubscriptionFlow should emit Success when getSubscription returns Success`() =
        runTest {
            coEvery {
                billingService.getSubscription()
            } returns GetSubscriptionResponse.Success(ACTIVE_SUBSCRIPTION_RESPONSE).asSuccess()

            repository.getSubscriptionFlow().test {
                repository.getSubscription()

                assertEquals(
                    SubscriptionResult.Success(
                        subscription = SubscriptionInfo(
                            status = PremiumSubscriptionStatus.ACTIVE,
                            cadence = PlanCadence.ANNUALLY,
                            seatsCost = BigDecimal("19.80"),
                            seatsDiscounts = emptyList(),
                            storageCost = null,
                            storageDiscounts = emptyList(),
                            subtotal = BigDecimal("19.80"),
                            cartDiscounts = emptyList(),
                            discountAmount = null,
                            estimatedTax = BigDecimal.ZERO,
                            total = BigDecimal("19.80"),
                            amountDue = BigDecimal("19.80"),
                            nextCharge = null,
                            cancelAt = null,
                            canceledDate = null,
                            suspensionDate = null,
                            gracePeriodDays = null,
                        ),
                    ),
                    awaitItem(),
                )
            }
        }

    @Test
    fun `getSubscriptionFlow should emit NotFound when getSubscription returns NotFound`() =
        runTest {
            coEvery {
                billingService.getSubscription()
            } returns GetSubscriptionResponse.NotFound.asSuccess()

            repository.getSubscriptionFlow().test {
                expectNoEvents()

                repository.getSubscription()
                assertEquals(SubscriptionResult.NotFound, awaitItem())
            }
        }

    @Test
    fun `getSubscriptionFlow should emit Error when getSubscription returns failure`() =
        runTest {
            val exception = RuntimeException("Network error")
            coEvery { billingService.getSubscription() } returns exception.asFailure()

            repository.getSubscriptionFlow().test {
                expectNoEvents()

                repository.getSubscription()
                assertEquals(SubscriptionResult.Error(error = exception), awaitItem())
            }
        }

    @Test
    fun `getSubscriptionFlow should emit a result for each call to getSubscription`() =
        runTest {
            val exception = RuntimeException("Network error")
            coEvery {
                billingService.getSubscription()
            } returns GetSubscriptionResponse.NotFound.asSuccess() andThen exception.asFailure()

            repository.getSubscriptionFlow().test {
                expectNoEvents()

                repository.getSubscription()
                assertEquals(SubscriptionResult.NotFound, awaitItem())

                repository.getSubscription()
                assertEquals(SubscriptionResult.Error(error = exception), awaitItem())
            }
        }
}

private val ACTIVE_SUBSCRIPTION_RESPONSE = BitwardenSubscriptionResponseJson(
    status = SubscriptionStatusJson.ACTIVE,
    invoicePreview = InvoicePreviewJson(
        passwordManager = PasswordManagerInvoicePreviewJson(
            seats = InvoicePreviewItemJson(
                quantity = 1,
                cost = BigDecimal("19.80"),
                discounts = null,
            ),
            additionalStorage = null,
        ),
        cadence = CadenceTypeJson.ANNUALLY,
        discounts = null,
        startingBalance = null,
        estimatedTax = BigDecimal.ZERO,
        total = BigDecimal("19.80"),
        amountDue = BigDecimal("19.80"),
        nextPaymentAttempt = null,
    ),
    storage = null,
    cancelAt = null,
    canceled = null,
    suspension = null,
    gracePeriod = null,
)
