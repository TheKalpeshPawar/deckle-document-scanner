package com.thekalpeshpawar.documentscanner.feature.scan

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.thekalpeshpawar.documentscanner.core.designsystem.component.AppButton
import com.thekalpeshpawar.documentscanner.core.designsystem.component.AppIconButton
import com.thekalpeshpawar.documentscanner.core.designsystem.component.ButtonStyle
import com.thekalpeshpawar.documentscanner.core.designsystem.component.MessageState
import com.thekalpeshpawar.documentscanner.core.designsystem.component.OverlayLabel
import com.thekalpeshpawar.documentscanner.core.designsystem.component.ShutterButton
import com.thekalpeshpawar.documentscanner.core.designsystem.icon.AppIcons
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppSpacing
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppTheme
import com.thekalpeshpawar.documentscanner.feature.scan.resources.Res
import com.thekalpeshpawar.documentscanner.feature.scan.resources.allow_camera
import com.thekalpeshpawar.documentscanner.feature.scan.resources.camera_denied_body
import com.thekalpeshpawar.documentscanner.feature.scan.resources.camera_denied_title
import com.thekalpeshpawar.documentscanner.feature.scan.resources.camera_rationale_body
import com.thekalpeshpawar.documentscanner.feature.scan.resources.camera_rationale_title
import com.thekalpeshpawar.documentscanner.feature.scan.resources.finding_corners
import com.thekalpeshpawar.documentscanner.feature.scan.resources.fit_page
import com.thekalpeshpawar.documentscanner.feature.scan.resources.import_images
import com.thekalpeshpawar.documentscanner.feature.scan.resources.light_off
import com.thekalpeshpawar.documentscanner.feature.scan.resources.light_on
import com.thekalpeshpawar.documentscanner.feature.scan.resources.open_settings
import com.thekalpeshpawar.documentscanner.feature.scan.resources.viewfinder
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** The camera image, or what the user can do to get it. */
@Composable
internal fun CameraView(state: ScanState, camera: ScanCamera, shutter: Shutter, modifier: Modifier = Modifier) {
    Box(modifier = modifier.background(AppTheme.colors.viewfinder), contentAlignment = Alignment.Center) {
        when (camera.permission) {
            CameraPermission.GRANTED -> {
                val label = stringResource(Res.string.viewfinder)
                camera.Viewfinder(Modifier.fillMaxSize().semantics { contentDescription = label })
                Box(Modifier.fillMaxSize().graphicsLayer { alpha = shutter.darkness.value }.background(AppTheme.colors.viewfinder))
                val hint = when {
                    state.isSavingPhotos -> Res.string.finding_corners
                    state.lastNumber == null -> Res.string.fit_page
                    else -> null
                }
                if (hint != null) OverlayLabel(stringResource(hint), Modifier.align(Alignment.BottomCenter).padding(AppSpacing.md))
            }
            CameraPermission.NOT_ASKED -> PermissionMessage(
                title = stringResource(Res.string.camera_rationale_title),
                body = stringResource(Res.string.camera_rationale_body),
                button = stringResource(Res.string.allow_camera),
                onClick = camera::requestPermission,
            )
            CameraPermission.DENIED -> PermissionMessage(
                title = stringResource(Res.string.camera_denied_title),
                body = stringResource(Res.string.camera_denied_body),
                button = stringResource(Res.string.open_settings),
                onClick = camera::openSettings,
            )
        }
    }
}

@Composable
private fun PermissionMessage(title: String, body: String, button: String, onClick: () -> Unit) {
    MessageState(
        title = title,
        body = body,
        modifier = Modifier.fillMaxSize().background(AppTheme.colors.background),
        action = { AppButton(button, onClick) },
    )
}

/** Button for the light of [camera]; nothing is shown when there is none. */
@Composable
internal fun LightButton(camera: ScanCamera) {
    if (camera.permission != CameraPermission.GRANTED || !camera.hasLight) return
    AppIconButton(
        icon = if (camera.isLightOn) AppIcons.Zap else AppIcons.ZapOff,
        contentDescription = stringResource(if (camera.isLightOn) Res.string.light_off else Res.string.light_on),
        onClick = camera::toggleLight,
    )
}

/** Takes one photo after the other and darkens the camera image for a moment. */
internal class Shutter(private val camera: ScanCamera, private val onAction: (ScanAction) -> Unit) {
    /** How dark the camera image is, from 0 to 1. */
    val darkness = Animatable(0f)

    /** True while a photo is taken. */
    var isBusy by mutableStateOf(false)
        private set

    suspend fun press() = coroutineScope {
        if (isBusy) return@coroutineScope
        isBusy = true
        launch {
            darkness.snapTo(1f)
            darkness.animateTo(0f)
        }
        try {
            val photo = camera.takePhoto()
            onAction(if (photo == null) ScanAction.OnPhotoFailed else ScanAction.OnPhotoTaken(photo))
        } finally {
            isBusy = false
        }
    }
}

/** The shutter in the middle of a bar with the import button beside it; [isVertical] places them on the side of the screen. */
@Composable
internal fun CameraControls(
    camera: ScanCamera,
    shutter: Shutter,
    importOptions: List<ImportOption>,
    canImport: Boolean,
    isVertical: Boolean,
) {
    val scope = rememberCoroutineScope()
    val surface = Modifier.background(AppTheme.colors.surface).padding(AppSpacing.lg)
    val takePhoto: @Composable () -> Unit = {
        if (camera.permission == CameraPermission.GRANTED) {
            ShutterButton(onClick = { scope.launch { shutter.press() } }, enabled = !shutter.isBusy)
        }
    }
    if (isVertical) {
        Column(surface.fillMaxHeight(), Arrangement.spacedBy(AppSpacing.xxl, Alignment.CenterVertically), Alignment.CenterHorizontally) {
            takePhoto()
            ImportMenu(importOptions, canImport)
        }
    } else {
        Row(surface.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f), Alignment.CenterStart) { ImportMenu(importOptions, canImport) }
            takePhoto()
            Box(Modifier.weight(1f))
        }
    }
}

/** Button that opens the places to import from. */
@Composable
private fun ImportMenu(options: List<ImportOption>, enabled: Boolean) {
    var isOpen by remember { mutableStateOf(false) }
    Box {
        AppButton(
            text = stringResource(Res.string.import_images),
            onClick = { isOpen = true },
            style = ButtonStyle.TEXT,
            icon = AppIcons.Images,
            enabled = enabled,
        )
        DropdownMenu(expanded = isOpen, onDismissRequest = { isOpen = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(stringResource(option.label), style = AppTheme.typography.body) },
                    onClick = {
                        isOpen = false
                        option.open()
                    },
                )
            }
        }
    }
}
