package com.thekalpeshpawar.documentscanner.core.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.thekalpeshpawar.documentscanner.core.model.settings.AppPreferences
import com.thekalpeshpawar.documentscanner.core.model.settings.SyncConnection
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged

/** Connections that count as Wi-Fi. */
internal val WIFI_TRANSPORTS = listOf(NetworkCapabilities.TRANSPORT_WIFI, NetworkCapabilities.TRANSPORT_ETHERNET)

/** Allows syncing over the connections that the user has chosen in [preferences]. */
internal class ConnectionSyncGate(context: Context, preferences: Flow<AppPreferences>) : SyncGate {
    private val manager = context.getSystemService(ConnectivityManager::class.java)

    /** What the connection of the device can do now, or null without a connection. */
    private val connection: Flow<NetworkCapabilities?> = callbackFlow {
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                trySend(networkCapabilities)
            }

            override fun onLost(network: Network) {
                trySend(null)
            }
        }
        trySend(manager.getNetworkCapabilities(manager.activeNetwork))
        manager.registerDefaultNetworkCallback(callback)
        awaitClose { manager.unregisterNetworkCallback(callback) }
    }.conflate()

    override val isChoosable = true

    override val isOpen: Flow<Boolean> = combine(preferences, connection) { preferences, connection ->
        preferences.syncConnection == SyncConnection.WIFI_AND_MOBILE_DATA ||
            connection == null ||
            WIFI_TRANSPORTS.any(connection::hasTransport)
    }.distinctUntilChanged()
}
