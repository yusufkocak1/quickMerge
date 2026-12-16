package com.quickmerge.app

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.quickmerge.app.ui.AppRoot
import com.quickmerge.app.ui.lock.LockScreen
import com.quickmerge.app.ui.theme.QuickMergeTheme
import com.quickmerge.app.vpn.TunnelState
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {

    private val container get() = (application as QuickMergeApp).container

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        lifecycleScope.launch { container.session.restore() }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.CREATED) {
                container.settings.collect { settings ->
                    if (settings.secureScreen) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }
        }

        setContent {
            QuickMergeTheme {
                Surface(color = MaterialTheme.colorScheme.background) {
                    val locked by container.appLock.locked.collectAsStateWithLifecycle()
                    var lockError by remember { mutableStateOf<String?>(null) }
                    var availability by remember { mutableStateOf(container.appLock.availability(this)) }

                    LaunchedEffect(locked) {
                        if (!locked) autoConnectVpn()
                    }

                    if (locked) {
                        LockScreen(availability, lockError) {
                            availability = container.appLock.availability(this)
                            lockError = null
                            if (availability == com.quickmerge.app.security.LockAvailability.READY) {
                                container.appLock.authenticate(this) { lockError = it }
                            }
                        }
                    } else {
                        AppRoot()
                    }
                }
            }
        }
    }

    private suspend fun autoConnectVpn() {
        val settings = container.settingsStore.current()
        if (!settings.vpnAutoConnect || !settings.hasVpnConfig) return
        if (container.wireGuard.state.value != TunnelState.Down) return
        if (container.wireGuard.permissionIntent() != null) return
        val config = container.settingsStore.loadVpnConfig() ?: return
        container.wireGuard.connect(config, settings.vpnAppOnly)
    }
}
