package com.quickmerge.app.data.api

import com.quickmerge.app.data.Account
import com.quickmerge.app.data.Branch
import com.quickmerge.app.data.Comment
import com.quickmerge.app.data.DiffLineType
import com.quickmerge.app.data.FileDiff
import com.quickmerge.app.data.Inbox
import com.quickmerge.app.data.InlineAnchor
import com.quickmerge.app.data.LineSide
import com.quickmerge.app.data.MergeStatus
import com.quickmerge.app.data.PrAction
import com.quickmerge.app.data.PrDraft
import com.quickmerge.app.data.PrState
import com.quickmerge.app.data.PullRequest
import com.quickmerge.app.data.RepoRef
import com.quickmerge.app.data.Repository
import com.quickmerge.app.data.ReviewStatus
import com.quickmerge.app.data.Reviewer
import com.quickmerge.app.data.TimelineItem
import com.quickmerge.app.data.User
import com.quickmerge.app.data.diff.UnifiedDiffParser
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.time.OffsetDateTime

class CloudApi(account: Account, options: ConnectionOptions) : BitbucketApi {

    private val http = HttpClient(account.baseUrl.ifBlank { DEFAULT_URL }, account.username, account.token, options)
    private val workspace = account.workspace
    private val userMutex = Mutex()
    private var me: User? = null
    private var members: List<User>? = null

    override val supportsCloseSourceBranch: Boolean = true

    private fun repoPath(repo: RepoRef) = "repositories/${repo.owner}/${repo.slug}"

    override suspend fun currentUser(): User = userMutex.withLock {
        me ?: user(http.get(http.url("user")).obj!!).also { me = it }
    }

    override suspend fun inbox(): Inbox = coroutineScope {
        val user = currentUser()
        val repos = http.get(
            http.url("repositories/$workspace", mapOf("sort" to "-updated_on", "pagelen" to 50, "role" to "member"))
        ).obj.a("values").mapNotNull { it.obj?.let(::repository) }
        val gate = Semaphore(6)
        val query = """state="OPEN" AND (reviewers.uuid="${user.id}" OR author.uuid="${user.id}")"""
        val all = repos.map { repo ->
            async {
                gate.withPermit {
                    runCatching {
                        http.get(
                            http.url(
                                "${repoPath(repo.ref)}/pullrequests",
                                mapOf("q" to query, "pagelen" to 50, "fields" to PR_FIELDS)
                            )
                        ).obj.a("values").mapNotNull { it.obj?.let(::pullRequest) }
                    }.getOrDefault(emptyList())
                }
            }
        }.awaitAll().flatten().sortedByDescending { it.updatedAt }
        Inbox(
            reviewing = all.filter { pr -> pr.reviewers.any { it.user.id == user.id } },
            authored = all.filter { it.author.id == user.id },
        )
    }

    override suspend fun repositories(query: String): List<Repository> {
        val params = mutableMapOf<String, Any?>("sort" to "-updated_on", "pagelen" to 100)
        if (query.isNotBlank()) params["q"] = """name ~ "${query.replace("\"", "")}""""
        return http.get(http.url("repositories/$workspace", params)).obj.a("values").mapNotNull { it.obj?.let(::repository) }
    }

    override suspend fun repository(repo: RepoRef): Repository = repository(http.get(http.url(repoPath(repo))).obj!!)

    override suspend fun pullRequests(repo: RepoRef, state: PrState): List<PullRequest> =
        http.get(
            http.url("${repoPath(repo)}/pullrequests", mapOf("state" to state.name, "pagelen" to 50, "fields" to PR_FIELDS))
        ).obj.a("values").mapNotNull { it.obj?.let(::pullRequest) }

    override suspend fun pullRequest(repo: RepoRef, id: Long): PullRequest =
        pullRequest(http.get(http.url("${repoPath(repo)}/pullrequests/$id")).obj!!)

    override suspend fun timeline(repo: RepoRef, id: Long): List<TimelineItem> = coroutineScope {
        val commentsJob = async {
            http.get(http.url("${repoPath(repo)}/pullrequests/$id/comments", mapOf("pagelen" to 100)))
                .obj.a("values").mapNotNull { it.obj }.filter { it.bool("deleted") != true }
        }
        val activityJob = async {
            runCatching {
                http.get(http.url("${repoPath(repo)}/pullrequests/$id/activity", mapOf("pagelen" to 50)))
                    .obj.a("values").mapNotNull { it.obj }
            }.getOrDefault(emptyList())
        }
        val raw = commentsJob.await()
        val byParent = raw.groupBy { it.o("parent").long("id") }
        fun build(o: JsonObject): Comment = comment(o).copy(
            replies = byParent[o.long("id")].orEmpty().map(::build).sortedBy { it.createdAt }
        )
        val comments = byParent[null].orEmpty().map { TimelineItem.CommentItem(build(it)) }
        val events = activityJob.await().mapNotNull { a ->
            a.o("approval")?.let { ap ->
                ap.o("user")?.let { TimelineItem.EventItem(user(it), PrAction.APPROVED, time(ap.str("date"))) }
            } ?: a.o("changes_requested")?.let { cr ->
                cr.o("user")?.let { TimelineItem.EventItem(user(it), PrAction.NEEDS_WORK, time(cr.str("date"))) }
            }
        }
        (comments + events).sortedBy { it.createdAt }
    }

    override suspend fun diff(repo: RepoRef, id: Long): List<FileDiff> =
        UnifiedDiffParser.parse(http.getText(http.url("${repoPath(repo)}/pullrequests/$id/diff")))

    override suspend fun mergeStatus(pr: PullRequest): MergeStatus? = null

    override suspend fun setReview(pr: PullRequest, status: ReviewStatus) {
        val path = "${repoPath(pr.repo)}/pullrequests/${pr.id}"
        when (status) {
            ReviewStatus.APPROVED -> http.send("POST", http.url("$path/approve"))
            ReviewStatus.NEEDS_WORK -> http.send("POST", http.url("$path/request-changes"))
            ReviewStatus.UNAPPROVED -> {
                runCatching { http.send("DELETE", http.url("$path/approve")) }
                runCatching { http.send("DELETE", http.url("$path/request-changes")) }
            }
        }
    }

    override suspend fun merge(pr: PullRequest, message: String?, closeSourceBranch: Boolean) {
        val body = buildJsonObject {
            put("close_source_branch", closeSourceBranch)
            if (!message.isNullOrBlank()) put("message", message)
        }
        http.send("POST", http.url("${repoPath(pr.repo)}/pullrequests/${pr.id}/merge"), body)
    }

    override suspend fun decline(pr: PullRequest) {
        http.send("POST", http.url("${repoPath(pr.repo)}/pullrequests/${pr.id}/decline"))
    }

    override suspend fun addComment(repo: RepoRef, id: Long, text: String, parentId: Long?, anchor: InlineAnchor?) {
        val body = buildJsonObject {
            putJsonObject("content") { put("raw", text) }
            if (parentId != null) putJsonObject("parent") { put("id", parentId) }
            if (anchor != null) putJsonObject("inline") {
                put("path", anchor.path)
                if (anchor.side == LineSide.OLD) put("from", anchor.line) else put("to", anchor.line)
            }
        }
        http.send("POST", http.url("${repoPath(repo)}/pullrequests/$id/comments"), body)
    }

    override suspend fun branches(repo: RepoRef, query: String): List<Branch> {
        val main = runCatching { repository(repo).defaultBranch }.getOrNull()
        val params = mutableMapOf<String, Any?>("pagelen" to 100, "sort" to "-target.date")
        if (query.isNotBlank()) params["q"] = """name ~ "${query.replace("\"", "")}""""
        return http.get(http.url("${repoPath(repo)}/refs/branches", params)).obj.a("values")
            .mapNotNull { it.obj?.str("name") }
            .map { Branch(it, it == main) }
    }

    override suspend fun searchUsers(repo: RepoRef, query: String): List<User> {
        val me = currentUser()
        val all = members ?: http.get(http.url("workspaces/${repo.owner}/members", mapOf("pagelen" to 100)))
            .obj.a("values").mapNotNull { it.obj.o("user")?.let(::user) }
            .also { members = it }
        return all.filter {
            it.id != me.id && (query.isBlank() || it.displayName.contains(query, true) || it.name.contains(query, true))
        }.take(25)
    }

    override suspend fun createPullRequest(draft: PrDraft): PullRequest {
        val body = buildJsonObject {
            put("title", draft.title)
            put("description", draft.description)
            putJsonObject("source") { putJsonObject("branch") { put("name", draft.sourceBranch) } }
            putJsonObject("destination") { putJsonObject("branch") { put("name", draft.targetBranch) } }
            put("close_source_branch", draft.closeSourceBranch)
            putJsonArray("reviewers") { draft.reviewers.forEach { r -> addJsonObject { put("uuid", r.id) } } }
        }
        return pullRequest(http.send("POST", http.url("${repoPath(draft.repo)}/pullrequests"), body).obj!!)
    }

    private fun user(o: JsonObject) = User(
        id = o.str("uuid") ?: o.str("account_id").orEmpty(),
        name = o.str("nickname") ?: o.str("username") ?: o.str("display_name").orEmpty(),
        displayName = o.str("display_name") ?: o.str("nickname").orEmpty(),
    )

    private fun repoRef(o: JsonObject?): RepoRef {
        val fullName = o.str("full_name").orEmpty()
        return RepoRef(
            owner = fullName.substringBefore('/'),
            slug = fullName.substringAfter('/'),
            name = o.str("name") ?: fullName.substringAfter('/'),
        )
    }

    private fun repository(o: JsonObject) = Repository(
        ref = repoRef(o),
        description = o.str("description")?.takeIf { it.isNotBlank() },
        defaultBranch = o.o("mainbranch").str("name"),
        isPrivate = o.bool("is_private") == true,
    )

    private fun pullRequest(o: JsonObject): PullRequest {
        val participants = o.a("participants").mapNotNull { it.obj }
        val reviewerIds = o.a("reviewers").mapNotNull { it.obj?.str("uuid") }.toSet()
        val reviewers = participants
            .filter { it.str("role") == "REVIEWER" || it.o("user").str("uuid") in reviewerIds }
            .mapNotNull { p ->
                p.o("user")?.let { u ->
                    val status = when {
                        p.bool("approved") == true || p.str("state") == "approved" -> ReviewStatus.APPROVED
                        p.str("state") == "changes_requested" -> ReviewStatus.NEEDS_WORK
                        else -> ReviewStatus.UNAPPROVED
                    }
                    Reviewer(user(u), status)
                }
            }
        val knownIds = reviewers.map { it.user.id }.toSet()
        val pendingReviewers = o.a("reviewers").mapNotNull { it.obj }
            .filter { it.str("uuid") !in knownIds }
            .map { Reviewer(user(it), ReviewStatus.UNAPPROVED) }
        return PullRequest(
            id = o.long("id") ?: 0,
            repo = repoRef(o.o("destination").o("repository")),
            title = o.str("title").orEmpty(),
            description = o.str("description").orEmpty(),
            state = runCatching { PrState.valueOf(o.str("state").orEmpty()) }.getOrDefault(PrState.OPEN),
            author = o.o("author")?.let(::user) ?: User("", "", "?"),
            sourceBranch = o.o("source").o("branch").str("name").orEmpty(),
            targetBranch = o.o("destination").o("branch").str("name").orEmpty(),
            reviewers = reviewers + pendingReviewers,
            createdAt = time(o.str("created_on")),
            updatedAt = time(o.str("updated_on")),
            commentCount = o.int("comment_count") ?: 0,
            taskCount = o.int("task_count") ?: 0,
            version = 0,
            webUrl = o.o("links").o("html").str("href"),
        )
    }

    private fun comment(o: JsonObject): Comment {
        val inline = o.o("inline")
        val anchor = inline?.let { i ->
            val path = i.str("path") ?: return@let null
            val to = i.int("to")
            val from = i.int("from")
            when {
                to != null -> InlineAnchor(path, to, LineSide.NEW, DiffLineType.ADDED)
                from != null -> InlineAnchor(path, from, LineSide.OLD, DiffLineType.REMOVED)
                else -> null
            }
        }
        return Comment(
            id = o.long("id") ?: 0,
            author = o.o("user")?.let(::user) ?: User("", "", "?"),
            text = o.o("content").str("raw").orEmpty(),
            createdAt = time(o.str("created_on")),
            anchor = anchor,
            replies = emptyList(),
        )
    }

    private fun time(value: String?): Long =
        value?.let { runCatching { OffsetDateTime.parse(it).toInstant().toEpochMilli() }.getOrNull() } ?: 0L

    companion object {
        const val DEFAULT_URL = "https://api.bitbucket.org/2.0"
        private const val PR_FIELDS = "+values.participants,+values.reviewers,+values.destination.repository.full_name"
    }
}
