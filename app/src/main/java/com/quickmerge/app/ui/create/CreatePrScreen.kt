package com.quickmerge.app.ui.create

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.outlined.Source
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.quickmerge.app.data.Branch
import com.quickmerge.app.data.PrDraft
import com.quickmerge.app.data.PullRequest
import com.quickmerge.app.data.RepoRef
import com.quickmerge.app.data.Repository
import com.quickmerge.app.data.SessionManager
import com.quickmerge.app.data.User
import com.quickmerge.app.ui.components.Avatar
import com.quickmerge.app.ui.components.PickerSheet
import com.quickmerge.app.ui.components.appContainer
import com.quickmerge.app.ui.components.friendlyMessage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CreatePrState(
    val repo: RepoRef? = null,
    val source: String? = null,
    val target: String? = null,
    val title: String = "",
    val titleEdited: Boolean = false,
    val description: String = "",
    val reviewers: List<User> = emptyList(),
    val closeSource: Boolean = true,
    val submitting: Boolean = false,
    val error: String? = null,
    val created: PullRequest? = null,
)

class CreatePrViewModel(private val session: SessionManager, initialRepo: RepoRef?) : ViewModel() {
    private val _state = MutableStateFlow(CreatePrState())
    val state: StateFlow<CreatePrState> = _state.asStateFlow()

    val supportsCloseSource: Boolean get() = session.api.supportsCloseSourceBranch

    init { initialRepo?.let(::selectRepo) }

    fun selectRepo(repo: RepoRef) {
        _state.update { CreatePrState(repo = repo, closeSource = it.closeSource) }
        viewModelScope.launch {
            val info = runCatching { session.api.repository(repo) }.getOrNull()
            val default = info?.defaultBranch
                ?: runCatching { session.api.branches(repo, "").firstOrNull { it.isDefault }?.name }.getOrNull()
            _state.update { if (it.repo == repo && it.target == null) it.copy(target = default) else it }
        }
    }

    fun selectSource(branch: String) = _state.update {
        it.copy(source = branch, title = if (it.titleEdited) it.title else titleFromBranch(branch))
    }

    fun selectTarget(branch: String) = _state.update { it.copy(target = branch) }
    fun swapBranches() = _state.update { it.copy(source = it.target, target = it.source) }
    fun setTitle(text: String) = _state.update { it.copy(title = text, titleEdited = true) }
    fun setDescription(text: String) = _state.update { it.copy(description = text) }
    fun addReviewer(user: User) = _state.update { s -> if (s.reviewers.any { it.id == user.id }) s else s.copy(reviewers = s.reviewers + user) }
    fun removeReviewer(user: User) = _state.update { s -> s.copy(reviewers = s.reviewers.filter { it.id != user.id }) }
    fun setCloseSource(value: Boolean) = _state.update { it.copy(closeSource = value) }

    suspend fun searchRepos(query: String): List<Repository> = session.api.repositories(query)
    suspend fun searchBranches(query: String): List<Branch> = _state.value.repo?.let { session.api.branches(it, query) }.orEmpty()
    suspend fun searchUsers(query: String): List<User> = _state.value.repo?.let { session.api.searchUsers(it, query) }.orEmpty()

    fun submit() {
        val s = _state.value
        val repo = s.repo ?: return
        val source = s.source ?: return
        val target = s.target ?: return
        if (source == target) {
            _state.update { it.copy(error = "Kaynak ve hedef branch aynı olamaz.") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(submitting = true, error = null) }
            runCatching {
                session.api.createPullRequest(
                    PrDraft(repo, source, target, s.title.trim(), s.description.trim(), s.reviewers, s.closeSource && supportsCloseSource)
                )
            }.onSuccess { pr -> _state.update { it.copy(submitting = false, created = pr) } }
                .onFailure { e -> _state.update { it.copy(submitting = false, error = e.friendlyMessage()) } }
        }
    }

    private fun titleFromBranch(branch: String): String {
        val name = branch.substringAfterLast('/')
        val ticket = Regex("^([A-Za-z][A-Za-z0-9]+-\\d+)[-_]?(.*)$").find(name)
        return if (ticket != null) {
            val rest = ticket.groupValues[2].replace('-', ' ').replace('_', ' ').trim()
            "${ticket.groupValues[1].uppercase()} ${rest.replaceFirstChar { it.uppercase() }}".trim()
        } else {
            name.replace('-', ' ').replace('_', ' ').replaceFirstChar { it.uppercase() }
        }
    }
}

private enum class Picker { REPO, SOURCE, TARGET, REVIEWER }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CreatePrScreen(initialRepo: RepoRef?, onBack: () -> Unit, onCreated: (PullRequest) -> Unit) {
    val container = appContainer()
    val vm: CreatePrViewModel = viewModel { CreatePrViewModel(container.session, initialRepo) }
    val state by vm.state.collectAsStateWithLifecycle()
    var picker by remember { mutableStateOf<Picker?>(null) }

    LaunchedEffect(state.created) { state.created?.let(onCreated) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Yeni pull request") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri") } },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SelectorCard(
                label = "Repository",
                value = state.repo?.fullName,
                placeholder = "Repo seçin",
                icon = { Icon(Icons.Outlined.Source, null) },
                onClick = { picker = Picker.REPO },
            )
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        BranchRow("Kaynak", state.source, enabled = state.repo != null) { picker = Picker.SOURCE }
                        BranchRow("Hedef", state.target, enabled = state.repo != null) { picker = Picker.TARGET }
                    }
                    IconButton(onClick = vm::swapBranches, enabled = state.source != null || state.target != null) {
                        Icon(Icons.Default.SwapVert, "Yer değiştir")
                    }
                }
            }
            OutlinedTextField(
                value = state.title,
                onValueChange = vm::setTitle,
                label = { Text("Başlık") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = state.description,
                onValueChange = vm::setDescription,
                label = { Text("Açıklama") },
                placeholder = { Text("Ne değişti? Nasıl test edildi?") },
                modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp),
            )
            Text("İnceleyenler", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                state.reviewers.forEach { user ->
                    InputChip(
                        selected = false,
                        onClick = { vm.removeReviewer(user) },
                        label = { Text(user.displayName) },
                        avatar = { Avatar(user, 22.dp) },
                        trailingIcon = { Icon(Icons.Default.Close, null, Modifier.size(16.dp)) },
                    )
                }
                OutlinedButton(onClick = { picker = Picker.REVIEWER }, enabled = state.repo != null) {
                    Icon(Icons.Default.PersonAdd, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Ekle")
                }
            }
            if (state.repo != null && vm.supportsCloseSource) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = state.closeSource, onCheckedChange = vm::setCloseSource)
                    Text("Merge sonrası kaynak branch'i sil")
                }
            }
            state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Button(
                onClick = vm::submit,
                enabled = !state.submitting && state.repo != null && state.source != null && state.target != null && state.title.isNotBlank(),
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) {
                if (state.submitting) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                else Text("Pull request oluştur")
            }
        }
    }

    when (picker) {
        Picker.REPO -> PickerSheet(
            title = "Repo seç",
            search = vm::searchRepos,
            onDismiss = { picker = null },
            onPick = { vm.selectRepo(it.ref); picker = null },
        ) { repo ->
            ListItem(
                headlineContent = { Text(repo.ref.name) },
                supportingContent = { Text(repo.ref.fullName) },
                leadingContent = { Icon(Icons.Outlined.Source, null) },
            )
        }
        Picker.SOURCE, Picker.TARGET -> PickerSheet(
            title = if (picker == Picker.SOURCE) "Kaynak branch" else "Hedef branch",
            search = vm::searchBranches,
            onDismiss = { picker = null },
            onPick = {
                if (picker == Picker.SOURCE) vm.selectSource(it.name) else vm.selectTarget(it.name)
                picker = null
            },
        ) { branch ->
            ListItem(
                headlineContent = { Text(branch.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                supportingContent = if (branch.isDefault) ({ Text("Varsayılan branch") }) else null,
                leadingContent = { Icon(Icons.Default.AccountTree, null) },
            )
        }
        Picker.REVIEWER -> PickerSheet(
            title = "İnceleyen ekle",
            search = vm::searchUsers,
            onDismiss = { picker = null },
            onPick = { vm.addReviewer(it); picker = null },
        ) { user ->
            ListItem(
                headlineContent = { Text(user.displayName) },
                supportingContent = { Text(user.name) },
                leadingContent = { Avatar(user) },
            )
        }
        null -> Unit
    }
}

@Composable
private fun SelectorCard(label: String, value: String?, placeholder: String, icon: @Composable () -> Unit, onClick: () -> Unit) {
    Card(onClick = onClick, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        ListItem(
            overlineContent = { Text(label) },
            headlineContent = {
                Text(
                    value ?: placeholder,
                    color = if (value == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                )
            },
            leadingContent = icon,
            colors = androidx.compose.material3.ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
        )
    }
}

@Composable
private fun BranchRow(label: String, value: String?, enabled: Boolean, onClick: () -> Unit) {
    ListItem(
        overlineContent = { Text(label) },
        headlineContent = {
            Text(
                value ?: "Branch seçin",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = if (value == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            )
        },
        leadingContent = { Icon(Icons.Default.AccountTree, null) },
        colors = androidx.compose.material3.ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
        modifier = Modifier.clickable(enabled = enabled, onClick = onClick),
    )
}
