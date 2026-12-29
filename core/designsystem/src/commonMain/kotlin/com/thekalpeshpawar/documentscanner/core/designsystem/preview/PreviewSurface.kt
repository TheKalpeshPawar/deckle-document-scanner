package com.thekalpeshpawar.documentscanner.core.designsystem.preview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppSpacing
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppTheme
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.DocumentScannerTheme

/** Shows preview [content] in the app theme on the window background. */
@Composable
fun PreviewSurface(darkTheme: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    DocumentScannerTheme(darkTheme = darkTheme) {
        Surface(color = AppTheme.colors.background, contentColor = AppTheme.colors.onBackground) {
            Column(
                modifier = Modifier.padding(AppSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
                content = content,
            )
        }
    }
}
