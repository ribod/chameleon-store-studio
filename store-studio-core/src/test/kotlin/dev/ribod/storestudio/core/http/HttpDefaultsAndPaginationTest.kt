package dev.ribod.storestudio.core.http

import com.skydoves.sandwich.ApiResponse
import com.sun.net.httpserver.HttpServer
import dev.ribod.storestudio.core.ci.CiPlatform
import dev.ribod.storestudio.core.ci.CommentAction
import dev.ribod.storestudio.core.ci.PrCommentClient
import dev.ribod.storestudio.core.ci.PrCommentTarget
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicInteger

class HttpDefaultsAndPaginationTest {

    private lateinit var server: HttpServer
    private var port: Int = 0

    @Before
    fun setUp() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        port = server.address.port
    }

    @After
    fun tearDown() {
        server.stop(0)
    }

    private fun respond(
        exchange: com.sun.net.httpserver.HttpExchange,
        status: Int,
        body: String,
        contentType: String = "application/json",
        extraHeaders: Map<String, String> = emptyMap(),
    ) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        exchange.responseHeaders.add("Content-Type", contentType)
        extraHeaders.forEach { (k, v) -> exchange.responseHeaders.add(k, v) }
        exchange.sendResponseHeaders(status, bytes.size.toLong())
        exchange.responseBody.use { it.write(bytes) }
    }

    @Test
    fun getRetriesOn503AndSucceeds() = runBlocking {
        val attempts = AtomicInteger(0)
        server.createContext("/retry-503") { ex ->
            val n = attempts.incrementAndGet()
            if (n < 3) {
                respond(ex, 503, "busy", "text/plain", mapOf("Retry-After" to "0"))
            } else {
                respond(ex, 200, "ok", "text/plain")
            }
        }
        server.start()

        HttpClient(OkHttp.create()) { installTimeoutAndRetry() }.use { client ->
            val res = client.get("http://127.0.0.1:$port/retry-503")
            assertEquals(200, res.status.value)
            assertEquals("ok", res.bodyAsText())
        }
        assertEquals(3, attempts.get())
    }

    @Test
    fun getRetriesOn429WithRetryAfterZero() = runBlocking {
        val attempts = AtomicInteger(0)
        server.createContext("/retry-429") { ex ->
            val n = attempts.incrementAndGet()
            if (n == 1) {
                respond(ex, 429, "slow down", "text/plain", mapOf("Retry-After" to "0"))
            } else {
                respond(ex, 200, "recovered", "text/plain")
            }
        }
        server.start()

        HttpClient(OkHttp.create()) { installTimeoutAndRetry() }.use { client ->
            val res = client.get("http://127.0.0.1:$port/retry-429")
            assertEquals(200, res.status.value)
            assertEquals("recovered", res.bodyAsText())
        }
        assertEquals(2, attempts.get())
    }

    @Test
    fun postIsNeverRetriedOn503() = runBlocking {
        val attempts = AtomicInteger(0)
        server.createContext("/no-retry-post") { ex ->
            attempts.incrementAndGet()
            respond(ex, 503, "error", "text/plain")
        }
        server.start()

        HttpClient(OkHttp.create()) { installTimeoutAndRetry() }.use { client ->
            val res = client.post("http://127.0.0.1:$port/no-retry-post")
            assertEquals(503, res.status.value)
        }
        assertEquals(1, attempts.get())
    }

    @Test
    fun prCommentClientPaginatesAndPatchesExistingCommentOnPage2() = runBlocking {
        val marker = "<!-- STORE_STUDIO_DIFF_COMMENT :app -->"
        val requestedPages = mutableListOf<String>()
        var patchedPath: String? = null
        var patchedBody: String? = null

        server.createContext("/repos/acme/app/issues/42/comments") { ex ->
            val query = ex.requestURI.rawQuery.orEmpty()
            requestedPages += query
            val body = if (query.split('&').any { it == "page=1" }) {
                (1..100).joinToString(",", prefix = "[", postfix = "]") { i ->
                    """{"id":$i,"body":"unrelated $i","html_url":"http://127.0.0.1/c/$i"}"""
                }
            } else {
                """[{"id":501,"body":"old summary\n\n$marker","html_url":"http://127.0.0.1/c/501"}]"""
            }
            respond(ex, 200, body)
        }
        server.createContext("/repos/acme/app/issues/comments/501") { ex ->
            patchedPath = "${ex.requestMethod} ${ex.requestURI.path}"
            patchedBody = ex.requestBody.bufferedReader().readText()
            respond(
                ex,
                200,
                """{"id":501,"body":"updated","html_url":"http://127.0.0.1/c/501"}""",
            )
        }
        server.start()

        PrCommentClient.create().use { client ->
            val result = client.postOrUpdateComment(
                PrCommentTarget(
                    platform = CiPlatform.GITHUB,
                    token = "tok",
                    repoOrProjectId = "acme/app",
                    prNumber = 42,
                    commentMarker = marker,
                    baseUrl = "http://127.0.0.1:$port",
                ),
                "new diff summary",
            )
            assertTrue("Expected success, got $result", result is ApiResponse.Success)
            val data = (result as ApiResponse.Success).data
            assertEquals(CommentAction.UPDATED, data.action)
            assertEquals(501L, data.commentId)
        }

        assertEquals(2, requestedPages.size)
        assertTrue(requestedPages[0].contains("page=1"))
        assertTrue(requestedPages[1].contains("page=2"))
        assertEquals("PATCH /repos/acme/app/issues/comments/501", patchedPath)
        assertTrue(patchedBody!!.contains("new diff summary"))
    }
}
