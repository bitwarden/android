package com.bitwarden.ui.platform.theme.color

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color

/**
 * The default [BitwardenColorScheme] for dark mode.
 */
val darkBitwardenColorScheme: BitwardenColorScheme = BitwardenColorScheme(
    isDarkTheme = true,
    isDynamicTheme = false,
    text = BitwardenColorScheme.TextColors(
        primary = PrimitiveColors.gray200,
        secondary = PrimitiveColors.gray500,
        interaction = PrimitiveColors.blue400,
        reversed = PrimitiveColors.gray1200,
        codePink = PrimitiveColors.pink200,
        codeBlue = PrimitiveColors.blue400,
    ),
    background = BitwardenColorScheme.BackgroundColors(
        primary = PrimitiveColors.gray1200,
        secondary = PrimitiveColors.gray1100,
        tertiary = PrimitiveColors.gray1000,
        alert = PrimitiveColors.gray300,
        scrim = PrimitiveColors.gray1400.copy(alpha = 0.4f),
        pressed = PrimitiveColors.gray500,
    ),
    stroke = BitwardenColorScheme.StrokeColors(
        divider = PrimitiveColors.gray900,
        border = PrimitiveColors.blue400,
        segmentedNav = PrimitiveColors.gray900,
    ),
    icon = BitwardenColorScheme.IconColors(
        primary = PrimitiveColors.gray500,
        secondary = PrimitiveColors.blue400,
        reversed = PrimitiveColors.gray1100,
        badgeBackground = PrimitiveColors.pink200,
        badgeForeground = PrimitiveColors.gray1100,
    ),
    filledButton = BitwardenColorScheme.FilledButtonColors(
        background = PrimitiveColors.blue400,
        backgroundDisabled = PrimitiveColors.gray1000,
        backgroundReversed = PrimitiveColors.gray1100,
        foreground = PrimitiveColors.gray1100,
        foregroundDisabled = PrimitiveColors.gray900,
        foregroundReversed = PrimitiveColors.blue400,
    ),
    outlineButton = BitwardenColorScheme.OutlineButtonColors(
        border = PrimitiveColors.blue400,
        borderDisabled = PrimitiveColors.gray900,
        borderReversed = PrimitiveColors.gray1100,
        foreground = PrimitiveColors.blue400,
        foregroundDisabled = PrimitiveColors.gray900,
        foregroundReversed = PrimitiveColors.gray1100,
    ),
    toggleButton = BitwardenColorScheme.ToggleButtonColors(
        backgroundOn = PrimitiveColors.blue400,
        backgroundOff = PrimitiveColors.gray900,
        switch = PrimitiveColors.gray100,
    ),
    sliderButton = BitwardenColorScheme.SliderButtonColors(
        knobBackground = PrimitiveColors.blue400,
        knobLabel = PrimitiveColors.gray1100,
        filled = PrimitiveColors.blue400,
        unfilled = PrimitiveColors.gray900,
    ),
    status = BitwardenColorScheme.StatusColors(
        strong = PrimitiveColors.green200,
        good = PrimitiveColors.blue400,
        weak1 = PrimitiveColors.red200,
        weak2 = PrimitiveColors.yellow200,
        error = PrimitiveColors.red200,
    ),
    statusBadge = BitwardenColorScheme.StatusBadgeColors(
        success = BitwardenColorScheme.StatusBadgeVariantColors(
            border = PrimitiveColors.green800,
            background = PrimitiveColors.green950,
            text = PrimitiveColors.green150,
        ),
        error = BitwardenColorScheme.StatusBadgeVariantColors(
            border = PrimitiveColors.red800,
            background = PrimitiveColors.red950,
            text = PrimitiveColors.red150,
        ),
        warning = BitwardenColorScheme.StatusBadgeVariantColors(
            border = PrimitiveColors.orange800,
            background = PrimitiveColors.orange950,
            text = PrimitiveColors.orange200,
        ),
        primary = BitwardenColorScheme.StatusBadgeVariantColors(
            border = PrimitiveColors.blue600,
            background = PrimitiveColors.blue700,
            text = PrimitiveColors.blue150,
        ),
    ),
    illustration = BitwardenColorScheme.IllustrationColors(
        stroke = PrimitiveColors.gray1100,
        fillPrimary = PrimitiveColors.blue200,
        fillSecondary = PrimitiveColors.blue300,
        fillTertiary = PrimitiveColors.blue100,
        fillAccent = PrimitiveColors.teal400,
        logo = PrimitiveColors.gray100,
    ),
    accent = BitwardenColorScheme.AccentColors(
        foregroundPrimaryStrong = PrimitiveColors.teal200,
        backgroundPrimarySoft = PrimitiveColors.teal950,
        borderPrimarySoft = PrimitiveColors.teal700,
    ),
)

/**
 * The default [BitwardenColorScheme] for light mode.
 */
val lightBitwardenColorScheme: BitwardenColorScheme = BitwardenColorScheme(
    isDarkTheme = false,
    isDynamicTheme = false,
    text = BitwardenColorScheme.TextColors(
        primary = PrimitiveColors.gray1300,
        secondary = PrimitiveColors.gray700,
        interaction = PrimitiveColors.blue500,
        reversed = PrimitiveColors.gray100,
        codePink = PrimitiveColors.pink100,
        codeBlue = PrimitiveColors.blue500,
    ),
    background = BitwardenColorScheme.BackgroundColors(
        primary = PrimitiveColors.gray200,
        secondary = PrimitiveColors.gray100,
        tertiary = PrimitiveColors.blue100,
        alert = PrimitiveColors.blue700,
        scrim = PrimitiveColors.gray1400.copy(alpha = 0.4f),
        pressed = PrimitiveColors.gray1000,
    ),
    stroke = BitwardenColorScheme.StrokeColors(
        divider = PrimitiveColors.gray400,
        border = PrimitiveColors.blue500,
        segmentedNav = PrimitiveColors.blue100,
    ),
    icon = BitwardenColorScheme.IconColors(
        primary = PrimitiveColors.gray700,
        secondary = PrimitiveColors.blue500,
        reversed = PrimitiveColors.gray100,
        badgeBackground = PrimitiveColors.pink100,
        badgeForeground = PrimitiveColors.gray100,
    ),
    filledButton = BitwardenColorScheme.FilledButtonColors(
        background = PrimitiveColors.blue500,
        backgroundDisabled = PrimitiveColors.gray400,
        backgroundReversed = PrimitiveColors.gray100,
        foreground = PrimitiveColors.gray100,
        foregroundDisabled = PrimitiveColors.gray500,
        foregroundReversed = PrimitiveColors.blue500,
    ),
    outlineButton = BitwardenColorScheme.OutlineButtonColors(
        border = PrimitiveColors.blue500,
        borderDisabled = PrimitiveColors.gray500,
        borderReversed = PrimitiveColors.gray100,
        foreground = PrimitiveColors.blue500,
        foregroundDisabled = PrimitiveColors.gray500,
        foregroundReversed = PrimitiveColors.gray100,
    ),
    toggleButton = BitwardenColorScheme.ToggleButtonColors(
        backgroundOn = PrimitiveColors.blue500,
        backgroundOff = PrimitiveColors.gray600,
        switch = PrimitiveColors.gray100,
    ),
    sliderButton = BitwardenColorScheme.SliderButtonColors(
        knobBackground = PrimitiveColors.blue500,
        knobLabel = PrimitiveColors.gray100,
        filled = PrimitiveColors.blue500,
        unfilled = PrimitiveColors.gray300,
    ),
    status = BitwardenColorScheme.StatusColors(
        strong = PrimitiveColors.green300,
        good = PrimitiveColors.blue500,
        weak1 = PrimitiveColors.red300,
        weak2 = PrimitiveColors.yellow300,
        error = PrimitiveColors.red300,
    ),
    statusBadge = BitwardenColorScheme.StatusBadgeColors(
        success = BitwardenColorScheme.StatusBadgeVariantColors(
            border = PrimitiveColors.green150,
            background = PrimitiveColors.green050,
            text = PrimitiveColors.green400,
        ),
        error = BitwardenColorScheme.StatusBadgeVariantColors(
            border = PrimitiveColors.red150,
            background = PrimitiveColors.red050,
            text = PrimitiveColors.red400,
        ),
        warning = BitwardenColorScheme.StatusBadgeVariantColors(
            border = PrimitiveColors.orange200,
            background = PrimitiveColors.orange050,
            text = PrimitiveColors.orange700,
        ),

        primary = BitwardenColorScheme.StatusBadgeVariantColors(
            border = PrimitiveColors.blue150,
            background = PrimitiveColors.blue050,
            text = PrimitiveColors.blue600,
        ),
    ),
    illustration = BitwardenColorScheme.IllustrationColors(
        stroke = PrimitiveColors.blue600,
        fillPrimary = PrimitiveColors.blue050,
        fillSecondary = PrimitiveColors.blue200,
        fillTertiary = PrimitiveColors.gray100,
        fillAccent = PrimitiveColors.teal400,
        logo = PrimitiveColors.blue500,
    ),
    accent = BitwardenColorScheme.AccentColors(
        foregroundPrimaryStrong = PrimitiveColors.teal700,
        backgroundPrimarySoft = PrimitiveColors.teal050,
        borderPrimarySoft = PrimitiveColors.teal200,
    ),
)

/**
 * Creates a [BitwardenColorScheme] based on dynamic Material You colors.
 */
@Suppress("LongMethod")
internal fun dynamicBitwardenColorScheme(
    materialColorScheme: ColorScheme,
    isDarkTheme: Boolean,
): BitwardenColorScheme {
    val defaultTheme = if (isDarkTheme) darkBitwardenColorScheme else lightBitwardenColorScheme
    return BitwardenColorScheme(
        isDarkTheme = isDarkTheme,
        isDynamicTheme = true,
        text = BitwardenColorScheme.TextColors(
            primary = materialColorScheme.onBackground,
            secondary = materialColorScheme.onSurface,
            interaction = materialColorScheme.primary,
            reversed = materialColorScheme.onTertiary,
            codePink = defaultTheme.text.codePink,
            codeBlue = defaultTheme.text.codeBlue,
        ),
        background = BitwardenColorScheme.BackgroundColors(
            primary = materialColorScheme.background,
            secondary = materialColorScheme.surfaceContainer,
            tertiary = materialColorScheme.surfaceContainerHighest,
            alert = materialColorScheme.inverseSurface,
            scrim = materialColorScheme.scrim.copy(alpha = 0.4f),
            pressed = materialColorScheme.onSurfaceVariant,
        ),
        stroke = BitwardenColorScheme.StrokeColors(
            divider = materialColorScheme.outlineVariant,
            border = materialColorScheme.primary,
            segmentedNav = materialColorScheme.outline,
        ),
        icon = BitwardenColorScheme.IconColors(
            primary = materialColorScheme.onBackground,
            secondary = materialColorScheme.primary,
            reversed = materialColorScheme.inversePrimary,
            badgeBackground = materialColorScheme.error,
            badgeForeground = materialColorScheme.onError,
        ),
        filledButton = BitwardenColorScheme.FilledButtonColors(
            background = materialColorScheme.primary,
            backgroundDisabled = materialColorScheme.onSurface.copy(alpha = 0.12f),
            backgroundReversed = materialColorScheme.surfaceContainerHighest,
            foreground = materialColorScheme.onPrimary,
            foregroundDisabled = materialColorScheme.onSurface.copy(alpha = 0.38f),
            foregroundReversed = materialColorScheme.onSurface,
        ),
        outlineButton = BitwardenColorScheme.OutlineButtonColors(
            border = materialColorScheme.outlineVariant,
            borderDisabled = materialColorScheme.outlineVariant,
            borderReversed = materialColorScheme.outlineVariant,
            foreground = materialColorScheme.primary,
            foregroundDisabled = materialColorScheme.onSurface,
            foregroundReversed = materialColorScheme.inversePrimary,
        ),
        toggleButton = BitwardenColorScheme.ToggleButtonColors(
            backgroundOn = materialColorScheme.primary,
            backgroundOff = materialColorScheme.onSurfaceVariant,
            switch = materialColorScheme.onPrimary,
        ),
        sliderButton = BitwardenColorScheme.SliderButtonColors(
            knobBackground = materialColorScheme.primary,
            knobLabel = materialColorScheme.onPrimary,
            filled = materialColorScheme.primary,
            unfilled = materialColorScheme.secondaryContainer,
        ),
        status = BitwardenColorScheme.StatusColors(
            strong = defaultTheme.status.strong,
            good = defaultTheme.status.good,
            weak1 = defaultTheme.status.weak1,
            weak2 = defaultTheme.status.weak2,
            error = defaultTheme.status.error,
        ),
        statusBadge = BitwardenColorScheme.StatusBadgeColors(
            success = defaultTheme.statusBadge.success,
            error = defaultTheme.statusBadge.error,
            warning = defaultTheme.statusBadge.warning,
            primary = defaultTheme.statusBadge.primary,
        ),
        illustration = BitwardenColorScheme.IllustrationColors(
            stroke = materialColorScheme.onSurface,
            fillPrimary = if (isDarkTheme) {
                materialColorScheme.outlineVariant
            } else {
                materialColorScheme.surfaceContainerHighest
            },
            fillSecondary = if (isDarkTheme) {
                materialColorScheme.surfaceContainerHighest
            } else {
                materialColorScheme.outlineVariant
            },
            fillTertiary = materialColorScheme.surface,
            fillAccent = materialColorScheme.tertiaryContainer,
            logo = materialColorScheme.primary,
        ),
        accent = BitwardenColorScheme.AccentColors(
            foregroundPrimaryStrong = materialColorScheme.tertiary,
            backgroundPrimarySoft = materialColorScheme.tertiaryContainer,
            borderPrimarySoft = materialColorScheme.tertiary.copy(alpha = 0.5f),
        ),
    )
}

/**
 * Derives a Material [ColorScheme] from the [BitwardenColorScheme] using the [defaultColorScheme]
 * as a baseline.
 */
internal fun BitwardenColorScheme.toMaterialColorScheme(
    defaultColorScheme: ColorScheme,
): ColorScheme = defaultColorScheme.copy(
    primary = this.stroke.border,
    onSurfaceVariant = this.text.secondary,
)

/**
 * The raw colors that support the [BitwardenColorScheme].
 */
private data object PrimitiveColors {
    val gray100: Color = Color(color = 0xFFFFFFFF)
    val gray200: Color = Color(color = 0xFFF3F6F9)
    val gray300: Color = Color(color = 0xFFE6E9EF)
    val gray400: Color = Color(color = 0xFFD3D9E3)
    val gray500: Color = Color(color = 0xFF96A3BB)
    val gray600: Color = Color(color = 0xFF7F8FAD)
    val gray700: Color = Color(color = 0xFF5A6D91)
    val gray800: Color = Color(color = 0xFF79808E)
    val gray900: Color = Color(color = 0xFF657185)
    val gray1000: Color = Color(color = 0xFF303946)
    val gray1100: Color = Color(color = 0xFF202733)
    val gray1200: Color = Color(color = 0xFF121A27)
    val gray1300: Color = Color(color = 0xFF1B2029)
    val gray1400: Color = Color(color = 0xFF000000)

    val blue050: Color = Color(color = 0xFFEEF6FF)
    val blue100: Color = Color(color = 0xFFDBE5F6)
    val blue150: Color = Color(color = 0xFFBEDBFF)
    val blue200: Color = Color(color = 0xFFAAC3EF)
    val blue300: Color = Color(color = 0xFF79A1E9)
    val blue400: Color = Color(color = 0xFF65ABFF)
    val blue500: Color = Color(color = 0xFF175DDC)
    val blue600: Color = Color(color = 0xFF1A41AC)
    val blue700: Color = Color(color = 0xFF020F66)

    val teal050: Color = Color(color = 0xFFECFEFF)
    val teal200: Color = Color(color = 0xFFA2F4FD)
    val teal400: Color = Color(color = 0xFF2CDDE9)
    val teal700: Color = Color(color = 0xFF006278)
    val teal950: Color = Color(color = 0xFF042E3E)

    val green050: Color = Color(color = 0xFFF0FDF4)
    val green100: Color = Color(color = 0xFFBFECC3)
    val green150: Color = Color(color = 0xFFB9F8CF)
    val green200: Color = Color(color = 0xFF6BF178)
    val green300: Color = Color(color = 0xFF0C8018)
    val green400: Color = Color(color = 0xFF08540F)
    val green800: Color = Color(color = 0xFF016630)
    val green950: Color = Color(color = 0xFF032E15)

    val red050: Color = Color(color = 0xFFFEF2F2)
    val red100: Color = Color(color = 0xFFFFECEF)
    val red150: Color = Color(color = 0xFFFFC9C9)
    val red200: Color = Color(color = 0xFFFF4E63)
    val red300: Color = Color(color = 0xFFCB263A)
    val red400: Color = Color(color = 0xFF951B2A)
    val red800: Color = Color(color = 0xFF9F0712)
    val red950: Color = Color(color = 0xFF460809)

    val yellow100: Color = Color(color = 0xFFFFF8E4)
    val yellow200: Color = Color(color = 0xFFFFBF00)
    val yellow300: Color = Color(color = 0xFFAC5800)

    val orange050: Color = Color(color = 0xFFFFF8F1)
    val orange200: Color = Color(color = 0xFFFCD9BD)
    val orange700: Color = Color(color = 0xFFB23300)
    val orange800: Color = Color(color = 0xFF8A2203)
    val orange950: Color = Color(color = 0xFF441600)

    val pink100: Color = Color(color = 0xFFC01176)
    val pink200: Color = Color(color = 0xFFFF8FD0)
}
