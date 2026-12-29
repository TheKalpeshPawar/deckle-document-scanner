package com.thekalpeshpawar.documentscanner.core.drive

import com.thekalpeshpawar.documentscanner.core.common.Error

/** Failures of Google Drive operations. */
enum class DriveError : Error {
    /** Drive cannot be reached, or the connection was lost. */
    NO_CONNECTION,

    /** No account is connected, or its access was withdrawn or has expired. */
    SIGN_IN_REQUIRED,

    /** The user's Google storage is full. */
    STORAGE_FULL,

    /** Drive still limits the requests after all retries. */
    RATE_LIMITED,

    /** The file does not exist on Drive. */
    NOT_FOUND,

    /** Drive still has a server error after all retries. */
    SERVER,

    /** Drive refused the request for another reason. */
    REFUSED,

    /** The answer of Drive cannot be read. */
    INVALID_RESPONSE,

    /** A file on this device cannot be read or written. */
    DEVICE_STORAGE,
}
