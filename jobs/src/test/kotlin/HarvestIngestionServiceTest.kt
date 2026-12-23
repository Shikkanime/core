package fr.shikkanime.jobs

import fr.shikkanime.core.TimeUtils
import fr.shikkanime.database.builders.impl.*
import fr.shikkanime.database.services.AnimeService
import fr.shikkanime.database.services.EpisodeService
import fr.shikkanime.jobs.builders.harvest
import fr.shikkanime.jobs.builders.harvestedAnime
import fr.shikkanime.jobs.builders.harvestedEpisode
import fr.shikkanime.jobs.services.HarvestIngestionService
import fr.shikkanime.models.*
import io.mockk.every
import io.mockk.impl.annotations.InjectMockKs
import io.mockk.impl.annotations.MockK
import io.mockk.junit5.MockKExtension
import io.mockk.slot
import io.mockk.verify
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.extension.ExtendWith
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.uuid.Uuid


@ExtendWith(MockKExtension::class)
@DisplayName("tests for the harvest ingestion service")
class HarvestIngestionServiceTest {
    @MockK private lateinit var animeService: AnimeService
    @MockK private lateinit var episodeService: EpisodeService

    @InjectMockKs private lateinit var ingestionService: HarvestIngestionService

    private val persistedAnimeId = Uuid.random()

    @BeforeEach
    fun setUp() {
        // By default the harvested episode is unknown to the persistence
        every { episodeService.findByPlatformAndPlatformId(any(), any()) } returns null
        every {
            episodeService.findByAnimeIdSeasonEpisodeTypeAndNumber(any(), any(), any(), any())
        } returns null
    }

    /**
     * Returns the aggregate as the persistence would return it: with the identifier of the saved row.
     *
     * @param anime aggregate passed to the persistence.
     * @return the aggregate carrying the identifier of the row just persisted.
     * @see [AnimeWithChildren]
     */
    private fun stored(anime: AnimeWithChildren): AnimeWithChildren =
        anime.copy(anime = anime.anime.copy(id = anime.anime.id ?: persistedAnimeId))

    /**
     * Builds a stored episode already published by the given platform.
     *
     * @param sourcePlatform streaming platform owning the stored release.
     * @param animeId identifier of the parent anime.
     * @param season season number of the stored episode.
     * @param number episode number of the stored episode.
     * @param duration duration in seconds of the stored episode.
     * @param platformId platform release identifier of the stored episode.
     * @return the stored episode aggregate.
     * @see [EpisodeWithChildren]
     */
    private fun storedEpisode(
        sourcePlatform: Platform,
        animeId: Uuid = persistedAnimeId,
        season: Int = 1,
        number: Int = 1,
        duration: Long = 1200,
        platformId: String = "stored-${sourcePlatform.name}"
    ): EpisodeWithChildren =
        EpisodeWithChildrenMockKBuilder {
            episode = EpisodeMockKBuilder {
                id = Uuid.random()
                this.animeId = animeId
                this.season = season
                this.number = number
                episodeType = EpisodeType.EPISODE
                releaseDateTime = TimeUtils.now()
                this.duration = duration
            }
                .build()
            releases = listOf(
                EpisodeReleaseMockKBuilder {
                    platform = sourcePlatform
                    this.platformId = platformId
                }
                    .build()
            )
        }
            .build()

    @Nested
    @DisplayName("tests for the 'saveAll' method")
    inner class SaveAllTests {
        @Test
        @DisplayName("should save a new anime when no stored anime carries the identity name")
        fun `should save a new anime when no stored anime carries the identity name`() {
            // Given
            every { animeService.findAllByNormalizedTitles(any()) } returns emptyMap()
            every { episodeService.save(any()) } returns EpisodeWithChildrenMockKBuilder()
                .build()
            val saved = slot<AnimeWithChildren>()
            every { animeService.save(capture(saved)) } answers { stored(firstArg()) }

            // When
            ingestionService.saveAll(listOf(harvest(true, harvestedEpisode(harvestedAnime()))))

            // Then
            assertEquals("123", saved.captured.platforms.single().platformId)
        }

        @Test
        @DisplayName("should reuse the stored anime identifier when one carries the identity name")
        fun `should reuse the stored anime identifier when one carries the identity name`() {
            // Given
            val existing = AnimeWithChildrenMockKBuilder {
                anime = AnimeMockKBuilder { id = Uuid.random() }

                    .build()
                platforms = listOf(
                    AnimePlatformMockKBuilder { platform = Platform.ANIMATION_DIGITAL_NETWORK }

                        .build()
                )
            }
                .build()
            every { animeService.findAllByNormalizedTitles(any()) } returns mapOf("Title" to existing)
            every { episodeService.save(any()) } returns EpisodeWithChildrenMockKBuilder()
                .build()
            val saved = slot<AnimeWithChildren>()
            every { animeService.save(capture(saved)) } answers { stored(firstArg()) }

            // When
            ingestionService.saveAll(listOf(harvest(true, harvestedEpisode(harvestedAnime()))))

            // Then
            assertEquals(existing.anime.id, saved.captured.anime.id)
        }

        @Test
        @DisplayName("should persist every source link but keep the stored anime metadata")
        fun `should persist every source link but keep the stored anime metadata`() {
            // Given: an anime already stored from the highest priority source
            val existing = AnimeWithChildrenMockKBuilder {
                anime = AnimeMockKBuilder { id = Uuid.random() }

                    .build()
                platforms = listOf(
                    AnimePlatformMockKBuilder { platform = Platform.ANIMATION_DIGITAL_NETWORK }

                        .build()
                )
            }
                .build()
            every { animeService.findAllByNormalizedTitles(any()) } returns mapOf("Title" to existing)
            val savedAnime = slot<AnimeWithChildren>()
            every { animeService.save(capture(savedAnime)) } answers { stored(firstArg()) }
            val savedEpisode = slot<EpisodeWithChildren>()
            every { episodeService.save(capture(savedEpisode)) } returns EpisodeWithChildrenMockKBuilder()
                .build()

            val lowerPriority = harvestedAnime(id = "456", platform = Platform.CRUNCHYROLL)

            // When
            ingestionService.saveAll(listOf(harvest(true, harvestedEpisode(lowerPriority, id = "4001"))))

            // Then: the metadata is kept, but the source link and the episode are persisted
            assertEquals(existing.anime.id, savedAnime.captured.anime.id)
            assertTrue(savedAnime.captured.localizations.isEmpty())
            assertTrue(savedAnime.captured.images.isEmpty())
            assertEquals("456", savedAnime.captured.platforms.single().platformId)
            assertEquals(existing.anime.id, savedEpisode.captured.episode.animeId)
            assertEquals("4001", savedEpisode.captured.releases.single().platformId)
        }

        @Test
        @DisplayName("should map the harvested children to the stored aggregate")
        fun `should map the harvested children to the stored aggregate`() {
            // Given
            every { animeService.findAllByNormalizedTitles(any()) } returns emptyMap()
            every { episodeService.save(any()) } returns EpisodeWithChildrenMockKBuilder()
                .build()
            val saved = slot<AnimeWithChildren>()
            every { animeService.save(capture(saved)) } answers { stored(firstArg()) }

            // When
            ingestionService.saveAll(listOf(harvest(true, harvestedEpisode(harvestedAnime()))))

            // Then
            val anime = saved.captured
            val localization = anime.localizations.single()
            assertEquals(Country.FR.defaultLocale, localization.locale)
            assertEquals("Title", localization.title)
            assertEquals("Description", localization.description)
            assertEquals(ImageType.BANNER, anime.images.single().type)
            assertEquals(Platform.ANIMATION_DIGITAL_NETWORK, anime.platforms.single().platform)
        }

        @Test
        @DisplayName("should persist the episode of the harvested anime")
        fun `should persist the episode of the harvested anime`() {
            // Given
            every { animeService.findAllByNormalizedTitles(any()) } returns emptyMap()
            every { animeService.save(any()) } answers { stored(firstArg()) }
            val saved = slot<EpisodeWithChildren>()
            every { episodeService.save(capture(saved)) } returns EpisodeWithChildrenMockKBuilder()
                .build()

            // When
            ingestionService.saveAll(listOf(harvest(true, harvestedEpisode(harvestedAnime(), id = "3001"))))

            // Then
            val episode = saved.captured
            assertEquals(persistedAnimeId, episode.episode.animeId)
            assertEquals(1, episode.episode.season)
            assertEquals(1, episode.episode.number)
            assertEquals(EpisodeType.EPISODE, episode.episode.episodeType)
            assertEquals("3001", episode.releases.single().platformId)
            assertEquals(Country.FR.defaultLocale, episode.localizations.single().locale)
            assertEquals(ImageType.BANNER, episode.images.single().type)
        }

        @Test
        @DisplayName("should persist one release per audio track of a video")
        fun `should persist one release per audio track of a video`() {
            // Given: a video published with a subtitled and a dubbed track
            every { animeService.findAllByNormalizedTitles(any()) } returns emptyMap()
            every { animeService.save(any()) } answers { stored(firstArg()) }
            val saved = slot<EpisodeWithChildren>()
            every { episodeService.save(capture(saved)) } returns EpisodeWithChildrenMockKBuilder()
                .build()
            val episode = harvestedEpisode(
                harvestedAnime(),
                id = "3001",
                audioLocales = listOf(Locale.JA_JP, Locale.FR_FR)
            )

            // When
            ingestionService.saveAll(listOf(harvest(true, episode)))

            // Then: one row per track, all pointing at the same video of the same episode
            val releases = saved.captured.releases
            assertEquals(
                setOf(Locale.JA_JP, Locale.FR_FR),
                releases.map(EpisodeRelease::audioLocale)
                    .toSet()
            )
            assertEquals(
                setOf("3001"),
                releases.map(EpisodeRelease::platformId)
                    .toSet()
            )
        }

        @Test
        @DisplayName("should persist the platform links and the episodes of every source")
        fun `should persist the platform links and the episodes of every source`() {
            // Given: both platforms harvest the same title
            every { animeService.findAllByNormalizedTitles(any()) } returns emptyMap()
            val savedAnime = slot<AnimeWithChildren>()
            every { animeService.save(capture(savedAnime)) } answers { stored(firstArg()) }
            val savedEpisodes = mutableListOf<EpisodeWithChildren>()
            every { episodeService.save(capture(savedEpisodes)) } returns EpisodeWithChildrenMockKBuilder()
                .build()

            val winning = harvestedEpisode(harvestedAnime(id = "123"), id = "3001")
            val losing = harvestedEpisode(
                harvestedAnime(id = "456", platform = Platform.CRUNCHYROLL),
                id = "4001"
            )

            // When
            ingestionService.saveAll(listOf(harvest(true, winning, losing)))

            // Then: the anime carries both source links and each source keeps its release
            assertEquals(
                setOf("123", "456"),
                savedAnime.captured.platforms
                    .map(AnimePlatform::platformId)
                    .toSet()
            )
            assertEquals(
                listOf("3001", "4001"),
                savedEpisodes.map { it.releases.single().platformId }
            )
        }

        @Test
        @DisplayName("should merge animes whose normalized titles differ only by case within one harvest")
        fun `should merge animes whose normalized titles differ only by case within one harvest`() {
            // Given: two platforms harvest the same anime with different casing
            every { animeService.findAllByNormalizedTitles(any()) } returns emptyMap()
            val savedAnime = slot<AnimeWithChildren>()
            every { animeService.save(capture(savedAnime)) } answers { stored(firstArg()) }
            val savedEpisodes = mutableListOf<EpisodeWithChildren>()
            every { episodeService.save(capture(savedEpisodes)) } returns EpisodeWithChildrenMockKBuilder()
                .build()

            val adnEpisode = harvestedEpisode(
                harvestedAnime(id = "123", title = "Rilakkuma"),
                id = "3001"
            )
            val crunchyrollEpisode = harvestedEpisode(
                harvestedAnime(id = "456", platform = Platform.CRUNCHYROLL, title = "RILAKKUMA"),
                id = "4001"
            )

            // When
            val saved = ingestionService.saveAll(listOf(harvest(true, adnEpisode, crunchyrollEpisode)))

            // Then: both sources merge into a single anime under the higher priority title
            assertEquals(1, saved)
            verify(exactly = 1) { animeService.save(any()) }
            assertEquals("Rilakkuma", savedAnime.captured.anime.normalizedTitle)
            assertEquals(
                setOf("123", "456"),
                savedAnime.captured.platforms
                    .map(AnimePlatform::platformId)
                    .toSet()
            )
            assertEquals(
                listOf(persistedAnimeId, persistedAnimeId),
                savedEpisodes.map { it.episode.animeId }
            )
        }

        @Test
        @DisplayName("should match a stored anime when the harvested title differs only by case")
        fun `should match a stored anime when the harvested title differs only by case`() {
            // Given: the anime is stored from the highest priority source under mixed case
            val existing = AnimeWithChildrenMockKBuilder {
                anime = AnimeMockKBuilder {
                    id = Uuid.random()
                    normalizedTitle = "Rilakkuma"
                }
                    .build()
                platforms = listOf(
                    AnimePlatformMockKBuilder { platform = Platform.ANIMATION_DIGITAL_NETWORK }

                        .build()
                )
            }
                .build()
            every { animeService.findAllByNormalizedTitles(any()) } returns mapOf("Rilakkuma" to existing)
            val savedAnime = slot<AnimeWithChildren>()
            every { animeService.save(capture(savedAnime)) } answers { stored(firstArg()) }
            every { episodeService.save(any()) } returns EpisodeWithChildrenMockKBuilder()
                .build()

            val crunchyroll = harvestedAnime(
                id = "456",
                platform = Platform.CRUNCHYROLL,
                title = "RILAKKUMA"
            )

            // When
            ingestionService.saveAll(listOf(harvest(true, harvestedEpisode(crunchyroll, id = "4001"))))

            // Then: the stored identity, title and metadata are preserved while adding the source link
            assertEquals(existing.anime.id, savedAnime.captured.anime.id)
            assertEquals("Rilakkuma", savedAnime.captured.anime.normalizedTitle)
            assertTrue(savedAnime.captured.localizations.isEmpty())
            assertTrue(savedAnime.captured.images.isEmpty())
            assertEquals("456", savedAnime.captured.platforms.single().platformId)
        }

        @Test
        @DisplayName(
            "should upgrade the stored normalized title when a higher priority source matches case-insensitively"
        )
        fun `should upgrade the stored normalized title when a higher priority source matches case-insensitively`() {
            // Given: the anime is stored from a lower priority source in uppercase
            val existing = AnimeWithChildrenMockKBuilder {
                anime = AnimeMockKBuilder {
                    id = Uuid.random()
                    normalizedTitle = "RILAKKUMA"
                }
                    .build()
                platforms = listOf(
                    AnimePlatformMockKBuilder { platform = Platform.CRUNCHYROLL }

                        .build()
                )
            }
                .build()
            every { animeService.findAllByNormalizedTitles(any()) } returns mapOf("RILAKKUMA" to existing)
            val savedAnime = slot<AnimeWithChildren>()
            every { animeService.save(capture(savedAnime)) } answers { stored(firstArg()) }
            every { episodeService.save(any()) } returns EpisodeWithChildrenMockKBuilder()
                .build()

            val adn = harvestedAnime(
                id = "123",
                platform = Platform.ANIMATION_DIGITAL_NETWORK,
                title = "Rilakkuma"
            )

            // When
            ingestionService.saveAll(listOf(harvest(true, harvestedEpisode(adn, id = "3001"))))

            // Then: the stored row keeps its identifier and upgrades to the higher priority title
            assertEquals(existing.anime.id, savedAnime.captured.anime.id)
            assertEquals("Rilakkuma", savedAnime.captured.anime.normalizedTitle)
        }

        @Test
        @DisplayName("should keep the stored episode metadata when a lower priority source is harvested")
        fun `should keep the stored episode metadata when a lower priority source is harvested`() {
            // Given: the episode is already stored from the highest priority source
            val existing = AnimeWithChildrenMockKBuilder {
                anime = AnimeMockKBuilder { id = Uuid.random() }

                    .build()
                platforms = listOf(
                    AnimePlatformMockKBuilder { platform = Platform.ANIMATION_DIGITAL_NETWORK }

                        .build()
                )
            }
                .build()
            every { animeService.findAllByNormalizedTitles(any()) } returns mapOf("Title" to existing)
            every { animeService.save(any()) } answers { stored(firstArg()) }
            val storedEpisode = storedEpisode(Platform.ANIMATION_DIGITAL_NETWORK)
            every {
                episodeService.findByAnimeIdSeasonEpisodeTypeAndNumber(any(), any(), any(), any())
            } returns storedEpisode
            val saved = slot<EpisodeWithChildren>()
            every { episodeService.save(capture(saved)) } returns EpisodeWithChildrenMockKBuilder()
                .build()

            val lowerPriority = harvestedAnime(platform = Platform.CRUNCHYROLL)

            // When
            ingestionService.saveAll(listOf(harvest(true, harvestedEpisode(lowerPriority, id = "4001"))))

            // Then: only the release is added, the metadata of the best source is kept
            assertEquals(storedEpisode.episode.id, saved.captured.episode.id)
            assertEquals(1200, saved.captured.episode.duration)
            assertTrue(saved.captured.localizations.isEmpty())
            assertTrue(saved.captured.images.isEmpty())
            assertEquals("4001", saved.captured.releases.single().platformId)
        }

        @Test
        @DisplayName("should take the episode metadata of a better priority source over the stored one")
        fun `should take the episode metadata of a better priority source over the stored one`() {
            // Given: the episode is stored from a lower priority source
            val existing = AnimeWithChildrenMockKBuilder {
                anime = AnimeMockKBuilder { id = Uuid.random() }

                    .build()
                platforms = listOf(
                    AnimePlatformMockKBuilder { platform = Platform.CRUNCHYROLL }

                        .build()
                )
            }
                .build()
            every { animeService.findAllByNormalizedTitles(any()) } returns mapOf("Title" to existing)
            every { animeService.save(any()) } answers { stored(firstArg()) }
            val storedEpisode = storedEpisode(Platform.CRUNCHYROLL)
            every {
                episodeService.findByAnimeIdSeasonEpisodeTypeAndNumber(any(), any(), any(), any())
            } returns storedEpisode
            val saved = slot<EpisodeWithChildren>()
            every { episodeService.save(capture(saved)) } returns EpisodeWithChildrenMockKBuilder()
                .build()

            // When
            ingestionService.saveAll(listOf(harvest(true, harvestedEpisode(harvestedAnime(), id = "3001"))))

            // Then: the better source owns the metadata, on the stored row
            assertEquals(storedEpisode.episode.id, saved.captured.episode.id)
            assertEquals(1440, saved.captured.episode.duration)
            assertEquals("Episode", saved.captured.localizations.single().title)
            assertEquals("3001", saved.captured.releases.single().platformId)
        }

        @Test
        @DisplayName("should skip the save workflow when no platform reports a change")
        fun `should skip the save workflow when no platform reports a change`() {
            // Given
            every { animeService.findAllByNormalizedTitles(any()) } returns emptyMap()
            every { animeService.save(any()) } answers { stored(firstArg()) }

            // When
            val saved = ingestionService.saveAll(listOf(harvest(false, harvestedEpisode(harvestedAnime()))))

            // Then: the workflow enters no read and no write
            assertEquals(0, saved)
            verify(exactly = 0) { animeService.findAllByNormalizedTitles(any()) }
            verify(exactly = 0) { animeService.save(any()) }
            verify(exactly = 0) { episodeService.save(any()) }
        }

        @Test
        @DisplayName("should run the save workflow when one platform reports a change")
        fun `should run the save workflow when one platform reports a change`() {
            // Given
            every { animeService.findAllByNormalizedTitles(any()) } returns emptyMap()
            every { animeService.save(any()) } answers { stored(firstArg()) }
            every { episodeService.save(any()) } returns EpisodeWithChildrenMockKBuilder()
                .build()
            val quiet = harvest(false, harvestedEpisode(harvestedAnime()))
            val changed = harvest(
                true,
                harvestedEpisode(anime = harvestedAnime(id = "456", title = "Other"), id = "1002")
            )

            // When
            val saved = ingestionService.saveAll(listOf(quiet, changed))

            // Then: one changed platform is enough, and the whole pooled harvest goes through
            assertEquals(2, saved)
            verify(exactly = 1) { animeService.findAllByNormalizedTitles(any()) }
            verify(exactly = 2) { animeService.save(any()) }
            verify(exactly = 2) { episodeService.save(any()) }
        }

        @Test
        @DisplayName("should run the save workflow on every reported change")
        fun `should run the save workflow on every reported change`() {
            // Given
            every { animeService.findAllByNormalizedTitles(any()) } returns emptyMap()
            every { animeService.save(any()) } answers { stored(firstArg()) }
            every { episodeService.save(any()) } returns EpisodeWithChildrenMockKBuilder()
                .build()

            // When: every platform of the pooled harvest reports a change
            val saved = ingestionService.saveAll(
                listOf(
                    harvest(true, harvestedEpisode(harvestedAnime())),
                    harvest(true, harvestedEpisode(harvestedAnime(id = "456", title = "Other"), id = "1002")),
                    harvest(true, harvestedEpisode(harvestedAnime(id = "789", title = "Third"), id = "1003"))
                )
            )

            // Then: every reported change is honored
            assertEquals(3, saved)
            verify(exactly = 3) { animeService.save(any()) }
            verify(exactly = 3) { episodeService.save(any()) }
        }

        @Test
        @DisplayName("should skip a harvest that reports a change but carries no episode")
        fun `should skip a harvest that reports a change but carries no episode`() {
            // Given
            every { animeService.findAllByNormalizedTitles(any()) } returns emptyMap()
            every { animeService.save(any()) } answers { stored(firstArg()) }

            // When
            val saved = ingestionService.saveAll(listOf(harvest(true)))

            // Then: an emptied payload has nothing to persist, the persistence is not even read
            assertEquals(0, saved)
            verify(exactly = 0) { animeService.findAllByNormalizedTitles(any()) }
            verify(exactly = 0) { animeService.save(any()) }
        }

        @Test
        @DisplayName("should skip an empty harvest without touching the persistence")
        fun `should skip an empty harvest without touching the persistence`() {
            // Given
            every { animeService.findAllByNormalizedTitles(any()) } returns emptyMap()
            every { animeService.save(any()) } answers { stored(firstArg()) }

            // When
            val saved = ingestionService.saveAll(emptyList())

            // Then: nothing to persist, the persistence is not even read
            assertEquals(0, saved)
            verify(exactly = 0) { animeService.findAllByNormalizedTitles(any()) }
            verify(exactly = 0) { animeService.save(any()) }
        }
    }

    @Nested
    @DisplayName("tests for the episode identity collisions")
    inner class IdentityCollisionTests {
        @Test
        @DisplayName("should reassign releases and keep canonical metadata on identity collision")
        fun `should reassign releases and keep canonical metadata on identity collision`() {
            // Given: the Chinese dub was stored under season 2 while Japanese is already season 1
            val storedSeason2 = storedEpisode(
                sourcePlatform = Platform.CRUNCHYROLL,
                season = 2,
                number = 13,
                duration = 1162,
                platformId = "GE00385727ZHCN"
            )
            val storedSeason1 = storedEpisode(
                sourcePlatform = Platform.CRUNCHYROLL,
                season = 1,
                number = 13,
                duration = 1138,
                platformId = "GE00375153JAJP"
            )
            val season2Id = requireNotNull(storedSeason2.id)
            val season1Id = requireNotNull(storedSeason1.id)
            val existingAnime = AnimeWithChildrenMockKBuilder {
                anime = AnimeMockKBuilder { id = persistedAnimeId }

                    .build()
                platforms = listOf(
                    AnimePlatformMockKBuilder { platform = Platform.CRUNCHYROLL }

                        .build()
                )
            }
                .build()
            every {
                animeService.findAllByNormalizedTitles(any())
            } returns mapOf("Paw & Palaces" to existingAnime)
            every { animeService.save(any()) } answers { stored(firstArg()) }
            every {
                episodeService.findByPlatformAndPlatformId(Platform.CRUNCHYROLL, "GE00385727ZHCN")
            } returns storedSeason2
            every {
                episodeService.findByAnimeIdSeasonEpisodeTypeAndNumber(
                    persistedAnimeId,
                    1,
                    EpisodeType.EPISODE,
                    13
                )
            } returns storedSeason1
            every {
                episodeService.reassignPlatformReleases(
                    season2Id,
                    season1Id,
                    Platform.CRUNCHYROLL,
                    "GE00385727ZHCN"
                )
            } returns true
            val saved = slot<EpisodeWithChildren>()
            every { episodeService.save(capture(saved)) } returns EpisodeWithChildrenMockKBuilder()
                .build()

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
                audioLocales = listOf(Locale.ZH_CN),
                isOriginal = false
            )

            // When
            ingestionService.saveAll(listOf(harvest(true, chineseDub)))

            // Then: the release is moved onto season 1 and season 1 keeps its original metadata
            verify(exactly = 1) {
                episodeService.reassignPlatformReleases(
                    season2Id,
                    season1Id,
                    Platform.CRUNCHYROLL,
                    "GE00385727ZHCN"
                )
            }
            assertEquals(season1Id, saved.captured.episode.id)
            assertEquals(1, saved.captured.episode.season)
            assertEquals(1138, saved.captured.episode.duration)
            assertTrue(saved.captured.localizations.isEmpty())
            assertTrue(saved.captured.images.isEmpty())
            assertEquals("GE00385727ZHCN", saved.captured.releases.single().platformId)
        }

        @Test
        @DisplayName("should update a stored episode in place when its release moves to a free slot")
        fun `should update a stored episode in place when its release moves to a free slot`() {
            // Given: the release was stored under season 2 and season 1 has no episode yet
            val storedSeason2 = storedEpisode(
                sourcePlatform = Platform.CRUNCHYROLL,
                season = 2,
                number = 13,
                duration = 1162,
                platformId = "GE00385727ZHCN"
            )
            every { animeService.findAllByNormalizedTitles(any()) } returns emptyMap()
            every { animeService.save(any()) } answers { stored(firstArg()) }
            every {
                episodeService.findByPlatformAndPlatformId(Platform.CRUNCHYROLL, "GE00385727ZHCN")
            } returns storedSeason2
            val saved = slot<EpisodeWithChildren>()
            every { episodeService.save(capture(saved)) } returns EpisodeWithChildrenMockKBuilder()
                .build()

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
                audioLocales = listOf(Locale.ZH_CN),
                isOriginal = false
            )

            // When
            ingestionService.saveAll(listOf(harvest(true, chineseDub)))

            // Then: no reassignment is needed and the stored row moves to season 1 in place
            verify(exactly = 0) {
                episodeService.reassignPlatformReleases(any(), any(), any(), any())
            }
            assertEquals(storedSeason2.episode.id, saved.captured.episode.id)
            assertEquals(1, saved.captured.episode.season)
        }
    }

    @Nested
    @DisplayName("tests for the same-platform metadata ownership")
    inner class SamePlatformOwnershipTests {
        @Test
        @DisplayName("should keep stored metadata when a dub arrives on the same platform")
        fun `should keep stored metadata when a dub arrives on the same platform`() {
            // Given: the original Crunchyroll release already owns the stored episode
            val stored = storedEpisode(
                sourcePlatform = Platform.CRUNCHYROLL,
                duration = 1138,
                platformId = "GE00375153JAJP"
            )
            every { animeService.findAllByNormalizedTitles(any()) } returns emptyMap()
            every { animeService.save(any()) } answers { stored(firstArg()) }
            every {
                episodeService.findByAnimeIdSeasonEpisodeTypeAndNumber(any(), any(), any(), any())
            } returns stored
            val saved = slot<EpisodeWithChildren>()
            every { episodeService.save(capture(saved)) } returns EpisodeWithChildrenMockKBuilder()
                .build()

            val dub = harvestedEpisode(
                anime = harvestedAnime(id = "GT00374496", platform = Platform.CRUNCHYROLL),
                id = "GE00385727ZHCN",
                duration = 1162,
                audioLocales = listOf(Locale.ZH_CN),
                isOriginal = false
            )

            // When
            ingestionService.saveAll(listOf(harvest(true, dub)))

            // Then: the dub release is attached without overwriting the original metadata
            assertEquals(stored.episode.id, saved.captured.episode.id)
            assertEquals(1138, saved.captured.episode.duration)
            assertTrue(saved.captured.localizations.isEmpty())
            assertTrue(saved.captured.images.isEmpty())
            assertEquals("GE00385727ZHCN", saved.captured.releases.single().platformId)
        }

        @Test
        @DisplayName("should upgrade metadata when an original release arrives after a dub")
        fun `should upgrade metadata when an original release arrives after a dub`() {
            // Given: a dub was stored first on Crunchyroll
            val stored = storedEpisode(
                sourcePlatform = Platform.CRUNCHYROLL,
                duration = 1162,
                platformId = "GE00385727ZHCN"
            )
            every { animeService.findAllByNormalizedTitles(any()) } returns emptyMap()
            every { animeService.save(any()) } answers { stored(firstArg()) }
            every {
                episodeService.findByAnimeIdSeasonEpisodeTypeAndNumber(any(), any(), any(), any())
            } returns stored
            val saved = slot<EpisodeWithChildren>()
            every { episodeService.save(capture(saved)) } returns EpisodeWithChildrenMockKBuilder()
                .build()

            val original = harvestedEpisode(
                anime = harvestedAnime(id = "GT00374496", platform = Platform.CRUNCHYROLL),
                id = "GE00375153JAJP",
                duration = 1138,
                audioLocales = listOf(Locale.JA_JP),
                isOriginal = true
            )

            // When
            ingestionService.saveAll(listOf(harvest(true, original)))

            // Then: the original release upgrades the stored metadata
            assertEquals(stored.episode.id, saved.captured.episode.id)
            assertEquals(1138, saved.captured.episode.duration)
            assertEquals("Episode", saved.captured.localizations.single().title)
            assertEquals(ImageType.BANNER, saved.captured.images.single().type)
            assertEquals("GE00375153JAJP", saved.captured.releases.single().platformId)
        }

        @Test
        @DisplayName("should refresh metadata when a lone dubbed release is harvested again")
        fun `should refresh metadata when a lone dubbed release is harvested again`() {
            // Given: the dub is the only release attached to the stored episode
            val stored = storedEpisode(
                sourcePlatform = Platform.CRUNCHYROLL,
                duration = 1162,
                platformId = "GE00385727ZHCN"
            )
            every { animeService.findAllByNormalizedTitles(any()) } returns emptyMap()
            every { animeService.save(any()) } answers { stored(firstArg()) }
            every {
                episodeService.findByPlatformAndPlatformId(Platform.CRUNCHYROLL, "GE00385727ZHCN")
            } returns stored
            val saved = slot<EpisodeWithChildren>()
            every { episodeService.save(capture(saved)) } returns EpisodeWithChildrenMockKBuilder()
                .build()

            val dub = harvestedEpisode(
                anime = harvestedAnime(id = "GT00374496", platform = Platform.CRUNCHYROLL),
                id = "GE00385727ZHCN",
                duration = 1200,
                audioLocales = listOf(Locale.ZH_CN),
                isOriginal = false
            )

            // When
            ingestionService.saveAll(listOf(harvest(true, dub)))

            // Then: without another release on the same platform, the lone dub refreshes itself
            assertEquals(stored.episode.id, saved.captured.episode.id)
            assertEquals(1200, saved.captured.episode.duration)
            assertEquals("Episode", saved.captured.localizations.single().title)
            assertEquals(ImageType.BANNER, saved.captured.images.single().type)
        }

        @Test
        @DisplayName("should persist original releases before dubbed releases within one harvest")
        fun `should persist original releases before dubbed releases within one harvest`() {
            // Given: the feed delivers the Chinese dub before the Japanese original
            every { animeService.findAllByNormalizedTitles(any()) } returns emptyMap()
            every { animeService.save(any()) } answers { stored(firstArg()) }
            val savedEpisodes = mutableListOf<EpisodeWithChildren>()
            every {
                episodeService.save(capture(savedEpisodes))
            } returns EpisodeWithChildrenMockKBuilder()
                .build()

            val anime = harvestedAnime(id = "GT00374496", platform = Platform.CRUNCHYROLL)
            val dub = harvestedEpisode(
                anime = anime,
                id = "GE00385727ZHCN",
                audioLocales = listOf(Locale.ZH_CN),
                isOriginal = false
            )
            val original = harvestedEpisode(
                anime = anime,
                id = "GE00375153JAJP",
                audioLocales = listOf(Locale.JA_JP),
                isOriginal = true
            )

            // When
            ingestionService.saveAll(listOf(harvest(true, dub, original)))

            // Then: the original release is saved first
            assertEquals(
                listOf("GE00375153JAJP", "GE00385727ZHCN"),
                savedEpisodes.map { it.releases.single().platformId }
            )
        }

        @Test
        @DisplayName("should merge genres, respect age rating priority, and keep platform urls")
        fun `should merge genres respect age rating priority and keep platform urls`() {
            // Given: Crunchyroll owns priority, Prime Video contributes extra genres and its own URL
            every { animeService.findAllByNormalizedTitles(any()) } returns emptyMap()
            val savedAnime = slot<AnimeWithChildren>()
            every { animeService.save(capture(savedAnime)) } answers { stored(firstArg()) }
            every { episodeService.save(any()) } returns EpisodeWithChildrenMockKBuilder()
                .build()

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
                ageRating = AgeRating.AGE_12,
                genres = setOf(Genre.ACTION, Genre.FANTASY, Genre.HORROR)
            )

            // When
            ingestionService.saveAll(
                listOf(
                    harvest(true, harvestedEpisode(crunchyroll, id = "EP-CR")),
                    harvest(true, harvestedEpisode(prime, id = "EP-PV"))
                )
            )

            // Then: Crunchyroll's ageRating wins, genres union, each link keeps its URL
            assertEquals(AgeRating.AGE_16, savedAnime.captured.anime.ageRating)
            assertEquals(
                setOf(Genre.ACTION, Genre.SUPERNATURAL, Genre.FANTASY, Genre.HORROR),
                savedAnime.captured.anime.genres
            )
            assertEquals(
                mapOf(
                    Platform.CRUNCHYROLL to "https://www.crunchyroll.com/fr/series/GP5HJ84D2/tougen-anki",
                    Platform.PRIME_VIDEO to "https://www.primevideo.com/-/fr/detail/0LT5I796GDNEXFC0NA9A653MJR"
                ),
                savedAnime.captured.platforms.associate { it.platform to it.url }
            )
        }
    }
}
