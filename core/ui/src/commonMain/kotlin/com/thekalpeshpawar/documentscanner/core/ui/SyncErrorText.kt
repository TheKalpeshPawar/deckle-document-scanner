package com.thekalpeshpawar.documentscanner.core.ui

import com.thekalpeshpawar.documentscanner.core.drive.SignInError
import com.thekalpeshpawar.documentscanner.core.sync.SyncError
import com.thekalpeshpawar.documentscanner.core.ui.resources.Res
import com.thekalpeshpawar.documentscanner.core.ui.resources.error_disk_full
import com.thekalpeshpawar.documentscanner.core.ui.resources.error_no_internet
import com.thekalpeshpawar.documentscanner.core.ui.resources.error_server
import com.thekalpeshpawar.documentscanner.core.ui.resources.error_sign_in
import com.thekalpeshpawar.documentscanner.core.ui.resources.error_unknown
import com.thekalpeshpawar.documentscanner.core.ui.resources.sign_in_failed
import com.thekalpeshpawar.documentscanner.core.ui.resources.sign_in_no_access
import com.thekalpeshpawar.documentscanner.core.ui.resources.sign_in_unavailable
import com.thekalpeshpawar.documentscanner.core.ui.resources.sync_changed
import com.thekalpeshpawar.documentscanner.core.ui.resources.sync_damaged
import com.thekalpeshpawar.documentscanner.core.ui.resources.sync_drive_full
import com.thekalpeshpawar.documentscanner.core.ui.resources.sync_gone
import com.thekalpeshpawar.documentscanner.core.ui.resources.sync_waits_for_wifi

/** Tells the user why a sync failed. */
fun SyncError.toUiText(): UiText = UiText.Resource(
    when (this) {
        SyncError.NO_CONNECTION -> Res.string.error_no_internet
        SyncError.WAITS_FOR_WIFI -> Res.string.sync_waits_for_wifi
        SyncError.SIGN_IN_REQUIRED -> Res.string.error_sign_in
        SyncError.DRIVE_FULL -> Res.string.sync_drive_full
        SyncError.DRIVE_UNAVAILABLE -> Res.string.error_server
        SyncError.DEVICE_FULL -> Res.string.error_disk_full
        SyncError.CHANGED_MEANWHILE -> Res.string.sync_changed
        SyncError.GONE -> Res.string.sync_gone
        SyncError.DAMAGED -> Res.string.sync_damaged
        SyncError.DEVICE_STORAGE -> Res.string.error_unknown
    },
)

/** Tells the user why no account was connected, or null when they closed the sign-in themselves. */
fun SignInError.toUiText(): UiText? = when (this) {
    SignInError.CANCELLED -> null
    SignInError.ACCESS_NOT_GRANTED -> UiText.Resource(Res.string.sign_in_no_access)
    SignInError.NO_CONNECTION -> UiText.Resource(Res.string.error_no_internet)
    SignInError.NOT_AVAILABLE -> UiText.Resource(Res.string.sign_in_unavailable)
    SignInError.TOKEN_STORAGE, SignInError.UNKNOWN -> UiText.Resource(Res.string.sign_in_failed)
}
