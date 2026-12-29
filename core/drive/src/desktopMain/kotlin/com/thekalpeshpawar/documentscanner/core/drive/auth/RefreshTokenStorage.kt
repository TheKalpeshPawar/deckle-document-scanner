package com.thekalpeshpawar.documentscanner.core.drive.auth

import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.nio.file.attribute.PosixFilePermissions
import kotlin.io.path.deleteIfExists
import kotlin.io.path.exists
import kotlin.io.path.readText
import kotlin.io.path.writeText

/** Keeps the long-lived sign-in token in the system's password store, or in [file] when the system has none. */
internal class RefreshTokenStorage(
    private val file: Path,
    private val openPasswordStore: () -> PasswordStore? = ::openSystemPasswordStore,
) {
    /** The stored token, or null when no account is connected. */
    @Throws(IOException::class)
    fun load(): String? =
        openPasswordStore()?.use { it.load() }?.ifEmpty { null } ?: if (file.exists()) file.readText().ifEmpty { null } else null

    /** Stores [token] in place of an earlier one. */
    @Throws(IOException::class)
    fun save(token: String) {
        val store = openPasswordStore()
        if (store == null) {
            writePrivately(token)
        } else {
            store.use { it.save(token) }
            file.deleteIfExists()
        }
    }

    /** Removes the token; an entry that cannot be overwritten is an error. */
    @Throws(IOException::class)
    fun clear() {
        openPasswordStore()?.use {
            it.save("")
            it.remove()
        }
        file.deleteIfExists()
    }

    /** Writes [token] to a file that only the current user can read. */
    private fun writePrivately(token: String) {
        Files.createDirectories(file.parent)
        val isPosix = "posix" in file.fileSystem.supportedFileAttributeViews()
        val onlyOwner = PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------"))
        val attributes = if (isPosix) arrayOf(onlyOwner) else emptyArray()
        val partial = Files.createTempFile(file.parent, file.fileName.toString(), ".partial", *attributes)
        try {
            partial.writeText(token)
            Files.move(partial, file, REPLACE_EXISTING)
        } finally {
            partial.deleteIfExists()
        }
    }
}
