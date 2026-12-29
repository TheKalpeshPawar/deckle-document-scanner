package com.thekalpeshpawar.documentscanner.core.designsystem.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.sp
import com.thekalpeshpawar.documentscanner.core.designsystem.resources.Res
import com.thekalpeshpawar.documentscanner.core.designsystem.resources.ibm_plex_mono_medium
import com.thekalpeshpawar.documentscanner.core.designsystem.resources.ibm_plex_sans_devanagari_medium
import com.thekalpeshpawar.documentscanner.core.designsystem.resources.ibm_plex_sans_devanagari_regular
import com.thekalpeshpawar.documentscanner.core.designsystem.resources.ibm_plex_sans_devanagari_semibold
import com.thekalpeshpawar.documentscanner.core.designsystem.resources.ibm_plex_sans_medium
import com.thekalpeshpawar.documentscanner.core.designsystem.resources.ibm_plex_sans_regular
import com.thekalpeshpawar.documentscanner.core.designsystem.resources.ibm_plex_sans_semibold
import org.jetbrains.compose.resources.Font

/** Text styles of the app. */
@Immutable
data class AppTypography(
    /** Largest text, 32sp. */
    val display: TextStyle,
    /** Screen headings, 24sp. */
    val headline: TextStyle,
    /** Top bar and dialog titles, 18sp. */
    val title: TextStyle,
    /** Document names, 16sp semibold. */
    val titleSmall: TextStyle,
    /** Reading text and field input, 16sp. */
    val body: TextStyle,
    /** Supporting text, 14sp. */
    val bodySmall: TextStyle,
    /** Buttons and field labels, 14sp. */
    val label: TextStyle,
    /** Helper text and tool labels, 12sp. */
    val caption: TextStyle,
    /** Mono text for measured values such as "2 pages · 14:05", 13sp. */
    val data: TextStyle,
    /** Mono text for page numbers, 11sp. */
    val dataSmall: TextStyle,
    /** Family used for text in Devanagari script. */
    val devanagari: FontFamily,
)

/** Builds the app's text styles from the bundled IBM Plex fonts. */
@Composable
internal fun appTypography(): AppTypography {
    val sans = FontFamily(
        Font(Res.font.ibm_plex_sans_regular, FontWeight.Normal),
        Font(Res.font.ibm_plex_sans_medium, FontWeight.Medium),
        Font(Res.font.ibm_plex_sans_semibold, FontWeight.SemiBold),
    )
    val devanagari = FontFamily(
        Font(Res.font.ibm_plex_sans_devanagari_regular, FontWeight.Normal),
        Font(Res.font.ibm_plex_sans_devanagari_medium, FontWeight.Medium),
        Font(Res.font.ibm_plex_sans_devanagari_semibold, FontWeight.SemiBold),
    )
    val mono = FontFamily(Font(Res.font.ibm_plex_mono_medium, FontWeight.Medium))
    return AppTypography(
        display = textStyle(sans, FontWeight.SemiBold, size = 32, line = 40, tracking = -0.5),
        headline = textStyle(sans, FontWeight.SemiBold, size = 24, line = 32, tracking = -0.25),
        title = textStyle(sans, FontWeight.SemiBold, size = 18, line = 24),
        titleSmall = textStyle(sans, FontWeight.SemiBold, size = 16, line = 22),
        body = textStyle(sans, FontWeight.Normal, size = 16, line = 24),
        bodySmall = textStyle(sans, FontWeight.Normal, size = 14, line = 20),
        label = textStyle(sans, FontWeight.Medium, size = 14, line = 20, tracking = 0.1),
        caption = textStyle(sans, FontWeight.Medium, size = 12, line = 16, tracking = 0.2),
        data = textStyle(mono, FontWeight.Medium, size = 13, line = 18),
        dataSmall = textStyle(mono, FontWeight.Medium, size = 11, line = 14, tracking = 0.2),
        devanagari = devanagari,
    )
}

private fun textStyle(family: FontFamily, weight: FontWeight, size: Int, line: Int, tracking: Double = 0.0) = TextStyle(
    fontFamily = family,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = tracking.sp,
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
)

/** These styles as a Material type scale, so Material components follow the app's typography. */
internal fun AppTypography.toMaterial(): Typography = Typography(
    displayLarge = display,
    displayMedium = display,
    displaySmall = display,
    headlineLarge = headline,
    headlineMedium = headline,
    headlineSmall = headline,
    titleLarge = title,
    titleMedium = titleSmall,
    titleSmall = label,
    bodyLarge = body,
    bodyMedium = bodySmall,
    bodySmall = caption,
    labelLarge = label,
    labelMedium = caption,
    labelSmall = caption,
)
