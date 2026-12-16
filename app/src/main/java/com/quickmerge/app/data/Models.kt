package com.quickmerge.app.data

enum class ServerType { CLOUD, DATA_CENTER }

data class Account(
    val type: ServerType,
    val baseUrl: String,
    val username: String,
    val token: String,
    val workspace: String,
)

data class User(
    val id: String,
    val name: String,
    val displayName: String,
)

enum class ReviewStatus { APPROVED, NEEDS_WORK, UNAPPROVED }

data class Reviewer(val user: User, val status: ReviewStatus)

enum class PrState { OPEN, MERGED, DECLINED, SUPERSEDED }

data class RepoRef(val owner: String, val slug: String, val name: String = slug) {
    val fullName: String get() = "$owner/$slug"
}

data class PullRequest(
    val id: Long,
    val repo: RepoRef,
    val title: String,
    val description: String,
    val state: PrState,
    val author: User,
    val sourceBranch: String,
    val targetBranch: String,
    val reviewers: List<Reviewer>,
    val createdAt: Long,
    val updatedAt: Long,
    val commentCount: Int,
    val taskCount: Int,
    val version: Int,
    val webUrl: String?,
)

data class Inbox(val reviewing: List<PullRequest>, val authored: List<PullRequest>)

enum class LineSide { OLD, NEW }

data class InlineAnchor(val path: String, val line: Int, val side: LineSide, val lineType: DiffLineType = DiffLineType.CONTEXT)

data class Comment(
    val id: Long,
    val author: User,
    val text: String,
    val createdAt: Long,
    val anchor: InlineAnchor?,
    val replies: List<Comment>,
)

sealed interface TimelineItem {
    val createdAt: Long

    data class CommentItem(val comment: Comment) : TimelineItem {
        override val createdAt: Long get() = comment.createdAt
    }

    data class EventItem(val user: User, val action: PrAction, override val createdAt: Long) : TimelineItem
}

enum class PrAction { OPENED, APPROVED, UNAPPROVED, NEEDS_WORK, MERGED, DECLINED, UPDATED, REOPENED }

data class MergeStatus(val canMerge: Boolean, val conflicted: Boolean, val vetoes: List<String>)

enum class DiffLineType { ADDED, REMOVED, CONTEXT }

data class DiffLine(val type: DiffLineType, val oldLine: Int?, val newLine: Int?, val text: String)

data class DiffHunk(val header: String, val lines: List<DiffLine>)

data class FileDiff(
    val oldPath: String?,
    val newPath: String?,
    val hunks: List<DiffHunk>,
    val binary: Boolean = false,
) {
    val path: String get() = newPath ?: oldPath ?: "?"
    val added: Int get() = hunks.sumOf { h -> h.lines.count { it.type == DiffLineType.ADDED } }
    val removed: Int get() = hunks.sumOf { h -> h.lines.count { it.type == DiffLineType.REMOVED } }
    val changeKind: ChangeKind
        get() = when {
            oldPath == null -> ChangeKind.ADDED
            newPath == null -> ChangeKind.DELETED
            oldPath != newPath -> ChangeKind.RENAMED
            else -> ChangeKind.MODIFIED
        }
}

enum class ChangeKind { ADDED, DELETED, RENAMED, MODIFIED }

data class Repository(
    val ref: RepoRef,
    val description: String?,
    val defaultBranch: String?,
    val isPrivate: Boolean,
    val numericId: Long? = null,
)

data class Branch(val name: String, val isDefault: Boolean)

data class PrDraft(
    val repo: RepoRef,
    val sourceBranch: String,
    val targetBranch: String,
    val title: String,
    val description: String,
    val reviewers: List<User>,
    val closeSourceBranch: Boolean,
)
