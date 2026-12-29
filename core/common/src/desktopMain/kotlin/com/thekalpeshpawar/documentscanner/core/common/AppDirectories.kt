package com.thekalpeshpawar.documentscanner.core.common

import java.io.File

/**
 * Folders of the app for the current user, following the conventions of each desktop system.
 *
 * | System | [data] | [config] |
 * |---|---|---|
 * | Linux | `$XDG_DATA_HOME/documentscanner` or `~/.local/share/documentscanner` | `$XDG_CONFIG_HOME/documentscanner` or `~/.config/documentscanner` |
 * | macOS | `~/Library/Application Support/DocumentScanner` | same as [data] |
 * | Windows | `%LOCALAPPDATA%\\DocumentScanner` | same as [data] |
 */
class AppDirectories(
    osName: String = System.getProperty("os.name"),
    home: File = File(System.getProperty("user.home")),
    environment: (String) -> String? = System::getenv,
) {
    /** Folder for documents and the database. */
    val data: File

    /** Folder for settings. */
    val config: File

    init {
        fun folder(variable: String, default: File): File =
            environment(variable)?.let(::File)?.takeIf { it.isAbsolute } ?: default

        when {
            osName.startsWith("Windows", ignoreCase = true) -> {
                data = folder("LOCALAPPDATA", home.resolve("AppData").resolve("Local")).resolve("DocumentScanner")
                config = data
            }
            osName.startsWith("Mac", ignoreCase = true) -> {
                data = home.resolve("Library").resolve("Application Support").resolve("DocumentScanner")
                config = data
            }
            else -> {
                data = folder("XDG_DATA_HOME", home.resolve(".local").resolve("share")).resolve("documentscanner")
                config = folder("XDG_CONFIG_HOME", home.resolve(".config")).resolve("documentscanner")
            }
        }
    }
}
