package fr.shikkanime.admin.usecases

import fr.shikkanime.admin.dtos.episode.AdminBulkReleaseDatesResultDto
import fr.shikkanime.admin.dtos.episode.AdminEpisodeDetailDto
import fr.shikkanime.admin.dtos.episode.EpisodeWithMetadataLinks
import fr.shikkanime.admin.dtos.episode.toAdminDetailDto
import fr.shikkanime.admin.usecases.impl.EpisodeReleaseDateUseCaseImpl
import fr.shikkanime.core.TimeUtils
import fr.shikkanime.database.builders.impl.EpisodeMockKBuilder
import fr.shikkanime.database.builders.impl.EpisodeWithChildrenMockKBuilder
import fr.shikkanime.database.services.EpisodeService
import fr.shikkanime.models.EpisodeType
import io.mockk.every
import io.mockk.impl.annotations.InjectMockKs
import io.mockk.impl.annotations.MockK
import io.mockk.junit5.MockKExtension
import io.mockk.verify
import kotlinx.datetime.LocalDateTime
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.extension.ExtendWith
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.uuid.Uuid

@ExtendWith(MockKExtension::class)
@DisplayName("tests for EpisodeReleaseDateUseCase")
class EpisodeReleaseDateUseCaseTest {
    @MockK private lateinit var episodeService: EpisodeService
    @MockK private lateinit var findEpisodeDetailUseCase: FindEpisodeDetailUseCase

    @InjectMockKs private lateinit var episodeReleaseDateUseCase: EpisodeReleaseDateUseCaseImpl

    private fun episodeDetailFixture(
        episodeId: Uuid,
        releaseDateTime: LocalDateTime,
        manualReleaseDate: Boolean
    ): AdminEpisodeDetailDto =
        EpisodeWithMetadataLinks(
            episode = EpisodeWithChildrenMockKBuilder {
                episode = EpisodeMockKBuilder {
                    id = episodeId
                    animeId = Uuid.random()
                    season = 1
                    episodeType = EpisodeType.EPISODE
                    number = 1
                    this.releaseDateTime = releaseDateTime
                    duration = 1440
                    createdAt = TimeUtils.now()
                    updatedAt = TimeUtils.now()
                    this.manualReleaseDate = manualReleaseDate
                }
                    .build()
                images = emptyList()
                localizations = emptyList()
                releases = emptyList()
            }
                .build(),
            metadataLinks = emptyList()
        )
            .toAdminDetailDto()

    @Nested
    @DisplayName("tests for the 'update' method")
    inner class UpdateTests {
        @Test
        @DisplayName("should return the reloaded episode detail when the episode exists")
        fun `should return the reloaded episode detail when the episode exists`() {
            // Given
            val episodeId = Uuid.random()
            val pinnedDate = LocalDateTime(2007, 4, 4, 21, 0)
            val saved = EpisodeWithChildrenMockKBuilder {
                episode = EpisodeMockKBuilder {
                    id = episodeId
                    releaseDateTime = pinnedDate
                    manualReleaseDate = true
                }
                    .build()
            }
                .build()
            val detail = episodeDetailFixture(episodeId, pinnedDate, manualReleaseDate = true)
            every { episodeService.saveManualReleaseDate(episodeId, pinnedDate) } returns saved
            every { findEpisodeDetailUseCase.findById(episodeId) } returns detail

            // When
            val result = episodeReleaseDateUseCase.update(episodeId, pinnedDate)

            // Then
            assertSame(detail, result)
            verify(exactly = 1) { episodeService.saveManualReleaseDate(episodeId, pinnedDate) }
            verify(exactly = 1) { findEpisodeDetailUseCase.findById(episodeId) }
        }

        @Test
        @DisplayName("should return null when the episode does not exist")
        fun `should return null when the episode does not exist`() {
            // Given
            val unknownId = Uuid.random()
            val pinnedDate = LocalDateTime(2007, 4, 4, 21, 0)
            every { episodeService.saveManualReleaseDate(unknownId, pinnedDate) } returns null

            // When
            val result = episodeReleaseDateUseCase.update(unknownId, pinnedDate)

            // Then
            assertNull(result)
            verify(exactly = 0) { findEpisodeDetailUseCase.findById(any()) }
        }
    }

    @Nested
    @DisplayName("tests for the 'reset' method")
    inner class ResetTests {
        @Test
        @DisplayName("should return the reloaded episode detail when the override is released")
        fun `should return the reloaded episode detail when the override is released`() {
            // Given
            val episodeId = Uuid.random()
            val currentDate = LocalDateTime(2007, 4, 4, 21, 0)
            val released = EpisodeWithChildrenMockKBuilder {
                episode = EpisodeMockKBuilder {
                    id = episodeId
                    releaseDateTime = currentDate
                    manualReleaseDate = false
                }
                    .build()
            }
                .build()
            val detail = episodeDetailFixture(episodeId, currentDate, manualReleaseDate = false)
            every { episodeService.clearManualReleaseDate(episodeId) } returns released
            every { findEpisodeDetailUseCase.findById(episodeId) } returns detail

            // When
            val result = episodeReleaseDateUseCase.reset(episodeId)

            // Then
            assertSame(detail, result)
            verify(exactly = 1) { episodeService.clearManualReleaseDate(episodeId) }
            verify(exactly = 1) { findEpisodeDetailUseCase.findById(episodeId) }
        }

        @Test
        @DisplayName("should return null when the episode does not exist")
        fun `should return null when the episode does not exist`() {
            // Given
            val unknownId = Uuid.random()
            every { episodeService.clearManualReleaseDate(unknownId) } returns null

            // When
            val result = episodeReleaseDateUseCase.reset(unknownId)

            // Then
            assertNull(result)
            verify(exactly = 0) { findEpisodeDetailUseCase.findById(any()) }
        }
    }

    @Nested
    @DisplayName("tests for the 'updateAll' method")
    inner class UpdateAllTests {
        @Test
        @DisplayName("should return the updated episode count when episodes match")
        fun `should return the updated episode count when episodes match`() {
            // Given
            val firstId = Uuid.random()
            val secondId = Uuid.random()
            val firstDate = LocalDateTime(2007, 4, 4, 21, 0)
            val secondDate = LocalDateTime(2007, 4, 11, 21, 0)
            val updatedEpisodes = listOf(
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
            val updates = mapOf(firstId to firstDate, secondId to secondDate)
            every { episodeService.saveManualReleaseDates(updates) } returns updatedEpisodes

            // When
            val result = episodeReleaseDateUseCase.updateAll(updates)

            // Then
            assertEquals(AdminBulkReleaseDatesResultDto(updatedCount = 2), result)
            verify(exactly = 1) { episodeService.saveManualReleaseDates(updates) }
        }

        @Test
        @DisplayName("should return null when none of the provided episodes exist")
        fun `should return null when none of the provided episodes exist`() {
            // Given
            val unknownId = Uuid.random()
            val pinnedDate = LocalDateTime(2007, 4, 4, 21, 0)
            val updates = mapOf(unknownId to pinnedDate)
            every { episodeService.saveManualReleaseDates(updates) } returns emptyList()

            // When
            val result = episodeReleaseDateUseCase.updateAll(updates)

            // Then
            assertNull(result)
            verify(exactly = 1) { episodeService.saveManualReleaseDates(updates) }
        }

        @Test
        @DisplayName("should reject an empty batch")
        fun `should reject an empty batch`() {
            // Given
            val emptyBatch = emptyMap<Uuid, LocalDateTime>()

            // When & Then
            assertThrows<IllegalArgumentException> {
                episodeReleaseDateUseCase.updateAll(emptyBatch)
            }
            verify(exactly = 0) { episodeService.saveManualReleaseDates(any()) }
        }

        @Test
        @DisplayName("should reject a batch exceeding the maximum allowed size")
        fun `should reject a batch exceeding the maximum allowed size`() {
            // Given
            val pinnedDate = LocalDateTime(2007, 4, 4, 21, 0)
            val oversizedBatch = buildMap(EpisodeReleaseDateUseCaseImpl.MAX_BULK_UPDATES + 1) {
                repeat(EpisodeReleaseDateUseCaseImpl.MAX_BULK_UPDATES + 1) {
                    put(Uuid.random(), pinnedDate)
                }
            }

            // When & Then
            assertThrows<IllegalArgumentException> {
                episodeReleaseDateUseCase.updateAll(oversizedBatch)
            }
            verify(exactly = 0) { episodeService.saveManualReleaseDates(any()) }
        }

        @Test
        @DisplayName("should accept a batch at the maximum allowed size")
        fun `should accept a batch at the maximum allowed size`() {
            // Given
            val pinnedDate = LocalDateTime(2007, 4, 4, 21, 0)
            val maxBatch = buildMap(EpisodeReleaseDateUseCaseImpl.MAX_BULK_UPDATES) {
                repeat(EpisodeReleaseDateUseCaseImpl.MAX_BULK_UPDATES) {
                    put(Uuid.random(), pinnedDate)
                }
            }
            val updatedEpisodes = maxBatch.map { (id, date) ->
                EpisodeMockKBuilder {
                    this.id = id
                    releaseDateTime = date
                    manualReleaseDate = true
                }
                    .build()
            }
            every { episodeService.saveManualReleaseDates(any()) } returns updatedEpisodes

            // When
            val result = episodeReleaseDateUseCase.updateAll(maxBatch)

            // Then
            assertEquals(
                AdminBulkReleaseDatesResultDto(
                    updatedCount = EpisodeReleaseDateUseCaseImpl.MAX_BULK_UPDATES
                ),
                result
            )
            verify(exactly = 1) { episodeService.saveManualReleaseDates(any()) }
        }
    }
}
