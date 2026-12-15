package com.x8bit.bitwarden.ui.tools.feature.send.util

import com.bitwarden.send.SendView
import com.bitwarden.ui.platform.components.icon.model.IconData
import com.x8bit.bitwarden.ui.tools.feature.send.model.SendStatusIcon
import com.x8bit.bitwarden.ui.vault.feature.itemlisting.model.ListingItemOverflowAction
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import java.time.Clock

/**
 * Creates the list of trailing label icons to be displayed for a [SendView].
 */
fun SendView.toLabelIcons(clock: Clock = Clock.systemDefaultZone()): ImmutableList<IconData> =
    listOfNotNull(
        SendStatusIcon.DISABLED.takeIf { disabled },
        SendStatusIcon.PASSWORD.takeIf { hasPassword },
        SendStatusIcon.MAX_ACCESS_COUNT_REACHED.takeIf {
            maxAccessCount?.let { maxCount -> accessCount >= maxCount } == true
        },
        SendStatusIcon.EXPIRED.takeIf { expirationDate?.isBefore(clock.instant()) == true },
        SendStatusIcon.PENDING_DELETE.takeIf { deletionDate.isBefore(clock.instant()) },
    )
        .map {
            IconData.Local(
                iconRes = it.iconRes,
                contentDescription = it.contentDescription,
                testTag = it.testTag,
            )
        }
        .toImmutableList()

/**
 * Creates the list of overflow actions to be displayed for a [SendView].
 *
 * @param baseWebSendUrl The base URL used to build the Send's sharable link.
 * @param policyDisablesRemovePassword Whether a policy prevents removing the Send's password.
 */
fun SendView.toOverflowActions(
    baseWebSendUrl: String,
    policyDisablesRemovePassword: Boolean,
): ImmutableList<ListingItemOverflowAction.SendAction> =
    this
        .id
        ?.let { sendId ->
            val sendUrl = toSendUrl(baseWebSendUrl = baseWebSendUrl)
            listOfNotNull(
                ListingItemOverflowAction.SendAction.CopyUrlClick(sendUrl = sendUrl)
                    .takeUnless { this.disabled },
                ListingItemOverflowAction.SendAction.ShareUrlClick(sendUrl = sendUrl)
                    .takeUnless { this.disabled },
                ListingItemOverflowAction.SendAction.ViewClick(sendId = sendId, sendType = type),
                ListingItemOverflowAction.SendAction.EditClick(sendId = sendId, sendType = type)
                    .takeUnless { this.disabled },
                ListingItemOverflowAction.SendAction.RemovePasswordClick(sendId = sendId)
                    .takeIf {
                        this.hasPassword && !this.disabled && !policyDisablesRemovePassword
                    },
                ListingItemOverflowAction.SendAction.DeleteClick(sendId = sendId),
            )
        }
        .orEmpty()
        .toImmutableList()

/**
 * Creates a sharable url from a [SendView].
 */
fun SendView.toSendUrl(
    baseWebSendUrl: String,
): String = "$baseWebSendUrl$accessId/$key"
