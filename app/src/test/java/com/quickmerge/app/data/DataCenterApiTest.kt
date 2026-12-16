package com.quickmerge.app.data

import com.quickmerge.app.data.api.ConnectionOptions
import com.quickmerge.app.data.api.DataCenterApi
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class DataCenterApiTest {

    private val server = MockWebServer()
    private val requests = mutableListOf<RecordedRequest>()

    private fun user(name: String, display: String) =
        """{"name":"$name","slug":"$name","displayName":"$display"}"""

    private fun pr(id: Int, reviewerStatus: String) = """
        {"id":$id,"version":3,"title":"Add login","description":"desc","state":"OPEN",
         "createdDate":1700000000000,"updatedDate":1700000500000,
         "fromRef":{"displayId":"feature/login","repository":{"slug":"app","name":"App","project":{"key":"MOB"}}},
         "toRef":{"displayId":"main","repository":{"slug":"app","name":"App","project":{"key":"MOB"}}},
         "author":{"user":${user("ali", "Ali Veli")}},
         "reviewers":[{"user":${user("deniz", "Deniz A")},"status":"$reviewerStatus","approved":${reviewerStatus == "APPROVED"}}],
         "properties":{"commentCount":4,"openTaskCount":1},
         "links":{"self":[{"href":"https://bb.local/projects/MOB/repos/app/pull-requests/$id"}]}}
    """.trimIndent()

    @Before
    fun setUp() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                requests += request
                val path = request.path.orEmpty()
                val body = when {
                    path.startsWith("/rest/api/1.0/users") -> """{"values":[${user("deniz", "Deniz A")}]}"""
                    path.startsWith("/rest/api/1.0/dashboard/pull-requests") && "REVIEWER" in path ->
                        """{"values":[${pr(7, "UNAPPROVED")}],"isLastPage":true}"""
                    path.startsWith("/rest/api/1.0/dashboard/pull-requests") -> """{"values":[],"isLastPage":true}"""
                    path.contains("/pull-requests/7/diff") -> """
                        {"diffs":[{"source":{"toString":"a.txt"},"destination":{"toString":"a.txt"},
                          "hunks":[{"sourceLine":1,"sourceSpan":2,"destinationLine":1,"destinationSpan":2,
                            "segments":[{"type":"CONTEXT","lines":[{"source":1,"destination":1,"line":"x"}]},
                                        {"type":"REMOVED","lines":[{"source":2,"destination":2,"line":"old"}]},
                                        {"type":"ADDED","lines":[{"source":3,"destination":2,"line":"new"}]}]}]}]}
                    """.trimIndent()
                    path.contains("/participants/") -> "{}"
                    request.method == "POST" && path.endsWith("/pull-requests") -> pr(8, "UNAPPROVED")
                    else -> return MockResponse().setResponseCode(404).setBody("""{"errors":[{"message":"nope"}]}""")
                }
                return MockResponse().setBody(body).setHeader("Content-Type", "application/json")
            }
        }
        server.start()
    }

    @After
    fun tearDown() = server.shutdown()

    private fun api() = DataCenterApi(
        Account(ServerType.DATA_CENTER, server.url("/").toString(), "deniz", "secret-token", ""),
        ConnectionOptions(extraHeaders = mapOf("CF-Access-Client-Id" to "abc")),
    )

    @Test
    fun inboxMapsDashboardAndSendsAuthHeaders() = runTest {
        val inbox = api().inbox()
        val pr = inbox.reviewing.single()
        assertEquals(7L, pr.id)
        assertEquals(RepoRef("MOB", "app", "App"), pr.repo)
        assertEquals("feature/login", pr.sourceBranch)
        assertEquals(4, pr.commentCount)
        assertEquals(ReviewStatus.UNAPPROVED, pr.reviewers.single().status)
        assertTrue(inbox.authored.isEmpty())
        val first = requests.first()
        assertTrue(first.getHeader("Authorization")!!.startsWith("Basic "))
        assertEquals("abc", first.getHeader("CF-Access-Client-Id"))
    }

    @Test
    fun approveUsesParticipantEndpoint() = runTest {
        val api = api()
        val pr = api.inbox().reviewing.single()
        api.setReview(pr, ReviewStatus.APPROVED)
        val put = requests.last { it.method == "PUT" }
        assertEquals("/rest/api/1.0/projects/MOB/repos/app/pull-requests/7/participants/deniz", put.path)
        val body = Json.parseToJsonElement(put.body.readUtf8()).jsonObject
        assertEquals("APPROVED", body["status"]!!.jsonPrimitive.content)
    }

    @Test
    fun diffSegmentsBecomeLines() = runTest {
        val file = api().diff(RepoRef("MOB", "app"), 7).single()
        assertEquals(listOf(DiffLineType.CONTEXT, DiffLineType.REMOVED, DiffLineType.ADDED), file.hunks.single().lines.map { it.type })
        assertEquals(2, file.hunks.single().lines[2].newLine)
    }

    @Test
    fun createPullRequestSendsRefs() = runTest {
        val created = api().createPullRequest(
            PrDraft(RepoRef("MOB", "app"), "feature/x", "main", "T", "D", listOf(User("ayse", "ayse", "Ayşe")), false)
        )
        assertEquals(8L, created.id)
        val body = Json.parseToJsonElement(requests.last().body.readUtf8()).jsonObject
        assertEquals("refs/heads/feature/x", body["fromRef"]!!.jsonObject["id"]!!.jsonPrimitive.content)
        assertTrue(body.toString().contains("\"ayse\""))
    }
}
