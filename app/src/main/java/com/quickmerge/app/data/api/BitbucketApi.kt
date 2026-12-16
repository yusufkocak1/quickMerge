package com.quickmerge.app.data.api

import com.quickmerge.app.data.Branch
import com.quickmerge.app.data.FileDiff
import com.quickmerge.app.data.InlineAnchor
import com.quickmerge.app.data.Inbox
import com.quickmerge.app.data.MergeStatus
import com.quickmerge.app.data.PrDraft
import com.quickmerge.app.data.PrState
import com.quickmerge.app.data.PullRequest
import com.quickmerge.app.data.RepoRef
import com.quickmerge.app.data.Repository
import com.quickmerge.app.data.ReviewStatus
import com.quickmerge.app.data.TimelineItem
import com.quickmerge.app.data.User

interface BitbucketApi {
    val supportsCloseSourceBranch: Boolean

    suspend fun currentUser(): User
    suspend fun inbox(): Inbox
    suspend fun repositories(query: String): List<Repository>
    suspend fun repository(repo: RepoRef): Repository
    suspend fun pullRequests(repo: RepoRef, state: PrState): List<PullRequest>
    suspend fun pullRequest(repo: RepoRef, id: Long): PullRequest
    suspend fun timeline(repo: RepoRef, id: Long): List<TimelineItem>
    suspend fun diff(repo: RepoRef, id: Long): List<FileDiff>
    suspend fun mergeStatus(pr: PullRequest): MergeStatus?
    suspend fun setReview(pr: PullRequest, status: ReviewStatus)
    suspend fun merge(pr: PullRequest, message: String?, closeSourceBranch: Boolean)
    suspend fun decline(pr: PullRequest)
    suspend fun addComment(repo: RepoRef, id: Long, text: String, parentId: Long?, anchor: InlineAnchor?)
    suspend fun branches(repo: RepoRef, query: String): List<Branch>
    suspend fun searchUsers(repo: RepoRef, query: String): List<User>
    suspend fun createPullRequest(draft: PrDraft): PullRequest
}
