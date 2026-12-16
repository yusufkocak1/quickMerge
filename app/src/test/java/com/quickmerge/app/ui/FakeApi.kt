package com.quickmerge.app.ui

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
import com.quickmerge.app.data.api.BitbucketApi
import com.quickmerge.app.data.diff.UnifiedDiffParser

class FakeApi : BitbucketApi {
    private val now = System.currentTimeMillis()
    val me = User("deniz", "deniz", "Deniz Arslan")
    private val ali = User("ali", "ali", "Ali Yılmaz")
    private val zeynep = User("zeynep", "zeynep", "Zeynep Demir")
    private val mert = User("mert", "mert", "Mert Kaya")
    private val repo = RepoRef("MOB", "android-app", "android-app")
    private val api = RepoRef("BE", "payment-service", "payment-service")

    private val prs = listOf(
        PullRequest(
            412, repo, "PAY-231 Ödeme ekranında kart doğrulama hatası düzeltildi",
            "Kart numarası boşluk içerdiğinde Luhn kontrolü başarısız oluyordu.\n\n- Girdi normalize edildi\n- Birim testleri eklendi",
            PrState.OPEN, ali, "bugfix/PAY-231-card-validation", "develop",
            listOf(Reviewer(me, ReviewStatus.UNAPPROVED), Reviewer(zeynep, ReviewStatus.APPROVED)),
            now - 86_400_000, now - 1_800_000, 3, 1, 2, null,
        ),
        PullRequest(
            87, api, "Refund endpoint için idempotency key desteği",
            "", PrState.OPEN, mert, "feature/refund-idempotency", "main",
            listOf(Reviewer(me, ReviewStatus.UNAPPROVED), Reviewer(ali, ReviewStatus.NEEDS_WORK), Reviewer(zeynep, ReviewStatus.UNAPPROVED)),
            now - 3 * 86_400_000L, now - 7_200_000, 8, 0, 5, null,
        ),
        PullRequest(
            415, repo, "Koyu tema renk düzeltmeleri", "", PrState.OPEN, zeynep, "feature/dark-theme", "develop",
            listOf(Reviewer(me, ReviewStatus.APPROVED), Reviewer(ali, ReviewStatus.APPROVED)),
            now - 5 * 3_600_000L, now - 600_000, 0, 0, 1, null,
        ),
    )

    override val supportsCloseSourceBranch = false
    override suspend fun currentUser() = me
    override suspend fun inbox() = Inbox(prs, emptyList())
    override suspend fun repositories(query: String) = listOf(
        Repository(repo, "Şirket Android uygulaması", "develop", true),
        Repository(api, "Ödeme mikroservisi", "main", true),
        Repository(RepoRef("WEB", "portal", "portal"), null, "main", true),
    )
    override suspend fun repository(repo: RepoRef) = repositories("").first { it.ref.slug == repo.slug }
    override suspend fun pullRequests(repo: RepoRef, state: PrState) = prs.filter { it.repo == repo }
    override suspend fun pullRequest(repo: RepoRef, id: Long) = prs.first { it.id == id }

    override suspend fun timeline(repo: RepoRef, id: Long): List<TimelineItem> = listOf(
        TimelineItem.EventItem(ali, PrAction.OPENED, now - 86_400_000),
        TimelineItem.CommentItem(
            Comment(1, zeynep, "Bu regex yerine `filter { it.isDigit() }` daha okunur olabilir.", now - 40_000_000,
                InlineAnchor("app/src/main/java/com/acme/pay/CardValidator.kt", 14, LineSide.NEW, DiffLineType.ADDED),
                listOf(Comment(2, ali, "Haklısın, güncelledim 👍", now - 30_000_000, null, emptyList())))
        ),
        TimelineItem.EventItem(zeynep, PrAction.APPROVED, now - 20_000_000),
    )

    override suspend fun diff(repo: RepoRef, id: Long): List<FileDiff> = UnifiedDiffParser.parse(
        """
        diff --git a/app/src/main/java/com/acme/pay/CardValidator.kt b/app/src/main/java/com/acme/pay/CardValidator.kt
        --- a/app/src/main/java/com/acme/pay/CardValidator.kt
        +++ b/app/src/main/java/com/acme/pay/CardValidator.kt
        @@ -10,9 +10,10 @@ object CardValidator {
             fun isValid(input: String): Boolean {
        -        val digits = input
        -        if (digits.length < 12) return false
        +        val digits = input.filter { it.isDigit() }
        +        if (digits.length !in 12..19) return false
                 var sum = 0
                 var alternate = false
                 for (i in digits.indices.reversed()) {
        +            val n = digits[i] - '0'
                     sum += luhn(n, alternate)
                     alternate = !alternate
        diff --git a/app/src/test/java/com/acme/pay/CardValidatorTest.kt b/app/src/test/java/com/acme/pay/CardValidatorTest.kt
        new file mode 100644
        --- /dev/null
        +++ b/app/src/test/java/com/acme/pay/CardValidatorTest.kt
        @@ -0,0 +1,6 @@
        +class CardValidatorTest {
        +    @Test
        +    fun acceptsSpaces() {
        +        assertTrue(CardValidator.isValid("4111 1111 1111 1111"))
        +    }
        +}
        """.trimIndent()
    )

    override suspend fun mergeStatus(pr: PullRequest) = MergeStatus(false, false, listOf("En az 2 onay gerekli (1/2)"))
    override suspend fun setReview(pr: PullRequest, status: ReviewStatus) = Unit
    override suspend fun merge(pr: PullRequest, message: String?, closeSourceBranch: Boolean) = Unit
    override suspend fun decline(pr: PullRequest) = Unit
    override suspend fun addComment(repo: RepoRef, id: Long, text: String, parentId: Long?, anchor: InlineAnchor?) = Unit
    override suspend fun branches(repo: RepoRef, query: String) = listOf(Branch("develop", true), Branch("feature/login", false))
    override suspend fun searchUsers(repo: RepoRef, query: String) = listOf(ali, zeynep, mert)
    override suspend fun createPullRequest(draft: PrDraft) = prs.first()
}
