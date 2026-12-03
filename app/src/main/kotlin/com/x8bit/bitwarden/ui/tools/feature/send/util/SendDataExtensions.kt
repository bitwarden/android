package com.x8bit.bitwarden.ui.tools.feature.send.util

import com.bitwarden.core.data.util.toFormattedDateTimeStyle
import com.bitwarden.send.SendType
import com.bitwarden.send.SendView
import com.x8bit.bitwarden.data.vault.repository.model.SendData
import com.x8bit.bitwarden.ui.tools.feature.send.SendState
import java.time.Clock
import java.time.format.FormatStyle

/**
 * Transforms [SendData] into [SendState.ViewState].
 *
 * @param baseWebSendUrl The base URL used to build each Send's sharable link.
 * @param policyDisablesRemovePassword Whether a policy prevents removing a Send's password.
 * @param clock The clock used to format dates.
 */
fun SendData.toViewState(
    baseWebSendUrl: String,
    policyDisablesRemovePassword: Boolean,
    clock: Clock = Clock.systemDefaultZone(),
): SendState.ViewState =
    this
        .sendViewList
        .takeUnless { it.isEmpty() }
        ?.toSendContent(
            baseWebSendUrl = baseWebSendUrl,
            policyDisablesRemovePassword = policyDisablesRemovePassword,
            clock = clock,
        )
        ?: SendState.ViewState.Empty

private fun List<SendView>.toSendContent(
    baseWebSendUrl: String,
    policyDisablesRemovePassword: Boolean,
    clock: Clock,
): SendState.ViewState.Content {
    return SendState.ViewState.Content(
        textTypeCount = this.count { it.type == SendType.TEXT },
        fileTypeCount = this.count { it.type == SendType.FILE },
        sendItems = this
            .map { sendView ->
                SendState.ViewState.Content.SendItem(
                    id = requireNotNull(sendView.id),
                    name = sendView.name,
                    deletionDate = sendView.deletionDate.toFormattedDateTimeStyle(
                        dateStyle = FormatStyle.MEDIUM,
                        timeStyle = FormatStyle.SHORT,
                        clock = clock,
                    ),
                    type = when (sendView.type) {
                        SendType.TEXT -> SendState.ViewState.Content.SendItem.Type.TEXT
                        SendType.FILE -> SendState.ViewState.Content.SendItem.Type.FILE
                        SendType.ITEM -> TODO("[PM-41095] Support Item SendType")
                    },
                    iconList = sendView.toLabelIcons(),
                    shareUrl = sendView.toSendUrl(baseWebSendUrl),
                    hasPassword = sendView.hasPassword,
                    overflowItems = sendView.toOverflowActions(
                        baseWebSendUrl = baseWebSendUrl,
                        policyDisablesRemovePassword = policyDisablesRemovePassword,
                    ),
                )
            },
    )
}
