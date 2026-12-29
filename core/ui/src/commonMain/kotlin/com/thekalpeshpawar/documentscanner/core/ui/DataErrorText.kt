package com.thekalpeshpawar.documentscanner.core.ui

import com.thekalpeshpawar.documentscanner.core.common.DataError
import com.thekalpeshpawar.documentscanner.core.ui.resources.Res
import com.thekalpeshpawar.documentscanner.core.ui.resources.error_disk_full
import com.thekalpeshpawar.documentscanner.core.ui.resources.error_no_internet
import com.thekalpeshpawar.documentscanner.core.ui.resources.error_not_found
import com.thekalpeshpawar.documentscanner.core.ui.resources.error_server
import com.thekalpeshpawar.documentscanner.core.ui.resources.error_sign_in
import com.thekalpeshpawar.documentscanner.core.ui.resources.error_timeout
import com.thekalpeshpawar.documentscanner.core.ui.resources.error_unknown
import com.thekalpeshpawar.documentscanner.core.ui.resources.error_unsupported_format

/** Message shown to the user for this failure. */
fun DataError.toUiText(): UiText = UiText.Resource(
    when (this) {
        DataError.Network.NO_INTERNET -> Res.string.error_no_internet
        DataError.Network.REQUEST_TIMEOUT -> Res.string.error_timeout
        DataError.Network.UNAUTHORIZED, DataError.Network.FORBIDDEN -> Res.string.error_sign_in
        DataError.Network.TOO_MANY_REQUESTS,
        DataError.Network.SERVER_ERROR,
        DataError.Network.SERVICE_UNAVAILABLE,
        -> Res.string.error_server
        DataError.Network.NOT_FOUND, DataError.Local.NOT_FOUND -> Res.string.error_not_found
        DataError.Local.UNSUPPORTED_FORMAT -> Res.string.error_unsupported_format
        DataError.Local.DISK_FULL -> Res.string.error_disk_full
        DataError.Network.BAD_REQUEST,
        DataError.Network.CONFLICT,
        DataError.Network.PAYLOAD_TOO_LARGE,
        DataError.Network.SERIALIZATION,
        DataError.Network.UNKNOWN,
        DataError.Local.UNKNOWN,
        -> Res.string.error_unknown
    },
)
