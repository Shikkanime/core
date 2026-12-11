package fr.shikkanime.media.cache

import fr.shikkanime.media.MAX_INPUT_BYTES
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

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

/**
 * Standard `java.net.http.HttpClient`-backed [ImageSourceFetcher] enforcing timeouts and
 * [MAX_INPUT_BYTES].
 *
 * @see [ImageSourceFetcher]
 * @see [MAX_INPUT_BYTES]
 */
class HttpImageSourceFetcher(
    connectTimeout: Duration = Duration.ofSeconds(5),
    private val requestTimeout: Duration = Duration.ofSeconds(15)
) : ImageSourceFetcher {
    private val client = HttpClient.newBuilder()
        .connectTimeout(connectTimeout)
        .followRedirects(HttpClient.Redirect.NORMAL)
        .build()

    override fun fetch(url: String): ByteArray {
        val uri = parseHttpUri(url)
        val request = HttpRequest.newBuilder(uri)
            .timeout(requestTimeout)
            .GET()
            .build()

        val response = try {
            client.send(request, HttpResponse.BodyHandlers.ofInputStream())
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            throw IOException("Interrupted while downloading image", e)
        }

        if (response.statusCode() !in 200..299) {
            response.body().close()
            throw IOException("Upstream image host returned HTTP ${response.statusCode()}")
        }

        return response.body().use(::readBounded)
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
