package com.thekalpeshpawar.documentscanner.core.datastore

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import com.thekalpeshpawar.documentscanner.core.model.settings.AppPreferences
import com.thekalpeshpawar.documentscanner.core.model.sync.ConnectedAccount
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.uuid.Uuid
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import okio.FileSystem
import okio.SYSTEM

class AccountDataSourceTest {
    private val folder = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "account-${Uuid.random()}"
    private val store = createPreferencesStore { (folder / "test.preferences_pb").toString() }
    private val accounts = AccountDataSource(store)

    @AfterTest
    fun deleteFolder() = FileSystem.SYSTEM.deleteRecursively(folder)

    @Test
    fun accountIsKeptUntilItIsForgotten() = runTest {
        assertThat(accounts.account.first()).isNull()
        accounts.setAccount(ConnectedAccount("1", "one@example.com"))
        accounts.setAccount(ConnectedAccount("2", "two@example.com"))
        assertThat(accounts.account.first()).isEqualTo(ConnectedAccount("2", "two@example.com"))
        accounts.setAccount(null)
        assertThat(accounts.account.first()).isNull()
    }

    @Test
    fun forgettingTheAccountKeepsThePreferences() = runTest {
        val settings = SettingsDataSource(store)
        settings.updateAppPreferences { it.copy(detectsEdges = false) }
        accounts.setAccount(ConnectedAccount("1", "one@example.com"))
        accounts.setAccount(null)
        assertThat(settings.appPreferences.first()).isEqualTo(AppPreferences(detectsEdges = false))
    }
}
