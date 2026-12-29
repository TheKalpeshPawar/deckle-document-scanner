package com.thekalpeshpawar.documentscanner.feature.scan

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.ui.Modifier

/** Whether the app may use the camera. */
enum class CameraPermission {
    /** The user was not asked on this screen yet. */
    NOT_ASKED,
    GRANTED,
    DENIED,
}

/** The camera of the device; its properties are observed by the screen. */
@Stable
interface ScanCamera {
    val permission: CameraPermission

    /** True when the camera has a light. */
    val hasLight: Boolean

    val isLightOn: Boolean

    /** Asks for the permission with the dialog of the system. */
    fun requestPermission()

    /** Opens the page of the system settings where the permission can be changed. */
    fun openSettings()

    fun toggleLight()

    /** The live image of the camera; it shows exactly what a photo contains. */
    @Composable
    fun Viewfinder(modifier: Modifier)

    /** Takes a photo, or returns null when that fails. */
    suspend fun takePhoto(): ImageSource?
}

/** The camera, or null when the device has none that works. */
@Composable
internal expect fun rememberScanCamera(): ScanCamera?
