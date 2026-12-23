package fr.shikkanime.jobs.metadata

import fr.shikkanime.core.TimeUtils
import fr.shikkanime.database.services.ApiCacheService
import fr.shikkanime.models.ApiCacheEntry
import fr.shikkanime.models.MetadataPlatform
import io.mockk.every
import io.mockk.impl.annotations.InjectMockKs
import io.mockk.impl.annotations.MockK
import io.mockk.junit5.MockKExtension
import io.mockk.verify
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDateTime
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours

@ExtendWith(MockKExtension::class)
@DisplayName("tests for MetadataApiCache")
class MetadataApiCacheTest {
    @MockK private lateinit var apiCacheService: ApiCacheService

    @InjectMockKs private lateinit var cache: MetadataApiCache

    @Test
    @DisplayName("returns the cached body while the entry is fresh")
    fun `returns the cached body while the entry is fresh`() {
        // Given
        val entry = ApiCacheEntry(
            id = null, createdAt = TimeUtils.now(), updatedAt = null,
            key = "k", body = "cached-body"
        )
        every { apiCacheService.findByKey("k") } returns entry

        // When
        val body = runBlocking { cache.getOrPut("k", 7.days) { "fetched" } }

        // Then
        assertEquals("cached-body", body)
        verify(exactly = 0) { apiCacheService.save(any()) }
    }

    @Test
    @DisplayName("fetches and stores the body when the entry is stale")
    fun `fetches and stores the body when the entry is stale`() {
        // Given
        val stale = ApiCacheEntry(
            id = null,
            createdAt = LocalDateTime(2000, 1, 1, 0, 0),
            updatedAt = null,
            key = "k", body = "old-body"
        )
        every { apiCacheService.findByKey("k") } returns stale
        every { apiCacheService.save(any()) } answers { firstArg() }

        // When
        val body = runBlocking { cache.getOrPut("k", 7.days) { "fetched-body" } }

        // Then
        assertEquals("fetched-body", body)
        verify { apiCacheService.save(match { it.key == "k" && it.body == "fetched-body" }) }
    }

    @Test
    @DisplayName("fetches and stores the body on cache miss")
    fun `fetches and stores the body on cache miss`() {
        // Given
        every { apiCacheService.findByKey("k") } returns null
        every { apiCacheService.save(any()) } answers { firstArg() }

        // When
        val body = runBlocking { cache.getOrPut("k", 1.hours) { "fetched-body" } }

        // Then
        assertEquals("fetched-body", body)
        verify { apiCacheService.save(any()) }
    }

    @Test
    @DisplayName("builds a bounded cache key")
    fun `builds a bounded cache key`() {
        // When
        val key = cache.key(
            MetadataPlatform.ANILIST, "search",
            "a very long title ".repeat(40)
        )

        // Then
        assertTrue(key.length <= 512)
        assertTrue(key.startsWith("anilist:search:"))
    }
}
