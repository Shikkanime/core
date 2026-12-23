package fr.shikkanime.jobs.metadata

import fr.shikkanime.database.services.ApiCacheService
import fr.shikkanime.models.MetadataPlatform
import io.mockk.impl.annotations.MockK
import io.mockk.junit5.MockKExtension
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@ExtendWith(MockKExtension::class)
@DisplayName("tests for AniListClient")
class AniListClientTest {
    @MockK(relaxed = true) private lateinit var apiCacheService: ApiCacheService

    private lateinit var cache: MetadataApiCache
    private lateinit var client: AniListClient

    @BeforeEach
    fun setUp() {
        cache = MetadataApiCache(apiCacheService)
        client = AniListClient(cache)
    }

    private fun fixture(name: String): String =
        requireNotNull(javaClass.getResourceAsStream("/metadata/$name"))
            .bufferedReader()
            .readText()

    @Test
    @DisplayName("maps a search result to an external anime")
    fun `maps a search result to an external anime`() {
        // Given: the real AniList search response for "Sgt. Frog"
        val response = cache.decode<AniListPageResponse>(
            fixture("anilist_search_sergeant_keroro.json")
        )
        val media = response.data!!.page!!.media!!.first()

        // When
        val anime = media.toExternalAnime()

        // Then
        assertEquals("516", anime.id)
        assertEquals(MetadataPlatform.ANILIST, anime.platform)
        assertEquals("516", anime.externalIds[MetadataPlatform.MYANIMELIST])
        assertTrue(anime.titles.contains("Keroro Gunsou"))
        assertTrue(anime.titles.contains("Sgt. Frog"))
        assertTrue(anime.titles.contains("ケロロ軍曹"))
        assertTrue(anime.titles.contains("Sargento Keroro"))
        assertNotNull(anime.description)
        assertTrue(anime.episodeCount!! > 0)
        assertEquals(2004, anime.year)
    }

    @Test
    @DisplayName("keeps only anime relations as related ids")
    fun `keeps only anime relations as related ids`() {
        // Given
        val response = cache.decode<AniListPageResponse>(
            fixture("anilist_search_sergeant_keroro.json")
        )
        val media = response.data!!.page!!.media!!.first()

        // When
        val anime = media.toExternalAnime()

        // Then: every related id is numeric and the set is not empty
        assertTrue(anime.relatedIds.isNotEmpty())
        assertTrue(anime.relatedIds.all { it.all(Char::isDigit) })
    }
}
