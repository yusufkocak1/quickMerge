package com.quickmerge.app

import android.content.Context
import com.quickmerge.app.data.SessionManager
import com.quickmerge.app.data.SettingsStore
import com.quickmerge.app.security.AppLock
import com.quickmerge.app.security.SecretCipher
import com.quickmerge.app.vpn.VpnMonitor
import com.quickmerge.app.vpn.WireGuardManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import com.quickmerge.app.data.AppSettings

class AppContainer(context: Context) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val cipher = SecretCipher()
    val settingsStore = SettingsStore(context, cipher)
    val settings = settingsStore.settings.stateIn(scope, SharingStarted.Eagerly, AppSettings())
    val session = SessionManager(context, settingsStore)
    val appLock = AppLock { settings.value.lockTimeoutSeconds }
    val vpnMonitor = VpnMonitor(context)
    val wireGuard = WireGuardManager(context)
}
