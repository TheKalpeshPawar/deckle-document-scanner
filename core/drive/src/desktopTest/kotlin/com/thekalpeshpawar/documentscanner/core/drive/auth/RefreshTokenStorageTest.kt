package com.thekalpeshpawar.documentscanner.core.drive.auth

import assertk.assertFailure
import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isInstanceOf
import assertk.assertions.isNull
import java.io.IOException
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions
import kotlin.io.path.exists
import kotlin.io.path.readText
import kotlin.test.Test

class RefreshTokenStorageTest {
    private val file = Files.createTempDirectory("token").resolve("new").resolve("google-sign-in")
    private var passwords: FakePasswordStore? = FakePasswordStore()
    private val storage = RefreshTokenStorage(file) { passwords }

    @Test
    fun tokenIsKeptInThePasswordStore() {
        storage.save("one")
        storage.save("two")
        assertThat(storage.load()).isEqualTo("two")
        assertThat(file.exists()).isFalse()
        storage.clear()
        assertThat(storage.load()).isNull()
        assertThat(passwords?.token).isNull()
    }

    @Test
    fun withoutAPasswordStoreOnlyTheUserCanReadTheFile() {
        passwords = null
        storage.save("one")
        assertThat(storage.load()).isEqualTo("one")
        assertThat(PosixFilePermissions.toString(Files.getPosixFilePermissions(file))).isEqualTo("rw-------")
        storage.save("two")
        assertThat(file.readText()).isEqualTo("two")
        storage.clear()
        assertThat(storage.load()).isNull()
    }

    @Test
    fun tokenMovesFromTheFileToANewPasswordStore() {
        passwords = null
        storage.save("one")
        passwords = FakePasswordStore()
        assertThat(storage.load()).isEqualTo("one")
        storage.save("two")
        assertThat(file.exists()).isFalse()
        assertThat(storage.load()).isEqualTo("two")
    }

    @Test
    fun lockedPasswordStoreIsAnErrorAndNoFileIsWritten() {
        passwords = FakePasswordStore(isLocked = true)
        assertFailure { storage.save("one") }.isInstanceOf<IOException>()
        assertFailure { storage.clear() }.isInstanceOf<IOException>()
        assertThat(file.exists()).isFalse()
    }
}

/** A password store in memory. */
internal class FakePasswordStore(private val isLocked: Boolean = false) : PasswordStore {
    var token: String? = null

    override fun load(): String? = token

    override fun save(token: String) {
        if (isLocked) throw IOException("Locked")
        this.token = token
    }

    override fun remove() {
        token = null
    }

    override fun close() = Unit
}
