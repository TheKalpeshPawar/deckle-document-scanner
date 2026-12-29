package com.thekalpeshpawar.documentscanner.core.designsystem.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.text.TextStyle

private val DevanagariBlock = '\u0900'..'\u097F'

/** True when this text contains a Devanagari letter, for example "बिजली बिल 2026". */
fun String.hasDevanagari(): Boolean = any { it in DevanagariBlock }

/** This style with the font family that covers the script of [text]. */
@Composable
@ReadOnlyComposable
fun TextStyle.forScriptOf(text: String): TextStyle =
    if (text.hasDevanagari()) copy(fontFamily = AppTheme.typography.devanagari) else this
