package com.quickmerge.app.data.api

import com.quickmerge.app.data.Account
import com.quickmerge.app.data.Branch
import com.quickmerge.app.data.Comment
import com.quickmerge.app.data.DiffHunk
import com.quickmerge.app.data.DiffLine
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
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

class DataCenterApi(account: Account, options: ConnectionOptions) : BitbucketApi {

    private val http = HttpClient(account.baseUrl, account.username, account.token, options)
    private val loginName = account.username
    private val userMutex = Mutex()
    private var me: User? = null

    override val supportsCloseSourceBranch: Boolean = false

    private fun api(path: String, query: Map<String, Any?> = emptyMap()) = http.url("rest/api/1.0/$path", query)

    private fun repoPath(repo: RepoRef) = "projects/${repo.owner}/repos/${repo.slug}"

    override suspend fun currentUser(): User = userMutex.withLock {
        me?.let { return it }
        val username = loginName.ifBlank { whoAmI() }
        val users = http.get(api("users", mapOf("filter" to username, "limit" to 50))).obj.a("values")
        val match = users.mapNotNull { it.obj }.firstOrNull {
            it.str("name").equals(username, true) || it.str("slug").equals(username, true)
        }
        val user = match?.let(::user) ?: User(username, username, username)
        me = user
        user
    }

    private suspend fun whoAmI(): String {
        val text = runCatching { http.getText(http.url("plugins/servlet/applinks/whoami")).trim() }.getOrNull()
        if (!text.isNullOrBlank() && !text.contains('<')) return text
        http.getRaw(api("application-properties")).use { response ->
            response.header("X-AUSERNAME")?.takeIf { it.isNotBlank() && it != "anonymous" }?.let { return it }
        }
        throw ApiException(401, "Kullanıcı bilgisi alınamadı. Token geçerli mi?")
    }

    override suspend fun inbox(): Inbox = coroutineScope {
        val reviewing = async { dashboard("REVIEWER") }
        val authored = async { dashboard("AUTHOR") }
        Inbox(reviewing.await(), authored.await())
    }

    private suspend fun dashboard(role: String): List<PullRequest> =
        http.get(api("dashboard/pull-requests", mapOf("role" to role, "state" to "OPEN", "limit" to 100, "order" to "NEWEST")))
            .obj.a("values").mapNotNull { it.obj?.let(::pullRequest) }

    override suspend fun repositories(query: String): List<Repository> =
        http.get(api("repos", mapOf("name" to query.ifBlank { null }, "limit" to 100)))
            .obj.a("values").mapNotNull { it.obj?.let(::repository) }

    override suspend fun repository(repo: RepoRef): Repository {
        val base = repository(http.get(api(repoPath(repo))).obj!!)
        val defaultBranch = runCatching {
            http.get(api("${repoPath(repo)}/branches/default")).obj.str("displayId")
        }.getOrNull()
        return base.copy(defaultBranch = defaultBranch)
    }

    override suspend fun pullRequests(repo: RepoRef, state: PrState): List<PullRequest> =
        http.get(api("${repoPath(repo)}/pull-requests", mapOf("state" to state.name, "limit" to 50, "order" to "NEWEST")))
            .obj.a("values").mapNotNull { it.obj?.let(::pullRequest) }

    override suspend fun pullRequest(repo: RepoRef, id: Long): PullRequest =
        pullRequest(http.get(api("${repoPath(repo)}/pull-requests/$id")).obj!!)

    override suspend fun timeline(repo: RepoRef, id: Long): List<TimelineItem> {
        val values = http.get(api("${repoPath(repo)}/pull-requests/$id/activities", mapOf("limit" to 200))).obj.a("values")
        return values.mapNotNull { element ->
            val activity = element.obj ?: return@mapNotNull null
            val actor = activity.o("user")?.let(::user) ?: return@mapNotNull null
            val time = activity.long("createdDate") ?: 0L
            when (activity.str("action")) {
                "COMMENTED" -> if (activity.str("commentAction") == "ADDED") {
                    activity.o("comment")?.let { TimelineItem.CommentItem(comment(it, activity.o("commentAnchor"))) }
                } else null
                "APPROVED" -> TimelineItem.EventItem(actor, PrAction.APPROVED, time)
                "UNAPPROVED" -> TimelineItem.EventItem(actor, PrAction.UNAPPROVED, time)
                "REVIEWED" -> TimelineItem.EventItem(actor, PrAction.NEEDS_WORK, time)
                "OPENED" -> TimelineItem.EventItem(actor, PrAction.OPENED, time)
                "MERGED" -> TimelineItem.EventItem(actor, PrAction.MERGED, time)
                "DECLINED" -> TimelineItem.EventItem(actor, PrAction.DECLINED, time)
                "REOPENED" -> TimelineItem.EventItem(actor, PrAction.REOPENED, time)
                "RESCOPED" -> TimelineItem.EventItem(actor, PrAction.UPDATED, time)
                else -> null
            }
        }.sortedBy { it.createdAt }
    }

    override suspend fun diff(repo: RepoRef, id: Long): List<FileDiff> {
        val diffs = http.get(
            api("${repoPath(repo)}/pull-requests/$id/diff", mapOf("contextLines" to 3, "withComments" to false))
        ).obj.a("diffs")
        return diffs.mapNotNull { element ->
            val d = element.obj ?: return@mapNotNull null
            val hunks = d.a("hunks").mapNotNull { it.obj }.map { h ->
                val lines = h.a("segments").mapNotNull { it.obj }.flatMap { seg ->
                    val type = when (seg.str("type")) {
                        "ADDED" -> DiffLineType.ADDED
                        "REMOVED" -> DiffLineType.REMOVED
                        else -> DiffLineType.CONTEXT
                    }
                    seg.a("lines").mapNotNull { it.obj }.map { l ->
                        DiffLine(
                            type = type,
                            oldLine = if (type == DiffLineType.ADDED) null else l.int("source"),
                            newLine = if (type == DiffLineType.REMOVED) null else l.int("destination"),
                            text = l.str("line").orEmpty(),
                        )
                    }
                }
                val header = "@@ -${h.int("sourceLine")},${h.int("sourceSpan")} +${h.int("destinationLine")},${h.int("destinationSpan")} @@"
                DiffHunk(header, lines)
            }
            FileDiff(
                oldPath = d.o("source")?.str("toString"),
                newPath = d.o("destination")?.str("toString"),
                hunks = hunks,
                binary = d.bool("binary") == true,
            )
        }
    }

    override suspend fun mergeStatus(pr: PullRequest): MergeStatus? = runCatching {
        val o = http.get(api("${repoPath(pr.repo)}/pull-requests/${pr.id}/merge")).obj
        MergeStatus(
            canMerge = o.bool("canMerge") == true,
            conflicted = o.bool("conflicted") == true,
            vetoes = o.a("vetoes").mapNotNull { v -> v.obj?.let { it.str("detailedMessage") ?: it.str("summaryMessage") } },
        )
    }.getOrNull()

    override suspend fun setReview(pr: PullRequest, status: ReviewStatus) {
        val user = currentUser()
        val body = buildJsonObject {
            putJsonObject("user") { put("name", user.name) }
            put("approved", status == ReviewStatus.APPROVED)
            put("status", status.name)
        }
        http.send("PUT", api("${repoPath(pr.repo)}/pull-requests/${pr.id}/participants/${user.id}"), body)
    }

    override suspend fun merge(pr: PullRequest, message: String?, closeSourceBranch: Boolean) {
        val body = buildJsonObject { if (!message.isNullOrBlank()) put("message", message) }
        http.send("POST", api("${repoPath(pr.repo)}/pull-requests/${pr.id}/merge", mapOf("version" to pr.version)), body)
    }

    override suspend fun decline(pr: PullRequest) {
        http.send("POST", api("${repoPath(pr.repo)}/pull-requests/${pr.id}/decline", mapOf("version" to pr.version)))
    }

    override suspend fun addComment(repo: RepoRef, id: Long, text: String, parentId: Long?, anchor: InlineAnchor?) {
        val body = buildJsonObject {
            put("text", text)
            if (parentId != null) putJsonObject("parent") { put("id", parentId) }
            if (anchor != null) putJsonObject("anchor") {
                put("path", anchor.path)
                put("line", anchor.line)
                put("lineType", anchor.lineType.name)
                put("fileType", if (anchor.side == LineSide.OLD) "FROM" else "TO")
                put("diffType", "EFFECTIVE")
            }
        }
        http.send("POST", api("${repoPath(repo)}/pull-requests/$id/comments"), body)
    }

    override suspend fun branches(repo: RepoRef, query: String): List<Branch> =
        http.get(api("${repoPath(repo)}/branches", mapOf("filterText" to query.ifBlank { null }, "limit" to 100, "orderBy" to "MODIFICATION")))
            .obj.a("values").mapNotNull { it.obj }
            .map { Branch(it.str("displayId").orEmpty(), it.bool("isDefault") == true) }

    override suspend fun searchUsers(repo: RepoRef, query: String): List<User> {
        val me = currentUser()
        return http.get(api("users", mapOf("filter" to query, "limit" to 25))).obj.a("values")
            .mapNotNull { it.obj?.let(::user) }
            .filter { it.id != me.id }
    }

    override suspend fun createPullRequest(draft: PrDraft): PullRequest {
        fun ref(branch: String) = buildJsonObject {
            put("id", "refs/heads/$branch")
            putJsonObject("repository") {
                put("slug", draft.repo.slug)
                putJsonObject("project") { put("key", draft.repo.owner) }
            }
        }
        val body = buildJsonObject {
            put("title", draft.title)
            put("description", draft.description)
            put("fromRef", ref(draft.sourceBranch))
            put("toRef", ref(draft.targetBranch))
            putJsonArray("reviewers") {
                draft.reviewers.forEach { r -> addJsonObject { putJsonObject("user") { put("name", r.name) } } }
            }
        }
        return pullRequest(http.send("POST", api("${repoPath(draft.repo)}/pull-requests"), body).obj!!)
    }

    private fun user(o: JsonObject) = User(
        id = o.str("slug") ?: o.str("name").orEmpty(),
        name = o.str("name").orEmpty(),
        displayName = o.str("displayName") ?: o.str("name").orEmpty(),
    )

    private fun repoRef(o: JsonObject?) = RepoRef(
        owner = o.o("project").str("key").orEmpty(),
        slug = o.str("slug").orEmpty(),
        name = o.str("name") ?: o.str("slug").orEmpty(),
    )

    private fun repository(o: JsonObject) = Repository(
        ref = repoRef(o),
        description = o.str("description"),
        defaultBranch = null,
        isPrivate = o.bool("public") != true,
        numericId = o.long("id"),
    )

    private fun reviewStatus(o: JsonObject?) = when (o.str("status")) {
        "APPROVED" -> ReviewStatus.APPROVED
        "NEEDS_WORK" -> ReviewStatus.NEEDS_WORK
        else -> if (o.bool("approved") == true) ReviewStatus.APPROVED else ReviewStatus.UNAPPROVED
    }

    private fun pullRequest(o: JsonObject): PullRequest {
        val to = o.o("toRef")
        return PullRequest(
            id = o.long("id") ?: 0,
            repo = repoRef(to.o("repository")),
            title = o.str("title").orEmpty(),
            description = o.str("description").orEmpty(),
            state = runCatching { PrState.valueOf(o.str("state").orEmpty()) }.getOrDefault(PrState.OPEN),
            author = o.o("author").o("user")?.let(::user) ?: User("", "", "?"),
            sourceBranch = o.o("fromRef").str("displayId").orEmpty(),
            targetBranch = to.str("displayId").orEmpty(),
            reviewers = o.a("reviewers").mapNotNull { r ->
                r.obj?.let { ro -> ro.o("user")?.let { Reviewer(user(it), reviewStatus(ro)) } }
            },
            createdAt = o.long("createdDate") ?: 0,
            updatedAt = o.long("updatedDate") ?: 0,
            commentCount = o.o("properties").int("commentCount") ?: 0,
            taskCount = o.o("properties").int("openTaskCount") ?: 0,
            version = o.int("version") ?: 0,
            webUrl = o.o("links").a("self").firstOrNull()?.obj.str("href"),
        )
    }

    private fun comment(o: JsonObject, anchorObj: JsonObject?): Comment {
        val anchorSource = anchorObj ?: o.o("anchor")
        val anchor = anchorSource?.let { a ->
            val path = a.str("path") ?: return@let null
            val line = a.int("line") ?: return@let null
            val lineType = when (a.str("lineType")) {
                "ADDED" -> DiffLineType.ADDED
                "REMOVED" -> DiffLineType.REMOVED
                else -> DiffLineType.CONTEXT
            }
            InlineAnchor(path, line, if (a.str("fileType") == "FROM") LineSide.OLD else LineSide.NEW, lineType)
        }
        return Comment(
            id = o.long("id") ?: 0,
            author = o.o("author")?.let(::user) ?: User("", "", "?"),
            text = o.str("text").orEmpty(),
            createdAt = o.long("createdDate") ?: 0,
            anchor = anchor,
            replies = o.a("comments").mapNotNull { it.obj?.let { c -> comment(c, null).copy(anchor = null) } },
        )
    }
}
