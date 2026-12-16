package com.quickmerge.app.vpn

import android.content.Context
import android.content.Intent
import android.net.VpnService
import com.wireguard.android.backend.BackendException
import com.wireguard.android.backend.GoBackend
import com.wireguard.android.backend.Tunnel
import com.wireguard.config.Config
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

sealed interface TunnelState {
    data object Down : TunnelState
    data object Connecting : TunnelState
    data object Up : TunnelState
    data class Failed(val message: String) : TunnelState
}

data class VpnConfigSummary(
    val addresses: List<String>,
    val endpoint: String?,
    val allowedIps: List<String>,
    val dns: List<String>,
    val appOnlyCompatible: Boolean,
)

data class TrafficStats(val rxBytes: Long, val txBytes: Long)

class WireGuardManager(private val context: Context) {

    private val backend by lazy { GoBackend(context.applicationContext) }
    private val _state = MutableStateFlow<TunnelState>(TunnelState.Down)
    val state: StateFlow<TunnelState> = _state.asStateFlow()

    private val tunnel = object : Tunnel {
        override fun getName() = TUNNEL_NAME
        override fun onStateChange(newState: Tunnel.State) {
            _state.value = if (newState == Tunnel.State.UP) TunnelState.Up else TunnelState.Down
        }
    }

    fun permissionIntent(): Intent? = VpnService.prepare(context)

    fun validate(text: String): Result<VpnConfigSummary> = runCatching {
        val config = Config.parse(text.byteInputStream())
        val iface = config.`interface`
        VpnConfigSummary(
            addresses = iface.addresses.map { it.toString() },
            endpoint = config.peers.firstOrNull()?.endpoint?.orElse(null)?.toString(),
            allowedIps = config.peers.flatMap { p -> p.allowedIps.map { it.toString() } },
            dns = iface.dnsServers.map { it.hostAddress.orEmpty() },
            appOnlyCompatible = iface.includedApplications.isEmpty() && iface.excludedApplications.isEmpty(),
        )
    }

    suspend fun connect(configText: String, appOnly: Boolean): Result<Unit> = withContext(Dispatchers.IO) {
        _state.value = TunnelState.Connecting
        runCatching {
            val text = if (appOnly) restrictToThisApp(configText) else configText
            backend.setState(tunnel, Tunnel.State.UP, Config.parse(text.byteInputStream()))
            _state.value = TunnelState.Up
        }.onFailure { _state.value = TunnelState.Failed(describe(it)) }.map { }
    }

    suspend fun disconnect() = withContext(Dispatchers.IO) {
        runCatching { backend.setState(tunnel, Tunnel.State.DOWN, null) }
        _state.value = TunnelState.Down
    }

    suspend fun stats(): TrafficStats? = withContext(Dispatchers.IO) {
        runCatching { backend.getStatistics(tunnel).let { TrafficStats(it.totalRx(), it.totalTx()) } }.getOrNull()
    }

    private fun restrictToThisApp(text: String): String {
        if (text.contains("IncludedApplications", true) || text.contains("ExcludedApplications", true)) return text
        val lines = text.lines().toMutableList()
        val index = lines.indexOfFirst { it.trim().equals("[Interface]", true) }
        if (index < 0) return text
        lines.add(index + 1, "IncludedApplications = ${context.packageName}")
        return lines.joinToString("\n")
    }

    private fun describe(error: Throwable): String = when (error) {
        is BackendException -> when (error.reason) {
            BackendException.Reason.VPN_NOT_AUTHORIZED -> "VPN izni verilmedi."
            BackendException.Reason.DNS_RESOLUTION_FAILURE -> "VPN sunucusunun adresi çözümlenemedi."
            BackendException.Reason.UNABLE_TO_START_VPN -> "VPN başlatılamadı. Başka bir VPN açık olabilir."
            BackendException.Reason.TUN_CREATION_ERROR -> "VPN arayüzü oluşturulamadı."
            else -> "Tünel hatası: ${error.reason}"
        }
        else -> error.message ?: error.javaClass.simpleName
    }

    companion object {
        const val TUNNEL_NAME = "quickmerge"
    }
}
