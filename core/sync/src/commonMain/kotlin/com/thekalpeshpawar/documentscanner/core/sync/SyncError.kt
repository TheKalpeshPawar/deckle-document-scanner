package com.thekalpeshpawar.documentscanner.core.sync

import com.thekalpeshpawar.documentscanner.core.common.DataError
import com.thekalpeshpawar.documentscanner.core.common.Error
import com.thekalpeshpawar.documentscanner.core.drive.DriveError

/** Reasons a sync, upload or download fails. */
enum class SyncError(
    /** True when the other documents would fail for the same reason. */
    internal val stopsSync: Boolean,
) : Error {
    NO_CONNECTION(true),

    /** The user allows syncing over Wi-Fi only, and the device uses another connection. */
    WAITS_FOR_WIFI(true),

    /** No account is connected, or it has to sign in again. */
    SIGN_IN_REQUIRED(true),

    /** The user's Google storage is full. */
    DRIVE_FULL(true),

    /** Drive does not work at the moment. */
    DRIVE_UNAVAILABLE(true),

    /** This device has no space left. */
    DEVICE_FULL(true),

    /** The document changed on Drive at the same moment; another attempt works. */
    CHANGED_MEANWHILE(false),

    /** The document does not exist on Drive any more. */
    GONE(false),

    /** The document on Drive cannot be read. */
    DAMAGED(false),

    /** Pages of the document cannot be read or written on this device. */
    DEVICE_STORAGE(false),
}

internal fun DriveError.toSyncError(): SyncError = when (this) {
    DriveError.NO_CONNECTION -> SyncError.NO_CONNECTION
    DriveError.SIGN_IN_REQUIRED -> SyncError.SIGN_IN_REQUIRED
    DriveError.STORAGE_FULL -> SyncError.DRIVE_FULL
    DriveError.NOT_FOUND -> SyncError.CHANGED_MEANWHILE
    DriveError.DEVICE_STORAGE -> SyncError.DEVICE_STORAGE
    DriveError.RATE_LIMITED, DriveError.SERVER, DriveError.REFUSED, DriveError.INVALID_RESPONSE -> SyncError.DRIVE_UNAVAILABLE
}

internal fun DataError.Local.toSyncError(): SyncError =
    if (this == DataError.Local.DISK_FULL) SyncError.DEVICE_FULL else SyncError.DEVICE_STORAGE
