package com.quickmerge.app.vpn

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class NetworkStatus(val online: Boolean, val vpnActive: Boolean)

class VpnMonitor(context: Context) {

    private val connectivity = context.getSystemService(ConnectivityManager::class.java)
    private val _status = MutableStateFlow(read(connectivity.activeNetwork))
    val status: StateFlow<NetworkStatus> = _status.asStateFlow()

    init {
        connectivity.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { _status.value = read(network) }
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                _status.value = NetworkStatus(
                    online = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET),
                    vpnActive = caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN),
                )
            }
            override fun onLost(network: Network) { _status.value = read(connectivity.activeNetwork) }
        })
    }

    private fun read(network: Network?): NetworkStatus {
        val caps = network?.let { connectivity.getNetworkCapabilities(it) } ?: return NetworkStatus(false, false)
        return NetworkStatus(
            online = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET),
            vpnActive = caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN),
        )
    }
}
