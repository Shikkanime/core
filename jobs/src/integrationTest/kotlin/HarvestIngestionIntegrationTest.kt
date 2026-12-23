package fr.shikkanime.jobs

import fr.shikkanime.core.LoggerFactory
import fr.shikkanime.database.DatabaseManager
import fr.shikkanime.database.services.AnimeService
import fr.shikkanime.database.services.EpisodeService
import fr.shikkanime.jobs.builders.harvest
import fr.shikkanime.jobs.builders.harvestedAnime
import fr.shikkanime.jobs.builders.harvestedEpisode
import fr.shikkanime.jobs.builders.impl.PlatformEpisodeLocalizationMockKBuilder
import fr.shikkanime.jobs.services.HarvestIngestionService
import fr.shikkanime.models.*
import kotlinx.datetime.LocalDateTime
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.koin.core.context.GlobalContext
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.util.logging.Handler
import java.util.logging.Level
import java.util.logging.LogRecord
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.uuid.Uuid


private const val SQL_LOGGER_NAME = "org.jetbrains.exposed.SQL"
// Statement ceilings of one ingestion of a new / an already stored episode. They are a cost gate,
// not a description: any write path that adds a query without a reason fails here.
private const val CREATE_BUDGET = 17
private const val UPDATE_BUDGET = 17

/**
 * End-to-end runs of the harvest persistence against a real database.
 *
 * These tests boot the application the way its own entrypoint does and let every bean be
 * the real one, so a wiring problem surfaces here instead of during a manual run: a service
 * consumed without its transactional proxy, a query outside a transaction, a mapping reading a
 * lazy relation twice.
 * Mocked unit tests cannot see any of those.
 */
@DisplayName("integration tests for the harvest ingestion")
class HarvestIngestionIntegrationTest {

    companion object {
        private val koin by lazy {
            GlobalContext.getOrNull() ?: bootstrap()
        }
    }

    @Nested
    @DisplayName("tests for the harvest persistence through the real application bootstrap")
    inner class IngestionRunsTests {
        @Test
        @DisplayName("should persist a harvested anime through the real application bootstrap")
        fun `should persist a harvested anime through the real application bootstrap`() {
            // Given
            freshDatabase()

            // When
            val saved = koin.get<HarvestIngestionService>()
                .saveAll(listOf(harvest(true, harvestedEpisode(harvestedAnime(id = "123"), id = "3001"))))

            // Then
            assertEquals(1, saved)
            val found = koin.get<AnimeService>()
                .findByPlatformAndPlatformId(Platform.ANIMATION_DIGITAL_NETWORK, "123")

            assertNotNull(found)
            assertEquals("Title", found.localizations.single().title)
            assertEquals("https://example.test/banner.png", found.images.single().url)
        }

        @Test
        @DisplayName("should persist the episodes of a harvested anime through the real application bootstrap")
        fun `should persist the episodes of a harvested anime through the real application bootstrap`() {
            // Given
            freshDatabase()

            // When
            koin.get<HarvestIngestionService>()
                .saveAll(listOf(harvest(true, harvestedEpisode(harvestedAnime(id = "123"), id = "3001"))))

            // Then
            val anime = assertNotNull(
                koin.get<AnimeService>()
                    .findByPlatformAndPlatformId(Platform.ANIMATION_DIGITAL_NETWORK, "123")
            )
            val episode = assertNotNull(
                koin.get<EpisodeService>()
                    .findByPlatformAndPlatformId(Platform.ANIMATION_DIGITAL_NETWORK, "3001")
            )

            assertEquals(anime.anime.id, episode.episode.animeId)
            assertEquals(EpisodeType.EPISODE, episode.episode.episodeType)
            assertEquals("Episode", episode.localizations.single().title)
            assertEquals("https://example.test/episode.png", episode.images.single().url)
        }

        @Test
        @DisplayName("should persist the dubbed and the subtitled releases of an episode with their own date")
        fun `should persist the dubbed and the subtitled releases of an episode with their own date`() {
            // Given: one episode published as a subtitled video, then as a dubbed one a week later
            freshDatabase()
            val subtitled = harvestedEpisode(
                harvestedAnime(id = "123"),
                id = "3001",
                releaseDateTime = ZonedDateTime.of(2026, 1, 1, 12, 0, 0, 0, ZoneOffset.UTC),
                audioLocales = listOf(Locale.JA_JP)
            )
            val dubbed = harvestedEpisode(
                harvestedAnime(id = "123"),
                id = "3002",
                releaseDateTime = ZonedDateTime.of(2026, 1, 8, 12, 0, 0, 0, ZoneOffset.UTC),
                audioLocales = listOf(Locale.FR_FR)
            )

            // When
            koin.get<HarvestIngestionService>()
                .saveAll(listOf(harvest(true, subtitled, dubbed)))

            // Then: one episode carries both releases, each one with its own identifier and date
            val episode = assertNotNull(
                koin.get<EpisodeService>()
                    .findByPlatformAndPlatformId(Platform.ANIMATION_DIGITAL_NETWORK, "3001")
            )
            val episodes = koin.get<EpisodeService>()
                .findAllByAnimeId(requireNotNull(episode.episode.animeId))

            assertEquals(1, episodes.size)
            assertEquals(
                mapOf(
                    Locale.JA_JP to LocalDateTime(2026, 1, 1, 12, 0),
                    Locale.FR_FR to LocalDateTime(2026, 1, 8, 12, 0)
                ),
                episodes.single()
                    .releases
                    .associate { it.audioLocale to it.releaseDateTime }
            )
        }

        @Test
        @DisplayName("should update a stored episode when the same platform release is harvested again")
        fun `should update a stored episode when the same platform release is harvested again`() {
            // Given: the same platform release is harvested twice
            freshDatabase()
            val ingestion = koin.get<HarvestIngestionService>()
            val harvest = harvest(true, harvestedEpisode(harvestedAnime(id = "123"), id = "3001"))

            // When
            ingestion.saveAll(listOf(harvest))
            ingestion.saveAll(listOf(harvest))

            // Then: the episode is updated, never duplicated
            val episode = assertNotNull(
                koin.get<EpisodeService>()
                    .findByPlatformAndPlatformId(Platform.ANIMATION_DIGITAL_NETWORK, "3001")
            )
            val episodes = koin.get<EpisodeService>()
                .findAllByAnimeId(requireNotNull(episode.episode.animeId))

            assertEquals(1, episodes.size)
            assertEquals(
                "Episode",
                episodes.single()
                    .localizations
                    .single()
                    .title
            )
        }

        @Test
        @DisplayName("should persist the episode of a lower priority source without overwriting the stored text")
        fun `should persist the episode of a lower priority source without overwriting the stored text`() {
            // Given: the anime and its episode are stored from the highest priority source
            freshDatabase()
            koin.get<HarvestIngestionService>()
                .saveAll(listOf(harvest(true, harvestedEpisode(harvestedAnime(id = "123"), id = "3001"))))

            // When: a lower priority source publishes the same episode with its own text
            koin.get<HarvestIngestionService>()
                .saveAll(
                    listOf(
                        harvest(
                            true,
                            harvestedEpisode(
                                harvestedAnime(
                                    id = "456",
                                    platform = Platform.CRUNCHYROLL,
                                    image = "https://example.test/crunchyroll-banner.png"
                                ),
                                id = "4001",
                                image = "https://example.test/crunchyroll-episode.png",
                                localizations = listOf(
                                    PlatformEpisodeLocalizationMockKBuilder {
                                        country = Country.FR
                                        title = "Crunchyroll episode"
                                        description = "Crunchyroll description"
                                    }
                                        .build()
                                )
                            )
                        )
                    )
                )

            // Then: the anime keeps the ADN metadata and gains the link of the other source
            val anime = assertNotNull(
                koin.get<AnimeService>()
                    .findByPlatformAndPlatformId(Platform.ANIMATION_DIGITAL_NETWORK, "123")
            )
            val otherSourceAnime = assertNotNull(
                koin.get<AnimeService>()
                    .findByPlatformAndPlatformId(Platform.CRUNCHYROLL, "456")
            )
            assertEquals(anime.anime.id, otherSourceAnime.anime.id)
            assertEquals("Title", otherSourceAnime.localizations.single().title)
            // The stored artwork is not deleted nor overwritten by the lower priority source
            assertEquals("https://example.test/banner.png", otherSourceAnime.images.single().url)
            val episode = assertNotNull(
                koin.get<EpisodeService>()
                    .findByPlatformAndPlatformId(Platform.CRUNCHYROLL, "4001")
            )

            assertEquals(anime.anime.id, episode.episode.animeId)
            assertEquals("Episode", episode.localizations.single().title)
            assertEquals("https://example.test/episode.png", episode.images.single().url)
            assertEquals(
                setOf(Platform.ANIMATION_DIGITAL_NETWORK, Platform.CRUNCHYROLL),
                episode.releases
                    .map(EpisodeRelease::platform)
                    .toSet()
            )
        }

        @Test
        @DisplayName("should take the episode metadata of the best source when it arrives after a lower priority one")
        fun `should take the episode metadata of the best source when it arrives after a lower priority one`() {
            // Given: a lower priority source is stored first
            freshDatabase()
            koin.get<HarvestIngestionService>()
                .saveAll(
                    listOf(
                        harvest(
                            true,
                            harvestedEpisode(
                                harvestedAnime(
                                    id = "456",
                                    platform = Platform.CRUNCHYROLL,
                                    image = "https://example.test/crunchyroll-banner.png"
                                ),
                                id = "4001",
                                image = "https://example.test/crunchyroll-episode.png",
                                duration = 1200
                            )
                        )
                    )
                )

            // When: the highest priority source publishes the same episode
            koin.get<HarvestIngestionService>()
                .saveAll(
                    listOf(
                        harvest(
                            true,
                            harvestedEpisode(harvestedAnime(id = "123"), id = "3001", duration = 1440)
                        )
                    )
                )

            // Then: the episode carries both releases and the metadata of ADN
            val episode = assertNotNull(
                koin.get<EpisodeService>()
                    .findByPlatformAndPlatformId(Platform.CRUNCHYROLL, "4001")
            )

            assertEquals(1440, episode.episode.duration)
            assertEquals("https://example.test/episode.png", episode.images.single().url)
            assertEquals(
                setOf(Platform.ANIMATION_DIGITAL_NETWORK, Platform.CRUNCHYROLL),
                episode.releases
                    .map(EpisodeRelease::platform)
                    .toSet()
            )
            val anime = assertNotNull(
                koin.get<AnimeService>()
                    .findByPlatformAndPlatformId(Platform.ANIMATION_DIGITAL_NETWORK, "123")
            )
            assertEquals(
                setOf(Platform.ANIMATION_DIGITAL_NETWORK, Platform.CRUNCHYROLL),
                anime.platforms
                    .map(AnimePlatform::platform)
                    .toSet()
            )
            assertEquals("https://example.test/banner.png", anime.images.single().url)
        }

        @Test
        @DisplayName("should update the stored anime when the same platform link is harvested again")
        fun `should update the stored anime when the same platform link is harvested again`() {
            // Given: the platform link is already stored from a previous harvest
            freshDatabase()
            koin.get<AnimeService>()
                .save(
                    harvestedAnime(id = "456")
                        .toModel()
                )
            val ingestion = koin.get<HarvestIngestionService>()

            // When
            ingestion.saveAll(
                listOf(
                    harvest(
                        true,
                        harvestedEpisode(
                            harvestedAnime(title = "Title (2024)", id = "456"),
                            id = "5001"
                        )
                    )
                )
            )

            // Then
            val found = koin.get<AnimeService>()
                .findByPlatformAndPlatformId(Platform.ANIMATION_DIGITAL_NETWORK, "456")

            assertNotNull(found)
            // The rules absorb a year in parentheses: same normalized title, so the row is updated
            assertEquals("Title (2024)", found.localizations.single().title)
            val storedAnimes = koin.get<AnimeService>()
                .findAll()
            assertEquals(1, storedAnimes.size)
        }

        @Test
        @DisplayName("should create a second anime when the identity name changes")
        fun `should create a second anime when the identity name changes`() {
            // Given: the platform link is already stored under its identity name
            freshDatabase()
            koin.get<AnimeService>()
                .save(
                    harvestedAnime(id = "789")
                        .toModel()
                )
            val ingestion = koin.get<HarvestIngestionService>()

            // When
            ingestion.saveAll(
                listOf(
                    harvest(
                        true,
                        harvestedEpisode(
                            harvestedAnime(title = "Renamed", id = "789"),
                            id = "7001"
                        )
                    )
                )
            )

            // Then: a rename is a new identity name, so a new anime - both are kept and may be merged
            val storedAnimes = koin.get<AnimeService>()
                .findAll()
            assertEquals(2, storedAnimes.size)
        }

        @Test
        @DisplayName("should merge animes whose titles differ only by case in the same harvest")
        fun `should merge animes whose titles differ only by case in the same harvest`() {
            // Given: two platforms publish the same anime with different casing in one harvest
            freshDatabase()
            val adnEpisode = harvestedEpisode(
                harvestedAnime(id = "123", title = "Rilakkuma"),
                id = "3001"
            )
            val crunchyrollEpisode = harvestedEpisode(
                harvestedAnime(id = "456", platform = Platform.CRUNCHYROLL, title = "RILAKKUMA"),
                id = "4001"
            )

            // When
            val saved = koin.get<HarvestIngestionService>()
                .saveAll(listOf(harvest(true, adnEpisode, crunchyrollEpisode)))

            // Then: one anime and one episode carry both platform links and releases
            assertEquals(1, saved)
            val storedAnimes = koin.get<AnimeService>()
                .findAll()
            assertEquals(1, storedAnimes.size)
            val anime = storedAnimes.single()
            assertEquals("Rilakkuma", anime.anime.normalizedTitle)
            assertEquals(
                setOf(Platform.ANIMATION_DIGITAL_NETWORK, Platform.CRUNCHYROLL),
                anime.platforms
                    .map(AnimePlatform::platform)
                    .toSet()
            )
            val episodes = koin.get<EpisodeService>()
                .findAllByAnimeId(requireNotNull(anime.anime.id))
            assertEquals(1, episodes.size)
            assertEquals(
                setOf("3001", "4001"),
                episodes.single()
                    .releases
                    .map(EpisodeRelease::platformId)
                    .toSet()
            )
        }

        @Test
        @DisplayName("should merge animes whose titles differ only by case across harvests")
        fun `should merge animes whose titles differ only by case across harvests`() {
            // Given: the lower priority source is stored first in uppercase
            freshDatabase()
            val ingestion = koin.get<HarvestIngestionService>()
            val crunchyrollEpisode = harvestedEpisode(
                harvestedAnime(id = "456", platform = Platform.CRUNCHYROLL, title = "RILAKKUMA"),
                id = "4001"
            )
            val adnEpisode = harvestedEpisode(
                harvestedAnime(id = "123", title = "Rilakkuma"),
                id = "3001"
            )

            // When: the higher priority source arrives in a subsequent harvest
            ingestion.saveAll(listOf(harvest(true, crunchyrollEpisode)))
            ingestion.saveAll(listOf(harvest(true, adnEpisode)))

            // Then: the existing row is reused, upgraded to ADN casing, and carries both releases
            val storedAnimes = koin.get<AnimeService>()
                .findAll()
            assertEquals(1, storedAnimes.size)
            val anime = storedAnimes.single()
            assertEquals("Rilakkuma", anime.anime.normalizedTitle)
            assertEquals(
                setOf(Platform.ANIMATION_DIGITAL_NETWORK, Platform.CRUNCHYROLL),
                anime.platforms
                    .map(AnimePlatform::platform)
                    .toSet()
            )
            val episodes = koin.get<EpisodeService>()
                .findAllByAnimeId(requireNotNull(anime.anime.id))
            assertEquals(1, episodes.size)
            assertEquals(
                setOf("3001", "4001"),
                episodes.single()
                    .releases
                    .map(EpisodeRelease::platformId)
                    .toSet()
            )
        }

        @Test
        @DisplayName("should merge original and dubbed Crunchyroll releases keeping original metadata")
        fun `should merge original and dubbed Crunchyroll releases keeping original metadata`() {
            // Given: the Chinese dub appears before the Japanese original in the same harvest
            freshDatabase()
            val anime = harvestedAnime(
                id = "GT00374496",
                platform = Platform.CRUNCHYROLL,
                title = "Paw & Palaces"
            )
            val chineseDub = harvestedEpisode(
                anime = anime,
                id = "GE00385727ZHCN",
                season = 1,
                number = 13,
                duration = 1162,
                image = "https://example.test/zh-cn.png",
                audioLocales = listOf(Locale.ZH_CN),
                localizations = listOf(
                    PlatformEpisodeLocalizationMockKBuilder {
                        country = Country.FR
                        title = "Episode CN"
                        description = "Description CN"
                    }
                        .build()
                ),
                isOriginal = false
            )
            val japaneseOriginal = harvestedEpisode(
                anime = anime,
                id = "GE00375153JAJP",
                season = 1,
                number = 13,
                duration = 1138,
                image = "https://example.test/ja-jp.png",
                audioLocales = listOf(Locale.JA_JP),
                localizations = listOf(
                    PlatformEpisodeLocalizationMockKBuilder {
                        country = Country.FR
                        title = "Episode JP"
                        description = "Description JP"
                    }
                        .build()
                ),
                isOriginal = true
            )

            // When
            koin.get<HarvestIngestionService>()
                .saveAll(listOf(harvest(true, chineseDub, japaneseOriginal)))

            // Then: one canonical S1E13 carries both releases and keeps the Japanese metadata
            val storedAnime = assertNotNull(
                koin.get<AnimeService>()
                    .findByPlatformAndPlatformId(Platform.CRUNCHYROLL, "GT00374496")
            )
            val episodes = koin.get<EpisodeService>()
                .findAllByAnimeId(requireNotNull(storedAnime.anime.id))

            assertEquals(1, episodes.size)
            val episode = episodes.single()
            assertEquals(1, episode.episode.season)
            assertEquals(13, episode.episode.number)
            assertEquals(1138, episode.episode.duration)
            assertEquals("https://example.test/ja-jp.png", episode.images.single().url)
            assertEquals("Episode JP", episode.localizations.single().title)
            assertEquals(
                mapOf(
                    "GE00375153JAJP" to Locale.JA_JP,
                    "GE00385727ZHCN" to Locale.ZH_CN
                ),
                episode.releases.associate { it.platformId to it.audioLocale }
            )
        }

        @Test
        @DisplayName("should migrate a season 2 dub onto an existing season 1 episode safely")
        fun `should migrate a season 2 dub onto an existing season 1 episode safely`() {
            // Given: the pre-fix state with Japanese on season 1 and Chinese erroneously on season 2
            freshDatabase()
            val ingestion = koin.get<HarvestIngestionService>()
            val episodeService = koin.get<EpisodeService>()
            val anime = harvestedAnime(
                id = "GT00374496",
                platform = Platform.CRUNCHYROLL,
                title = "Paw & Palaces"
            )
            val japaneseOriginal = harvestedEpisode(
                anime = anime,
                id = "GE00375153JAJP",
                season = 1,
                number = 13,
                duration = 1138,
                image = "https://example.test/ja-jp.png",
                audioLocales = listOf(Locale.JA_JP),
                localizations = listOf(
                    PlatformEpisodeLocalizationMockKBuilder {
                        country = Country.FR
                        title = "Episode JP"
                        description = "Description JP"
                    }
                        .build()
                ),
                isOriginal = true
            )
            val misclassifiedSeason2Dub = harvestedEpisode(
                anime = anime,
                id = "GE00385727ZHCN",
                season = 2,
                number = 13,
                duration = 1162,
                image = "https://example.test/zh-cn.png",
                audioLocales = listOf(Locale.ZH_CN),
                localizations = listOf(
                    PlatformEpisodeLocalizationMockKBuilder {
                        country = Country.FR
                        title = "Episode CN"
                        description = "Description CN"
                    }
                        .build()
                ),
                isOriginal = false
            )
            ingestion.saveAll(listOf(harvest(true, japaneseOriginal, misclassifiedSeason2Dub)))

            val storedSeason1 = assertNotNull(
                episodeService.findByPlatformAndPlatformId(Platform.CRUNCHYROLL, "GE00375153JAJP")
            )
            val storedSeason2 = assertNotNull(
                episodeService.findByPlatformAndPlatformId(Platform.CRUNCHYROLL, "GE00385727ZHCN")
            )
            val season2Id = requireNotNull(storedSeason2.episode.id)

            // When: the Chinese dub is re-harvested with its corrected canonical season 1
            val correctedSeason1Dub = harvestedEpisode(
                anime = anime,
                id = "GE00385727ZHCN",
                season = 1,
                number = 13,
                duration = 1162,
                image = "https://example.test/zh-cn.png",
                audioLocales = listOf(Locale.ZH_CN),
                localizations = listOf(
                    PlatformEpisodeLocalizationMockKBuilder {
                        country = Country.FR
                        title = "Episode CN"
                        description = "Description CN"
                    }
                        .build()
                ),
                isOriginal = false
            )
            ingestion.saveAll(listOf(harvest(true, correctedSeason1Dub)))

            // Then: no unique constraint violation, S2 orphan is deleted, S1 holds both releases
            val episodes = episodeService.findAllByAnimeId(requireNotNull(storedSeason1.episode.animeId))
            assertEquals(1, episodes.size)
            val merged = episodes.single()
            assertEquals(storedSeason1.episode.id, merged.episode.id)
            assertEquals(1, merged.episode.season)
            assertEquals(13, merged.episode.number)
            assertEquals(1138, merged.episode.duration)
            assertEquals("https://example.test/ja-jp.png", merged.images.single().url)
            assertEquals("Episode JP", merged.localizations.single().title)
            assertEquals(
                mapOf(
                    "GE00375153JAJP" to Locale.JA_JP,
                    "GE00385727ZHCN" to Locale.ZH_CN
                ),
                merged.releases.associate { it.platformId to it.audioLocale }
            )
            assertNull(episodeService.findById(season2Id))
        }
    }

    @Nested
    @DisplayName("tests for the number of statements of one ingestion")
    inner class StatementCountTests {
        @Test
        @DisplayName("should create an anime and its episode within the statement budget")
        fun `should create an anime and its episode within the statement budget`() {
            // Given
            freshDatabase()

            // When
            val statements = countStatements {
                koin.get<HarvestIngestionService>()
                    .saveAll(listOf(harvest(true, harvestedEpisode(harvestedAnime(), id = "3001"))))
            }

            // Then
            assertTrue(statements <= CREATE_BUDGET)
        }

        @Test
        @DisplayName("should update an anime and its episode within the statement budget")
        fun `should update an anime and its episode within the statement budget`() {
            // Given: the anime and its episode are stored
            freshDatabase()
            val ingestion = koin.get<HarvestIngestionService>()
            ingestion.saveAll(
                listOf(harvest(true, harvestedEpisode(harvestedAnime(), id = "3001", duration = 1200)))
            )

            // When: the same release is harvested again with a new duration
            val statements = countStatements {
                ingestion.saveAll(
                    listOf(harvest(true, harvestedEpisode(harvestedAnime(), id = "3001", duration = 1500)))
                )
            }

            // Then
            assertTrue(statements <= UPDATE_BUDGET)
        }

        @Test
        @DisplayName("should persist and merge age rating, genres, and platform urls")
        fun `should persist and merge age rating genres and platform urls`() {
            // Given: Crunchyroll stores first with age rating, then Prime joins with extra genres
            freshDatabase()
            val ingestion = koin.get<HarvestIngestionService>()
            val crunchyroll = harvestedAnime(
                id = "GP5HJ84D2",
                title = "TOUGEN ANKI",
                platform = Platform.CRUNCHYROLL,
                url = "https://www.crunchyroll.com/fr/series/GP5HJ84D2/tougen-anki",
                ageRating = AgeRating.AGE_16,
                genres = setOf(Genre.ACTION, Genre.SUPERNATURAL)
            )
            val prime = harvestedAnime(
                id = "0LT5I796GDNEXFC0NA9A653MJR",
                title = "TOUGEN ANKI",
                platform = Platform.PRIME_VIDEO,
                url = "https://www.primevideo.com/-/fr/detail/0LT5I796GDNEXFC0NA9A653MJR",
                ageRating = AgeRating.AGE_18,
                genres = setOf(Genre.FANTASY, Genre.HORROR)
            )

            // When
            ingestion.saveAll(listOf(harvest(true, harvestedEpisode(crunchyroll, id = "CR1"))))
            ingestion.saveAll(listOf(harvest(true, harvestedEpisode(prime, id = "PV1"))))

            // Then
            val stored = assertNotNull(
                koin.get<AnimeService>()
                    .findByNormalizedTitle("tougen anki")
            )
            assertEquals(AgeRating.AGE_16, stored.ageRating)
            assertEquals(
                setOf(Genre.ACTION, Genre.SUPERNATURAL, Genre.FANTASY, Genre.HORROR),
                stored.genres
            )
            assertEquals(
                mapOf(
                    Platform.CRUNCHYROLL to "https://www.crunchyroll.com/fr/series/GP5HJ84D2/tougen-anki",
                    Platform.PRIME_VIDEO to "https://www.primevideo.com/-/fr/detail/0LT5I796GDNEXFC0NA9A653MJR"
                ),
                stored.platforms.associate { it.platform to it.url }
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

    /**
     * Counts the SQL statements Exposed executes inside [block].
     *
     * The count is read from the `org.jetbrains.exposed.SQL` logger the framework already uses to
     * trace statements, so it measures what the database really receives, not what the code calls.
     *
     * @param block operation whose statements are counted.
     * @return the number of statements executed by the block.
     */
    private fun countStatements(block: () -> Unit): Int {
        val logger = LoggerFactory.getLogger(SQL_LOGGER_NAME)
        val handler = object : Handler() {
            var statements = 0

            override fun publish(record: LogRecord) {
                statements++
            }

            override fun flush() = Unit

            override fun close() = Unit
        }
        handler.level = Level.ALL
        logger.addHandler(handler)

        try {
            block()
        } finally {
            logger.removeHandler(handler)
        }

        return handler.statements
    }
}
