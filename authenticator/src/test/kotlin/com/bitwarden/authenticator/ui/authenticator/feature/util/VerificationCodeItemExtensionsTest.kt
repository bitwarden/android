package com.bitwarden.authenticator.ui.authenticator.feature.util

import com.bitwarden.authenticator.data.authenticator.manager.util.createMockLocalAuthenticatorItemSource
import com.bitwarden.authenticator.data.authenticator.manager.util.createMockSharedAuthenticatorItemSource
import com.bitwarden.authenticator.data.authenticator.manager.util.createMockVerificationCodeItem
import com.bitwarden.authenticator.data.authenticator.repository.model.AuthenticatorItem
import com.bitwarden.authenticator.data.authenticator.repository.model.SharedVerificationCodesState
import com.bitwarden.authenticator.ui.platform.components.listitem.model.VerificationCodeDisplayItem
import com.bitwarden.ui.platform.components.icon.model.IconData
import com.bitwarden.ui.platform.resource.BitwardenDrawable
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class VerificationCodeItemExtensionsTest {

    @Test
    fun `toDisplayItem should map Local items correctly`() {
        val alertThresholdSeconds = 7
        val favoriteItem = createMockVerificationCodeItem(
            number = 1,
            source = createMockLocalAuthenticatorItemSource(isFavorite = true),
        )
        val nonFavoriteItem = createMockVerificationCodeItem(number = 2)

        val expectedFavoriteItem = VerificationCodeDisplayItem(
            id = favoriteItem.id,
            title = favoriteItem.issuer!!,
            subtitle = favoriteItem.label,
            timeLeftSeconds = favoriteItem.timeLeftSeconds,
            periodSeconds = favoriteItem.periodSeconds,
            alertThresholdSeconds = alertThresholdSeconds,
            authCode = favoriteItem.code,
            nextAuthCode = null,
            favorite = (favoriteItem.source as AuthenticatorItem.Source.Local).isFavorite,
            showOverflow = true,
            showMoveToBitwarden = false,
        )

        val expectedNonFavoriteItem = VerificationCodeDisplayItem(
            id = nonFavoriteItem.id,
            title = nonFavoriteItem.issuer!!,
            subtitle = nonFavoriteItem.label,
            timeLeftSeconds = nonFavoriteItem.timeLeftSeconds,
            periodSeconds = nonFavoriteItem.periodSeconds,
            alertThresholdSeconds = alertThresholdSeconds,
            authCode = nonFavoriteItem.code,
            nextAuthCode = null,
            favorite = (nonFavoriteItem.source as AuthenticatorItem.Source.Local).isFavorite,
            showOverflow = true,
            showMoveToBitwarden = false,
        )

        assertEquals(
            expectedFavoriteItem,
            favoriteItem.toDisplayItem(
                alertThresholdSeconds = alertThresholdSeconds,
                isShowNextCodeEnabled = true,
                isIconLoadingDisabled = true,
                sharedVerificationCodesState = SharedVerificationCodesState.Error,
                showOverflow = true,
            ),
        )
        assertEquals(
            expectedNonFavoriteItem,
            nonFavoriteItem.toDisplayItem(
                alertThresholdSeconds = alertThresholdSeconds,
                isShowNextCodeEnabled = true,
                isIconLoadingDisabled = true,
                sharedVerificationCodesState = SharedVerificationCodesState.Error,
                showOverflow = true,
            ),
        )
    }

    @Test
    @Suppress("MaxLineLength")
    fun `toDisplayItem should only showMoveToBitwarden when SharedVerificationCodesState is Success`() {
        val alertThresholdSeconds = 7
        val item = createMockVerificationCodeItem(1)
        val expectedDontShowMoveToBitwardenItem =
            VerificationCodeDisplayItem(
                id = item.id,
                title = item.issuer!!,
                subtitle = item.label,
                timeLeftSeconds = item.timeLeftSeconds,
                periodSeconds = item.periodSeconds,
                alertThresholdSeconds = alertThresholdSeconds,
                authCode = item.code,
                nextAuthCode = null,
                favorite = false,
                showOverflow = true,
                showMoveToBitwarden = false,
            )

        assertEquals(
            expectedDontShowMoveToBitwardenItem,
            item.toDisplayItem(
                alertThresholdSeconds = alertThresholdSeconds,
                isShowNextCodeEnabled = true,
                isIconLoadingDisabled = true,
                sharedVerificationCodesState = SharedVerificationCodesState.AppNotInstalled,
                showOverflow = true,
            ),
        )
        assertEquals(
            expectedDontShowMoveToBitwardenItem,
            item.toDisplayItem(
                alertThresholdSeconds = alertThresholdSeconds,
                isShowNextCodeEnabled = true,
                isIconLoadingDisabled = true,
                sharedVerificationCodesState = SharedVerificationCodesState.Error,
                showOverflow = true,
            ),
        )
        assertEquals(
            expectedDontShowMoveToBitwardenItem,
            item.toDisplayItem(
                alertThresholdSeconds = alertThresholdSeconds,
                isShowNextCodeEnabled = true,
                isIconLoadingDisabled = true,
                sharedVerificationCodesState = SharedVerificationCodesState.FeatureNotEnabled,
                showOverflow = true,
            ),
        )
        assertEquals(
            expectedDontShowMoveToBitwardenItem,
            item.toDisplayItem(
                alertThresholdSeconds = alertThresholdSeconds,
                isShowNextCodeEnabled = true,
                isIconLoadingDisabled = true,
                sharedVerificationCodesState = SharedVerificationCodesState.Loading,
                showOverflow = true,
            ),
        )
        assertEquals(
            expectedDontShowMoveToBitwardenItem,
            item.toDisplayItem(
                alertThresholdSeconds = alertThresholdSeconds,
                isShowNextCodeEnabled = true,
                isIconLoadingDisabled = true,
                sharedVerificationCodesState = SharedVerificationCodesState.OsVersionNotSupported,
                showOverflow = true,
            ),
        )
        assertEquals(
            expectedDontShowMoveToBitwardenItem,
            item.toDisplayItem(
                alertThresholdSeconds = alertThresholdSeconds,
                isShowNextCodeEnabled = true,
                isIconLoadingDisabled = true,
                sharedVerificationCodesState = SharedVerificationCodesState.SyncNotEnabled,
                showOverflow = true,
            ),
        )

        val expectedShouldShowMoveToBitwardenItem = expectedDontShowMoveToBitwardenItem.copy(
            showMoveToBitwarden = true,
        )
        assertEquals(
            expectedShouldShowMoveToBitwardenItem,
            item.toDisplayItem(
                alertThresholdSeconds = alertThresholdSeconds,
                isShowNextCodeEnabled = true,
                isIconLoadingDisabled = true,
                sharedVerificationCodesState = SharedVerificationCodesState.Success(emptyList()),
                showOverflow = true,
            ),
        )
    }

    @Test
    @Suppress("MaxLineLength")
    fun `toDisplayItem should populate nextAuthCode when setting enabled and time below threshold`() {
        val alertThresholdSeconds = 7
        val item = createMockVerificationCodeItem(
            number = 1,
            timeLeftSeconds = 5,
        )
        val expected = VerificationCodeDisplayItem(
            id = item.id,
            title = item.issuer!!,
            subtitle = item.label,
            timeLeftSeconds = item.timeLeftSeconds,
            periodSeconds = item.periodSeconds,
            alertThresholdSeconds = alertThresholdSeconds,
            authCode = item.code,
            nextAuthCode = item.nextCode,
            favorite = false,
            showOverflow = true,
            showMoveToBitwarden = false,
        )
        assertEquals(
            expected,
            item.toDisplayItem(
                alertThresholdSeconds = alertThresholdSeconds,
                isShowNextCodeEnabled = true,
                isIconLoadingDisabled = true,
                sharedVerificationCodesState = SharedVerificationCodesState.Error,
                showOverflow = true,
            ),
        )
    }

    @Test
    @Suppress("MaxLineLength")
    fun `toDisplayItem should return null nextAuthCode when setting disabled even below threshold`() {
        val alertThresholdSeconds = 7
        val item = createMockVerificationCodeItem(
            number = 1,
            timeLeftSeconds = 5,
        )
        val expected = VerificationCodeDisplayItem(
            id = item.id,
            title = item.issuer!!,
            subtitle = item.label,
            timeLeftSeconds = item.timeLeftSeconds,
            periodSeconds = item.periodSeconds,
            alertThresholdSeconds = alertThresholdSeconds,
            authCode = item.code,
            nextAuthCode = null,
            favorite = false,
            showOverflow = true,
            showMoveToBitwarden = false,
        )
        assertEquals(
            expected,
            item.toDisplayItem(
                alertThresholdSeconds = alertThresholdSeconds,
                isShowNextCodeEnabled = false,
                isIconLoadingDisabled = true,
                sharedVerificationCodesState = SharedVerificationCodesState.Error,
                showOverflow = true,
            ),
        )
    }

    @Test
    @Suppress("MaxLineLength")
    fun `toDisplayItem should return null nextAuthCode when time above threshold even with setting enabled`() {
        val alertThresholdSeconds = 7
        val item = createMockVerificationCodeItem(
            number = 1,
            timeLeftSeconds = 15,
        )
        val expected = VerificationCodeDisplayItem(
            id = item.id,
            title = item.issuer!!,
            subtitle = item.label,
            timeLeftSeconds = item.timeLeftSeconds,
            periodSeconds = item.periodSeconds,
            alertThresholdSeconds = alertThresholdSeconds,
            authCode = item.code,
            nextAuthCode = null,
            favorite = false,
            showOverflow = true,
            showMoveToBitwarden = false,
        )
        assertEquals(
            expected,
            item.toDisplayItem(
                alertThresholdSeconds = alertThresholdSeconds,
                isShowNextCodeEnabled = true,
                isIconLoadingDisabled = true,
                sharedVerificationCodesState = SharedVerificationCodesState.Error,
                showOverflow = true,
            ),
        )
    }

    @Test
    fun `toDisplayItem should map Shared items correctly`() {
        val alertThresholdSeconds = 7
        val favoriteItem = createMockVerificationCodeItem(
            number = 1,
            source = createMockSharedAuthenticatorItemSource(
                number = 1,
                userId = "1",
                nameOfUser = "John Doe",
                email = "test@bitwarden.com",
                environmentLabel = "bitwarden.com",
            ),
        )

        val expectedFavoriteItem = VerificationCodeDisplayItem(
            id = favoriteItem.id,
            title = favoriteItem.issuer!!,
            subtitle = favoriteItem.label,
            timeLeftSeconds = favoriteItem.timeLeftSeconds,
            periodSeconds = favoriteItem.periodSeconds,
            alertThresholdSeconds = alertThresholdSeconds,
            authCode = favoriteItem.code,
            nextAuthCode = null,
            favorite = false,
            showOverflow = false,
            showMoveToBitwarden = false,
        )

        assertEquals(
            expectedFavoriteItem,
            favoriteItem.toDisplayItem(
                alertThresholdSeconds = alertThresholdSeconds,
                isShowNextCodeEnabled = true,
                isIconLoadingDisabled = true,
                sharedVerificationCodesState = SharedVerificationCodesState.Error,
                showOverflow = false,
            ),
        )
    }

    @Test
    fun `toDisplayItem should return network icon slugified from issuer when icons enabled`() {
        val item = createMockVerificationCodeItem(number = 1, issuer = "Google")
        val displayItem = item.toDisplayItem(
            alertThresholdSeconds = 7,
            isShowNextCodeEnabled = true,
            isIconLoadingDisabled = false,
            sharedVerificationCodesState = SharedVerificationCodesState.Error,
            showOverflow = true,
        )
        assertEquals(
            IconData.Network(
                uri = "https://icons.bitwarden.net/google.com/icon.png",
                fallbackIconRes = BitwardenDrawable.ic_login_item,
                testTag = "BitwardenIcon",
            ),
            displayItem.startIcon,
        )
    }

    @Test
    fun `toDisplayItem should return network icon using dotted issuer as host`() {
        val item = createMockVerificationCodeItem(number = 1, issuer = "Battle.net")
        val displayItem = item.toDisplayItem(
            alertThresholdSeconds = 7,
            isShowNextCodeEnabled = true,
            isIconLoadingDisabled = false,
            sharedVerificationCodesState = SharedVerificationCodesState.Error,
            showOverflow = true,
        )
        assertEquals(
            IconData.Network(
                uri = "https://icons.bitwarden.net/battle.net/icon.png",
                fallbackIconRes = BitwardenDrawable.ic_login_item,
                testTag = "BitwardenIcon",
            ),
            displayItem.startIcon,
        )
    }

    @Test
    fun `toDisplayItem should return local icon when icon loading is disabled`() {
        val item = createMockVerificationCodeItem(number = 1, issuer = "Google")
        val displayItem = item.toDisplayItem(
            alertThresholdSeconds = 7,
            isShowNextCodeEnabled = true,
            isIconLoadingDisabled = true,
            sharedVerificationCodesState = SharedVerificationCodesState.Error,
            showOverflow = true,
        )
        assertEquals(
            IconData.Local(
                iconRes = BitwardenDrawable.ic_login_item,
                testTag = "BitwardenIcon",
            ),
            displayItem.startIcon,
        )
    }

    @Test
    fun `toDisplayItem should return local icon when issuer is blank`() {
        val item = createMockVerificationCodeItem(number = 1, issuer = "   ")
        val displayItem = item.toDisplayItem(
            alertThresholdSeconds = 7,
            isShowNextCodeEnabled = true,
            isIconLoadingDisabled = false,
            sharedVerificationCodesState = SharedVerificationCodesState.Error,
            showOverflow = true,
        )
        assertEquals(
            IconData.Local(
                iconRes = BitwardenDrawable.ic_login_item,
                testTag = "BitwardenIcon",
            ),
            displayItem.startIcon,
        )
    }
}
