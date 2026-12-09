package com.bitwarden.ui.platform.components.appbar.action

import androidx.annotation.DrawableRes
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.isUnspecified
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.bitwarden.ui.platform.base.util.interactiveBorder
import com.bitwarden.ui.platform.base.util.nullableTestTag
import com.bitwarden.ui.platform.components.appbar.color.bitwardenMenuItemColors
import com.bitwarden.ui.platform.components.appbar.model.OverflowMenuItemData
import com.bitwarden.ui.platform.components.badge.premiumTrialSupportingLabelData
import com.bitwarden.ui.platform.components.button.BitwardenStandardIconButton
import com.bitwarden.ui.platform.components.model.SupportingLabelData
import com.bitwarden.ui.platform.components.util.rememberVectorPainter
import com.bitwarden.ui.platform.resource.BitwardenDrawable
import com.bitwarden.ui.platform.resource.BitwardenString
import com.bitwarden.ui.platform.theme.BitwardenTheme
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/**
 * Represents a composable overflow item specifically tailored for Bitwarden's UI.
 *
 * This composable wraps an [IconButton] with an "overflow" icon, typically used to
 * indicate more actions available that are not immediately visible on the interface.
 * The item is centrally aligned within a predefined [Box] of size 24.dp.
 *
 * @param menuItemDataList The list of [OverflowMenuItemData] that will populate the overflow
 * dropdown menu.
 * @param modifier The [Modifier] for this composable.
 * @param isVisible Indicates if this composable should be shown.
 * @param contentDescription The content description for the icon button.
 * @param vectorIconRes The resource indicating what icon to display.
 * @param testTag The test tag applied to this composable.
 */
@Composable
fun BitwardenOverflowActionItem(
    menuItemDataList: ImmutableList<OverflowMenuItemData>,
    modifier: Modifier = Modifier,
    isVisible: Boolean = true,
    contentDescription: String = stringResource(id = BitwardenString.more_options),
    @DrawableRes vectorIconRes: Int = BitwardenDrawable.ic_ellipsis_vertical,
    testTag: String? = "HeaderBarOptionsButton",
) {
    if (menuItemDataList.isEmpty() || !isVisible) return
    var isOverflowMenuVisible by rememberSaveable { mutableStateOf(false) }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier,
    ) {
        BitwardenStandardIconButton(
            vectorIconRes = vectorIconRes,
            contentDescription = contentDescription,
            onClick = { isOverflowMenuVisible = !isOverflowMenuVisible },
            modifier = Modifier.nullableTestTag(tag = testTag),
        )
        DropdownMenu(
            shape = BitwardenTheme.shapes.menu,
            expanded = isOverflowMenuVisible,
            onDismissRequest = { isOverflowMenuVisible = false },
            offset = DpOffset(x = (-12).dp, y = 0.dp),
            containerColor = BitwardenTheme.colorScheme.background.primary,
            modifier = Modifier
                .semantics { testTagsAsResourceId = true }
                .testTag("FloatingOptionsContent")
                .widthIn(
                    min = 112.dp,
                    max = 280.dp,
                ),
            content = {
                menuItemDataList.forEach { dropdownMenuItemData ->
                    BitwardenDropdownMenuItem(
                        data = dropdownMenuItemData,
                        onHideOverflowMenu = { isOverflowMenuVisible = false },
                    )
                }
            },
        )
    }
}

@Composable
private fun BitwardenDropdownMenuItem(
    data: OverflowMenuItemData,
    onHideOverflowMenu: () -> Unit,
    modifier: Modifier = Modifier,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
) {
    val itemContentDescription = if (data.isExternalLink) {
        stringResource(id = BitwardenString.external_link_format, formatArgs = arrayOf(data.text))
    } else {
        data.text
    }
    // The content description replaces the text for screen readers, so it must include the label.
    val contentDescriptionText = listOfNotNull(itemContentDescription, data.supportingLabel?.text)
        .joinToString(separator = ", ")
    DropdownMenuItem(
        modifier = modifier
            .semantics(mergeDescendants = true) {
                this.contentDescription = contentDescriptionText
                this.role = Role.Button
            }
            .interactiveBorder(
                interactionSource = interactionSource,
                shape = BitwardenTheme.shapes.row,
                color = data
                    .color
                    .takeUnless { it.isUnspecified }
                    ?: BitwardenTheme.colorScheme.stroke.border,
            )
            .testTag(tag = data.testTag),
        interactionSource = interactionSource,
        colors = bitwardenMenuItemColors(
            textColor = data
                .color
                .takeUnless { it.isUnspecified }
                ?: BitwardenTheme.colorScheme.text.primary,
        ),
        enabled = data.isEnabled,
        text = {
            BitwardenDropdownMenuItemText(
                text = data.text,
                supportingLabel = data.supportingLabel,
            )
        },
        trailingIcon = supportingLabelIcon(supportingLabel = data.supportingLabel),
        onClick = {
            onHideOverflowMenu()
            data.onClick()
        },
    )
}

/**
 * Returns the trailing icon for the [supportingLabel], or `null` when it has no icon. The icon is
 * decorative, so it has no content description.
 */
private fun supportingLabelIcon(
    supportingLabel: SupportingLabelData?,
): (@Composable () -> Unit)? {
    val iconRes = supportingLabel?.iconRes ?: return null
    return {
        Icon(
            painter = rememberVectorPainter(id = iconRes),
            contentDescription = null,
            tint = supportingLabel.color,
            modifier = Modifier
                .size(size = 16.dp)
                .testTag(tag = "SupportingLabelIcon"),
        )
    }
}

@Composable
private fun BitwardenDropdownMenuItemText(
    text: String,
    supportingLabel: SupportingLabelData?,
) {
    // The item's content description includes both texts, so screen readers skip them here.
    Column {
        Text(
            text = text,
            style = BitwardenTheme.typography.bodyLarge,
            modifier = Modifier.semantics { hideFromAccessibility() },
        )
        supportingLabel?.let {
            Text(
                text = it.text,
                style = BitwardenTheme.typography.bodyMedium,
                color = it.color,
                modifier = Modifier.semantics { hideFromAccessibility() },
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun BitwardenOverflowActionItem_preview() {
    BitwardenTheme {
        BitwardenOverflowActionItem(
            menuItemDataList = persistentListOf(
                OverflowMenuItemData(
                    text = "Test",
                    onClick = {},
                ),
                OverflowMenuItemData(
                    text = "Test with label",
                    onClick = {},
                    supportingLabel = premiumTrialSupportingLabelData().copy(iconRes = null),
                ),
            ),
        )
    }
}
