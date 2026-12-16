package com.quickmerge.app.ui.lock

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.quickmerge.app.security.LockAvailability

@Composable
fun LockScreen(availability: LockAvailability, error: String?, onUnlock: () -> Unit) {
    val context = LocalContext.current
    LaunchedEffect(availability) { if (availability == LockAvailability.READY) onUnlock() }
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(scheme.primaryContainer, scheme.surface)))
    ) {
        Column(
            Modifier.fillMaxSize().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                Modifier.size(96.dp).background(scheme.primary, RoundedCornerShape(28.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Default.Lock, null, Modifier.size(44.dp), tint = scheme.onPrimary)
            }
            Spacer(Modifier.height(24.dp))
            Text("QuickMerge kilitli", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(8.dp))
            Text(
                when (availability) {
                    LockAvailability.READY -> "Devam etmek için kimliğinizi doğrulayın."
                    LockAvailability.NOT_ENROLLED ->
                        "Bu uygulama şirket kodlarına erişir. Kullanmak için telefonunuzda PIN, desen, şifre veya parmak izi tanımlayın."
                    LockAvailability.UNAVAILABLE -> "Bu cihazda güvenli kilit doğrulaması kullanılamıyor."
                },
                textAlign = TextAlign.Center,
                color = scheme.onSurfaceVariant,
            )
            if (error != null) {
                Spacer(Modifier.height(12.dp))
                Text(error, color = scheme.error, textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(32.dp))
            if (availability == LockAvailability.READY) {
                Button(onClick = onUnlock, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                    Icon(Icons.Default.Fingerprint, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Kilidi aç")
                }
            } else {
                OutlinedButton(
                    onClick = { context.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS)) },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) {
                    Icon(Icons.Default.Settings, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Ekran kilidi ayarla")
                }
                Spacer(Modifier.height(12.dp))
                Button(onClick = onUnlock, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Tekrar kontrol et") }
            }
        }
    }
}
