package com.thekalpeshpawar.documentscanner.core.drive.auth

import java.awt.Desktop
import java.io.IOException
import java.net.URI

/** Opens [address] in the user's browser, and returns false when that is not possible. */
internal fun openInBrowser(address: String): Boolean = try {
    if (System.getProperty("os.name").startsWith("Linux")) {
        ProcessBuilder("xdg-open", address)
            .redirectOutput(ProcessBuilder.Redirect.DISCARD)
            .redirectError(ProcessBuilder.Redirect.DISCARD)
            .start()
        true
    } else {
        val canBrowse = Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)
        if (canBrowse) Desktop.getDesktop().browse(URI(address))
        canBrowse
    }
} catch (exception: IOException) {
    false
}
