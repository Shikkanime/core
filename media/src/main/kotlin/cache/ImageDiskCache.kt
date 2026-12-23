package fr.shikkanime.media.cache

import fr.shikkanime.media.ImageFormat
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.FileTime
import java.util.UUID
import java.util.concurrent.TimeUnit

private const val TEMP_STALE_MILLIS = 300_000L
private const val TEMP_MARKER = ".tmp."
private const val HIGH_WATER_NUMERATOR = 8L
private const val HIGH_WATER_DENOMINATOR = 10L
private val SAFE_KEY_REGEX = Regex("""^[0-9a-f]{64}$""")

/**
 * Bounded disk cache for transcoded artwork with idle TTL and LRU quota eviction.
 *
 * Cache files are keyed strictly by lowercase SHA-256 hex digest and [ImageFormat.extension],
 * written atomically via temporary files, and touched lazily on reads so eviction tracks real
 * access recency without excessive disk metadata writes.
 *
 * @param cacheDir Root directory storing cached image files.
 * @param ttlDays Maximum idle age in days since last access before eviction.
 * @param maxCacheBytes Maximum total disk budget in bytes before LRU pruning runs.
 * @param touchIntervalMillis Minimum interval between `mtime` updates on cache hits.
 */
class ImageDiskCache(
    private val cacheDir: Path,
    private val ttlDays: Long,
    private val maxCacheBytes: Long,
    private val touchIntervalMillis: Long = 3_600_000L
) {
    private data class CachedEntry(
        val path: Path,
        val size: Long,
        val lastModifiedMillis: Long
    )

    private val ttlMillis = TimeUnit.DAYS.toMillis(ttlDays.coerceAtLeast(1L))
    private val highWaterBytes = (maxCacheBytes * HIGH_WATER_NUMERATOR) / HIGH_WATER_DENOMINATOR

    /**
     * Reads cached bytes for [key] and [format], updating `mtime` when older than
     * [touchIntervalMillis].
     *
     * @param key 64-character lowercase SHA-256 cache key.
     * @param format Target [ImageFormat] matching the cached file extension.
     * @param nowMillis Current epoch timestamp in milliseconds.
     * @return Cached image bytes, or `null` on a cache miss.
     */
    fun get(
        key: String,
        format: ImageFormat,
        nowMillis: Long = System.currentTimeMillis()
    ): ByteArray? {
        val path = entryPath(key, format)
        if (!Files.isRegularFile(path))
            return null

        return try {
            val bytes = Files.readAllBytes(path)
            touchIfStale(path, nowMillis)
            bytes
        } catch (_: IOException) {
            null
        }
    }

    /**
     * Atomically writes [bytes] to the cache slot identified by [key] and [format].
     *
     * @param key 64-character lowercase SHA-256 cache key.
     * @param format Target [ImageFormat] matching the cached file extension.
     * @param bytes Transcoded image bytes to persist.
     */
    fun put(key: String, format: ImageFormat, bytes: ByteArray) {
        Files.createDirectories(cacheDir)
        val target = entryPath(key, format)
        val temp = cacheDir.resolve("${target.fileName}$TEMP_MARKER${UUID.randomUUID()}")

        try {
            Files.write(temp, bytes)
            moveAtomically(temp, target)
        } finally {
            Files.deleteIfExists(temp)
        }
    }

    /**
     * Removes orphaned temporary files, entries older than [ttlDays], and least-recently-used
     * files while total disk usage exceeds [maxCacheBytes].
     *
     * @param nowMillis Current epoch timestamp in milliseconds.
     * @return Total number of files deleted from [cacheDir].
     */
    fun evictExpiredAndOverQuota(nowMillis: Long = System.currentTimeMillis()): Int {
        if (!Files.isDirectory(cacheDir))
            return 0

        var deleted = 0
        val retained = mutableListOf<CachedEntry>()

        Files.list(cacheDir)
            .use { stream ->
                for (path in stream) {
                    if (!Files.isRegularFile(path))
                        continue

                    if (shouldDeleteOnScan(path, nowMillis)) {
                        if (deleteQuietly(path))
                            deleted++
                        continue
                    }

                    retained += readEntry(path) ?: continue
                }
            }

        return deleted + evictOverQuota(retained)
    }

    /**
     * Resolves a validated cache file path from [key] and [format].
     *
     * @param key 64-character lowercase SHA-256 cache key.
     * @param format Target [ImageFormat].
     * @return Resolved [Path] inside [cacheDir].
     */
    private fun entryPath(key: String, format: ImageFormat): Path {
        require(SAFE_KEY_REGEX.matches(key)) { "Invalid image cache key" }
        return cacheDir.resolve("$key.${format.extension}")
    }

    /**
     * Refreshes the file modification timestamp at most once per [touchIntervalMillis].
     *
     * @param path Cached file path.
     * @param nowMillis Current epoch timestamp in milliseconds.
     */
    private fun touchIfStale(path: Path, nowMillis: Long) {
        val lastModified = Files.getLastModifiedTime(path)
            .toMillis()
        if (nowMillis - lastModified >= touchIntervalMillis)
            Files.setLastModifiedTime(path, FileTime.fromMillis(nowMillis))
    }

    /**
     * Moves [source] to [target] atomically when supported by the filesystem.
     *
     * @param source Temporary file path.
     * @param target Final cache entry path.
     */
    private fun moveAtomically(source: Path, target: Path) {
        try {
            Files.move(source, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING)
        }
    }

    /**
     * Determines whether [path] should be deleted during the scan pass (stale `.tmp.` or expired TTL).
     *
     * @param path Candidate file inside [cacheDir].
     * @param nowMillis Current epoch timestamp in milliseconds.
     * @return `true` when the file is an expired cache entry or an orphaned temp file.
     */
    private fun shouldDeleteOnScan(path: Path, nowMillis: Long): Boolean {
        val lastModified = Files.getLastModifiedTime(path)
            .toMillis()
        val age = nowMillis - lastModified
        val name = path.fileName.toString()

        if (TEMP_MARKER in name)
            return age > TEMP_STALE_MILLIS

        return age > ttlMillis
    }

    /**
     * Reads metadata for a retained cache entry, returning `null` if the file vanished concurrently.
     *
     * @param path Cached file path.
     * @return [CachedEntry] snapshot, or `null` on I/O failure.
     */
    private fun readEntry(path: Path): CachedEntry? =
        try {
            CachedEntry(
                path = path,
                size = Files.size(path),
                lastModifiedMillis = Files.getLastModifiedTime(path)
                    .toMillis()
            )
        } catch (_: IOException) {
            null
        }

    /**
     * Prunes the oldest entries in [entries] when their combined size exceeds [maxCacheBytes].
     *
     * @param entries Currently retained cache entries.
     * @return Number of evicted files.
     */
    private fun evictOverQuota(entries: MutableList<CachedEntry>): Int {
        var totalSize = entries.sumOf(CachedEntry::size)
        if (totalSize <= maxCacheBytes)
            return 0

        entries.sortBy(CachedEntry::lastModifiedMillis)
        var deleted = 0

        for ((path, size) in entries) {
            if (totalSize <= highWaterBytes)
                break
            if (deleteQuietly(path)) {
                totalSize -= size
                deleted++
            }
        }

        return deleted
    }

    /**
     * Deletes [path] without throwing on concurrent removal or permission errors.
     *
     * @param path File path to delete.
     * @return `true` if a file was deleted.
     */
    private fun deleteQuietly(path: Path): Boolean =
        try {
            Files.deleteIfExists(path)
        } catch (_: IOException) {
            false
        }
}
