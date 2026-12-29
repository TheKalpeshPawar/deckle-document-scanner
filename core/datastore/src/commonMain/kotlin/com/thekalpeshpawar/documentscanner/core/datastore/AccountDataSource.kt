package com.thekalpeshpawar.documentscanner.core.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.thekalpeshpawar.documentscanner.core.model.sync.ConnectedAccount
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Stores which Google account is connected on this device. */
class AccountDataSource(private val store: DataStore<Preferences>) {
    /** The connected account, or null. */
    val account: Flow<ConnectedAccount?> = store.data.map { stored ->
        stored[ACCOUNT_ID]?.let { ConnectedAccount(it, stored[ACCOUNT_EMAIL].orEmpty()) }
    }.distinctUntilChanged()

    /** Saves [account], or forgets the current one when it is null. */
    suspend fun setAccount(account: ConnectedAccount?) {
        store.edit { stored ->
            if (account == null) {
                stored.remove(ACCOUNT_ID)
                stored.remove(ACCOUNT_EMAIL)
            } else {
                stored[ACCOUNT_ID] = account.accountId
                stored[ACCOUNT_EMAIL] = account.email
            }
        }
    }

    private companion object {
        val ACCOUNT_ID = stringPreferencesKey("google_account_id")
        val ACCOUNT_EMAIL = stringPreferencesKey("google_account_email")
    }
}
