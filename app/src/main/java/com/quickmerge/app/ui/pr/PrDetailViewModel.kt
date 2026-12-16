package com.quickmerge.app.ui.pr

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.quickmerge.app.data.FileDiff
import com.quickmerge.app.data.InlineAnchor
import com.quickmerge.app.data.MergeStatus
import com.quickmerge.app.data.PullRequest
import com.quickmerge.app.data.RepoRef
import com.quickmerge.app.data.ReviewStatus
import com.quickmerge.app.data.SessionManager
import com.quickmerge.app.data.TimelineItem
import com.quickmerge.app.data.User
import com.quickmerge.app.ui.components.Load
import com.quickmerge.app.ui.components.friendlyMessage
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

class PrDetailViewModel(
    private val session: SessionManager,
    private val repo: RepoRef,
    private val id: Long,
) : ViewModel() {

    private val api get() = session.api

    private val _pr = MutableStateFlow<Load<PullRequest>>(Load.Loading)
    val pr: StateFlow<Load<PullRequest>> = _pr.asStateFlow()

    private val _timeline = MutableStateFlow<Load<List<TimelineItem>>>(Load.Loading)
    val timeline: StateFlow<Load<List<TimelineItem>>> = _timeline.asStateFlow()

    private val _diff = MutableStateFlow<Load<List<FileDiff>>?>(null)
    val diff: StateFlow<Load<List<FileDiff>>?> = _diff.asStateFlow()

    private val _mergeStatus = MutableStateFlow<MergeStatus?>(null)
    val mergeStatus: StateFlow<MergeStatus?> = _mergeStatus.asStateFlow()

    private val _me = MutableStateFlow<User?>(null)
    val me: StateFlow<User?> = _me.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    val supportsCloseSourceBranch: Boolean get() = runCatching { api.supportsCloseSourceBranch }.getOrDefault(false)

    init {
        viewModelScope.launch { _me.value = session.currentUser() }
        refresh()
    }

    fun refresh(pull: Boolean = false) {
        viewModelScope.launch {
            if (pull) _refreshing.value = true
            val prJob = async { runCatching { api.pullRequest(repo, id) } }
            val timelineJob = async { runCatching { api.timeline(repo, id) } }
            val prResult = prJob.await()
            _pr.value = prResult.fold({ Load.Ready(it) }, { Load.Failed(it) })
            _timeline.value = timelineJob.await().fold({ Load.Ready(it) }, { Load.Failed(it) })
            prResult.getOrNull()?.let { _mergeStatus.value = runCatching { api.mergeStatus(it) }.getOrNull() }
            if (pull && _diff.value != null) loadDiff(force = true)
            _refreshing.value = false
        }
    }

    fun loadDiff(force: Boolean = false) {
        if (!force && _diff.value is Load.Ready) return
        viewModelScope.launch {
            if (_diff.value !is Load.Ready) _diff.value = Load.Loading
            _diff.value = runCatching { api.diff(repo, id) }.fold({ Load.Ready(it) }, { Load.Failed(it) })
        }
    }

    private fun currentPr(): PullRequest? = (_pr.value as? Load.Ready)?.data

    private fun act(success: String, block: suspend (PullRequest) -> Unit) {
        val pr = currentPr() ?: return
        viewModelScope.launch {
            _busy.value = true
            runCatching { block(pr) }
                .onSuccess {
                    _messages.send(success)
                    refresh()
                }
                .onFailure { _messages.send(it.friendlyMessage()) }
            _busy.value = false
        }
    }

    fun review(status: ReviewStatus) = act(
        when (status) {
            ReviewStatus.APPROVED -> "PR onaylandı ✓"
            ReviewStatus.NEEDS_WORK -> "Değişiklik istendi"
            ReviewStatus.UNAPPROVED -> "İnceleme durumu geri alındı"
        }
    ) { api.setReview(it, status) }

    fun merge(message: String?, closeSource: Boolean) = act("PR birleştirildi 🎉") { api.merge(it, message, closeSource) }

    fun decline() = act("PR reddedildi") { api.decline(it) }

    fun comment(text: String, parentId: Long?, anchor: InlineAnchor?) =
        act(if (parentId != null) "Yanıt gönderildi" else "Yorum eklendi") { api.addComment(repo, id, text, parentId, anchor) }
}
