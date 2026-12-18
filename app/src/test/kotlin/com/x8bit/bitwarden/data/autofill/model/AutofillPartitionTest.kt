package com.x8bit.bitwarden.data.autofill.model

import android.service.autofill.SaveInfo
import android.view.View
import android.view.autofill.AutofillId
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class AutofillPartitionTest {
    private val usernameId: AutofillId = mockk()
    private val emailId: AutofillId = mockk()
    private val passwordId: AutofillId = mockk()

    @Test
    fun `Login with a password is not username only and requires the password`() {
        // Setup
        val partition = AutofillPartition.Login(
            views = listOf(usernameView(), passwordView()),
        )

        // Verify: this is how a single screen login has always worked
        assertFalse(partition.isUsernameOnly)
        assertEquals(listOf(passwordId), partition.requiredSaveIds)
        assertEquals(listOf(usernameId), partition.optionalSaveIds)
        assertEquals(SaveInfo.SAVE_DATA_TYPE_PASSWORD, partition.saveType)
    }

    @Test
    fun `Login with only a username is username only and requires the username`() {
        // Setup: the first screen of a login that is split over more than one screen
        val partition = AutofillPartition.Login(views = listOf(usernameView()))

        // Verify
        assertTrue(partition.isUsernameOnly)
        assertTrue(partition.canPerformSaveRequest)
        assertEquals(listOf(usernameId), partition.requiredSaveIds)
        assertEquals(emptyList<AutofillId>(), partition.optionalSaveIds)
        assertEquals(SaveInfo.SAVE_DATA_TYPE_USERNAME, partition.saveType)
    }

    @Test
    fun `Login with only an email is username only and requires the email`() {
        // Setup
        val partition = AutofillPartition.Login(
            views = listOf(AutofillView.Login.Email(data = viewData(emailId))),
        )

        // Verify
        assertTrue(partition.isUsernameOnly)
        assertEquals(listOf(emailId), partition.requiredSaveIds)
    }

    @Test
    fun `Login with no views is not username only and cannot perform a save request`() {
        // Setup
        val partition = AutofillPartition.Login(views = emptyList())

        // Verify
        assertFalse(partition.isUsernameOnly)
        assertFalse(partition.canPerformSaveRequest)
    }

    private fun usernameView() = AutofillView.Login.Username(data = viewData(usernameId))

    private fun passwordView() = AutofillView.Login.Password(data = viewData(passwordId))

    private fun viewData(autofillId: AutofillId) = AutofillView.Data(
        autofillId = autofillId,
        autofillOptions = emptyList(),
        autofillType = View.AUTOFILL_TYPE_TEXT,
        isFocused = false,
        textValue = null,
        hasPasswordTerms = false,
        website = null,
    )
}
