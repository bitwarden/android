package com.x8bit.bitwarden.ui.tools.feature.send.util

import com.bitwarden.send.SendType
import com.bitwarden.ui.platform.components.icon.model.IconData
import com.x8bit.bitwarden.data.vault.datasource.sdk.model.createMockSendView
import com.x8bit.bitwarden.ui.tools.feature.send.model.SendStatusIcon
import com.x8bit.bitwarden.ui.vault.feature.itemlisting.model.ListingItemOverflowAction
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class SendViewExtensionsTest {

    private val clock: Clock = Clock.fixed(
        Instant.parse("2023-10-27T12:00:00Z"),
        ZoneOffset.UTC,
    )

    @Test
    fun `toLabelIcons should return all of the icons when all checks have passed`() {
        val sendView = createMockSendView(
            number = 1,
            // Show the password icon when true
            hasPassword = true,
            // Show the disabled icon when true
            disabled = true,
            // Show the max access count reached icon when accessCount is greater than or equal to
            // the maxAccessCount
            maxAccessCount = 1u,
            accessCount = 1u,
            // Show the pending deletion icon when the deletion date is in the past
            deletionDate = Instant.parse("2023-10-26T12:00:00Z"),
            // Show the expired icon when the expiration date is in the past
            expirationDate = Instant.parse("2023-10-26T12:00:00Z"),
        )

        val result = sendView.toLabelIcons(clock)

        assertEquals(ALL_SEND_STATUS_ICONS, result)
    }

    @Test
    fun `toLabelIcons should return none of the icons when none of the checks have passed`() {
        val sendView = createMockSendView(
            number = 1,
            // Hide the password icon when false
            hasPassword = false,
            // Hide the disabled icon when false
            disabled = false,
            // Hide the max access count reached icon when accessCount is less than the
            // maxAccessCount
            maxAccessCount = 10u,
            accessCount = 1u,
            // Hide the pending deletion icon when the deletion date is in the future
            deletionDate = Instant.parse("2023-10-28T12:00:00Z"),
            // Hide the expired icon when the expiration date is in the future
            expirationDate = Instant.parse("2023-10-28T12:00:00Z"),
        )

        val result = sendView.toLabelIcons(clock)

        assertEquals(emptyList<IconData.Local>(), result)
    }

    @Suppress("MaxLineLength")
    @Test
    fun `toOverflowActions should return overflow options with remove password when there is a password`() {
        val baseWebSendUrl = "www.test.com"
        val sendView = createMockSendView(
            number = 1,
            // Make sure there is a password for the remove password action
            hasPassword = true,
        )

        val result = sendView.toOverflowActions(
            baseWebSendUrl = baseWebSendUrl,
            policyDisablesRemovePassword = false,
        )

        assertEquals(ALL_SEND_OVERFLOW_OPTIONS, result)
    }

    @Suppress("MaxLineLength")
    @Test
    fun `toOverflowActions should return overflow options without Remove Password when there is no password`() {
        val baseWebSendUrl = "www.test.com"
        val sendView = createMockSendView(
            number = 1,
            // Make sure there is no password for the remove password action
            hasPassword = false,
        )

        val result = sendView.toOverflowActions(
            baseWebSendUrl = baseWebSendUrl,
            policyDisablesRemovePassword = false,
        )

        assertEquals(
            ALL_SEND_OVERFLOW_OPTIONS.filter {
                it !is ListingItemOverflowAction.SendAction.RemovePasswordClick
            },
            result,
        )
    }

    @Suppress("MaxLineLength")
    @Test
    fun `toOverflowActions should return overflow options without Remove Password when the policy disables removing the password`() {
        val baseWebSendUrl = "www.test.com"
        val sendView = createMockSendView(
            number = 1,
            hasPassword = true,
        )

        val result = sendView.toOverflowActions(
            baseWebSendUrl = baseWebSendUrl,
            policyDisablesRemovePassword = true,
        )

        assertEquals(
            ALL_SEND_OVERFLOW_OPTIONS.filter {
                it !is ListingItemOverflowAction.SendAction.RemovePasswordClick
            },
            result,
        )
    }

    @Suppress("MaxLineLength")
    @Test
    fun `toOverflowActions should return overflow options without Copy, Share, Edit, and RemovePassword when the send is disabled`() {
        val baseWebSendUrl = "www.test.com"
        val sendView = createMockSendView(
            number = 1,
            // Make sure the Send is disabled to remove the edit action
            disabled = true,
        )

        val result = sendView.toOverflowActions(
            baseWebSendUrl = baseWebSendUrl,
            policyDisablesRemovePassword = false,
        )

        assertEquals(
            ALL_SEND_OVERFLOW_OPTIONS.filter {
                it !is ListingItemOverflowAction.SendAction.CopyUrlClick &&
                    it !is ListingItemOverflowAction.SendAction.ShareUrlClick &&
                    it !is ListingItemOverflowAction.SendAction.EditClick &&
                    it !is ListingItemOverflowAction.SendAction.RemovePasswordClick
            },
            result,
        )
    }

    @Test
    fun `toOverflowActions should return no overflow options when the id is null`() {
        val baseWebSendUrl = "www.test.com"
        val sendView = createMockSendView(number = 1, id = null)

        val result = sendView.toOverflowActions(
            baseWebSendUrl = baseWebSendUrl,
            policyDisablesRemovePassword = false,
        )

        assertEquals(emptyList<ListingItemOverflowAction>(), result)
    }

    @Test
    fun `toSendUrl should create an appropriate url`() {
        val sendView = createMockSendView(number = 1)

        val result = sendView.toSendUrl(baseWebSendUrl = "www.test.com/")

        assertEquals("www.test.com/mockAccessId-1/mockKey-1", result)
    }
}

private val ALL_SEND_STATUS_ICONS: ImmutableList<IconData> = persistentListOf(
    IconData.Local(
        iconRes = SendStatusIcon.DISABLED.iconRes,
        contentDescription = SendStatusIcon.DISABLED.contentDescription,
        testTag = SendStatusIcon.DISABLED.testTag,
    ),
    IconData.Local(
        iconRes = SendStatusIcon.PASSWORD.iconRes,
        contentDescription = SendStatusIcon.PASSWORD.contentDescription,
        testTag = SendStatusIcon.PASSWORD.testTag,
    ),
    IconData.Local(
        iconRes = SendStatusIcon.MAX_ACCESS_COUNT_REACHED.iconRes,
        contentDescription = SendStatusIcon.MAX_ACCESS_COUNT_REACHED.contentDescription,
        testTag = SendStatusIcon.MAX_ACCESS_COUNT_REACHED.testTag,
    ),
    IconData.Local(
        iconRes = SendStatusIcon.EXPIRED.iconRes,
        contentDescription = SendStatusIcon.EXPIRED.contentDescription,
        testTag = SendStatusIcon.EXPIRED.testTag,
    ),
    IconData.Local(
        iconRes = SendStatusIcon.PENDING_DELETE.iconRes,
        contentDescription = SendStatusIcon.PENDING_DELETE.contentDescription,
        testTag = SendStatusIcon.PENDING_DELETE.testTag,
    ),
)

private val ALL_SEND_OVERFLOW_OPTIONS: List<ListingItemOverflowAction> =
    listOf(
        ListingItemOverflowAction.SendAction.CopyUrlClick(
            sendUrl = "www.test.commockAccessId-1/mockKey-1",
        ),
        ListingItemOverflowAction.SendAction.ShareUrlClick(
            sendUrl = "www.test.commockAccessId-1/mockKey-1",
        ),
        ListingItemOverflowAction.SendAction.ViewClick(
            sendId = "mockId-1",
            sendType = SendType.FILE,
        ),
        ListingItemOverflowAction.SendAction.EditClick(
            sendId = "mockId-1",
            sendType = SendType.FILE,
        ),
        ListingItemOverflowAction.SendAction.RemovePasswordClick(sendId = "mockId-1"),
        ListingItemOverflowAction.SendAction.DeleteClick(sendId = "mockId-1"),
    )
