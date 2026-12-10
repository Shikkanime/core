package fr.shikkanime.admin.controllers

import fr.shikkanime.admin.dtos.episode.AdminBulkReleaseDatesResultDto
import fr.shikkanime.admin.dtos.requests.BulkUpdateEpisodeReleaseDatesRequest
import fr.shikkanime.admin.dtos.requests.EpisodeReleaseDateEntryRequest
import fr.shikkanime.admin.usecases.EpisodeReleaseDateUseCase
import fr.shikkanime.admin.usecases.FindEpisodeDetailUseCase
import fr.shikkanime.admin.usecases.FindLatestEpisodesUseCase
import fr.shikkanime.database.services.EpisodeService
import io.ktor.http.HttpStatusCode
import io.mockk.every
import io.mockk.impl.annotations.InjectMockKs
import io.mockk.impl.annotations.MockK
import io.mockk.junit5.MockKExtension
import io.mockk.verify
import kotlinx.datetime.LocalDateTime
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import kotlin.test.assertEquals
import kotlin.uuid.Uuid

@ExtendWith(MockKExtension::class)
@DisplayName("tests for EpisodeController")
class EpisodeControllerTest {
    @MockK private lateinit var episodeService: EpisodeService
    @MockK private lateinit var findEpisodeDetailUseCase: FindEpisodeDetailUseCase
    @MockK private lateinit var findLatestEpisodesUseCase: FindLatestEpisodesUseCase
    @MockK private lateinit var episodeReleaseDateUseCase: EpisodeReleaseDateUseCase

    @InjectMockKs private lateinit var episodeController: EpisodeController

    @Nested
    @DisplayName("tests for the 'updateReleaseDates' method")
    inner class UpdateReleaseDatesTests {
        @Test
        @DisplayName("should reject duplicate episode identifiers with HTTP 400")
        fun `should reject duplicate episode identifiers with HTTP 400`() {
            // Given
            val duplicateId = Uuid.random()
            val request = BulkUpdateEpisodeReleaseDatesRequest(
                updates = listOf(
                    EpisodeReleaseDateEntryRequest(duplicateId, LocalDateTime(2007, 4, 4, 21, 0)),
                    EpisodeReleaseDateEntryRequest(duplicateId, LocalDateTime(2007, 4, 11, 21, 0))
                )
            )

            // When
            val response = episodeController.updateReleaseDates(request)

            // Then
            assertEquals(HttpStatusCode.BadRequest, response.status)
            verify(exactly = 0) { episodeReleaseDateUseCase.updateAll(any()) }
        }

        @Test
        @DisplayName("should convert valid updates to a map and return HTTP 200")
        fun `should convert valid updates to a map and return HTTP 200`() {
            // Given
            val firstId = Uuid.random()
            val secondId = Uuid.random()
            val firstDate = LocalDateTime(2007, 4, 4, 21, 0)
            val secondDate = LocalDateTime(2007, 4, 11, 21, 0)
            val request = BulkUpdateEpisodeReleaseDatesRequest(
                updates = listOf(
                    EpisodeReleaseDateEntryRequest(firstId, firstDate),
                    EpisodeReleaseDateEntryRequest(secondId, secondDate)
                )
            )
            val expectedMap = mapOf(firstId to firstDate, secondId to secondDate)
            val expectedBody = AdminBulkReleaseDatesResultDto(updatedCount = 2)
            every { episodeReleaseDateUseCase.updateAll(expectedMap) } returns expectedBody

            // When
            val response = episodeController.updateReleaseDates(request)

            // Then
            assertEquals(HttpStatusCode.OK, response.status)
            assertEquals(expectedBody, response.body)
            verify(exactly = 1) { episodeReleaseDateUseCase.updateAll(expectedMap) }
        }
    }
}
