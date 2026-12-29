package com.thekalpeshpawar.documentscanner.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.thekalpeshpawar.documentscanner.core.designsystem.component.AppButton
import com.thekalpeshpawar.documentscanner.core.designsystem.component.ButtonStyle
import com.thekalpeshpawar.documentscanner.core.designsystem.icon.AppIcons
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppSizes
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppSpacing
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppTheme
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.DocumentScannerTheme
import com.thekalpeshpawar.documentscanner.feature.settings.resources.Res
import com.thekalpeshpawar.documentscanner.feature.settings.resources.consent_accept
import com.thekalpeshpawar.documentscanner.feature.settings.resources.consent_body
import com.thekalpeshpawar.documentscanner.feature.settings.resources.consent_decline
import com.thekalpeshpawar.documentscanner.feature.settings.resources.consent_device
import com.thekalpeshpawar.documentscanner.feature.settings.resources.consent_error
import com.thekalpeshpawar.documentscanner.feature.settings.resources.consent_later
import com.thekalpeshpawar.documentscanner.feature.settings.resources.consent_sent
import com.thekalpeshpawar.documentscanner.feature.settings.resources.consent_title
import com.thekalpeshpawar.documentscanner.feature.settings.resources.consent_version
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** Connects the consent question to the settings; the caller stops showing it once an answer is stored. */
@Composable
fun ConsentRoot(viewModel: SettingsViewModel = koinViewModel()) {
    ConsentScreen(onAnswer = { viewModel.onAction(SettingsAction.OnCrashReportsChange(it)) })
}

/** Asks whether crash reports may be sent; both answers have the same weight. */
@Composable
fun ConsentScreen(onAnswer: (isAllowed: Boolean) -> Unit) {
    Box(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).safeDrawingPadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 480.dp).padding(AppSpacing.xxl),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.lg),
        ) {
            Text(
                text = stringResource(Res.string.consent_title),
                modifier = Modifier.semantics { heading() },
                color = AppTheme.colors.onSurface,
                style = AppTheme.typography.headline,
            )
            Text(stringResource(Res.string.consent_body), color = AppTheme.colors.onSurface, style = AppTheme.typography.body)
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                Text(stringResource(Res.string.consent_sent), color = AppTheme.colors.onSurface, style = AppTheme.typography.titleSmall)
                listOf(Res.string.consent_device, Res.string.consent_version, Res.string.consent_error).forEach { item ->
                    Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm), verticalAlignment = Alignment.CenterVertically) {
                        Icon(AppIcons.Check, contentDescription = null, modifier = Modifier.size(AppSizes.iconSmall), tint = AppTheme.colors.onSurfaceVariant)
                        Text(stringResource(item), color = AppTheme.colors.onSurface, style = AppTheme.typography.body)
                    }
                }
            }
            Column(modifier = Modifier.padding(top = AppSpacing.sm), verticalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
                AppButton(stringResource(Res.string.consent_accept), { onAnswer(true) }, Modifier.fillMaxWidth(), style = ButtonStyle.OUTLINE)
                AppButton(stringResource(Res.string.consent_decline), { onAnswer(false) }, Modifier.fillMaxWidth(), style = ButtonStyle.OUTLINE)
            }
            Text(stringResource(Res.string.consent_later), color = AppTheme.colors.onSurfaceVariant, style = AppTheme.typography.bodySmall)
        }
    }
}

@Preview(name = "Consent", widthDp = 400, heightDp = 800)
@Composable
private fun ConsentPreview() = DocumentScannerTheme(darkTheme = false) {
    Surface(color = AppTheme.colors.background) { ConsentScreen(onAnswer = {}) }
}
