package com.quickmerge.app.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.ScreenLockPortrait
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.quickmerge.app.BuildConfig
import com.quickmerge.app.data.ServerType
import com.quickmerge.app.ui.components.Avatar
import com.quickmerge.app.ui.components.appContainer
import kotlinx.coroutines.launch

private val timeouts = listOf(0 to "Hemen", 30 to "30 saniye", 60 to "1 dakika", 300 to "5 dakika")

@Composable
fun SettingsScreen(modifier: Modifier = Modifier) {
    val container = appContainer()
    val session by container.session.session.collectAsStateWithLifecycle()
    val settings by container.settings.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var confirmLogout by remember { mutableStateOf(false) }
    var timeoutOpen by remember { mutableStateOf(false) }
    val transparent = ListItemDefaults.colors(containerColor = Color.Transparent)

    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        session?.let { s ->
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                    Row(Modifier.padding(20.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        s.user?.let { Avatar(it, 52.dp) }
                        Spacer(Modifier.width(16.dp))
                        Column {
                            Text(s.user?.displayName ?: s.account.username, style = MaterialTheme.typography.titleLarge)
                            Text(
                                if (s.account.type == ServerType.CLOUD) "Bitbucket Cloud · ${s.account.workspace}"
                                else s.account.baseUrl,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                Column {
                    ListItem(
                        headlineContent = { Text("Otomatik kilit") },
                        supportingContent = {
                            Text("Arka planda ${timeouts.firstOrNull { it.first == settings.lockTimeoutSeconds }?.second?.lowercase() ?: "${settings.lockTimeoutSeconds} sn"} kalınca kilitlenir")
                        },
                        leadingContent = { Icon(Icons.Outlined.Timer, null) },
                        modifier = Modifier.clickable { timeoutOpen = true },
                        colors = transparent,
                    )
                    ListItem(
                        headlineContent = { Text("Ekran görüntüsünü engelle") },
                        supportingContent = { Text("Kod ve yorumlar ekran görüntüsünde ve son uygulamalarda gizlenir") },
                        leadingContent = { Icon(Icons.Outlined.ScreenLockPortrait, null) },
                        trailingContent = {
                            Switch(settings.secureScreen, onCheckedChange = { v -> scope.launch { container.settingsStore.setSecureScreen(v) } })
                        },
                        colors = transparent,
                    )
                    ListItem(
                        headlineContent = { Text("Şimdi kilitle") },
                        leadingContent = { Icon(Icons.Default.Lock, null) },
                        modifier = Modifier.clickable { container.appLock.lockNow() },
                        colors = transparent,
                    )
                }
            }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                Column {
                    ListItem(
                        headlineContent = { Text("Sürüm") },
                        supportingContent = { Text(BuildConfig.VERSION_NAME) },
                        leadingContent = { Icon(Icons.Outlined.Dns, null) },
                        colors = transparent,
                    )
                    ListItem(
                        headlineContent = { Text("Çıkış yap", color = MaterialTheme.colorScheme.error) },
                        supportingContent = { Text("Token ve tüm yerel ayarlar silinir") },
                        leadingContent = { Icon(Icons.AutoMirrored.Filled.Logout, null, tint = MaterialTheme.colorScheme.error) },
                        modifier = Modifier.clickable { confirmLogout = true },
                        colors = transparent,
                    )
                }
            }
        }
    }

    if (timeoutOpen) {
        AlertDialog(
            onDismissRequest = { timeoutOpen = false },
            title = { Text("Otomatik kilit") },
            text = {
                Column {
                    timeouts.forEach { (seconds, label) ->
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                scope.launch { container.settingsStore.setLockTimeout(seconds) }
                                timeoutOpen = false
                            },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = settings.lockTimeoutSeconds == seconds, onClick = null)
                            Spacer(Modifier.width(8.dp))
                            Text(label, modifier = Modifier.padding(vertical = 12.dp))
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { timeoutOpen = false }) { Text("Kapat") } },
        )
    }

    if (confirmLogout) {
        AlertDialog(
            onDismissRequest = { confirmLogout = false },
            title = { Text("Çıkış yapılsın mı?") },
            text = { Text("Token, VPN yapılandırması ve ZTNA kimlik bilgileri bu cihazdan silinecek.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmLogout = false
                    scope.launch {
                        container.wireGuard.disconnect()
                        container.settingsStore.clearAll()
                        container.session.logout()
                    }
                }) { Text("Çıkış yap", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmLogout = false }) { Text("Vazgeç") } },
        )
    }
}
