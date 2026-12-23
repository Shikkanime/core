package fr.shikkanime.database.services

import fr.shikkanime.core.TimeUtils
import fr.shikkanime.core.pagination.Page
import fr.shikkanime.core.pagination.PageRequest
import fr.shikkanime.database.builders.impl.EpisodeLocalizationMockKBuilder
import fr.shikkanime.database.builders.impl.EpisodeMockKBuilder
import fr.shikkanime.database.builders.impl.EpisodeReleaseMockKBuilder
import fr.shikkanime.database.builders.impl.EpisodeWithChildrenMockKBuilder
import fr.shikkanime.database.builders.impl.ImageMockKBuilder
import fr.shikkanime.database.repositories.EpisodeLocalizationRepository
import fr.shikkanime.database.repositories.EpisodeMetadataLinkRepository
import fr.shikkanime.database.repositories.EpisodeReleaseRepository
import fr.shikkanime.database.repositories.EpisodeRepository
import fr.shikkanime.database.repositories.ImageRepository
import fr.shikkanime.database.services.impl.EpisodeServiceImpl
import fr.shikkanime.models.EpisodeLocalization
import fr.shikkanime.models.EpisodeRelease
import fr.shikkanime.models.EpisodeType
import fr.shikkanime.models.EpisodeWithChildren
import fr.shikkanime.models.Image
import fr.shikkanime.models.ImageType
import fr.shikkanime.models.Locale
import fr.shikkanime.models.Platform
import io.mockk.every
import io.mockk.impl.annotations.InjectMockKs
import io.mockk.impl.annotations.MockK
import io.mockk.junit5.MockKExtension
import io.mockk.slot
import io.mockk.verify
import kotlinx.datetime.LocalDateTime
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.extension.ExtendWith
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

@ExtendWith(MockKExtension::class)
@DisplayName("tests for the episode service")
class EpisodeServiceTest {
    @MockK private lateinit var episodeRepository: EpisodeRepository
    @MockK private lateinit var localizationRepository: EpisodeLocalizationRepository
    @MockK private lateinit var releaseRepository: EpisodeReleaseRepository
    @MockK private lateinit var imageRepository: ImageRepository
    @MockK private lateinit var metadataLinkRepository: EpisodeMetadataLinkRepository

    @InjectMockKs private lateinit var episodeService: EpisodeServiceImpl

    /**
     * Builds the aggregate fixture around the canonical root episode of these tests.
     *
     * @param configuration lambda receiving the builder to set the children of the aggregate.
     * @return the aggregate fixture around the "Episode" root episode.
     * @see [EpisodeWithChildrenMockKBuilder]
     */
    private fun episodeWithChildrenFixture(
        configuration: EpisodeWithChildrenMockKBuilder.() -> Unit
    ): EpisodeWithChildren =
        EpisodeWithChildrenMockKBuilder {
            episode = EpisodeMockKBuilder {
                id = Uuid.random()
                animeId = Uuid.random()
                season = 1
                number = 1
                episodeType = EpisodeType.EPISODE
                releaseDateTime = TimeUtils.now()
                duration = 1440
                createdAt = TimeUtils.now()
                updatedAt = TimeUtils.now()
            }
                .build()
            configuration()
        }
            .build()


    @Nested
    @DisplayName("tests for the 'save' method")
    inner class SaveTests {
        @Test
        @DisplayName("should persist the identity and every child of the aggregate")
        fun `should persist the identity and every child of the aggregate`() {
            // Given
            val episode = episodeWithChildrenFixture {
                localizations = listOf(
                    EpisodeLocalizationMockKBuilder {
                        id = Uuid.random()
                        createdAt = TimeUtils.now()
                        updatedAt = TimeUtils.now()
                        locale = Locale.FR_FR
                        title = "Episode"
                        description = "Description"
                    }
                        .build()
                )
                releases = listOf(
                    EpisodeReleaseMockKBuilder {
                        id = Uuid.random()
                        createdAt = TimeUtils.now()
                        updatedAt = TimeUtils.now()
                        platform = Platform.ANIMATION_DIGITAL_NETWORK
                        platformId = "3001"
                        url = "https://example.test/episodes/3001"
                        audioLocale = Locale.FR_FR
                        uncensored = false
                        releaseDateTime = TimeUtils.now()
                    }
                        .build()
                )
                images = listOf(
                    ImageMockKBuilder {
                        id = Uuid.random()
                        createdAt = TimeUtils.now()
                        updatedAt = TimeUtils.now()
                        entityId = Uuid.random()
                        type = ImageType.BANNER
                        url = "https://example.test/episode.png"
                    }
                        .build()
                )
            }
            val root = episode.episode

            every { episodeRepository.save(root) } returns root
            every { localizationRepository.save(any()) } returns episode.localizations.single()
            every { releaseRepository.save(any()) } returns episode.releases.single()
            every { imageRepository.save(any()) } returns episode.images.single()

            // When
            val saved = episodeService.save(episode)

            // Then
            verify(exactly = 1) { episodeRepository.save(root) }
            verify(exactly = 1) { localizationRepository.save(any()) }
            verify(exactly = 1) { releaseRepository.save(any()) }
            verify(exactly = 1) { imageRepository.save(any()) }
            assertEquals(root.id, saved.episode.id)
        }

        @Test
        @DisplayName("should store images under the episode identifier whatever owner the image carries")
        fun `should store images under the episode identifier whatever owner the image carries`() {
            // Given
            val episode = episodeWithChildrenFixture {
                localizations = emptyList()
                releases = emptyList()
                images = listOf(
                    ImageMockKBuilder {
                        id = Uuid.random()
                        createdAt = TimeUtils.now()
                        updatedAt = TimeUtils.now()
                        entityId = Uuid.random()
                        type = ImageType.BANNER
                        url = "https://example.test/episode.png"
                    }
                        .build()
                )
            }
            val root = episode.episode
            val stored = slot<Image>()

            every { episodeRepository.save(root) } returns root
            every { imageRepository.save(capture(stored)) } returns episode.images.single()

            // When
            episodeService.save(episode)

            // Then
            assertEquals(root.id, stored.captured.entityId)
        }

        @Test
        @DisplayName("should store children under the episode identifier whatever owner the child carries")
        fun `should store children under the episode identifier whatever owner the child carries`() {
            // Given
            val episode = episodeWithChildrenFixture {
                localizations = listOf(
                    EpisodeLocalizationMockKBuilder {
                        id = Uuid.random()
                        episodeId = Uuid.random()
                        locale = Locale.FR_FR
                        title = "Episode"
                        description = "Description"
                    }
                        .build()
                )
                releases = listOf(
                    EpisodeReleaseMockKBuilder {
                        id = Uuid.random()
                        episodeId = Uuid.random()
                        platform = Platform.ANIMATION_DIGITAL_NETWORK
                        platformId = "3001"
                        url = "https://example.test/episodes/3001"
                        audioLocale = Locale.FR_FR
                        uncensored = false
                        releaseDateTime = TimeUtils.now()
                    }
                        .build()
                )
                images = emptyList()
            }
            val root = episode.episode
            val storedLocalization = slot<EpisodeLocalization>()
            val storedPlatform = slot<EpisodeRelease>()

            every { episodeRepository.save(root) } returns root
            every { localizationRepository.save(capture(storedLocalization)) } returns episode.localizations.single()
            every { releaseRepository.save(capture(storedPlatform)) } returns episode.releases.single()

            // When
            episodeService.save(episode)

            // Then
            assertEquals(root.id, storedLocalization.captured.episodeId)
            assertEquals(root.id, storedPlatform.captured.episodeId)
        }

    }

    @Nested
    @DisplayName("tests for the read methods")
    inner class ReadTests {
        @Test
        @DisplayName("should return null when the episode does not exist")
        fun `should return null when the episode does not exist`() {
            // Given
            val unknown = Uuid.random()
            every { episodeRepository.findModelById(unknown) } returns null

            // When
            val found = episodeService.findById(unknown)

            // Then
            assertNull(found)
        }

        @Test
        @DisplayName("should return the aggregate read from the episode repository")
        fun `should return the aggregate read from the episode repository`() {
            // Given
            val episode = episodeWithChildrenFixture {
                localizations = listOf(
                    EpisodeLocalizationMockKBuilder {
                        id = Uuid.random()
                        locale = Locale.FR_FR
                        title = "Episode"
                    }
                        .build()
                )
                releases = emptyList()
                images = emptyList()
            }
            every { episodeRepository.findModelById(any()) } returns episode
            every { episodeRepository.findAllByAnimeId(any()) } returns listOf(episode)
            every {
                episodeRepository.findByAnimeIdSeasonEpisodeTypeAndNumber(any(), any(), any(), any())
            } returns episode

            // When
            val found = episodeService.findById(requireNotNull(episode.episode.id))
            val foundByAnime = episodeService.findAllByAnimeId(requireNotNull(episode.episode.animeId))
            val foundByIdentity = episodeService.findByAnimeIdSeasonEpisodeTypeAndNumber(
                requireNotNull(episode.episode.animeId),
                episode.episode.season,
                episode.episode.episodeType,
                episode.episode.number
            )

            // Then
            assertEquals("Episode", found?.localizations?.single()?.title)
            assertEquals(listOf(episode), foundByAnime)
            assertSame(episode, foundByIdentity)
        }
    }

    @Nested
    @DisplayName("tests for the paged read")
    inner class FindPageTests {
        @Test
        @DisplayName("should delegate the requested page to the repository")
        fun `should delegate the requested page to the repository`() {
            // Given
            val animeId = Uuid.random()
            val request = PageRequest(page = 1, size = 20)
            val page = Page(
                data = emptyList<EpisodeWithChildren>(),
                page = 1,
                size = 20,
                totalElements = 0
            )
            every { episodeRepository.findPageByAnimeId(animeId, request) } returns page

            // When
            val found = episodeService.findPageByAnimeId(animeId, request)

            // Then
            assertEquals(page, found)
        }
    }

    @Nested
    @DisplayName("tests for the 'saveManualReleaseDates' method")
    inner class SaveManualReleaseDatesTests {
        @Test
        @DisplayName("should delegate bulk manual release dates without touching child repositories")
        fun `should delegate bulk manual release dates without touching child repositories`() {
            // Given
            val firstId = Uuid.random()
            val secondId = Uuid.random()
            val firstDate = LocalDateTime(2007, 4, 4, 21, 0)
            val secondDate = LocalDateTime(2007, 4, 11, 21, 0)
            val updates = mapOf(firstId to firstDate, secondId to secondDate)
            val expected = listOf(
                EpisodeMockKBuilder {
                    id = firstId
                    releaseDateTime = firstDate
                    manualReleaseDate = true
                }
                    .build(),
                EpisodeMockKBuilder {
                    id = secondId
                    releaseDateTime = secondDate
                    manualReleaseDate = true
                }
                    .build()
            )
            every { episodeRepository.saveManualReleaseDates(updates) } returns expected

            // When
            val updated = episodeService.saveManualReleaseDates(updates)

            // Then
            assertEquals(expected, updated)
            verify(exactly = 1) { episodeRepository.saveManualReleaseDates(updates) }
            verify(exactly = 0) { imageRepository.findAllByEntityIds(any()) }
            verify(exactly = 0) { localizationRepository.findAllByEpisodeIds(any()) }
            verify(exactly = 0) { releaseRepository.findAllByEpisodeIds(any()) }
        }
    }

    @Nested
    @DisplayName("tests for the 'reassignPlatformReleases' method")
    inner class ReassignPlatformReleasesTests {
        @Test
        @DisplayName("should reassign platform releases and delete the orphaned source episode")
        fun `should reassign platform releases and delete the orphaned source episode`() {
            // Given: the moved release is the last release attached to the source episode
            val sourceId = Uuid.random()
            val targetId = Uuid.random()
            every {
                releaseRepository.reassignPlatformReleases(
                    sourceId,
                    targetId,
                    Platform.CRUNCHYROLL,
                    "GE00385727ZHCN"
                )
            } returns 1
            every { releaseRepository.existsByEpisodeId(sourceId) } returns false
            every { metadataLinkRepository.deleteAllByEpisodeId(sourceId) } returns 1
            every { localizationRepository.deleteAllByEpisodeId(sourceId) } returns 1
            every { imageRepository.deleteAllByEntityId(sourceId) } returns 1
            every { episodeRepository.deleteById(sourceId) } returns true

            // When
            val deleted = episodeService.reassignPlatformReleases(
                sourceId,
                targetId,
                Platform.CRUNCHYROLL,
                "GE00385727ZHCN"
            )

            // Then: the release moves and the orphaned source row plus its children are removed
            assertTrue(deleted)
            verify(exactly = 1) {
                releaseRepository.reassignPlatformReleases(
                    sourceId,
                    targetId,
                    Platform.CRUNCHYROLL,
                    "GE00385727ZHCN"
                )
            }
            verify(exactly = 1) { metadataLinkRepository.deleteAllByEpisodeId(sourceId) }
            verify(exactly = 1) { localizationRepository.deleteAllByEpisodeId(sourceId) }
            verify(exactly = 1) { imageRepository.deleteAllByEntityId(sourceId) }
            verify(exactly = 1) { episodeRepository.deleteById(sourceId) }
        }

        @Test
        @DisplayName("should keep the source episode when other releases remain attached")
        fun `should keep the source episode when other releases remain attached`() {
            // Given: another release still belongs to the source episode after reassignment
            val sourceId = Uuid.random()
            val targetId = Uuid.random()
            every {
                releaseRepository.reassignPlatformReleases(
                    sourceId,
                    targetId,
                    Platform.CRUNCHYROLL,
                    "GE00385727ZHCN"
                )
            } returns 1
            every { releaseRepository.existsByEpisodeId(sourceId) } returns true

            // When
            val deleted = episodeService.reassignPlatformReleases(
                sourceId,
                targetId,
                Platform.CRUNCHYROLL,
                "GE00385727ZHCN"
            )

            // Then: only the release moves, the source episode and its children are preserved
            assertFalse(deleted)
            verify(exactly = 0) { metadataLinkRepository.deleteAllByEpisodeId(any()) }
            verify(exactly = 0) { localizationRepository.deleteAllByEpisodeId(any()) }
            verify(exactly = 0) { imageRepository.deleteAllByEntityId(any()) }
            verify(exactly = 0) { episodeRepository.deleteById(any()) }
        }

        @Test
        @DisplayName("should do nothing when the source and target episodes are identical")
        fun `should do nothing when the source and target episodes are identical`() {
            // Given
            val episodeId = Uuid.random()

            // When
            val deleted = episodeService.reassignPlatformReleases(
                episodeId,
                episodeId,
                Platform.CRUNCHYROLL,
                "GE00385727ZHCN"
            )

            // Then
            assertFalse(deleted)
            verify(exactly = 0) {
                releaseRepository.reassignPlatformReleases(any(), any(), any(), any())
            }
            verify(exactly = 0) { episodeRepository.deleteById(any()) }
        }
    }
}
