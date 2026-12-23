package fr.shikkanime.database.repositories.impl

import fr.shikkanime.core.TimeUtils
import fr.shikkanime.core.pagination.PageRequest
import fr.shikkanime.database.DatabaseManager
import fr.shikkanime.database.builders.impl.EpisodeLocalizationMockKBuilder
import fr.shikkanime.database.builders.impl.EpisodeMockKBuilder
import fr.shikkanime.database.builders.impl.EpisodeReleaseMockKBuilder
import fr.shikkanime.database.builders.impl.EpisodeWithChildrenMockKBuilder
import fr.shikkanime.database.builders.impl.ImageMockKBuilder
import fr.shikkanime.database.builders.impl.savedAnime
import fr.shikkanime.database.entities.AnimeTable
import fr.shikkanime.database.entities.EpisodeTable
import fr.shikkanime.database.repositories.AnimeRepository
import fr.shikkanime.database.repositories.EpisodeLocalizationRepository
import fr.shikkanime.database.repositories.EpisodeRepository
import fr.shikkanime.database.repositories.EpisodeReleaseRepository
import fr.shikkanime.database.repositories.ImageRepository
import fr.shikkanime.models.EpisodeType
import fr.shikkanime.models.EpisodeWithChildren
import fr.shikkanime.models.ImageType
import fr.shikkanime.models.Locale
import fr.shikkanime.models.Platform
import io.mockk.every
import io.mockk.impl.annotations.MockK
import io.mockk.junit5.MockKExtension
import kotlinx.datetime.LocalDateTime
import org.jetbrains.exposed.v1.core.dao.id.EntityID
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.extension.ExtendWith
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

@ExtendWith(MockKExtension::class)
@DisplayName("tests for the episode repository")
class EpisodeRepositoryImplTest {
    @MockK private lateinit var animeRepository: AnimeRepository
    @MockK private lateinit var imageRepository: ImageRepository
    @MockK private lateinit var localizationRepository: EpisodeLocalizationRepository
    @MockK private lateinit var releaseRepository: EpisodeReleaseRepository
    @MockK private lateinit var referencedEpisodeRepository: EpisodeRepository

    private lateinit var episodeRepository: EpisodeRepositoryImpl

    @BeforeEach
    fun setUp() {
        val databaseManager = DatabaseManager("jdbc:h2:mem:${Uuid.random()};DB_CLOSE_DELAY=-1")
        databaseManager.databaseWrapper.connect()
        databaseManager.databaseWrapper.initializeSchema()

        every { animeRepository.getReference(any()) } answers { EntityID(firstArg(), AnimeTable) }
        every { imageRepository.findAllByEntityIds(any()) } returns emptyMap()
        every { localizationRepository.findAllByEpisodeIds(any()) } returns emptyMap()
        every { releaseRepository.findAllByEpisodeIds(any()) } returns emptyMap()
        every { referencedEpisodeRepository.getReference(any()) } answers {
            EntityID(firstArg(), EpisodeTable)
        }

        // The children are injected directly: they resolve the episode reference from the model
        episodeRepository = EpisodeRepositoryImpl(
            animeRepository,
            imageRepository,
            lazyOf(localizationRepository),
            lazyOf(releaseRepository)
        )
    }

    private fun episodeFixture(
        animeId: Uuid,
        number: Int = 1,
        season: Int = 1,
        episodeType: EpisodeType = EpisodeType.EPISODE,
        releaseDateTime: LocalDateTime = TimeUtils.now(),
        manualReleaseDate: Boolean = false
    ): EpisodeWithChildren =
        EpisodeWithChildrenMockKBuilder {
            episode = EpisodeMockKBuilder {
                id = Uuid.random()
                this.animeId = animeId
                this.season = season
                this.number = number
                this.episodeType = episodeType
                this.releaseDateTime = releaseDateTime
                this.manualReleaseDate = manualReleaseDate
                duration = 1440
            }
                .build()
        }
            .build()

    @Nested
    @DisplayName("tests for the 'save' method")
    inner class SaveTests {
        @Test
        @DisplayName("should create the episode identity row when it does not exist yet")
        fun `should create the episode identity row when it does not exist yet`() {
            // Given
            val anime = savedAnime()
            val episode = episodeFixture(requireNotNull(anime.id))

            // When
            val saved = transaction { episodeRepository.save(episode.episode) }

            // Then
            val found = transaction { episodeRepository.findModelById(requireNotNull(saved.id)) }
            assertEquals(episode.episode.id, assertNotNull(found).episode.id)
        }

        @Test
        @DisplayName("should return the existing episode untouched when the same identifier is saved twice")
        fun `should return the existing episode untouched when the same identifier is saved twice`() {
            // Given
            val anime = savedAnime()
            val episode = episodeFixture(requireNotNull(anime.id))
            val first = transaction { episodeRepository.save(episode.episode) }

            // When
            val second = transaction { episodeRepository.save(episode.episode) }

            // Then
            assertEquals(first.id, second.id)
            assertEquals(first.createdAt, second.createdAt)
        }

        @Test
        @DisplayName("should update the metadata when the same episode is saved with new values")
        fun `should update the metadata when the same episode is saved with new values`() {
            // Given
            val anime = savedAnime()
            val episode = episodeFixture(requireNotNull(anime.id))
            transaction { episodeRepository.save(episode.episode) }
            val changed = EpisodeWithChildrenMockKBuilder {
                this.episode = EpisodeMockKBuilder {
                    id = episode.episode.id
                    animeId = episode.episode.animeId
                    season = 1
                    number = 2
                    episodeType = EpisodeType.EPISODE
                    releaseDateTime = TimeUtils.now()
                    duration = 2880
                }
                    .build()
            }
                .build()

            // When
            val saved = transaction { episodeRepository.save(changed.episode) }

            // Then
            assertEquals(2, saved.number)
            assertEquals(2880, saved.duration)
        }
    }

    @Nested
    @DisplayName("tests for the 'findModelById' method")
    inner class FindModelByIdTests {
        @Test
        @DisplayName("should return null when the episode does not exist")
        fun `should return null when the episode does not exist`() {
            // Given
            val unknown = Uuid.random()

            // When
            val found = transaction { episodeRepository.findModelById(unknown) }

            // Then
            assertNull(found)
        }

        @Test
        @DisplayName("should compose the children of the episode with one batch read per relation")
        fun `should compose the children of the episode with one batch read per relation`() {
            // Given
            val anime = savedAnime()
            val episode = episodeFixture(requireNotNull(anime.id))
            val ownerId = episode.episode.id
            val images = listOf(
                ImageMockKBuilder {
                    id = Uuid.random()
                    type = ImageType.BANNER
                    entityId = ownerId
                }
                    .build()
            )
            val localizations = listOf(
                EpisodeLocalizationMockKBuilder {
                    id = Uuid.random()
                    episodeId = ownerId
                    locale = Locale.FR_FR
                    title = "Episode"
                    description = "Description"
                }
                    .build()
            )
            val releases = listOf(
                EpisodeReleaseMockKBuilder {
                    id = Uuid.random()
                    episodeId = ownerId
                    platform = Platform.ANIMATION_DIGITAL_NETWORK
                    platformId = "3001"
                }
                    .build()
            )
            every { imageRepository.findAllByEntityIds(any()) } returns mapOf(ownerId to images)
            every { localizationRepository.findAllByEpisodeIds(any()) } returns mapOf(ownerId to localizations)
            every { releaseRepository.findAllByEpisodeIds(any()) } returns mapOf(ownerId to releases)

            transaction {
                episodeRepository.save(episode.episode)
            }

            // When
            val found = assertNotNull(
                transaction { episodeRepository.findModelById(requireNotNull(episode.episode.id)) }
            )

            // Then
            assertEquals(ImageType.BANNER, found.images.single().type)
            assertEquals("Episode", found.localizations.single().title)
            assertEquals("3001", found.releases.single().platformId)
        }

        @Test
        @DisplayName("should return an episode without child when it has none")
        fun `should return an episode without child when it has none`() {
            // Given
            val anime = savedAnime()
            val episode = episodeFixture(requireNotNull(anime.id))
            transaction { episodeRepository.save(episode.episode) }

            // When
            val found = assertNotNull(
                transaction { episodeRepository.findModelById(requireNotNull(episode.episode.id)) }
            )

            // Then
            assertTrue(found.localizations.isEmpty())
            assertTrue(found.releases.isEmpty())
            assertTrue(found.images.isEmpty())
        }
    }

    @Nested
    @DisplayName("tests for the 'findAllByAnimeId' method")
    inner class FindAllByAnimeIdTests {
        @Test
        @DisplayName("should return an empty list when the anime holds no episode")
        fun `should return an empty list when the anime holds no episode`() {
            // Given
            val anime = savedAnime()

            // When
            val found = transaction { episodeRepository.findAllByAnimeId(requireNotNull(anime.id)) }

            // Then
            assertTrue(found.isEmpty())
        }

        @Test
        @DisplayName("should return the episodes of the anime in broadcast order")
        fun `should return the episodes of the anime in broadcast order`() {
            // Given
            val anime = savedAnime()
            val animeId = requireNotNull(anime.id)
            val second = episodeFixture(animeId, number = 2)
            val first = episodeFixture(animeId, number = 1)
            transaction {
                episodeRepository.save(second.episode)
                episodeRepository.save(first.episode)
            }

            // When
            val found = transaction { episodeRepository.findAllByAnimeId(animeId) }

            // Then
            assertEquals(listOf(1, 2), found.map { it.episode.number })
        }

        @Test
        @DisplayName("should return the requested page and the total number of episodes")
        fun `should return the requested page and the total number of episodes`() {
            // Given
            val anime = savedAnime()
            val animeId = requireNotNull(anime.id)
            transaction {
                (1..3).forEach { number ->
                    episodeRepository.save(episodeFixture(animeId, number = number).episode)
                }
            }

            // When
            val found = transaction {
                episodeRepository.findPageByAnimeId(animeId, PageRequest(page = 2, size = 2))
            }

            // Then
            assertEquals(listOf(3), found.data.map { it.episode.number })
            assertEquals(2, found.page)
            assertEquals(2, found.size)
            assertEquals(3L, found.totalElements)
            assertEquals(2, found.totalPages)
        }
    }

    @Nested
    @DisplayName("tests for the 'findByAnimeIdSeasonEpisodeTypeAndNumber' method")
    inner class FindByAnimeIdAndSeasonAndNumberAndEpisodeTypeTests {
        @Test
        @DisplayName("should return null when no episode carries the identity")
        fun `should return null when no episode carries the identity`() {
            // Given
            val anime = savedAnime()

            // When
            val found = transaction {
                episodeRepository.findByAnimeIdSeasonEpisodeTypeAndNumber(
                    requireNotNull(anime.id),
                    1,
                    EpisodeType.EPISODE,
                    1
                )
            }

            // Then
            assertNull(found)
        }

        @Test
        @DisplayName("should return the episode carrying the identity")
        fun `should return the episode carrying the identity`() {
            // Given
            val anime = savedAnime()
            val episode = episodeFixture(requireNotNull(anime.id))
            transaction { episodeRepository.save(episode.episode) }

            // When
            val found = transaction {
                episodeRepository.findByAnimeIdSeasonEpisodeTypeAndNumber(
                    requireNotNull(anime.id),
                    1,
                    EpisodeType.EPISODE,
                    1
                )
            }

            // Then
            assertEquals(episode.episode.id, assertNotNull(found).episode.id)
        }
    }

    @Nested
    @DisplayName("tests for the 'findByPlatformAndPlatformId' method")
    inner class FindByPlatformAndPlatformIdTests {
        @Test
        @DisplayName("should return null when no episode carries the platform release")
        fun `should return null when no episode carries the platform release`() {
            // Given
            // When
            val found = transaction {
                episodeRepository.findByPlatformAndPlatformId(Platform.ANIMATION_DIGITAL_NETWORK, "404")
            }

            // Then
            assertNull(found)
        }

        @Test
        @DisplayName("should return the episode owning the platform release")
        fun `should return the episode owning the platform release`() {
            // Given
            val anime = savedAnime()
            val episode = episodeFixture(requireNotNull(anime.id))
            transaction {
                episodeRepository.save(episode.episode)
                EpisodeReleaseRepositoryImpl(referencedEpisodeRepository)
                    .save(
                        EpisodeReleaseMockKBuilder {
                            id = Uuid.random()
                            episodeId = episode.episode.id
                            platform = Platform.ANIMATION_DIGITAL_NETWORK
                            platformId = "3001"
                            url = "https://example.test/episodes/3001"
                            audioLocale = Locale.FR_FR
                            uncensored = false
                            releaseDateTime = TimeUtils.now()
                        }
                            .build()
                    )
            }

            // When
            val found = transaction {
                episodeRepository.findByPlatformAndPlatformId(Platform.ANIMATION_DIGITAL_NETWORK, "3001")
            }

            // Then
            assertEquals(episode.episode.id, assertNotNull(found).episode.id)
        }
    }

    @Nested
    @DisplayName("tests for the 'findPageByReleaseDate' method")
    inner class FindPageByReleaseDateTests {
        @Test
        @DisplayName("should order every episode by its own release date, newest first")
        fun `should order every episode by its own release date, newest first`() {
            // Given
            val anime = savedAnime()
            val animeId = requireNotNull(anime.id)
            val newest = LocalDateTime(2026, 11, 2, 18, 0)
            val older = LocalDateTime(2026, 10, 29, 18, 0)
            val oldest = LocalDateTime(2026, 10, 1, 18, 0)

            transaction {
                episodeRepository.save(episodeFixture(animeId, number = 1, releaseDateTime = older).episode)
                episodeRepository.save(episodeFixture(animeId, number = 2, releaseDateTime = newest).episode)
                episodeRepository.save(episodeFixture(animeId, number = 3, releaseDateTime = oldest).episode)
            }

            // When
            val page = transaction { episodeRepository.findPageByReleaseDate(PageRequest(1, 20)) }

            // Then
            assertEquals(3, page.data.size)
            assertEquals(3L, page.totalElements)
            assertEquals(
                listOf(newest, older, oldest),
                page.data.map { it.episode.releaseDateTime }
            )
        }

        @Test
        @DisplayName("should break release date ties on the anime title, season, type and number")
        fun `should break release date ties on the anime title, season, type and number`() {
            // Given
            val sameInstant = LocalDateTime(2026, 11, 2, 18, 0)
            val beta = savedAnime("Beta")
            val alpha = savedAnime("Alpha")

            transaction {
                // "Beta" sorts after "Alpha": its episodes come first at equal dates, and the
                // highest number wins inside the same anime, season and type
                episodeRepository.save(
                    episodeFixture(requireNotNull(alpha.id), number = 9, releaseDateTime = sameInstant).episode
                )
                episodeRepository.save(
                    episodeFixture(requireNotNull(beta.id), number = 1, releaseDateTime = sameInstant).episode
                )
                episodeRepository.save(
                    episodeFixture(requireNotNull(beta.id), number = 7, releaseDateTime = sameInstant).episode
                )
            }

            // When
            val page = transaction { episodeRepository.findPageByReleaseDate(PageRequest(1, 20)) }

            // Then
            assertEquals(
                listOf(7, 1, 9),
                page.data.map { it.episode.number }
            )
        }
    }

    @Nested
    @DisplayName("tests for the manual broadcast date")
    inner class ManualReleaseDateTests {
        @Test
        @DisplayName("should keep a pinned release date on a platform write")
        fun `should keep a pinned release date on a platform write`() {
            // Given
            val anime = savedAnime()
            val animeId = requireNotNull(anime.id)
            val pinned = LocalDateTime(2007, 4, 4, 21, 0)
            val episode = episodeFixture(animeId, releaseDateTime = TimeUtils.now())
            val saved = transaction { episodeRepository.save(episode.episode) }

            transaction {
                episodeRepository.saveManualReleaseDate(requireNotNull(saved.id), pinned)
            }

            // When a harvest writes the platform date again
            val platformDate = LocalDateTime(2026, 11, 2, 18, 0)
            transaction {
                episodeRepository.save(
                    episodeFixture(animeId, number = 1, releaseDateTime = platformDate)
                        .episode
                        .copy(id = saved.id)
                )
            }

            // Then the pinned date survives and stays flagged as manual
            val found = transaction { episodeRepository.findModelById(requireNotNull(saved.id)) }
            assertEquals(pinned, assertNotNull(found).episode.releaseDateTime)
            assertTrue(assertNotNull(found).episode.manualReleaseDate)
        }

        @Test
        @DisplayName("should update the release date on a platform write when it is not manual")
        fun `should update the release date on a platform write when it is not manual`() {
            // Given
            val anime = savedAnime()
            val animeId = requireNotNull(anime.id)
            val episode = episodeFixture(animeId, releaseDateTime = TimeUtils.now())
            val saved = transaction { episodeRepository.save(episode.episode) }
            val platformDate = LocalDateTime(2026, 11, 2, 18, 0)

            // When
            transaction {
                episodeRepository.save(
                    episodeFixture(animeId, number = 1, releaseDateTime = platformDate)
                        .episode
                        .copy(id = saved.id)
                )
            }

            // Then
            val found = transaction { episodeRepository.findModelById(requireNotNull(saved.id)) }
            assertEquals(platformDate, assertNotNull(found).episode.releaseDateTime)
        }

        @Test
        @DisplayName("should hand the date back to the harvests on a manual release")
        fun `should hand the date back to the harvests on a manual release`() {
            // Given
            val anime = savedAnime()
            val animeId = requireNotNull(anime.id)
            val pinned = LocalDateTime(2007, 4, 4, 21, 0)
            val episode = episodeFixture(animeId, releaseDateTime = TimeUtils.now())
            val saved = transaction { episodeRepository.save(episode.episode) }
            transaction {
                episodeRepository.saveManualReleaseDate(requireNotNull(saved.id), pinned)
            }

            // When the override is released and a harvest writes again
            transaction { episodeRepository.clearManualReleaseDate(requireNotNull(saved.id)) }
            val platformDate = LocalDateTime(2026, 11, 2, 18, 0)
            transaction {
                episodeRepository.save(
                    episodeFixture(animeId, number = 1, releaseDateTime = platformDate)
                        .episode
                        .copy(id = saved.id)
                )
            }

            // Then the platform date is taken again
            val found = transaction { episodeRepository.findModelById(requireNotNull(saved.id)) }
            assertEquals(platformDate, assertNotNull(found).episode.releaseDateTime)
            assertTrue(!assertNotNull(found).episode.manualReleaseDate)
        }

        @Test
        @DisplayName("should return null when the episode is unknown")
        fun `should return null when the episode is unknown`() {
            // When
            val pinned = transaction {
                episodeRepository.saveManualReleaseDate(
                    Uuid.random(),
                    LocalDateTime(2007, 4, 4, 21, 0)
                )
            }
            val released = transaction {
                episodeRepository.clearManualReleaseDate(Uuid.random())
            }

            // Then
            assertNull(pinned)
            assertNull(released)
        }
    }

    @Nested
    @DisplayName("tests for the 'saveManualReleaseDates' method")
    inner class SaveManualReleaseDatesTests {
        @Test
        @DisplayName("should return an empty list when the update map is empty")
        fun `should return an empty list when the update map is empty`() {
            // Given
            val updates = emptyMap<Uuid, LocalDateTime>()

            // When
            val updated = transaction { episodeRepository.saveManualReleaseDates(updates) }

            // Then
            assertTrue(updated.isEmpty())
        }

        @Test
        @DisplayName("should pin the release dates of all matching episodes and protect them from harvests")
        fun `should pin the release dates of all matching episodes and protect them from harvests`() {
            // Given
            val anime = savedAnime()
            val animeId = requireNotNull(anime.id)
            val originalDate = LocalDateTime(2026, 10, 1, 18, 0)
            val firstSaved = transaction {
                episodeRepository.save(
                    episodeFixture(animeId, number = 1, releaseDateTime = originalDate).episode
                )
            }
            val secondSaved = transaction {
                episodeRepository.save(
                    episodeFixture(animeId, number = 2, releaseDateTime = originalDate).episode
                )
            }
            val untouchedSaved = transaction {
                episodeRepository.save(
                    episodeFixture(animeId, number = 3, releaseDateTime = originalDate).episode
                )
            }
            val firstId = requireNotNull(firstSaved.id)
            val secondId = requireNotNull(secondSaved.id)
            val untouchedId = requireNotNull(untouchedSaved.id)
            val pinnedFirst = LocalDateTime(2007, 4, 4, 21, 0)
            val pinnedSecond = LocalDateTime(2007, 4, 11, 21, 0)

            // When
            val updated = transaction {
                episodeRepository.saveManualReleaseDates(
                    mapOf(firstId to pinnedFirst, secondId to pinnedSecond)
                )
            }

            // Then
            assertEquals(2, updated.size)
            val updatedById = updated.associateBy { requireNotNull(it.id) }
            assertEquals(pinnedFirst, updatedById.getValue(firstId).releaseDateTime)
            assertTrue(updatedById.getValue(firstId).manualReleaseDate)
            assertEquals(pinnedSecond, updatedById.getValue(secondId).releaseDateTime)
            assertTrue(updatedById.getValue(secondId).manualReleaseDate)

            val untouched = transaction { episodeRepository.findModelById(untouchedId) }
            assertEquals(originalDate, assertNotNull(untouched).episode.releaseDateTime)
            assertTrue(!untouched.episode.manualReleaseDate)

            val platformDate = LocalDateTime(2026, 11, 2, 18, 0)
            transaction {
                episodeRepository.save(
                    episodeFixture(animeId, number = 1, releaseDateTime = platformDate)
                        .episode
                        .copy(id = firstId)
                )
            }
            val reloadedFirst = transaction { episodeRepository.findModelById(firstId) }
            assertEquals(pinnedFirst, assertNotNull(reloadedFirst).episode.releaseDateTime)
            assertTrue(reloadedFirst.episode.manualReleaseDate)
        }

        @Test
        @DisplayName("should ignore unknown identifiers and update only existing episodes")
        fun `should ignore unknown identifiers and update only existing episodes`() {
            // Given
            val anime = savedAnime()
            val animeId = requireNotNull(anime.id)
            val saved = transaction {
                episodeRepository.save(episodeFixture(animeId, number = 1).episode)
            }
            val existingId = requireNotNull(saved.id)
            val unknownId = Uuid.random()
            val pinnedDate = LocalDateTime(2007, 4, 4, 21, 0)

            // When
            val updated = transaction {
                episodeRepository.saveManualReleaseDates(
                    mapOf(existingId to pinnedDate, unknownId to pinnedDate)
                )
            }

            // Then
            assertEquals(1, updated.size)
            assertEquals(existingId, updated.single().id)
            assertEquals(pinnedDate, updated.single().releaseDateTime)
            assertTrue(updated.single().manualReleaseDate)
        }

        @Test
        @DisplayName("should return an empty list when none of the identifiers exist")
        fun `should return an empty list when none of the identifiers exist`() {
            // Given
            val updates = mapOf(
                Uuid.random() to LocalDateTime(2007, 4, 4, 21, 0),
                Uuid.random() to LocalDateTime(2007, 4, 11, 21, 0)
            )

            // When
            val updated = transaction { episodeRepository.saveManualReleaseDates(updates) }

            // Then
            assertTrue(updated.isEmpty())
        }
    }

    @Nested
    @DisplayName("tests for the 'deleteById' method")
    inner class DeleteByIdTests {
        @Test
        @DisplayName("should delete an existing episode and return true")
        fun `should delete an existing episode and return true`() {
            // Given
            val anime = savedAnime()
            val saved = transaction {
                episodeRepository.save(episodeFixture(requireNotNull(anime.id), number = 1).episode)
            }
            val episodeId = requireNotNull(saved.id)

            // When
            val deleted = transaction { episodeRepository.deleteById(episodeId) }

            // Then
            assertTrue(deleted)
            assertNull(transaction { episodeRepository.findModelById(episodeId) })
        }

        @Test
        @DisplayName("should return false when no episode carries the identifier")
        fun `should return false when no episode carries the identifier`() {
            // Given
            val unknown = Uuid.random()

            // When
            val deleted = transaction { episodeRepository.deleteById(unknown) }

            // Then
            assertEquals(false, deleted)
        }
    }
}
