package com.quickmerge.app.ui.pr

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.CallMerge
import androidx.compose.material.icons.automirrored.outlined.Comment
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.quickmerge.app.data.Comment
import com.quickmerge.app.data.DiffLineType
import com.quickmerge.app.data.InlineAnchor
import com.quickmerge.app.data.LineSide
import com.quickmerge.app.data.MergeStatus
import com.quickmerge.app.data.PrAction
import com.quickmerge.app.data.PrState
import com.quickmerge.app.data.PullRequest
import com.quickmerge.app.data.RepoRef
import com.quickmerge.app.data.ReviewStatus
import com.quickmerge.app.data.TimelineItem
import com.quickmerge.app.data.User
import com.quickmerge.app.ui.components.Avatar
import com.quickmerge.app.ui.components.BranchPill
import com.quickmerge.app.ui.components.EmptyView
import com.quickmerge.app.ui.components.ErrorView
import com.quickmerge.app.ui.components.Load
import com.quickmerge.app.ui.components.LoadingView
import com.quickmerge.app.ui.components.ReviewSummaryPill
import com.quickmerge.app.ui.components.StatePill
import com.quickmerge.app.ui.components.appContainer
import com.quickmerge.app.ui.components.dataOrNull
import com.quickmerge.app.ui.components.relativeTime
import com.quickmerge.app.ui.theme.LocalStatusColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrDetailScreen(repo: RepoRef, id: Long, onBack: () -> Unit, onOpenNetwork: () -> Unit) {
    val container = appContainer()
    val vm: PrDetailViewModel = viewModel(key = "${repo.fullName}#$id") { PrDetailViewModel(container.session, repo, id) }
    val prState by vm.pr.collectAsStateWithLifecycle()
    val timeline by vm.timeline.collectAsStateWithLifecycle()
    val diff by vm.diff.collectAsStateWithLifecycle()
    val mergeStatus by vm.mergeStatus.collectAsStateWithLifecycle()
    val me by vm.me.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val refreshing by vm.refreshing.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current

    var tab by rememberSaveable { mutableIntStateOf(0) }
    var menuOpen by remember { mutableStateOf(false) }
    var commentTarget by remember { mutableStateOf<CommentTarget?>(null) }
    var showMerge by remember { mutableStateOf(false) }
    var showDecline by remember { mutableStateOf(false) }
    var expandedFiles by rememberSaveable { mutableStateOf(setOf<String>()) }
    var autoExpanded by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }
    LaunchedEffect(tab) { if (tab == 1) vm.loadDiff() }
    LaunchedEffect(diff) {
        val files = diff?.dataOrNull ?: return@LaunchedEffect
        if (!autoExpanded) {
            autoExpanded = true
            val total = files.sumOf { f -> f.hunks.sumOf { it.lines.size } }
            expandedFiles = if (total < 1500) files.map { it.path }.toSet() else files.take(1).map { it.path }.toSet()
        }
    }

    val pr = prState.dataOrNull
    val comments = timeline.dataOrNull.orEmpty().filterIsInstance<TimelineItem.CommentItem>().map { it.comment }
    val inlineIndex = remember(comments) { inlineCommentIndex(comments) }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("#$id", style = MaterialTheme.typography.titleMedium)
                        Text(repo.fullName, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri") } },
                actions = {
                    IconButton(onClick = { commentTarget = CommentTarget("Yorum ekle") }, enabled = pr != null) {
                        Icon(Icons.AutoMirrored.Outlined.Comment, "Yorum")
                    }
                    IconButton(onClick = { menuOpen = true }) { Icon(Icons.Default.MoreVert, "Diğer") }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        pr?.webUrl?.let { url ->
                            DropdownMenuItem(
                                text = { Text("Tarayıcıda aç") },
                                leadingIcon = { Icon(Icons.AutoMirrored.Outlined.OpenInNew, null) },
                                onClick = { menuOpen = false; context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) },
                            )
                        }
                        if (pr?.state == PrState.OPEN) {
                            DropdownMenuItem(
                                text = { Text("Birleştir (merge)") },
                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.CallMerge, null) },
                                onClick = { menuOpen = false; showMerge = true },
                            )
                            DropdownMenuItem(
                                text = { Text("Reddet (decline)") },
                                leadingIcon = { Icon(Icons.Default.Close, null) },
                                onClick = { menuOpen = false; showDecline = true },
                            )
                        }
                    }
                },
            )
        },
        bottomBar = {
            if (pr != null && pr.state == PrState.OPEN) {
                ReviewBar(pr, me, busy, onReview = vm::review, onMerge = { showMerge = true })
            }
        },
    ) { padding ->
        when (val s = prState) {
            Load.Loading -> LoadingView(Modifier.padding(padding))
            is Load.Failed -> ErrorView(s.error, onRetry = { vm.refresh() }, onOpenNetwork = onOpenNetwork, modifier = Modifier.padding(padding))
            is Load.Ready -> Column(Modifier.padding(padding).fillMaxSize()) {
                PrimaryTabRow(selectedTabIndex = tab) {
                    Tab(tab == 0, onClick = { tab = 0 }, text = { Text("Genel") })
                    Tab(tab == 1, onClick = { tab = 1 }, text = {
                        Text(diff?.dataOrNull?.let { "Dosyalar (${it.size})" } ?: "Dosyalar")
                    })
                    Tab(tab == 2, onClick = { tab = 2 }, text = { Text("Aktivite (${comments.size})") })
                }
                PullToRefreshBox(refreshing, onRefresh = { vm.refresh(pull = true) }, modifier = Modifier.fillMaxSize()) {
                    when (tab) {
                        0 -> OverviewTab(s.data, mergeStatus)
                        1 -> when (val d = diff) {
                            null, Load.Loading -> LoadingView()
                            is Load.Failed -> ErrorView(d.error, onRetry = { vm.loadDiff(force = true) }, onOpenNetwork = onOpenNetwork)
                            is Load.Ready -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                                if (d.data.isEmpty()) item { EmptyView(Icons.Outlined.ChatBubbleOutline, "Değişiklik yok") }
                                diffItems(
                                    files = d.data,
                                    expanded = expandedFiles,
                                    inlineComments = inlineIndex,
                                    onToggle = { path ->
                                        expandedFiles = if (path in expandedFiles) expandedFiles - path else expandedFiles + path
                                    },
                                    onLineClick = { file, line ->
                                        val side = if (line.type == DiffLineType.REMOVED) LineSide.OLD else LineSide.NEW
                                        val number = (if (side == LineSide.OLD) line.oldLine else line.newLine) ?: return@diffItems
                                        commentTarget = CommentTarget(
                                            title = "${file.path.substringAfterLast('/')}:$number satırına yorum",
                                            anchor = InlineAnchor(file.path, number, side, line.type),
                                            quote = line.text,
                                        )
                                    },
                                    onReply = { c -> commentTarget = replyTarget(c) },
                                )
                            }
                        }
                        else -> ActivityTab(timeline, onReply = { c -> commentTarget = replyTarget(c) }, onRetry = { vm.refresh() })
                    }
                }
            }
        }
    }

    commentTarget?.let { target ->
        CommentSheet(target, onDismiss = { commentTarget = null }) { text ->
            vm.comment(text, target.parentId, target.anchor)
            commentTarget = null
        }
    }

    if (showMerge && pr != null) {
        MergeDialog(pr, mergeStatus, vm.supportsCloseSourceBranch, onDismiss = { showMerge = false }) { message, close ->
            showMerge = false
            vm.merge(message, close)
        }
    }

    if (showDecline) {
        AlertDialog(
            onDismissRequest = { showDecline = false },
            title = { Text("PR reddedilsin mi?") },
            text = { Text("Bu pull request kapatılacak. Daha sonra yeniden açılabilir.") },
            confirmButton = {
                TextButton(onClick = { showDecline = false; vm.decline() }) {
                    Text("Reddet", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { showDecline = false }) { Text("Vazgeç") } },
        )
    }
}

private fun replyTarget(c: Comment) = CommentTarget(
    title = "${c.author.displayName} kullanıcısına yanıt",
    parentId = c.id,
    quote = c.text.take(200),
)

@Composable
private fun ReviewBar(
    pr: PullRequest,
    me: User?,
    busy: Boolean,
    onReview: (ReviewStatus) -> Unit,
    onMerge: () -> Unit,
) {
    val colors = LocalStatusColors.current
    val myStatus = pr.reviewers.firstOrNull { it.user.id == me?.id }?.status ?: ReviewStatus.UNAPPROVED
    val isAuthor = me != null && pr.author.id == me.id
    BottomAppBar(contentPadding = PaddingValues(horizontal = 12.dp)) {
        if (busy) {
            CircularProgressIndicator(Modifier.size(24.dp))
            Spacer(Modifier.width(12.dp))
            Text("İşleniyor…")
            return@BottomAppBar
        }
        if (isAuthor) {
            Text(
                "Bu PR sizin. İncelemeleri bekleyin veya birleştirin.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f),
            )
            Button(onClick = onMerge) {
                Icon(Icons.AutoMirrored.Filled.CallMerge, null)
                Spacer(Modifier.width(6.dp))
                Text("Birleştir")
            }
            return@BottomAppBar
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (myStatus == ReviewStatus.APPROVED) {
                OutlinedButton(onClick = { onReview(ReviewStatus.UNAPPROVED) }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.AutoMirrored.Filled.Undo, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Onayı geri al", maxLines = 1)
                }
            } else {
                Button(
                    onClick = { onReview(ReviewStatus.APPROVED) },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.success, contentColor = colors.onSuccess),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Default.Check, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Onayla")
                }
            }
            if (myStatus == ReviewStatus.NEEDS_WORK) {
                OutlinedButton(onClick = { onReview(ReviewStatus.UNAPPROVED) }, modifier = Modifier.weight(1f)) {
                    Text("İsteği geri al", maxLines = 1)
                }
            } else {
                FilledTonalButton(
                    onClick = { onReview(ReviewStatus.NEEDS_WORK) },
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Değişiklik iste", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            IconButton(onClick = onMerge) { Icon(Icons.AutoMirrored.Filled.CallMerge, "Birleştir") }
        }
    }
}

@Composable
private fun OverviewTab(pr: PullRequest, mergeStatus: MergeStatus?) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatePill(pr.state)
                    ReviewSummaryPill(pr.reviewers)
                }
                Spacer(Modifier.height(10.dp))
                SelectionContainer { Text(pr.title, style = MaterialTheme.typography.headlineSmall) }
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Column(Modifier.weight(1f, fill = false)) { BranchPill(pr.sourceBranch) }
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, null, Modifier.size(16.dp))
                    Column(Modifier.weight(1f, fill = false)) { BranchPill(pr.targetBranch) }
                }
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Avatar(pr.author, 32.dp)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(pr.author.displayName, style = MaterialTheme.typography.labelLarge)
                        Text(
                            "açtı · ${relativeTime(pr.createdAt)} · güncellendi ${relativeTime(pr.updatedAt)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        if (mergeStatus != null && pr.state == PrState.OPEN) item { MergeStatusCard(mergeStatus) }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                Column(Modifier.padding(16.dp).fillMaxWidth()) {
                    Text("Açıklama", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(8.dp))
                    SelectionContainer {
                        Text(
                            pr.description.ifBlank { "Açıklama eklenmemiş." },
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (pr.description.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
        item {
            Text("İnceleyenler", style = MaterialTheme.typography.titleSmall)
        }
        if (pr.reviewers.isEmpty()) item {
            Text("İnceleyen atanmamış.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        items(pr.reviewers, key = { it.user.id }) { r ->
            val colors = LocalStatusColors.current
            Row(verticalAlignment = Alignment.CenterVertically) {
                Avatar(r.user, 36.dp, r.status)
                Spacer(Modifier.width(12.dp))
                Text(r.user.displayName, modifier = Modifier.weight(1f))
                when (r.status) {
                    ReviewStatus.APPROVED -> Text("Onayladı", color = colors.success, style = MaterialTheme.typography.labelLarge)
                    ReviewStatus.NEEDS_WORK -> Text("Değişiklik istedi", color = colors.warning, style = MaterialTheme.typography.labelLarge)
                    ReviewStatus.UNAPPROVED -> Text("Bekleniyor", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun MergeStatusCard(status: MergeStatus) {
    val colors = LocalStatusColors.current
    val ok = status.canMerge && !status.conflicted
    Card(colors = CardDefaults.cardColors(containerColor = if (ok) colors.successContainer else colors.warningContainer)) {
        Row(Modifier.padding(16.dp).fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Icon(
                if (ok) Icons.AutoMirrored.Filled.CallMerge else Icons.Outlined.Warning,
                null,
                tint = if (ok) colors.success else colors.warning,
            )
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    when {
                        status.conflicted -> "Çakışma var — birleştirilemez"
                        ok -> "Birleştirmeye hazır"
                        else -> "Birleştirme koşulları sağlanmadı"
                    },
                    style = MaterialTheme.typography.titleSmall,
                )
                status.vetoes.forEach {
                    Spacer(Modifier.height(4.dp))
                    Text("• $it", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun ActivityTab(timeline: Load<List<TimelineItem>>, onReply: (Comment) -> Unit, onRetry: () -> Unit) {
    when (timeline) {
        Load.Loading -> LoadingView()
        is Load.Failed -> ErrorView(timeline.error, onRetry = onRetry)
        is Load.Ready -> LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (timeline.data.isEmpty()) item {
                EmptyView(Icons.Outlined.ChatBubbleOutline, "Henüz aktivite yok", "Sağ üstteki yorum simgesiyle ilk yorumu yazın.")
            }
            items(timeline.data.reversed()) { item ->
                when (item) {
                    is TimelineItem.CommentItem -> CommentCard(item.comment, showAnchor = true, onReply = onReply)
                    is TimelineItem.EventItem -> EventRow(item)
                }
            }
        }
    }
}

@Composable
private fun EventRow(item: TimelineItem.EventItem) {
    val colors = LocalStatusColors.current
    val (text, color) = when (item.action) {
        PrAction.APPROVED -> "onayladı" to colors.success
        PrAction.UNAPPROVED -> "onayını geri aldı" to MaterialTheme.colorScheme.onSurfaceVariant
        PrAction.NEEDS_WORK -> "değişiklik istedi" to colors.warning
        PrAction.OPENED -> "PR'ı açtı" to MaterialTheme.colorScheme.primary
        PrAction.MERGED -> "birleştirdi" to colors.merged
        PrAction.DECLINED -> "reddetti" to colors.danger
        PrAction.UPDATED -> "yeni commit ekledi" to MaterialTheme.colorScheme.onSurfaceVariant
        PrAction.REOPENED -> "yeniden açtı" to MaterialTheme.colorScheme.primary
    }
    Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Avatar(item.user, 22.dp)
        Spacer(Modifier.width(8.dp))
        Text(item.user.displayName, style = MaterialTheme.typography.labelLarge)
        Text(" $text", style = MaterialTheme.typography.labelLarge, color = color, modifier = Modifier.weight(1f))
        Text(relativeTime(item.createdAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun MergeDialog(
    pr: PullRequest,
    status: MergeStatus?,
    supportsClose: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String?, Boolean) -> Unit,
) {
    var message by rememberSaveable { mutableStateOf("") }
    var closeSource by rememberSaveable { mutableStateOf(true) }
    val blocked = status != null && (!status.canMerge || status.conflicted)
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.AutoMirrored.Filled.CallMerge, null) },
        title = { Text("PR birleştirilsin mi?") },
        text = {
            Column {
                Text("${pr.sourceBranch} → ${pr.targetBranch}", style = MaterialTheme.typography.bodyMedium)
                if (blocked) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        status?.vetoes?.joinToString("\n") { "• $it" }?.ifBlank { null } ?: "Birleştirme koşulları sağlanmadı.",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = message,
                    onValueChange = { message = it },
                    label = { Text("Merge mesajı (opsiyonel)") },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (supportsClose) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = closeSource, onCheckedChange = { closeSource = it })
                        Text("Kaynak branch'i sil")
                    }
                }
            }
        },
        confirmButton = {
            Button(enabled = !blocked, onClick = { onConfirm(message.ifBlank { null }, closeSource && supportsClose) }) {
                Text("Birleştir")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } },
    )
}
