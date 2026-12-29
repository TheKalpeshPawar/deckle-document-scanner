package com.thekalpeshpawar.documentscanner.core.drive.auth

import com.github.javakeyring.BackendNotSupportedException
import com.github.javakeyring.Keyring
import com.github.javakeyring.PasswordAccessException
import java.io.IOException

/** The password store of the system, such as KWallet or the Windows Credential Manager. */
internal interface PasswordStore : AutoCloseable {
    /** The stored token, or null when there is none or the store stays locked. */
    fun load(): String?

    /** Stores [token] in place of an earlier one. */
    @Throws(IOException::class)
    fun save(token: String)

    /** Removes the entry if it exists. */
    fun remove()
}

/** Opens the password store of this system, or returns null when it has none. */
internal fun openSystemPasswordStore(): PasswordStore? = try {
    KeyringPasswordStore(Keyring.create())
} catch (exception: BackendNotSupportedException) {
    null
}

/** [PasswordStore] with one entry in [keyring]. */
private class KeyringPasswordStore(private val keyring: Keyring) : PasswordStore {
    override fun load(): String? = try {
        keyring.getPassword(SERVICE, ACCOUNT)
    } catch (exception: PasswordAccessException) {
        null
    }

    override fun save(token: String) = try {
        keyring.setPassword(SERVICE, ACCOUNT, token)
    } catch (exception: PasswordAccessException) {
        throw IOException("The password store refused the token", exception)
    }

    override fun remove() = try {
        keyring.deletePassword(SERVICE, ACCOUNT)
    } catch (exception: PasswordAccessException) {
        Unit
    }

    override fun close() = keyring.close()

    private companion object {
        const val SERVICE = "Document Scanner"
        const val ACCOUNT = "Google Drive"
    }
}
