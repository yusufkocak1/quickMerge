package com.quickmerge.app.ui.repos

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.FolderOff
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Source
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.quickmerge.app.data.Repository
import com.quickmerge.app.data.SessionManager
import com.quickmerge.app.ui.components.EmptyView
import com.quickmerge.app.ui.components.ErrorView
import com.quickmerge.app.ui.components.Load
import com.quickmerge.app.ui.components.LoadingView
import com.quickmerge.app.ui.components.appContainer
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class ReposViewModel(private val session: SessionManager) : ViewModel() {
    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()
    private val _state = MutableStateFlow<Load<List<Repository>>>(Load.Loading)
    val state: StateFlow<Load<List<Repository>>> = _state.asStateFlow()
    private var job: Job? = null

    init { search("") }

    fun search(text: String, debounce: Boolean = false) {
        _query.value = text
        job?.cancel()
        job = viewModelScope.launch {
            if (debounce) delay(350)
            _state.value = Load.Loading
            _state.value = runCatching { session.api.repositories(text.trim()) }.fold({ Load.Ready(it) }, { Load.Failed(it) })
        }
    }
}

@Composable
fun ReposScreen(onOpenRepo: (Repository) -> Unit, onOpenNetwork: () -> Unit, modifier: Modifier = Modifier) {
    val container = appContainer()
    val vm: ReposViewModel = viewModel { ReposViewModel(container.session) }
    val query by vm.query.collectAsStateWithLifecycle()
    val state by vm.state.collectAsStateWithLifecycle()

    Column(modifier.fillMaxSize()) {
        OutlinedTextField(
            value = query,
            onValueChange = { vm.search(it, debounce = true) },
            leadingIcon = { Icon(Icons.Default.Search, null) },
            placeholder = { Text("Repo ara") },
            singleLine = true,
            shape = RoundedCornerShape(28.dp),
            modifier = Modifier.fillMaxWidth().padding(16.dp),
        )
        when (val s = state) {
            Load.Loading -> LoadingView()
            is Load.Failed -> ErrorView(s.error, onRetry = { vm.search(query) }, onOpenNetwork = onOpenNetwork)
            is Load.Ready -> LazyColumn(Modifier.fillMaxSize()) {
                if (s.data.isEmpty()) item { EmptyView(Icons.Outlined.FolderOff, "Repo bulunamadı") }
                items(s.data, key = { it.ref.fullName }) { repo ->
                    ListItem(
                        headlineContent = { Text(repo.ref.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        supportingContent = {
                            Text(
                                repo.description ?: repo.ref.fullName,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        overlineContent = { Text(repo.ref.owner) },
                        leadingContent = { Icon(Icons.Outlined.Source, null, tint = MaterialTheme.colorScheme.primary) },
                        trailingContent = { if (repo.isPrivate) Icon(Icons.Outlined.Lock, null) },
                        modifier = Modifier.clickable { onOpenRepo(repo) },
                    )
                    HorizontalDivider(Modifier.padding(start = 72.dp))
                }
            }
        }
    }
}
