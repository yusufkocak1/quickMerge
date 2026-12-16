package com.quickmerge.app.ui.vpn

import android.app.Activity
import android.content.Intent
import android.provider.Settings
import android.security.KeyChain
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.GppBad
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lan
import androidx.compose.material.icons.outlined.VpnKey
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.quickmerge.app.ui.components.Pill
import com.quickmerge.app.ui.components.appContainer
import com.quickmerge.app.ui.theme.LocalStatusColors
import com.quickmerge.app.ui.theme.MonoStyle
import com.quickmerge.app.vpn.AccessKind
import com.quickmerge.app.vpn.SecureAccessApps
import com.quickmerge.app.vpn.TunnelState

@Composable
fun NetworkScreen(modifier: Modifier = Modifier) {
    val container = appContainer()
    val vm: NetworkViewModel = viewModel { NetworkViewModel(container) }
    val context = LocalContext.current
    val network by vm.network.collectAsStateWithLifecycle()
    val tunnel by vm.tunnel.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val summary by vm.summary.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val stats by vm.stats.collectAsStateWithLifecycle()
    val headers by vm.headers.collectAsStateWithLifecycle()
    val test by vm.test.collectAsStateWithLifecycle()
    val installedApps = remember { SecureAccessApps.installed(context) }
    val colors = LocalStatusColors.current

    var pasteOpen by remember { mutableStateOf(false) }
    var headersOpen by remember { mutableStateOf(false) }

    val vpnPermission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == Activity.RESULT_OK) vm.connect()
    }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
        }.getOrNull()?.let(vm::importConfig)
    }

    fun connect() {
        val intent = vm.needsPermission()
        if (intent != null) vpnPermission.launch(intent) else vm.connect()
    }

    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            val connected = network.vpnActive
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (connected) colors.successContainer else MaterialTheme.colorScheme.surfaceContainerHigh
                )
            ) {
                Column(Modifier.padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            if (connected) Icons.Default.VerifiedUser else Icons.Outlined.GppBad,
                            null,
                            Modifier.size(40.dp),
                            tint = if (connected) colors.success else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                when {
                                    tunnel == TunnelState.Up -> "Dahili VPN bağlı"
                                    connected -> "VPN / ZTNA aktif"
                                    !network.online -> "İnternet bağlantısı yok"
                                    else -> "Şirket ağına bağlı değil"
                                },
                                style = MaterialTheme.typography.titleLarge,
                            )
                            Text(
                                when {
                                    tunnel == TunnelState.Up -> "QuickMerge trafiği WireGuard tüneli üzerinden gidiyor."
                                    connected -> "Cihazda bir VPN veya ZTNA ajanı trafiği yönlendiriyor."
                                    else -> "Şirket dışındaysanız aşağıdan VPN veya ZTNA ile bağlanın."
                                },
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                    if (vm.hasSession) {
                        Spacer(Modifier.height(16.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            FilledTonalButton(onClick = vm::runTest, enabled = test != ReachTest.Running) {
                                Icon(Icons.Default.NetworkCheck, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Bitbucket erişimini test et")
                            }
                            Spacer(Modifier.width(12.dp))
                            when (val t = test) {
                                ReachTest.Running -> CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                                is ReachTest.Ok -> Text("✓ ${t.millis} ms", color = colors.success, style = MaterialTheme.typography.labelLarge)
                                else -> Unit
                            }
                        }
                        (test as? ReachTest.Fail)?.let {
                            Spacer(Modifier.height(8.dp))
                            Text(it.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }

        item { SectionTitle("Dahili VPN (WireGuard)", Icons.Outlined.VpnKey) }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                Column(Modifier.padding(16.dp)) {
                    val s = summary
                    if (s == null) {
                        Text(
                            "BT ekibinizden aldığınız WireGuard yapılandırma dosyasını (.conf) içe aktarın. Ayrı bir VPN uygulamasına gerek kalmaz; tünel isterseniz yalnızca QuickMerge için açılır.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { filePicker.launch(arrayOf("*/*")) }) {
                                Icon(Icons.Default.FileOpen, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Dosyadan")
                            }
                            OutlinedButton(onClick = { pasteOpen = true }) {
                                Icon(Icons.Default.ContentPaste, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Yapıştır")
                            }
                        }
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Şirket tüneli", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    when (val t = tunnel) {
                                        TunnelState.Up -> "Bağlı"
                                        TunnelState.Connecting -> "Bağlanıyor…"
                                        TunnelState.Down -> "Bağlı değil"
                                        is TunnelState.Failed -> t.message
                                    },
                                    color = when (tunnel) {
                                        TunnelState.Up -> colors.success
                                        is TunnelState.Failed -> MaterialTheme.colorScheme.error
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                            if (tunnel == TunnelState.Connecting) CircularProgressIndicator(Modifier.size(24.dp))
                            else Switch(
                                checked = tunnel == TunnelState.Up,
                                onCheckedChange = { if (it) connect() else vm.disconnect() },
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        HorizontalDivider()
                        Spacer(Modifier.height(8.dp))
                        InfoRow("Sunucu", s.endpoint ?: "-")
                        InfoRow("Adres", s.addresses.joinToString())
                        InfoRow("Yönlendirilen ağlar", s.allowedIps.joinToString())
                        if (s.dns.isNotEmpty()) InfoRow("DNS", s.dns.joinToString())
                        stats?.let { InfoRow("Trafik", "↓ ${formatBytes(it.rxBytes)}  ↑ ${formatBytes(it.txBytes)}") }
                        Spacer(Modifier.height(8.dp))
                        ToggleRow(
                            "Sadece QuickMerge trafiği",
                            if (s.appOnlyCompatible) "Diğer uygulamalar normal internetten devam eder."
                            else "Yapılandırma kendi uygulama listesini tanımlıyor.",
                            checked = settings.vpnAppOnly && s.appOnlyCompatible,
                            enabled = s.appOnlyCompatible,
                            onChange = vm::setAppOnly,
                        )
                        ToggleRow(
                            "Açılışta otomatik bağlan",
                            "Kilidi açtığınızda tünel kendiliğinden kurulur.",
                            checked = settings.vpnAutoConnect,
                            onChange = vm::setAutoConnect,
                        )
                        TextButton(onClick = vm::removeConfig) {
                            Icon(Icons.Default.Delete, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Yapılandırmayı sil")
                        }
                    }
                    error?.let {
                        Spacer(Modifier.height(8.dp))
                        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        item { SectionTitle("ZTNA & şirket VPN uygulamaları", Icons.Default.Shield) }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                Column(Modifier.padding(vertical = 8.dp)) {
                    if (installedApps.isEmpty()) {
                        Text(
                            "Cihazda desteklenen bir ZTNA/VPN ajanı bulunamadı. Şirketiniz Zscaler, Cloudflare One, Netskope, Twingate, Prisma Access, FortiClient, Cisco Secure Client gibi bir ajan kullanıyorsa Play Store'dan yükleyin; burada otomatik görünür.",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                    installedApps.forEach { app ->
                        ListItem(
                            headlineContent = { Text(app.label) },
                            supportingContent = { Text(if (app.kind == AccessKind.ZTNA) "Zero Trust ajanı" else "VPN istemcisi") },
                            leadingContent = {
                                Pill(
                                    if (app.kind == AccessKind.ZTNA) "ZTNA" else "VPN",
                                    MaterialTheme.colorScheme.primaryContainer,
                                    MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            },
                            trailingContent = {
                                IconButton(onClick = {
                                    SecureAccessApps.launchIntent(context, app)?.let(context::startActivity)
                                }) { Icon(Icons.AutoMirrored.Filled.OpenInNew, "Aç") }
                            },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        )
                    }
                    TextButton(
                        onClick = { context.startActivity(Intent(Settings.ACTION_VPN_SETTINGS)) },
                        modifier = Modifier.padding(horizontal = 8.dp),
                    ) {
                        Icon(Icons.Default.Settings, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Android VPN ayarları")
                    }
                }
            }
        }

        item { SectionTitle("ZTNA erişim kimliği", Icons.Outlined.Lan) }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        "Bitbucket bir Zero Trust erişim proxy'si (ör. Cloudflare Access) arkasındaysa servis token başlıklarını veya cihaz sertifikanızı (mTLS) burada tanımlayın.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(12.dp))
                    ListItem(
                        headlineContent = { Text("Erişim başlıkları") },
                        supportingContent = {
                            Text(if (headers.isEmpty()) "Tanımlı değil" else headers.joinToString { it.first })
                        },
                        leadingContent = { Icon(Icons.Outlined.Key, null) },
                        trailingContent = { TextButton(onClick = { headersOpen = true }) { Text("Düzenle") } },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    )
                    ListItem(
                        headlineContent = { Text("İstemci sertifikası (mTLS)") },
                        supportingContent = { Text(settings.clientCertAlias ?: "Seçilmedi") },
                        leadingContent = { Icon(Icons.Outlined.Badge, null) },
                        trailingContent = {
                            if (settings.clientCertAlias != null) {
                                TextButton(onClick = { vm.setClientCert(null) }) { Text("Kaldır") }
                            } else {
                                TextButton(onClick = {
                                    val activity = context as? Activity ?: return@TextButton
                                    KeyChain.choosePrivateKeyAlias(activity, { alias -> alias?.let(vm::setClientCert) }, null, null, null, -1, null)
                                }) { Text("Seç") }
                            }
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    )
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }

    if (pasteOpen) PasteConfigDialog(onDismiss = { pasteOpen = false }) { vm.importConfig(it); pasteOpen = false }
    if (headersOpen) HeadersDialog(headers, onDismiss = { headersOpen = false }) { vm.saveHeaders(it); headersOpen = false }
}

@Composable
private fun SectionTitle(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
        Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(Modifier.padding(vertical = 3.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(130.dp))
        Text(value, style = MonoStyle, maxLines = 3, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ToggleRow(title: String, subtitle: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

@Composable
private fun PasteConfigDialog(onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("WireGuard yapılandırması") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text("[Interface]\nPrivateKey = …\nAddress = …\n\n[Peer]\n…", style = MonoStyle) },
                textStyle = MonoStyle,
                modifier = Modifier.fillMaxWidth().heightIn(min = 200.dp),
            )
        },
        confirmButton = { Button(onClick = { onSave(text) }, enabled = text.isNotBlank()) { Text("Kaydet") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } },
    )
}

@Composable
private fun HeadersDialog(initial: List<Pair<String, String>>, onDismiss: () -> Unit, onSave: (List<Pair<String, String>>) -> Unit) {
    var rows by remember { mutableStateOf(initial.ifEmpty { listOf("" to "") }) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ZTNA erişim başlıkları") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = {
                    rows = rows.filter { it.first.isNotBlank() } +
                        listOf("CF-Access-Client-Id" to "", "CF-Access-Client-Secret" to "")
                }) { Text("Cloudflare Access şablonu ekle") }
                rows.forEachIndexed { index, (name, value) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            OutlinedTextField(
                                value = name,
                                onValueChange = { v -> rows = rows.toMutableList().also { it[index] = v to value } },
                                label = { Text("Başlık") },
                                singleLine = true,
                            )
                            OutlinedTextField(
                                value = value,
                                onValueChange = { v -> rows = rows.toMutableList().also { it[index] = name to v } },
                                label = { Text("Değer") },
                                singleLine = true,
                            )
                        }
                        IconButton(onClick = { rows = rows.filterIndexed { i, _ -> i != index } }) {
                            Icon(Icons.Default.Delete, "Sil")
                        }
                    }
                }
                TextButton(onClick = { rows = rows + ("" to "") }) {
                    Icon(Icons.Default.Add, null)
                    Text("Başlık ekle")
                }
                Text(
                    "Değerler cihazda şifreli saklanır ve yalnızca Bitbucket isteklerine eklenir.",
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        },
        confirmButton = { Button(onClick = { onSave(rows) }) { Text("Kaydet") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } },
    )
}

private fun formatBytes(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "%.1f KB".format(bytes / 1024.0)
    else -> "%.1f MB".format(bytes / (1024.0 * 1024))
}
