package com.quickmerge.app.ui.repos

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.quickmerge.app.data.PrState
import com.quickmerge.app.data.PullRequest
import com.quickmerge.app.data.RepoRef
import com.quickmerge.app.data.SessionManager
import com.quickmerge.app.ui.components.EmptyView
import com.quickmerge.app.ui.components.ErrorView
import com.quickmerge.app.ui.components.Load
import com.quickmerge.app.ui.components.LoadingView
import com.quickmerge.app.ui.components.PrCard
import com.quickmerge.app.ui.components.appContainer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class RepoPullRequestsViewModel(private val session: SessionManager, private val repo: RepoRef) : ViewModel() {
    private val _filter = MutableStateFlow(PrState.OPEN)
    val filter: StateFlow<PrState> = _filter.asStateFlow()
    private val _state = MutableStateFlow<Load<List<PullRequest>>>(Load.Loading)
    val state: StateFlow<Load<List<PullRequest>>> = _state.asStateFlow()
    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    init { load() }

    fun setFilter(state: PrState) {
        _filter.value = state
        load()
    }

    fun load(pull: Boolean = false) {
        viewModelScope.launch {
            if (pull) _refreshing.value = true else _state.value = Load.Loading
            _state.value = runCatching { session.api.pullRequests(repo, _filter.value) }
                .fold({ Load.Ready(it) }, { Load.Failed(it) })
            _refreshing.value = false
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RepoPullRequestsScreen(
    repo: RepoRef,
    onBack: () -> Unit,
    onOpenPr: (PullRequest) -> Unit,
    onCreatePr: () -> Unit,
    onOpenNetwork: () -> Unit,
) {
    val container = appContainer()
    val vm: RepoPullRequestsViewModel = viewModel(key = repo.fullName) { RepoPullRequestsViewModel(container.session, repo) }
    val filter by vm.filter.collectAsStateWithLifecycle()
    val state by vm.state.collectAsStateWithLifecycle()
    val refreshing by vm.refreshing.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(repo.name)
                        Text(repo.owner, style = androidx.compose.material3.MaterialTheme.typography.labelMedium)
                    }
                },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri") } },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = onCreatePr, icon = { Icon(Icons.Default.Add, null) }, text = { Text("Yeni PR") })
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(PrState.OPEN to "Açık", PrState.MERGED to "Birleşmiş", PrState.DECLINED to "Reddedilmiş").forEach { (s, label) ->
                    FilterChip(selected = filter == s, onClick = { vm.setFilter(s) }, label = { Text(label) })
                }
            }
            when (val s = state) {
                Load.Loading -> LoadingView()
                is Load.Failed -> ErrorView(s.error, onRetry = { vm.load() }, onOpenNetwork = onOpenNetwork)
                is Load.Ready -> PullToRefreshBox(refreshing, onRefresh = { vm.load(true) }, modifier = Modifier.fillMaxSize()) {
                    LazyColumn(
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        if (s.data.isEmpty()) item { EmptyView(Icons.Outlined.Inbox, "Bu filtrede PR yok") }
                        items(s.data, key = { it.id }) { pr -> PrCard(pr, onClick = { onOpenPr(pr) }) }
                    }
                }
            }
        }
    }
}
