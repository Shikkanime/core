package fr.shikkanime.media.cache

import fr.shikkanime.ktor.createHttpClient
import fr.shikkanime.media.MAX_INPUT_BYTES
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.http.contentLength
import io.ktor.http.isSuccess
import io.ktor.utils.io.jvm.javaio.toInputStream
import kotlinx.coroutines.runBlocking
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.URI

/**
 * Port for downloading raw upstream image bytes from a stored source URL.
 *
 * @see [HttpImageSourceFetcher]
 * @see [ImageProxyService]
 */
fun interface ImageSourceFetcher {
    /**
     * Downloads the raw image bytes from [url].
     *
     * @param url Upstream HTTP(S) artwork URL.
     * @return Downloaded raw image bytes.
     * @throws IOException If the URL is invalid or the upstream fetch fails.
     */
    fun fetch(url: String): ByteArray
}

private const val DEFAULT_USER_AGENT = "Mozilla/5.0"
private const val DEFAULT_ACCEPT = "image/webp,image/png,image/*,*/*;q=0.8"

/**
 * Ktor [HttpClient]-backed [ImageSourceFetcher] using the framework's [createHttpClient] and
 * enforcing [MAX_INPUT_BYTES] while streaming the response body.
 *
 * @param client Ktor [HttpClient] executing upstream image downloads.
 * @see [ImageSourceFetcher]
 * @see [createHttpClient]
 * @see [MAX_INPUT_BYTES]
 */
class HttpImageSourceFetcher(
    private val client: HttpClient = createHttpClient()
) : ImageSourceFetcher, AutoCloseable {

    override fun fetch(url: String): ByteArray {
        val uri = parseHttpUri(url)

        return try {
            runBlocking {
                // CDNs such as ADN's CloudFront reject default HTTP client User-Agents with 403
                // and fall back to opaque JPEG on transparent logos when no Accept header is sent.
                client.prepareGet(uri.toString()) {
                    header(HttpHeaders.UserAgent, DEFAULT_USER_AGENT)
                    header(HttpHeaders.Accept, DEFAULT_ACCEPT)
                }.execute { response ->
                    if (!response.status.isSuccess())
                        throw IOException("Upstream image host returned HTTP ${response.status.value}")

                    val advertisedLength = response.contentLength()
                    if (advertisedLength != null && advertisedLength > MAX_INPUT_BYTES)
                        throw IOException(
                            "Upstream image exceeds maximum size of $MAX_INPUT_BYTES bytes"
                        )

                    response.bodyAsChannel().toInputStream().use(::readBounded)
                }
            }
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            throw IOException("Interrupted while downloading image", e)
        } catch (e: IOException) {
            throw e
        } catch (e: Exception) {
            throw IOException("Failed to download upstream image", e)
        }
    }

    override fun close() {
        client.close()
    }

    /**
     * Validates that [url] uses an `http` or `https` URI scheme.
     *
     * @param url Raw URL stored in database.
     * @return Parsed [URI].
     * @throws IOException If [url] is malformed or uses a disallowed scheme.
     */
    private fun parseHttpUri(url: String): URI {
        val uri = try {
            URI.create(url.trim())
        } catch (e: IllegalArgumentException) {
            throw IOException("Invalid image URL", e)
        }
        val scheme = uri.scheme?.lowercase()
        if (scheme != "http" && scheme != "https")
            throw IOException("Unsupported image URL scheme")
        return uri
    }

    /**
     * Reads [input] up to [MAX_INPUT_BYTES], failing fast if the upstream response exceeds the cap.
     *
     * @param input Upstream HTTP body stream.
     * @return Downloaded bytes, guaranteed non-empty and within [MAX_INPUT_BYTES].
     * @throws IOException If the body is empty or exceeds [MAX_INPUT_BYTES].
     */
    private fun readBounded(input: InputStream): ByteArray {
        val buffer = ByteArray(8192)
        val out = ByteArrayOutputStream()
        var total = 0

        while (true) {
            val read = input.read(buffer)
            if (read < 0)
                break
            total += read
            if (total > MAX_INPUT_BYTES)
                throw IOException("Upstream image exceeds maximum size of $MAX_INPUT_BYTES bytes")
            out.write(buffer, 0, read)
        }

        if (total == 0)
            throw IOException("Upstream image returned empty body")

        return out.toByteArray()
    }
}
