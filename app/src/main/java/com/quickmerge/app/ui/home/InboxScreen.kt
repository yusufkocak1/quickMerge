package com.quickmerge.app.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.RateReview
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.quickmerge.app.data.Inbox
import com.quickmerge.app.data.PullRequest
import com.quickmerge.app.data.SessionManager
import com.quickmerge.app.ui.components.EmptyView
import com.quickmerge.app.ui.components.ErrorView
import com.quickmerge.app.ui.components.Load
import com.quickmerge.app.ui.components.LoadingView
import com.quickmerge.app.ui.components.PrCard
import com.quickmerge.app.ui.components.appContainer
import com.quickmerge.app.ui.components.dataOrNull
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class InboxViewModel(private val session: SessionManager) : ViewModel() {
    private val _state = MutableStateFlow<Load<Inbox>>(Load.Loading)
    val state: StateFlow<Load<Inbox>> = _state.asStateFlow()
    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    init { load() }

    fun load(pull: Boolean = false) {
        viewModelScope.launch {
            if (pull) _refreshing.value = true else if (_state.value !is Load.Ready) _state.value = Load.Loading
            _state.value = runCatching { session.api.inbox() }.fold({ Load.Ready(it) }, { Load.Failed(it) })
            _refreshing.value = false
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InboxScreen(
    refreshKey: Int,
    onOpenPr: (PullRequest) -> Unit,
    onOpenNetwork: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val container = appContainer()
    val vm: InboxViewModel = viewModel { InboxViewModel(container.session) }
    val state by vm.state.collectAsStateWithLifecycle()
    val refreshing by vm.refreshing.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }

    LaunchedEffect(refreshKey) { if (refreshKey > 0) vm.load(pull = true) }

    Column(modifier.fillMaxSize()) {
        val inbox = state.dataOrNull
        PrimaryTabRow(selectedTabIndex = tab) {
            listOf("İnceleme bekleyen" to inbox?.reviewing?.size, "Benim PR'larım" to inbox?.authored?.size)
                .forEachIndexed { index, (title, count) ->
                    Tab(
                        selected = tab == index,
                        onClick = { tab = index },
                        text = {
                            BadgedBox(badge = { if (count != null && count > 0) Badge { Text("$count") } }) {
                                Text(title, modifier = Modifier.padding(end = if (count != null && count > 0) 12.dp else 0.dp))
                            }
                        },
                    )
                }
        }
        when (val s = state) {
            Load.Loading -> LoadingView()
            is Load.Failed -> ErrorView(s.error, onRetry = { vm.load() }, onOpenNetwork = onOpenNetwork)
            is Load.Ready -> PullToRefreshBox(
                isRefreshing = refreshing,
                onRefresh = { vm.load(pull = true) },
                modifier = Modifier.fillMaxSize(),
            ) {
                val list = if (tab == 0) s.data.reviewing else s.data.authored
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    if (list.isEmpty()) item {
                        if (tab == 0) EmptyView(Icons.Outlined.RateReview, "Bekleyen inceleme yok", "Sizden review bekleyen açık PR bulunmuyor. 🎉")
                        else EmptyView(Icons.Outlined.Inbox, "Açık PR'ınız yok", "Yeni bir PR açmak için + butonuna dokunun.")
                    }
                    items(list, key = { "${it.repo.fullName}#${it.id}" }) { pr -> PrCard(pr, onClick = { onOpenPr(pr) }) }
                }
            }
        }
    }
}
