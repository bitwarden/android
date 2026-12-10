package com.x8bit.bitwarden.data.autofill.util

import com.x8bit.bitwarden.data.autofill.model.AutofillSaveItem
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class AutofillSaveItemExtensionsTest {
    @Test
    fun `toSaveItemWithEarlierUsername returns null for no items`() {
        assertNull(emptyList<AutofillSaveItem>().toSaveItemWithEarlierUsername())
    }

    @Test
    fun `toSaveItemWithEarlierUsername returns the last item when it already has a username`() {
        // Setup: a login on a single screen
        val last = login(username = "last", password = "password")

        // Test
        val actual = listOf(login(username = "first", password = null), last)
            .toSaveItemWithEarlierUsername()

        // Verify
        assertEquals(last, actual)
    }

    @Test
    fun `toSaveItemWithEarlierUsername adds the username from an earlier login for the same uri`() {
        // Setup: a login split over two screens, with the password only on the last
        val actual = listOf(
            login(username = "user@example.com", password = null),
            login(username = null, password = "password"),
        ).toSaveItemWithEarlierUsername()

        // Verify
        assertEquals(login(username = "user@example.com", password = "password"), actual)
    }

    @Test
    fun `toSaveItemWithEarlierUsername uses the most recent earlier username`() {
        // Setup: the user went back and changed the username
        val actual = listOf(
            login(username = "old@example.com", password = null),
            login(username = "new@example.com", password = null),
            login(username = null, password = "password"),
        ).toSaveItemWithEarlierUsername()

        // Verify
        assertEquals(login(username = "new@example.com", password = "password"), actual)
    }

    @Test
    fun `toSaveItemWithEarlierUsername ignores a username from a different uri`() {
        // Setup: a username from another app must never be combined with this password
        val last = login(username = null, password = "password", uri = "androidapp://com.one")

        // Test
        val actual = listOf(
            login(username = "user@example.com", password = null, uri = "androidapp://com.two"),
            last,
        ).toSaveItemWithEarlierUsername()

        // Verify
        assertEquals(last, actual)
    }

    @Test
    fun `toSaveItemWithEarlierUsername returns a card item unchanged`() {
        // Setup
        val card = AutofillSaveItem.Card(
            cardholderName = null,
            number = "4111111111111111",
            expirationMonth = null,
            expirationYear = null,
            securityCode = null,
            brand = null,
        )

        // Verify
        assertEquals(card, listOf(card).toSaveItemWithEarlierUsername())
    }

    @Test
    fun `logName should return a constant name for each save item type`() {
        assertEquals("Login", login(username = null, password = null).logName)
        assertEquals(
            "Card",
            AutofillSaveItem
                .Card(
                    cardholderName = null,
                    number = null,
                    expirationMonth = null,
                    expirationYear = null,
                    securityCode = null,
                    brand = null,
                )
                .logName,
        )
    }

    private fun login(
        username: String?,
        password: String?,
        uri: String = "androidapp://com.example",
    ) = AutofillSaveItem.Login(username = username, password = password, uri = uri)
}
