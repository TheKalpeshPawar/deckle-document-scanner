package com.thekalpeshpawar.documentscanner.core.designsystem.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/** Semantic colour roles of one theme. */
@Immutable
data class AppColors(
    /** Window background. */
    val background: Color,
    /** Content on [background]. */
    val onBackground: Color,
    /** Bars, rows, cards and fields. */
    val surface: Color,
    /** Content on [surface]. */
    val onSurface: Color,
    /** Secondary text and icons. */
    val onSurfaceVariant: Color,
    /** Recessed areas: search field, page preview, skeletons. */
    val surfaceContainer: Color,
    /** Dialogs, sheets and tags. */
    val surfaceContainerHigh: Color,
    /** Borders of controls. */
    val outline: Color,
    /** Dividers and card borders. */
    val outlineVariant: Color,
    /** Main action buttons and coloured text. */
    val primary: Color,
    /** Content on [primary]. */
    val onPrimary: Color,
    /** Selected rows and highlighted matches. */
    val primaryContainer: Color,
    /** Content on [primaryContainer]. */
    val onPrimaryContainer: Color,
    /** Scan, shutter, crop handles and the selected page only. */
    val signal: Color,
    /** Content on [signal]. */
    val onSignal: Color,
    /** Destructive buttons and error text. */
    val error: Color,
    /** Content on [error]. */
    val onError: Color,
    /** Error callouts. */
    val errorContainer: Color,
    /** Content on [errorContainer]. */
    val onErrorContainer: Color,
    /** Warning callouts. */
    val warningContainer: Color,
    /** Content on [warningContainer]. */
    val onWarningContainer: Color,
    /** Success callouts. */
    val successContainer: Color,
    /** Content on [successContainer]. */
    val onSuccessContainer: Color,
    /** Info callouts. */
    val infoContainer: Color,
    /** Content on [infoContainer]. */
    val onInfoContainer: Color,
    /** Snackbars and labels over photos. */
    val inverseSurface: Color,
    /** Content on [inverseSurface]. */
    val onInverseSurface: Color,
    /** Actions on [inverseSurface]. */
    val inversePrimary: Color,
    /** Keyboard focus outline. */
    val focusRing: Color,
    /** Dims content behind dialogs. */
    val scrim: Color,
    /** Page thumbnails; white in both themes. */
    val paper: Color,
    /** Backdrop of the camera and crop canvas; near black in both themes. */
    val viewfinder: Color,
)

/** Colour roles of the light theme. */
internal val LightAppColors = AppColors(
    background = Palette.Neutral50,
    onBackground = Palette.Neutral900,
    surface = Palette.Neutral0,
    onSurface = Palette.Neutral900,
    onSurfaceVariant = Palette.Neutral600,
    surfaceContainer = Palette.Neutral100,
    surfaceContainerHigh = Palette.Neutral0,
    outline = Palette.Neutral500,
    outlineVariant = Palette.Neutral200,
    primary = Palette.Orange700,
    onPrimary = Palette.Neutral0,
    primaryContainer = Palette.Orange100,
    onPrimaryContainer = Palette.Orange900,
    signal = Palette.Orange500,
    onSignal = Palette.Neutral950,
    error = Palette.Red600,
    onError = Palette.Neutral0,
    errorContainer = Palette.Red100,
    onErrorContainer = Palette.Red900,
    warningContainer = Palette.Amber100,
    onWarningContainer = Palette.Amber900,
    successContainer = Palette.Green100,
    onSuccessContainer = Palette.Green900,
    infoContainer = Palette.Blue100,
    onInfoContainer = Palette.Blue900,
    inverseSurface = Palette.Neutral800,
    onInverseSurface = Palette.Neutral50,
    inversePrimary = Palette.Orange400,
    focusRing = Palette.Orange700,
    scrim = Palette.Neutral950,
    paper = Palette.Neutral0,
    viewfinder = Palette.Neutral950,
)

/** Colour roles of the dark theme. */
internal val DarkAppColors = AppColors(
    background = Palette.Neutral950,
    onBackground = Palette.Neutral100,
    surface = Palette.Neutral900,
    onSurface = Palette.Neutral100,
    onSurfaceVariant = Palette.Neutral300,
    surfaceContainer = Palette.Neutral850,
    surfaceContainerHigh = Palette.Neutral800,
    outline = Palette.Neutral400,
    outlineVariant = Palette.Neutral700,
    primary = Palette.Orange400,
    onPrimary = Palette.Neutral950,
    primaryContainer = Palette.Orange800,
    onPrimaryContainer = Palette.Orange100,
    signal = Palette.Orange500,
    onSignal = Palette.Neutral950,
    error = Palette.Red300,
    onError = Palette.Red900,
    errorContainer = Palette.Red800,
    onErrorContainer = Palette.Red100,
    warningContainer = Palette.Amber800,
    onWarningContainer = Palette.Amber100,
    successContainer = Palette.Green800,
    onSuccessContainer = Palette.Green100,
    infoContainer = Palette.Blue800,
    onInfoContainer = Palette.Blue100,
    inverseSurface = Palette.Neutral100,
    onInverseSurface = Palette.Neutral900,
    inversePrimary = Palette.Orange700,
    focusRing = Palette.Orange300,
    scrim = Palette.Neutral950,
    paper = Palette.Neutral0,
    viewfinder = Palette.Neutral950,
)

/** These roles as a Material colour scheme, so Material components follow the app's colours. */
internal fun AppColors.toMaterial(darkTheme: Boolean): ColorScheme =
    (if (darkTheme) darkColorScheme() else lightColorScheme()).copy(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        inversePrimary = inversePrimary,
        secondary = primary,
        onSecondary = onPrimary,
        secondaryContainer = primaryContainer,
        onSecondaryContainer = onPrimaryContainer,
        tertiary = primary,
        onTertiary = onPrimary,
        tertiaryContainer = primaryContainer,
        onTertiaryContainer = onPrimaryContainer,
        background = background,
        onBackground = onBackground,
        surface = surface,
        onSurface = onSurface,
        surfaceVariant = surfaceContainer,
        onSurfaceVariant = onSurfaceVariant,
        surfaceTint = surface,
        inverseSurface = inverseSurface,
        inverseOnSurface = onInverseSurface,
        error = error,
        onError = onError,
        errorContainer = errorContainer,
        onErrorContainer = onErrorContainer,
        outline = outline,
        outlineVariant = outlineVariant,
        scrim = scrim,
        surfaceBright = surfaceContainerHigh,
        surfaceDim = surfaceContainer,
        surfaceContainerLowest = surface,
        surfaceContainerLow = surface,
        surfaceContainer = surfaceContainer,
        surfaceContainerHigh = surfaceContainerHigh,
        surfaceContainerHighest = surfaceContainer,
    )
