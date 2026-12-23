package fr.shikkanime.media.cache

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.io.IOException
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@DisplayName("tests for HttpImageSourceFetcher")
class HttpImageSourceFetcherTest {

    @Nested
    @DisplayName("tests for the 'fetch' method")
    inner class FetchTests {

        @Test
        @DisplayName("should send browser-compatible User-Agent and Accept headers")
        fun `should send browser-compatible User-Agent and Accept headers`() {
            // Given
            var receivedUserAgent: String? = null
            var receivedAccept: String? = null
            val payload = byteArrayOf(1, 2, 3, 4)
            val client = HttpClient(
                MockEngine { request ->
                    receivedUserAgent = request.headers[HttpHeaders.UserAgent]
                    receivedAccept = request.headers[HttpHeaders.Accept]
                    respond(
                        content = payload,
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "image/webp")
                    )
                }
            )

            // When & Then
            HttpImageSourceFetcher(client)
                .use { fetcher ->
                    val result = fetcher.fetch("https://media.animationdigitalnetwork.com/images/show/test/logo.fr")

                    assertContentEquals(payload, result)
                    assertEquals("Mozilla/5.0", receivedUserAgent)
                    val accept = assertNotNull(receivedAccept)
                    assertTrue(accept.contains("image/webp"))
                    assertTrue(accept.contains("image/png"))
                }
        }

        @Test
        @DisplayName("should throw IOException when upstream returns non-2xx status")
        fun `should throw IOException when upstream returns non-2xx status`() {
            // Given
            val client = HttpClient(
                MockEngine {
                    respondError(HttpStatusCode.Forbidden)
                }
            )

            // When & Then
            HttpImageSourceFetcher(client)
                .use { fetcher ->
                    assertThrows<IOException> {
                        fetcher.fetch("https://media.animationdigitalnetwork.com/images/show/test/logo.fr")
                    }
                }
        }
    }
}
