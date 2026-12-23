package fr.shikkanime.jobs

import fr.shikkanime.core.LoggerFactory
import fr.shikkanime.ktor.createHttpClient
import io.ktor.client.*
import io.ktor.client.call.*
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.http.content.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import org.koin.core.annotation.Single
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours

/**
 * Smart HTTP client wrapper designed for scheduled jobs polling remote APIs.
 *
 * Provides:
 * - Content change detection via HTTP 304, ETags, Last-Modified, and body hash comparisons.
 * - Single-flight request coalescing to prevent concurrent duplicate network calls.
 * - Memory-bounded LRU cache with automatic eviction and stale expiration without third-party libraries.
 * - Raw body archiving of every changed GET response, to debug what a detected change actually
 *   carries when the downstream data ends up identical.
 */
@Single
class SmartHttpClient(
    val client: HttpClient = createHttpClient(),
    val maxCacheCapacity: Int = 1000,
    val maxStaleRetention: Duration = 24.hours,
    val responseDumpDir: File = File("logs/http-responses")
) {
    data class HttpCacheEntry(
        val data: Any,
        val contentHash: Int,
        val etag: String?,
        val lastModified: String?,
        val expiresAtMillis: Long,
        val fetchedAtMillis: Long
    )

    /**
     * Thread-safe LRU memory cache built upon standard JDK [LinkedHashMap] with access-order eviction.
     * Automatically evicts the least recently used entries when [capacity] is reached and purges
     * entries exceeding [maxStaleMillis].
     */
    class LruMemoryCache(
        private val capacity: Int,
        private val maxStaleMillis: Long
    ) {
        private val map = object : LinkedHashMap<String, HttpCacheEntry>(capacity, 0.75f, true) {
            override fun removeEldestEntry(
                eldest: MutableMap.MutableEntry<String, HttpCacheEntry>?
            ): Boolean =
                size > capacity
        }

        /**
         * Returns the entry stored for the given key, or `null` when it is absent or stale.
         *
         * A hit refreshes the recency of the entry in the LRU order.
         *
         * @param key the cache key to look up.
         * @return the stored [HttpCacheEntry], or `null`.
         */
        @Synchronized
        operator fun get(key: String): HttpCacheEntry? {
            val entry = map[key] ?: return null
            val nowMillis = Clock.System.now()
                .toEpochMilliseconds()
            if (nowMillis > entry.expiresAtMillis + maxStaleMillis) {
                map.remove(key)
                return null
            }
            return entry
        }

        /**
         * Stores the entry for the given key after purging the expired entries.
         *
         * @param key the cache key to store under.
         * @param value the [HttpCacheEntry] to store.
         */
        @Synchronized
        operator fun set(key: String, value: HttpCacheEntry) {
            cleanUpExpired(
                Clock.System.now()
                    .toEpochMilliseconds()
            )
            map[key] = value
        }

        /**
         * Removes the entry stored for the given key.
         *
         * @param key the cache key to remove.
         * @return the removed entry, or null when the key is absent.
         */
        @Synchronized
        fun remove(key: String): HttpCacheEntry? =
            map.remove(key)

        /**
         * Removes every entry from the cache.
         *
         * @return nothing.
         */
        @Suppress("unused")
        @Synchronized
        fun clear() {
            map.clear()
        }

        /**
         * Removes every entry whose freshness window plus the stale retention has elapsed.
         *
         * @param nowMillis the reference timestamp in epoch milliseconds.
         * @return nothing.
         */
        @Synchronized
        fun cleanUpExpired(
            nowMillis: Long = Clock.System.now()
                .toEpochMilliseconds()
        ) {
            val iterator = map.entries.iterator()
            while (iterator.hasNext()) {
                val entry = iterator.next().value
                if (nowMillis > entry.expiresAtMillis + maxStaleMillis)
                    iterator.remove()
            }
        }

        val size: Int
            @Synchronized get() =
                map.size
    }

    private companion object {
        const val MAX_DUMP_KEY_LENGTH = 200
        const val MINUTE_MILLIS = 60_000L
        const val MAX_HISTORY_FILES = 10
        const val KEY_HASH_SUFFIX_LENGTH = 9 // '-' + 8 hexadecimal digits of the key hash
        val DUMP_RETENTION = 7.days
        val ILLEGAL_FILENAME_CHARS = Regex("[^A-Za-z0-9._-]")
    }

    val logger = LoggerFactory.getLogger()
    val cache = LruMemoryCache(maxCacheCapacity, maxStaleRetention.inWholeMilliseconds)
    val inFlight = ConcurrentHashMap<String, CompletableDeferred<SmartResponse<*>>>()

    /**
     * Performs a cached GET request with content change detection.
     *
     * @param T type of the expected response payload.
     * @param url the remote URL to query.
     * @param cacheKey the cache key identifying this payload.
     * @param ttl the freshness duration of the cached payload; a whole number of minutes
     * expires on the next minute boundary instead of a rolling delay.
     * @param staleOnError whether a stale cached payload may be served on request failure.
     * @param headers the request headers sent with the query.
     * @return the [SmartResponse] carrying the payload and its change flag.
     */
    suspend inline fun <reified T : Any> get(
        url: String,
        cacheKey: String = url,
        ttl: Duration = Duration.ZERO,
        staleOnError: Boolean = true,
        headers: Map<String, String> = emptyMap()
    ): SmartResponse<T> =
        cachedRequest(url, HttpMethod.Get, cacheKey, ttl, staleOnError, headers)

    /**
     * Performs a cached POST request with content change detection.
     *
     * The body is sent as [contentType] encoded content: [String] bodies are wrapped in a
     * [TextContent] (covering the form urlencoded payloads of token endpoints), while any other
     * body is serialized by the client content negotiation, typically as JSON.
     *
     * @param T type of the expected response payload.
     * @param url the remote URL to query.
     * @param body the request body sent with the query.
     * @param cacheKey the cache key identifying this payload.
     * @param ttl the freshness duration of the cached payload; a whole number of minutes
     * expires on the next minute boundary instead of a rolling delay.
     * @param staleOnError whether a stale cached payload may be served on request failure.
     * @param headers the request headers sent with the query.
     * @param contentType the content type of the request body.
     * @return the [SmartResponse] carrying the payload and its change flag.
     */
    suspend inline fun <reified T : Any> post(
        url: String,
        body: Any,
        cacheKey: String = url,
        ttl: Duration = Duration.ZERO,
        staleOnError: Boolean = true,
        headers: Map<String, String> = emptyMap(),
        contentType: ContentType = ContentType.Application.Json
    ): SmartResponse<T> =
        cachedRequest(url, HttpMethod.Post, cacheKey, ttl, staleOnError, headers) {
            if (body is String) {
                setBody(TextContent(body, contentType))
            } else {
                this.contentType(contentType)
                setBody(body)
            }
        }

    /**
     * Shared implementation of the cached requests of this client.
     *
     * Applies the memory cache, the single-flight coalescing, the conditional headers and the
     * stale-on-error fallback to every cached call, whether it is a GET or a POST.
     *
     * @param T type of the expected response payload.
     * @param url the remote URL to query.
     * @param httpMethod the HTTP method of the request.
     * @param cacheKey the cache key identifying this payload.
     * @param ttl the freshness duration of the cached payload; a whole number of minutes
     * expires on the next minute boundary instead of a rolling delay.
     * @param staleOnError whether a stale cached payload may be served on request failure.
     * @param headers the request headers sent with the query.
     * @param configure additional configuration of the request builder.
     * @return the [SmartResponse] carrying the payload and its change flag.
     */
    @PublishedApi
    internal suspend inline fun <reified T : Any> cachedRequest(
        url: String,
        httpMethod: HttpMethod,
        cacheKey: String,
        ttl: Duration,
        staleOnError: Boolean,
        headers: Map<String, String>,
        noinline configure: HttpRequestBuilder.() -> Unit = {}
    ): SmartResponse<T> {
        val nowMillis = Clock.System.now()
            .toEpochMilliseconds()
        val cached = cache[cacheKey]
        findFreshCached<T>(cached, nowMillis, cacheKey)
            ?.let { return it }

        // Coalesce concurrent requests for the same key to avoid duplicate network calls
        while (true) {
            val deferred = CompletableDeferred<SmartResponse<*>>()
            val inProgress = inFlight.putIfAbsent(cacheKey, deferred)

            if (inProgress != null) {
                awaitInFlight<T>(inProgress, cacheKey)
                    ?.let { return it }
                continue
            }

            try {
                val response = executeRequest(url, httpMethod, cached, headers, configure)
                val now = Clock.System.now()
                    .toEpochMilliseconds()
                val result = resolveHttpResponse<T>(
                    response, cached, httpMethod, cacheKey, url, ttl, now, staleOnError
                )
                deferred.complete(result)
                return result
            } catch (e: CancellationException) {
                deferred.completeExceptionally(e)
                throw e
            } catch (e: Exception) {
                handleRequestFailure<T>(cached, staleOnError, url, cacheKey, e, deferred)
                    ?.let { return it }
                throw e
            } catch (e: Throwable) {
                // Errors (not only Exceptions) must complete the deferred so that follower
                // coroutines waiting on the single-flight entry are not left hanging.
                deferred.completeExceptionally(e)
                throw e
            } finally {
                inFlight.remove(cacheKey, deferred)
            }
        }
    }

    /**
     * Returns a fresh cached response when [cached] has not yet expired.
     *
     * @param T expected payload type.
     * @param cached cached entry for the key, or `null`.
     * @param nowMillis current timestamp in epoch milliseconds.
     * @param cacheKey key identifying the cached payload.
     * @return fresh [SmartResponse] when usable, or `null`.
     */
    @PublishedApi
    @Suppress("UNCHECKED_CAST")
    internal fun <T : Any> findFreshCached(
        cached: HttpCacheEntry?,
        nowMillis: Long,
        cacheKey: String
    ): SmartResponse<T>? {
        if (cached == null || nowMillis >= cached.expiresAtMillis)
            return null
        logger.fine("Cache hit (fresh) for key: $cacheKey")
        return SmartResponse(
            cached.data as T,
            hasChanged = false,
            fetchedAtMillis = cached.fetchedAtMillis
        )
    }

    /**
     * Awaits an in-flight leader request, returning `null` if the leader was cancelled while this
     * coroutine remains active so the caller can retry.
     *
     * @param T expected payload type.
     * @param inProgress leader deferred registered for [cacheKey].
     * @param cacheKey key identifying the coalesced request.
     * @return coalesced [SmartResponse], or `null` to retry after leader cancellation.
     */
    @PublishedApi
    @Suppress("UNCHECKED_CAST")
    internal suspend fun <T : Any> awaitInFlight(
        inProgress: CompletableDeferred<SmartResponse<*>>,
        cacheKey: String
    ): SmartResponse<T>? {
        logger.fine("Coalescing concurrent request for key: $cacheKey")
        return try {
            inProgress.await() as SmartResponse<T>
        } catch (e: CancellationException) {
            if (currentCoroutineContext().isActive)
                null
            else
                throw e
        }
    }

    /**
     * Executes the underlying HTTP request with conditional validation headers when cached.
     *
     * @param url remote URL to query.
     * @param httpMethod HTTP method to send.
     * @param cached previous cache entry supplying ETag/Last-Modified validators.
     * @param headers request headers supplied by the caller.
     * @param configure additional request builder customization.
     * @return the received [HttpResponse].
     */
    @PublishedApi
    internal suspend fun executeRequest(
        url: String,
        httpMethod: HttpMethod,
        cached: HttpCacheEntry?,
        headers: Map<String, String>,
        configure: HttpRequestBuilder.() -> Unit
    ): HttpResponse {
        logger.info("Executing ${httpMethod.value} request to $url")
        return client.request(url) {
            method = httpMethod
            headers.forEach { (key, value) -> header(key, value) }

            if (cached != null) {
                cached.etag?.let { header(HttpHeaders.IfNoneMatch, it) }
                cached.lastModified?.let { header(HttpHeaders.IfModifiedSince, it) }
            }

            configure()
        }
    }

    /**
     * Interprets an HTTP response into a [SmartResponse], updating the cache or serving stale data.
     *
     * @param T expected payload type.
     * @param response received HTTP response.
     * @param cached previous cache entry, or `null`.
     * @param httpMethod HTTP method used for the request.
     * @param cacheKey key identifying the cached payload.
     * @param url remote URL queried.
     * @param ttl freshness duration for cache entries.
     * @param now timestamp when the response completed.
     * @param staleOnError whether stale cache data may be returned on non-success status codes.
     * @return resolved [SmartResponse].
     */
    @PublishedApi
    internal suspend inline fun <reified T : Any> resolveHttpResponse(
        response: HttpResponse,
        cached: HttpCacheEntry?,
        httpMethod: HttpMethod,
        cacheKey: String,
        url: String,
        ttl: Duration,
        now: Long,
        staleOnError: Boolean
    ): SmartResponse<T> {
        if (cached != null && response.status == HttpStatusCode.NotModified)
            return revalidateCached(cacheKey, cached, now, ttl)

        if (response.status.isSuccess())
            return handleSuccessResponse(response, cached, httpMethod, cacheKey, url, ttl, now)

        if (cached != null && staleOnError)
            return serveStale(
                cached,
                "HTTP ${response.status.value} from $url, serving stale cache for key: $cacheKey"
            )

        error("HTTP request failed with status: ${response.status.value} for URL: $url")
    }

    /**
     * Extends the expiry of a revalidated `304 Not Modified` cache entry.
     *
     * @param T expected payload type.
     * @param cacheKey key identifying the cached payload.
     * @param cached existing cache entry to revalidate.
     * @param now reference timestamp in epoch milliseconds.
     * @param ttl freshness duration to apply.
     * @return unchanged [SmartResponse] wrapping the cached payload.
     */
    @PublishedApi
    @Suppress("UNCHECKED_CAST")
    internal fun <T : Any> revalidateCached(
        cacheKey: String,
        cached: HttpCacheEntry,
        now: Long,
        ttl: Duration
    ): SmartResponse<T> {
        logger.fine("Cache revalidated (304 Not Modified) for key: $cacheKey")
        val updated = cached.copy(expiresAtMillis = expiryMillis(now, ttl))
        cache[cacheKey] = updated
        return SmartResponse(
            updated.data as T,
            hasChanged = false,
            fetchedAtMillis = updated.fetchedAtMillis
        )
    }

    /**
     * Processes a successful HTTP response, reusing the cache on matching content hash or storing
     * and archiving the newly parsed payload.
     *
     * @param T expected payload type.
     * @param response successful HTTP response.
     * @param cached previous cache entry, or `null`.
     * @param httpMethod HTTP method used for the request.
     * @param cacheKey key identifying the cached payload.
     * @param url remote URL queried.
     * @param ttl freshness duration for the cached entry.
     * @param now timestamp when the response completed.
     * @return resulting [SmartResponse] with change status.
     */
    @PublishedApi
    @Suppress("UNCHECKED_CAST")
    internal suspend inline fun <reified T : Any> handleSuccessResponse(
        response: HttpResponse,
        cached: HttpCacheEntry?,
        httpMethod: HttpMethod,
        cacheKey: String,
        url: String,
        ttl: Duration,
        now: Long
    ): SmartResponse<T> {
        val etag = response.headers[HttpHeaders.ETag]
        val lastModified = response.headers[HttpHeaders.LastModified]
        val bodyText = response.bodyAsText()
        val contentHash = bodyText.hashCode()

        // Avoid deserialization and downstream processing if content hash matches previous response
        if (cached != null && cached.contentHash == contentHash)
            return refreshUnchangedCached(cacheKey, cached, etag, lastModified, now, ttl)

        val parsedData: T = if (T::class == String::class)
            bodyText as T
        else
            response.body<T>()

        // Only GET bodies are archived: POST payloads may carry credentials
        // (the Crunchyroll token endpoint, for example) that must not hit the disk.
        if (httpMethod == HttpMethod.Get)
            archiveResponseBody(cacheKey, url, bodyText)

        cache[cacheKey] = HttpCacheEntry(
            data = parsedData,
            contentHash = contentHash,
            etag = etag,
            lastModified = lastModified,
            expiresAtMillis = expiryMillis(now, ttl),
            fetchedAtMillis = now
        )

        return SmartResponse(parsedData, hasChanged = true, fetchedAtMillis = now)
    }

    /**
     * Refreshes cache validators and expiry when a fetched body hashes identically to [cached].
     *
     * @param T expected payload type.
     * @param cacheKey key identifying the cached payload.
     * @param cached previous cache entry.
     * @param etag ETag header of the new response, if present.
     * @param lastModified Last-Modified header of the new response, if present.
     * @param now timestamp when the response completed.
     * @param ttl freshness duration to apply.
     * @return unchanged [SmartResponse] wrapping the cached payload.
     */
    @PublishedApi
    @Suppress("UNCHECKED_CAST")
    internal fun <T : Any> refreshUnchangedCached(
        cacheKey: String,
        cached: HttpCacheEntry,
        etag: String?,
        lastModified: String?,
        now: Long,
        ttl: Duration
    ): SmartResponse<T> {
        logger.fine("Content unchanged (Hash match) for key: $cacheKey")
        val updated = cached.copy(
            etag = etag ?: cached.etag,
            lastModified = lastModified ?: cached.lastModified,
            expiresAtMillis = expiryMillis(now, ttl)
        )
        cache[cacheKey] = updated
        return SmartResponse(
            updated.data as T,
            hasChanged = false,
            fetchedAtMillis = updated.fetchedAtMillis
        )
    }

    /**
     * Handles an exception during the leader HTTP request, completing [deferred] with stale cache
     * when permitted or exceptionally otherwise.
     *
     * @param T expected payload type.
     * @param cached previous cache entry, or `null`.
     * @param staleOnError whether stale cache data may be served on failure.
     * @param url remote URL queried.
     * @param cacheKey key identifying the cached payload.
     * @param error failure raised by the request.
     * @param deferred leader deferred waiting for resolution.
     * @return stale [SmartResponse] when recovered, or `null` when the caller must rethrow [error].
     */
    @PublishedApi
    internal fun <T : Any> handleRequestFailure(
        cached: HttpCacheEntry?,
        staleOnError: Boolean,
        url: String,
        cacheKey: String,
        error: Exception,
        deferred: CompletableDeferred<SmartResponse<*>>
    ): SmartResponse<T>? {
        if (cached != null && staleOnError) {
            val result = serveStale<T>(
                cached,
                "Request failed for $url (${error.message}), serving stale cache for key: $cacheKey"
            )
            deferred.complete(result)
            return result
        }
        deferred.completeExceptionally(error)
        return null
    }

    /**
     * Logs a warning and wraps a stale cached entry as an unchanged [SmartResponse].
     *
     * @param T expected payload type.
     * @param cached stale cache entry to return.
     * @param warningMessage warning describing why stale data is served.
     * @return unchanged [SmartResponse] wrapping [cached].
     */
    @PublishedApi
    @Suppress("UNCHECKED_CAST")
    internal fun <T : Any> serveStale(
        cached: HttpCacheEntry,
        warningMessage: String
    ): SmartResponse<T> {
        logger.warning(warningMessage)
        return SmartResponse(
            cached.data as T,
            hasChanged = false,
            fetchedAtMillis = cached.fetchedAtMillis
        )
    }

    /**
     * Archives the raw body of a changed GET response under [responseDumpDir].
     *
     * Each cache key gets its own directory holding two files: `latest.body` always carries the
     * most recently fetched body and `previous.body` the one it replaced, so a detected change
     * can be inspected with a plain diff. Every fetched body is also appended to a `history`
     * subdirectory, pruned to the [MAX_HISTORY_FILES] most recent ones, so successive changes
     * never erase the versions in between. When a previous body exists, the first difference
     * between the two is logged with a context excerpt of both sides.
     *
     * Cache keys embedding rotating identifiers (the batched CMS objects requests, for
     * example) would otherwise accumulate one directory per key combination forever, so the
     * dump directories whose last archived body is older than [DUMP_RETENTION] are pruned on
     * every archive.
     *
     * The archiving is best-effort: an IO failure is logged and never interrupts the fetch.
     *
     * @param cacheKey the cache key identifying the archived payload.
     * @param url the remote URL the body was fetched from.
     * @param bodyText the raw response body to archive.
     * @return nothing.
     */
    @PublishedApi
    internal fun archiveResponseBody(cacheKey: String, url: String, bodyText: String) {
        runCatching {
            val keyDir = dumpDirFor(cacheKey) ?: return@runCatching

            archiveLatestVersion(keyDir, cacheKey, url, bodyText)
            val timestamp = appendToHistory(keyDir, bodyText)

            pruneStaleDumpDirs(timestamp)
        }
            .onFailure { e ->
                logger.warning("Failed to archive the response body of '$cacheKey': ${e.message}")
            }
    }

    /**
     * Resolves the dump directory of a cache key, creating it when missing.
     *
     * The hash suffix keeps distinct keys in distinct directories even when their sanitized
     * names collide or truncate to the same prefix.
     *
     * @param cacheKey the cache key identifying the archived payload.
     * @return the dump directory of the key, or `null` when it cannot be created.
     */
    private fun dumpDirFor(cacheKey: String): File? {
        val hashSuffix = cacheKey.hashCode()
            .toUInt()
            .toString(16)
        val keyDir = File(
            responseDumpDir,
            cacheKey.replace(ILLEGAL_FILENAME_CHARS, "_")
                .take(MAX_DUMP_KEY_LENGTH - KEY_HASH_SUFFIX_LENGTH) + "-$hashSuffix"
        )
        return keyDir.takeIf { it.isDirectory || it.mkdirs() || it.isDirectory }
    }

    /**
     * Rotates the archived body of a key into `previous.body`, logs the first difference with
     * the body just fetched, then writes it as `latest.body`.
     *
     * @param keyDir the dump directory of the key.
     * @param cacheKey the cache key identifying the archived payload.
     * @param url the remote URL the body was fetched from.
     * @param bodyText the raw response body to archive.
     * @return nothing.
     */
    private fun archiveLatestVersion(keyDir: File, cacheKey: String, url: String, bodyText: String) {
        val latest = File(keyDir, "latest.body")
        val previousBody = latest.takeIf(File::isFile)
            ?.readText()
        if (previousBody != null) {
            File(keyDir, "previous.body")
                .writeText(previousBody)
            logBodyDifference(cacheKey, url, previousBody, bodyText)
        }
        latest.writeText(bodyText)
    }

    /**
     * Appends a body to the `history` subdirectory of a dump directory and prunes it to the
     * [MAX_HISTORY_FILES] most recent files.
     *
     * @param keyDir the dump directory of the key.
     * @param bodyText the raw response body to archive.
     * @return the timestamp in epoch milliseconds used for the history file name.
     */
    private fun appendToHistory(keyDir: File, bodyText: String): Long {
        val historyDir = File(keyDir, "history")
        historyDir.mkdirs()
        val timestamp = Clock.System.now()
            .toEpochMilliseconds()
        var historyFile = File(historyDir, "$timestamp.body")
        var collision = 1
        while (historyFile.exists()) {
            historyFile = File(historyDir, "$timestamp-$collision.body")
            collision++
        }
        historyFile.writeText(bodyText)
        historyDir.listFiles()
            ?.sortedByDescending {
                it.nameWithoutExtension
                    .substringBefore('-')
                    .toLongOrNull() ?: 0L
            }
            ?.drop(MAX_HISTORY_FILES)
            ?.forEach(File::delete)
        return timestamp
    }

    /**
     * Deletes the dump directories whose most recent archived body is older than [DUMP_RETENTION].
     *
     * @param nowMillis the reference timestamp in epoch milliseconds.
     * @return nothing.
     */
    private fun pruneStaleDumpDirs(nowMillis: Long) {
        runCatching {
            responseDumpDir.listFiles()
                ?.filter { dir -> dir.isDirectory && isDumpDirStale(dir, nowMillis) }
                ?.forEach(File::deleteRecursively)
        }
            .onFailure { e ->
                logger.warning("Failed to prune stale response dumps: ${e.message}")
            }
    }

    /**
     * Checks whether a dump directory's latest archived body is older than [DUMP_RETENTION].
     *
     * @param dir dump directory to inspect.
     * @param nowMillis reference timestamp in epoch milliseconds.
     * @return `true` when the directory is stale and eligible for removal.
     */
    private fun isDumpDirStale(dir: File, nowMillis: Long): Boolean {
        val latest = File(dir, "latest.body")
        val lastModified = if (latest.isFile)
            latest.lastModified()
        else
            dir.lastModified()
        return nowMillis - lastModified > DUMP_RETENTION.inWholeMilliseconds
    }

    /**
     * Logs the position of the first difference between two versions of a response body.
     *
     * @param cacheKey the cache key identifying the payload.
     * @param url the remote URL the body was fetched from.
     * @param previous the body archived before this fetch.
     * @param current the body just fetched.
     * @return nothing.
     */
    private fun logBodyDifference(cacheKey: String, url: String, previous: String, current: String) {
        val firstDifference = previous.commonPrefixWith(current).length
        val context = 120
        val previousExcerpt = previous.substring(
            maxOf(0, firstDifference - context),
            minOf(previous.length, firstDifference + context)
        )
        val currentExcerpt = current.substring(
            maxOf(0, firstDifference - context),
            minOf(current.length, firstDifference + context)
        )
        logger.info(
            "Response body changed for key '$cacheKey' ($url): first difference at char " +
                "$firstDifference (previous ${previous.length} chars, current ${current.length} chars)\n" +
                "  previous: …$previousExcerpt…\n" +
                "  current : …$currentExcerpt…"
        )
    }

    /**
     * Computes the expiration timestamp of a cache entry for the given TTL.
     *
     * A TTL made of whole minutes expires on the minute boundary that many minutes after the
     * current one, so every platform refreshes its catalog at the start of a minute — before
     * the harvest persists the episodes. Any other TTL keeps the rolling `now + ttl` delay.
     *
     * @param nowMillis the reference timestamp in epoch milliseconds.
     * @param ttl the freshness duration of the cached payload.
     * @return the expiration timestamp in epoch milliseconds.
     */
    @PublishedApi
    internal fun expiryMillis(nowMillis: Long, ttl: Duration): Long {
        val ttlMillis = ttl.inWholeMilliseconds
        if (ttlMillis > 0 && ttlMillis % MINUTE_MILLIS == 0L)
            return (nowMillis / MINUTE_MILLIS + ttlMillis / MINUTE_MILLIS) * MINUTE_MILLIS
        return nowMillis + ttlMillis
    }
}
