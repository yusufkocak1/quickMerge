package com.quickmerge.app.ui.login

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.VpnLock
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.quickmerge.app.data.Account
import com.quickmerge.app.data.ServerType
import com.quickmerge.app.data.SessionManager
import com.quickmerge.app.data.api.CloudApi
import com.quickmerge.app.ui.components.friendlyMessage
import com.quickmerge.app.ui.theme.LocalStatusColors
import kotlinx.coroutines.launch

@Composable
fun LoginScreen(session: SessionManager, onOpenNetwork: () -> Unit) {
    var type by rememberSaveable { mutableStateOf(ServerType.DATA_CENTER) }
    var url by rememberSaveable { mutableStateOf("") }
    var username by rememberSaveable { mutableStateOf("") }
    var token by rememberSaveable { mutableStateOf("") }
    var workspace by rememberSaveable { mutableStateOf("") }
    var showToken by rememberSaveable { mutableStateOf(false) }
    var busy by rememberSaveable { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    val normalizedUrl = url.trim().trimEnd('/').let {
        if (it.isNotEmpty() && !it.startsWith("http://") && !it.startsWith("https://")) "https://$it" else it
    }
    val canSubmit = token.isNotBlank() && when (type) {
        ServerType.DATA_CENTER -> normalizedUrl.isNotBlank()
        ServerType.CLOUD -> workspace.isNotBlank() && username.isNotBlank()
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(horizontal = 24.dp, vertical = 48.dp),
    ) {
        Text("QuickMerge", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.primary)
        Text(
            "Bitbucket pull request'lerinizi cebinizden yönetin.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(32.dp))

        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            ServerType.entries.forEachIndexed { index, option ->
                SegmentedButton(
                    selected = type == option,
                    onClick = { type = option; error = null },
                    shape = SegmentedButtonDefaults.itemShape(index, ServerType.entries.size),
                ) { Text(if (option == ServerType.CLOUD) "Bitbucket Cloud" else "Server / Data Center") }
            }
        }
        Spacer(Modifier.height(20.dp))

        if (type == ServerType.DATA_CENTER) {
            OutlinedTextField(
                value = url, onValueChange = { url = it },
                label = { Text("Sunucu adresi") },
                placeholder = { Text("https://bitbucket.sirket.com") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                modifier = Modifier.fillMaxWidth(),
            )
            if (normalizedUrl.startsWith("http://")) {
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Warning, null, Modifier.size(16.dp), tint = LocalStatusColors.current.warning)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "Şifresiz (http) bağlantı. Token yalnızca güvendiğiniz bir VPN üzerinden gönderilmeli.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalStatusColors.current.warning,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = username, onValueChange = { username = it },
                label = { Text("Kullanıcı adı (opsiyonel)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            OutlinedTextField(
                value = workspace, onValueChange = { workspace = it.trim() },
                label = { Text("Workspace") },
                placeholder = { Text("sirket-workspace") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = username, onValueChange = { username = it.trim() },
                label = { Text("Atlassian e-posta adresi") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = token, onValueChange = { token = it.trim() },
            label = { Text(if (type == ServerType.CLOUD) "API token" else "HTTP access token") },
            singleLine = true,
            visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                IconButton(onClick = { showToken = !showToken }) {
                    Icon(if (showToken) Icons.Default.VisibilityOff else Icons.Default.Visibility, null)
                }
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(Modifier.height(16.dp))
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
            Text(
                if (type == ServerType.CLOUD)
                    "Atlassian hesap ayarları → Güvenlik → \"API token oluştur (kapsamlı)\". Bitbucket için read/write: pullrequest, repository, account ve workspace kapsamlarını seçin."
                else
                    "Bitbucket'ta profil resminiz → Manage account → HTTP access tokens → Create token. Proje/Repo izinlerini en az \"Write\" yapın.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(14.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (error != null) {
            Spacer(Modifier.height(16.dp))
            Text(error!!, color = MaterialTheme.colorScheme.error)
        }

        Spacer(Modifier.height(24.dp))
        Button(
            enabled = canSubmit && !busy,
            onClick = {
                busy = true; error = null
                scope.launch {
                    val account = Account(
                        type = type,
                        baseUrl = if (type == ServerType.CLOUD) CloudApi.DEFAULT_URL else normalizedUrl,
                        username = username.trim(),
                        token = token,
                        workspace = workspace,
                    )
                    session.login(account).onFailure { error = it.friendlyMessage() }
                    busy = false
                }
            },
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) {
            if (busy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
            else Text("Bağlan")
        }
        Spacer(Modifier.height(12.dp))
        TextButton(onClick = onOpenNetwork, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Icon(Icons.Default.VpnLock, null)
            Spacer(Modifier.width(8.dp))
            Text("Şirket ağı: VPN / ZTNA ayarları")
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.Center, modifier = Modifier.fillMaxWidth()) {
            Text(
                "Token'ınız cihazda Android Keystore ile şifreli saklanır.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
