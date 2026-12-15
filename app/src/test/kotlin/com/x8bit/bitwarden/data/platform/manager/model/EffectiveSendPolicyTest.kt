package com.x8bit.bitwarden.data.platform.manager.model

import com.bitwarden.network.model.SendAccessTypeJson
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class EffectiveSendPolicyTest {

    @Test
    fun `disablesRemovePassword should be false when whoCanAccess is null`() {
        assertFalse(DEFAULT_POLICY.copy(whoCanAccess = null).disablesRemovePassword)
    }

    @Test
    fun `disablesRemovePassword should be false when whoCanAccess is ANY`() {
        assertFalse(
            DEFAULT_POLICY.copy(whoCanAccess = SendAccessTypeJson.ANY).disablesRemovePassword,
        )
    }

    @Test
    fun `disablesRemovePassword should be true when whoCanAccess is PASSWORD_PROTECTED`() {
        assertTrue(
            DEFAULT_POLICY
                .copy(whoCanAccess = SendAccessTypeJson.PASSWORD_PROTECTED)
                .disablesRemovePassword,
        )
    }

    @Test
    fun `disablesRemovePassword should be true when whoCanAccess is SPECIFIC_PEOPLE`() {
        assertTrue(
            DEFAULT_POLICY
                .copy(whoCanAccess = SendAccessTypeJson.SPECIFIC_PEOPLE)
                .disablesRemovePassword,
        )
    }
}

private val DEFAULT_POLICY = EffectiveSendPolicy(
    allowedDomains = null,
    allowedSendTypes = null,
    deletionHours = null,
    disableHideEmail = false,
    disableSend = false,
    whoCanAccess = null,
)
