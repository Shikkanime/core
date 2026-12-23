package fr.shikkanime.jobs

import fr.shikkanime.database.DatabaseManager
import fr.shikkanime.database.services.AnimeService
import fr.shikkanime.database.services.TrackedShowService
import fr.shikkanime.jobs.platforms.impl.PrimeVideoPlatform
import fr.shikkanime.jobs.services.HarvestIngestionService
import fr.shikkanime.models.Platform
import io.mockk.impl.annotations.MockK
import io.mockk.junit5.MockKExtension
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.koin.core.context.GlobalContext
import kotlin.test.assertTrue
import kotlin.uuid.Uuid


/**
 * Live end-to-end runs of the Prime Video platform against the real Prime Video web endpoints.
 *
 * Unlike the mocked unit tests, these runs exercise the whole chain: the public detail pages,
 * the season resolution, the `getDetailWidgets` pagination, the episode mapping and the
 * persistence of the harvested episodes. They require a network connection and a Prime Video
 * frontend that is not blocking the client.
 *
 * They are skipped unless the `RUN_PRIME_VIDEO_LIVE_TESTS` environment variable is set, so
 * that CI builds do not depend on the availability of the external service.
 */
@ExtendWith(MockKExtension::class)
@DisplayName("live end-to-end tests for the Prime Video platform")
class PrimeVideoPlatformLiveTest {

    companion object {
        private val koin by lazy {
            GlobalContext.getOrNull() ?: bootstrap()
        }

        private fun assumeLiveTestsEnabled() {
            assumeTrue(
                System.getenv("RUN_PRIME_VIDEO_LIVE_TESTS") == "true",
                "live tests disabled: set RUN_PRIME_VIDEO_LIVE_TESTS=true to run them"
            )
        }
    }

    @MockK(relaxed = true) private lateinit var trackedShowService: TrackedShowService

    @Test
    @DisplayName("should harvest the episodes of a tracked show from the real Prime Video API")
    fun `should harvest the episodes of a tracked show from the real Prime Video API`() =
        runTest {
            // Given
            assumeLiveTestsEnabled()
            val platform = PrimeVideoPlatform(
                client = SmartHttpClient(),
                trackedShowService = trackedShowService,
                showIdsOverride = setOf("0MNO6WKB8I3016041RSOV5NKH4")
            )

            // When
            val harvest = platform.fetchLatestEpisodes()

            // Then
            println("hasChanged=${harvest.hasChanged}, episodes=${harvest.data.size}")
            harvest.data
                .take(5)
                .forEach {
                    println(
                        "- ${it.id} | ${it.anime.localizations.single().title} | " +
                            "S${it.season}E${it.number} | ${it.audioLocales}"
                    )
                }
            assertTrue(harvest.data.isNotEmpty(), "no episode harvested from the real API")
        }

    @Test
    @DisplayName("should persist the harvested episodes through the real application bootstrap")
    fun `should persist the harvested episodes through the real application bootstrap`() =
        runTest {
            // Given: a fresh database and the platform resolved by the real dependency injection
            assumeLiveTestsEnabled()
            freshDatabase()
            koin.get<TrackedShowService>()
                .seedIfEmpty(Platform.PRIME_VIDEO, PrimeVideoPlatform.DEFAULT_SHOW_IDS)
            val platform = koin.get<PrimeVideoPlatform>()

            // When: the harvest of the real API goes through the ingestion service
            val harvest = platform.fetchLatestEpisodes()
            val saved = koin.get<HarvestIngestionService>()
                .saveAll(listOf(harvest))

            // Then: the harvested animes are persisted and readable back
            println("saved=$saved animes")
            assertTrue(saved > 0, "no anime persisted from the real harvest")

            val stored = koin.get<AnimeService>()
                .findAll()
            assertTrue(stored.isNotEmpty(), "no anime readable from the database")
            stored.take(5)
                .forEach {
                    println(
                        "- ${it.anime.id} | ${it.localizations.single().title} | " +
                            "${it.platforms.size} platform(s)"
                    )
                }
        }

    /**
     * Boots one fresh in-memory database for a single test.
     *
     * @return the connected database manager, with its schema initialized.
     */
    private fun freshDatabase(): DatabaseManager =
        DatabaseManager("jdbc:h2:mem:${Uuid.random()};DB_CLOSE_DELAY=-1")
            .apply {
                databaseWrapper.connect()
                databaseWrapper.initializeSchema()
            }
}
