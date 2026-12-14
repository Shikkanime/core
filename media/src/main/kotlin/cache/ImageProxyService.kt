package fr.shikkanime.media.cache

import fr.shikkanime.media.ImageConverter
import fr.shikkanime.media.ImageDimensions
import fr.shikkanime.media.ImageFormat
import fr.shikkanime.models.Image
import fr.shikkanime.models.ImageType
import org.koin.core.annotation.Single
import java.io.IOException
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit

/**
 * Transcoded image payload paired with its target [ImageFormat] and HTTP `ETag`.
 *
 * Declared as a regular class rather than a `data class` because it holds a raw [ByteArray].
 *
 * @see [ImageProxyService]
 */
class ResolvedImage(
    val bytes: ByteArray,
    val format: ImageFormat,
    val etag: String
)

/**
 * On-demand image proxy combining [ImageDiskCache], single-flight request coalescing, bounded
 * concurrent transcoding, short negative caching, and periodic TTL/LRU disk eviction.
 *
 * @param config Cache, format, concurrency, and TTL configuration.
 * @param fetcher Upstream byte fetcher used on cache misses.
 * @param startCleanupScheduler Whether to start the periodic background eviction task.
 * @see [ImageDiskCache]
 * @see [ImageProxyConfig]
 * @see [ImageConverter]
 */
@Single
class ImageProxyService(
    val config: ImageProxyConfig = ImageProxyConfig.fromEnv(),
    private val fetcher: ImageSourceFetcher = HttpImageSourceFetcher(),
    startCleanupScheduler: Boolean = true
) : AutoCloseable {
    private val diskCache = ImageDiskCache(
        cacheDir = config.cacheDir,
        ttlDays = config.ttlDays,
        maxCacheBytes = config.maxCacheBytes,
        touchIntervalMillis = config.touchIntervalMillis
    )
    private val inFlight = ConcurrentHashMap<String, CompletableFuture<ResolvedImage>>()
    private val negativeCache = ConcurrentHashMap<String, Long>()
    private val encodeSemaphore = Semaphore(config.maxConcurrentEncodes.coerceAtLeast(1))
    private val cleanupExecutor: ScheduledExecutorService? = if (startCleanupScheduler)
        startScheduler()
    else
        null

    /**
     * Resolves [image] in [ImageProxyConfig.targetFormat], serving from [ImageDiskCache] on hit
     * or fetching, resizing, and transcoding once across concurrent callers on miss.
     *
     * @param image Stored artwork metadata carrying source URL and [ImageType].
     * @param requestedWidth Optional desired display width snapped to role-specific tiers.
     * @return Resolved [ResolvedImage] ready for HTTP streaming.
     * @throws IOException If the image failed recently, cannot be fetched, or cannot be transcoded.
     * @throws IllegalArgumentException If [requestedWidth] is non-null and `<= 0`.
     * @see [ImageConverter.convert]
     * @see [targetImageDimensions]
     */
    fun resolve(image: Image, requestedWidth: Int? = null): ResolvedImage =
        resolve(image.url, image.type, requestedWidth)

    /**
     * Resolves [url] resized to [type] (or the matching width tier for [requestedWidth]) in
     * [ImageProxyConfig.targetFormat], serving from [ImageDiskCache] on hit or fetching, resizing,
     * and transcoding once across concurrent callers.
     *
     * @param url Upstream HTTP(S) source URL.
     * @param type Target [ImageType] carrying canonical dimensions.
     * @param requestedWidth Optional desired display width snapped to role-specific tiers.
     * @return Resolved [ResolvedImage] ready for HTTP streaming.
     * @throws IOException If the image failed recently, cannot be fetched, or cannot be transcoded.
     * @throws IllegalArgumentException If [requestedWidth] is non-null and `<= 0`.
     * @see [ImageConverter.convert]
     * @see [targetImageDimensions]
     */
    fun resolve(
        url: String,
        type: ImageType,
        requestedWidth: Int? = null
    ): ResolvedImage {
        val target = targetImageDimensions(type, requestedWidth)
        val format = config.targetFormat
        val key = imageCacheKey(url, type, format, requestedWidth)
        val etag = "\"${key.take(16)}\""

        diskCache.get(key, format)?.let { bytes ->
            return ResolvedImage(bytes, format, etag)
        }

        checkNegativeCache(key)
        return resolveWithSingleFlight(url, target, key, etag, format)
    }

    /**
     * Runs TTL and LRU quota eviction immediately and returns the number of deleted files.
     *
     * @param nowMillis Current epoch timestamp in milliseconds.
     * @return Number of cache files deleted.
     * @see [ImageDiskCache.evictExpiredAndOverQuota]
     */
    fun evictNow(nowMillis: Long = System.currentTimeMillis()): Int =
        diskCache.evictExpiredAndOverQuota(nowMillis)

    override fun close() {
        cleanupExecutor?.shutdownNow()
        (fetcher as? AutoCloseable)?.close()
    }

    /**
     * Rejects requests for keys that failed upstream recently until [ImageProxyConfig.negativeCacheMillis]
     * elapses.
     *
     * @param key 64-character cache key.
     * @throws IOException When [key] is still within the negative cache window.
     */
    private fun checkNegativeCache(key: String) {
        val expiresAt = negativeCache[key] ?: return
        if (System.currentTimeMillis() < expiresAt)
            throw IOException("Image temporarily unavailable")
        negativeCache.remove(key, expiresAt)
    }

    /**
     * Coalesces concurrent cache misses for the same [key] onto a single fetch-and-transcode call.
     *
     * @param url Upstream source URL.
     * @param target Target [ImageDimensions] for the resolved variant.
     * @param key 64-character cache key.
     * @param etag Quoted HTTP entity tag for the variant.
     * @param format Target [ImageFormat].
     * @return The resolved [ResolvedImage].
     */
    private fun resolveWithSingleFlight(
        url: String,
        target: ImageDimensions,
        key: String,
        etag: String,
        format: ImageFormat
    ): ResolvedImage {
        val ownedFuture = CompletableFuture<ResolvedImage>()
        val existingFuture = inFlight.putIfAbsent(key, ownedFuture)
        if (existingFuture != null)
            return awaitFuture(existingFuture)

        try {
            val resolved = fetchConvertAndStore(url, target, key, etag, format)
            ownedFuture.complete(resolved)
            return resolved
        } catch (e: Throwable) {
            ownedFuture.completeExceptionally(e)
            throw e
        } finally {
            inFlight.remove(key, ownedFuture)
        }
    }

    /**
     * Waits for an in-flight conversion owned by another thread and unwraps its failure.
     *
     * @param future In-flight [CompletableFuture].
     * @return The completed [ResolvedImage].
     */
    private fun awaitFuture(future: CompletableFuture<ResolvedImage>): ResolvedImage =
        try {
            future.get()
        } catch (e: ExecutionException) {
            throw e.cause ?: IOException("Image resolution failed", e)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            throw IOException("Interrupted while waiting for image conversion", e)
        }

    /**
     * Re-checks disk cache, downloads upstream bytes, transcodes under [encodeSemaphore], and
     * persists the result atomically.
     *
     * @param url Upstream source URL.
     * @param target Target [ImageDimensions] for resizing.
     * @param key 64-character cache key.
     * @param etag Quoted HTTP entity tag for the variant.
     * @param format Target [ImageFormat].
     * @return The newly cached [ResolvedImage].
     */
    private fun fetchConvertAndStore(
        url: String,
        target: ImageDimensions,
        key: String,
        etag: String,
        format: ImageFormat
    ): ResolvedImage {
        diskCache.get(key, format)?.let { cached ->
            return ResolvedImage(cached, format, etag)
        }

        return try {
            val rawBytes = fetcher.fetch(url)
            val converted = encodeSemaphore.withPermit {
                ImageConverter.convert(
                    sourceBytes = rawBytes,
                    targetFormat = format,
                    width = target.width,
                    height = target.height,
                    quality = config.quality
                )
            }
            diskCache.put(key, format, converted)
            negativeCache.remove(key)
            ResolvedImage(converted, format, etag)
        } catch (e: IOException) {
            negativeCache[key] = System.currentTimeMillis() + config.negativeCacheMillis
            throw e
        } catch (e: Exception) {
            negativeCache[key] = System.currentTimeMillis() + config.negativeCacheMillis
            throw IOException("Failed to convert image", e)
        }
    }

    /**
     * Executes [block] while holding one permit of this [Semaphore].
     *
     * @param block Work protected by the concurrency cap.
     * @return Result of [block].
     */
    private inline fun <T> Semaphore.withPermit(block: () -> T): T {
        acquire()
        return try {
            block()
        } finally {
            release()
        }
    }

    /**
     * Starts a daemon scheduler pruning expired and over-quota entries periodically.
     *
     * @return Running [ScheduledExecutorService].
     */
    private fun startScheduler(): ScheduledExecutorService {
        val intervalMinutes = config.cleanupIntervalMinutes.coerceAtLeast(1L)
        val executor = Executors.newSingleThreadScheduledExecutor { runnable ->
            Thread(runnable, "media-cache-evictor").apply { isDaemon = true }
        }
        executor.scheduleAtFixedRate(
            { runCatching { evictNow() } },
            1L,
            intervalMinutes,
            TimeUnit.MINUTES
        )
        return executor
    }
}
