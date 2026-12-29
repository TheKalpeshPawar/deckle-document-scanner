package com.thekalpeshpawar.documentscanner.core.designsystem.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf

private val LocalAppColors = staticCompositionLocalOf<AppColors> { error("DocumentScannerTheme is missing") }

private val LocalAppTypography = staticCompositionLocalOf<AppTypography> { error("DocumentScannerTheme is missing") }

/** Values of the current [DocumentScannerTheme]. */
object AppTheme {
    /** Colour roles of the current theme. */
    val colors: AppColors
        @Composable @ReadOnlyComposable
        get() = LocalAppColors.current

    /** Text styles of the current theme. */
    val typography: AppTypography
        @Composable @ReadOnlyComposable
        get() = LocalAppTypography.current
}

/** The app's theme; [darkTheme] follows the system unless given. */
@Composable
fun DocumentScannerTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val colors = if (darkTheme) DarkAppColors else LightAppColors
    val typography = appTypography()
    CompositionLocalProvider(LocalAppColors provides colors, LocalAppTypography provides typography) {
        MaterialTheme(
            colorScheme = colors.toMaterial(darkTheme),
            typography = typography.toMaterial(),
            shapes = MaterialShapes,
            content = content,
        )
    }
}
