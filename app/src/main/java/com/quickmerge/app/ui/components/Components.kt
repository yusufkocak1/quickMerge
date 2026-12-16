package com.quickmerge.app.ui.components

import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMerge
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.PriorityHigh
import androidx.compose.material.icons.filled.VpnLock
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quickmerge.app.data.PrState
import com.quickmerge.app.data.ReviewStatus
import com.quickmerge.app.data.Reviewer
import com.quickmerge.app.data.User
import com.quickmerge.app.data.api.ApiException
import com.quickmerge.app.ui.theme.LocalStatusColors
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException
import kotlin.math.absoluteValue

private val avatarPalette = listOf(
    Color(0xFF2563EB), Color(0xFF7C3AED), Color(0xFFDB2777), Color(0xFFEA580C),
    Color(0xFF16A34A), Color(0xFF0891B2), Color(0xFF4F46E5), Color(0xFFCA8A04),
)

@Composable
fun Avatar(user: User, size: Dp = 36.dp, status: ReviewStatus? = null) {
    val initials = user.displayName.split(' ', '.', '_', '-').filter { it.isNotBlank() }
        .take(2).joinToString("") { it.first().uppercase() }.ifBlank { "?" }
    val color = avatarPalette[(user.id.ifBlank { user.displayName }.hashCode()).absoluteValue % avatarPalette.size]
    Box {
        Box(
            modifier = Modifier.size(size).background(color, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(initials, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = (size.value * 0.38f).sp)
        }
        if (status != null && status != ReviewStatus.UNAPPROVED) {
            val colors = LocalStatusColors.current
            val (bg, icon) = if (status == ReviewStatus.APPROVED) colors.success to Icons.Default.Check
            else colors.warning to Icons.Default.PriorityHigh
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(size * 0.45f)
                    .background(bg, CircleShape)
                    .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, tint = Color.White, modifier = Modifier.size(size * 0.28f))
            }
        }
    }
}

@Composable
fun ReviewerStack(reviewers: List<Reviewer>, max: Int = 4) {
    Row(horizontalArrangement = Arrangement.spacedBy((-8).dp)) {
        reviewers.take(max).forEach { Avatar(it.user, 28.dp, it.status) }
        if (reviewers.size > max) {
            Box(
                Modifier.size(28.dp).background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape),
                contentAlignment = Alignment.Center,
            ) { Text("+${reviewers.size - max}", style = MaterialTheme.typography.labelSmall) }
        }
    }
}

@Composable
fun Pill(text: String, container: Color, content: Color, icon: ImageVector? = null) {
    Surface(color = container, contentColor = content, shape = RoundedCornerShape(50)) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Icon(icon, null, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
            }
            Text(text, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun BranchPill(name: String) {
    Pill(
        text = name,
        container = MaterialTheme.colorScheme.secondaryContainer,
        content = MaterialTheme.colorScheme.onSecondaryContainer,
    )
}

@Composable
fun StatePill(state: PrState) {
    val c = LocalStatusColors.current
    when (state) {
        PrState.OPEN -> Pill("Açık", c.successContainer, c.success)
        PrState.MERGED -> Pill("Birleştirildi", c.merged.copy(alpha = 0.15f), c.merged, Icons.AutoMirrored.Filled.CallMerge)
        PrState.DECLINED -> Pill("Reddedildi", c.dangerContainer, c.danger, Icons.Default.Close)
        PrState.SUPERSEDED -> Pill("Geçersiz", MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun ReviewSummaryPill(reviewers: List<Reviewer>) {
    val c = LocalStatusColors.current
    val approved = reviewers.count { it.status == ReviewStatus.APPROVED }
    val needsWork = reviewers.count { it.status == ReviewStatus.NEEDS_WORK }
    when {
        needsWork > 0 -> Pill("Değişiklik istendi", c.warningContainer, c.warning, Icons.Default.PriorityHigh)
        reviewers.isNotEmpty() && approved == reviewers.size -> Pill("Onaylandı", c.successContainer, c.success, Icons.Default.Check)
        approved > 0 -> Pill("$approved/${reviewers.size} onay", c.successContainer, c.success, Icons.Default.Check)
        else -> Unit
    }
}

fun relativeTime(millis: Long): String =
    if (millis <= 0) "" else DateUtils.getRelativeTimeSpanString(
        millis, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE
    ).toString()

fun Throwable.isNetworkProblem(): Boolean =
    this is UnknownHostException || this is ConnectException || this is SocketTimeoutException ||
        this is SSLException || (this is IOException && this !is ApiException)

fun Throwable.friendlyMessage(): String = when (this) {
    is ApiException -> message ?: "Sunucu hatası"
    is UnknownHostException -> "Sunucu adresi bulunamadı. Şirket ağına (VPN/ZTNA) bağlı mısınız?"
    is ConnectException -> "Sunucuya bağlanılamadı. VPN/ZTNA bağlantınızı kontrol edin."
    is SocketTimeoutException -> "Bağlantı zaman aşımına uğradı. VPN/ZTNA bağlantınızı kontrol edin."
    is SSLException -> "Güvenli bağlantı kurulamadı (SSL). Şirket sertifikası veya istemci sertifikası gerekebilir."
    else -> message ?: javaClass.simpleName
}

@Composable
fun LoadingView(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
}

@Composable
fun ErrorView(
    error: Throwable,
    onRetry: () -> Unit,
    onOpenNetwork: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val network = error.isNetworkProblem()
    Column(
        modifier = modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            if (network) Icons.Default.CloudOff else Icons.Default.ErrorOutline,
            contentDescription = null,
            modifier = Modifier.size(56.dp),
            tint = MaterialTheme.colorScheme.error,
        )
        Spacer(Modifier.height(16.dp))
        Text(error.friendlyMessage(), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (network && onOpenNetwork != null) {
                FilledTonalButton(onClick = onOpenNetwork) {
                    Icon(Icons.Default.VpnLock, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("VPN / ZTNA")
                }
            }
            Button(onClick = onRetry) { Text("Tekrar dene") }
        }
    }
}

@Composable
fun EmptyView(icon: ImageVector, title: String, subtitle: String? = null, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth().padding(vertical = 64.dp, horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(88.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
        }
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        if (subtitle != null) {
            Spacer(Modifier.height(6.dp))
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}
