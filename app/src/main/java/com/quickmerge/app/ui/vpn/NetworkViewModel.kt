package com.quickmerge.app.ui.vpn

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.quickmerge.app.AppContainer
import com.quickmerge.app.ui.components.friendlyMessage
import com.quickmerge.app.vpn.TrafficStats
import com.quickmerge.app.vpn.TunnelState
import com.quickmerge.app.vpn.VpnConfigSummary
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

sealed interface ReachTest {
    data object Idle : ReachTest
    data object Running : ReachTest
    data class Ok(val millis: Long, val user: String) : ReachTest
    data class Fail(val message: String) : ReachTest
}

class NetworkViewModel(private val container: AppContainer) : ViewModel() {

    val network = container.vpnMonitor.status
    val tunnel = container.wireGuard.state
    val settings = container.settings

    private val _summary = MutableStateFlow<VpnConfigSummary?>(null)
    val summary: StateFlow<VpnConfigSummary?> = _summary.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _stats = MutableStateFlow<TrafficStats?>(null)
    val stats: StateFlow<TrafficStats?> = _stats.asStateFlow()

    private val _headers = MutableStateFlow<List<Pair<String, String>>>(emptyList())
    val headers: StateFlow<List<Pair<String, String>>> = _headers.asStateFlow()

    private val _test = MutableStateFlow<ReachTest>(ReachTest.Idle)
    val test: StateFlow<ReachTest> = _test.asStateFlow()

    private var statsJob: Job? = null

    init {
        viewModelScope.launch {
            container.settingsStore.loadVpnConfig()?.let { _summary.value = container.wireGuard.validate(it).getOrNull() }
            _headers.value = container.settingsStore.loadZtnaHeaders().toList()
        }
        viewModelScope.launch {
            tunnel.collect { state ->
                statsJob?.cancel()
                if (state == TunnelState.Up) statsJob = launch {
                    while (isActive) {
                        _stats.value = container.wireGuard.stats()
                        delay(2000)
                    }
                } else _stats.value = null
            }
        }
    }

    val hasSession: Boolean get() = container.session.session.value != null

    fun importConfig(text: String) {
        viewModelScope.launch {
            container.wireGuard.validate(text)
                .onSuccess {
                    container.settingsStore.saveVpnConfig(text)
                    _summary.value = it
                    _error.value = null
                }
                .onFailure { _error.value = "Geçersiz WireGuard yapılandırması: ${it.message ?: it.javaClass.simpleName}" }
        }
    }

    fun removeConfig() {
        viewModelScope.launch {
            container.wireGuard.disconnect()
            container.settingsStore.saveVpnConfig(null)
            _summary.value = null
        }
    }

    fun needsPermission() = container.wireGuard.permissionIntent()

    fun connect() {
        viewModelScope.launch {
            val config = container.settingsStore.loadVpnConfig() ?: return@launch
            _error.value = null
            container.wireGuard.connect(config, settings.value.vpnAppOnly).onFailure { _error.value = it.message }
        }
    }

    fun disconnect() {
        viewModelScope.launch { container.wireGuard.disconnect() }
    }

    fun setAppOnly(enabled: Boolean) {
        viewModelScope.launch {
            container.settingsStore.setVpnAppOnly(enabled)
            if (tunnel.value == TunnelState.Up) {
                container.wireGuard.disconnect()
                container.settingsStore.loadVpnConfig()?.let { container.wireGuard.connect(it, enabled) }
            }
        }
    }

    fun setAutoConnect(enabled: Boolean) {
        viewModelScope.launch { container.settingsStore.setVpnAutoConnect(enabled) }
    }

    fun saveHeaders(list: List<Pair<String, String>>) {
        val clean = list.map { it.first.trim() to it.second.trim() }.filter { it.first.isNotEmpty() }
        viewModelScope.launch {
            container.settingsStore.saveZtnaHeaders(clean.toMap())
            _headers.value = clean
            container.session.reconnect()
        }
    }

    fun setClientCert(alias: String?) {
        viewModelScope.launch {
            container.settingsStore.setClientCertAlias(alias)
            container.session.reconnect()
        }
    }

    fun runTest() {
        if (!hasSession) return
        viewModelScope.launch {
            _test.value = ReachTest.Running
            container.session.reconnect()
            val started = System.currentTimeMillis()
            _test.value = runCatching { container.session.api.currentUser() }.fold(
                { ReachTest.Ok(System.currentTimeMillis() - started, it.displayName) },
                { ReachTest.Fail(it.friendlyMessage()) },
            )
        }
    }
}
