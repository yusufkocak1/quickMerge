package com.quickmerge.app.data

import com.quickmerge.app.data.api.CloudApi
import com.quickmerge.app.data.api.ConnectionOptions
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class CloudApiTest {

    private val server = MockWebServer()
    private val requests = mutableListOf<RecordedRequest>()

    private val prJson = """
        {"id":12,"title":"Fix crash","description":"","state":"OPEN",
         "created_on":"2026-12-01T10:00:00.000000+00:00","updated_on":"2026-12-02T10:00:00+00:00",
         "author":{"uuid":"{a}","display_name":"Ali","nickname":"ali"},
         "source":{"branch":{"name":"bugfix/crash"}},
         "destination":{"branch":{"name":"develop"},"repository":{"full_name":"acme/mobile","name":"mobile"}},
         "participants":[{"user":{"uuid":"{me}","display_name":"Me"},"role":"REVIEWER","approved":false,"state":"changes_requested"}],
         "reviewers":[{"uuid":"{me}","display_name":"Me"},{"uuid":"{z}","display_name":"Zeynep"}],
         "comment_count":2,"task_count":0,
         "links":{"html":{"href":"https://bitbucket.org/acme/mobile/pull-requests/12"}}}
    """.trimIndent()

    @Before
    fun setUp() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                requests += request
                val path = request.path.orEmpty()
                val body = when {
                    path == "/2.0/user" -> """{"uuid":"{me}","display_name":"Me","nickname":"me"}"""
                    path.startsWith("/2.0/repositories/acme/mobile/pullrequests/12/diff") -> "diff --git a/a b/a\n--- a/a\n+++ b/a\n@@ -1 +1 @@\n-x\n+y\n"
                    path.startsWith("/2.0/repositories/acme/mobile/pullrequests/12/comments") -> "{}"
                    path.startsWith("/2.0/repositories/acme/mobile/pullrequests/12/approve") -> "{}"
                    path.startsWith("/2.0/repositories/acme/mobile/pullrequests/12") -> prJson
                    path.startsWith("/2.0/repositories/acme/mobile/pullrequests") -> """{"values":[$prJson]}"""
                    path.startsWith("/2.0/repositories/acme") -> """{"values":[{"full_name":"acme/mobile","name":"mobile","is_private":true,"mainbranch":{"name":"develop"}}]}"""
                    else -> return MockResponse().setResponseCode(404)
                }
                return MockResponse().setBody(body)
            }
        }
        server.start()
    }

    @After
    fun tearDown() = server.shutdown()

    private fun api() = CloudApi(
        Account(ServerType.CLOUD, server.url("/2.0").toString(), "me@acme.com", "tok", "acme"),
        ConnectionOptions(),
    )

    @Test
    fun mapsParticipantsAndPendingReviewers() = runTest {
        val pr = api().pullRequest(RepoRef("acme", "mobile"), 12)
        assertEquals("bugfix/crash", pr.sourceBranch)
        assertEquals(RepoRef("acme", "mobile", "mobile"), pr.repo)
        assertEquals(
            listOf("{me}" to ReviewStatus.NEEDS_WORK, "{z}" to ReviewStatus.UNAPPROVED),
            pr.reviewers.map { it.user.id to it.status },
        )
    }

    @Test
    fun inboxSplitsReviewingAndAuthored() = runTest {
        val inbox = api().inbox()
        assertEquals(1, inbox.reviewing.size)
        assertEquals(0, inbox.authored.size)
        val query = requests.first { it.path!!.contains("/pullrequests?") }.requestUrl!!.queryParameter("q")!!
        assertEquals("""state="OPEN" AND (reviewers.uuid="{me}" OR author.uuid="{me}")""", query)
    }

    @Test
    fun inlineCommentUsesToLine() = runTest {
        api().addComment(RepoRef("acme", "mobile"), 12, "nit", null, InlineAnchor("src/a.kt", 42, LineSide.NEW))
        val body = Json.parseToJsonElement(requests.last().body.readUtf8()).jsonObject
        assertEquals("42", body["inline"]!!.jsonObject["to"]!!.jsonPrimitive.content)
        assertEquals("nit", body["content"]!!.jsonObject["raw"]!!.jsonPrimitive.content)
    }

    @Test
    fun approveAndDiff() = runTest {
        val api = api()
        val pr = api.pullRequest(RepoRef("acme", "mobile"), 12)
        api.setReview(pr, ReviewStatus.APPROVED)
        assertEquals("POST", requests.last().method)
        assertEquals("/2.0/repositories/acme/mobile/pullrequests/12/approve", requests.last().path)
        assertEquals(1, api.diff(pr.repo, 12).single().added)
    }
}
