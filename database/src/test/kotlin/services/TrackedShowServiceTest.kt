package fr.shikkanime.database.services

import fr.shikkanime.core.pagination.Page
import fr.shikkanime.core.pagination.PageRequest
import fr.shikkanime.database.builders.impl.AnimeMockKBuilder
import fr.shikkanime.database.builders.impl.AnimePlatformMockKBuilder
import fr.shikkanime.database.builders.impl.TrackedShowMockKBuilder
import fr.shikkanime.database.repositories.AnimePlatformRepository
import fr.shikkanime.database.repositories.AnimeRepository
import fr.shikkanime.database.repositories.TrackedShowRepository
import fr.shikkanime.database.services.impl.TrackedShowServiceImpl
import fr.shikkanime.models.Platform
import io.mockk.every
import io.mockk.impl.annotations.InjectMockKs
import io.mockk.impl.annotations.MockK
import io.mockk.junit5.MockKExtension
import io.mockk.verify
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

@ExtendWith(MockKExtension::class)
@DisplayName("tests for the tracked show service")
class TrackedShowServiceTest {
    @MockK private lateinit var trackedShowRepository: TrackedShowRepository
    @MockK private lateinit var animePlatformRepository: AnimePlatformRepository
    @MockK private lateinit var animeRepository: AnimeRepository

    @InjectMockKs private lateinit var trackedShowService: TrackedShowServiceImpl

    @Nested
    @DisplayName("tests for the 'findPage' method")
    inner class FindPageTests {
        @Test
        @DisplayName("should attach resolved anime titles using one batch lookup per platform")
        fun `should attach resolved anime titles using one batch lookup per platform`() {
            // Given
            val animeId = Uuid.random()
            val showLinked = TrackedShowMockKBuilder {
                id = Uuid.random()
                platform = Platform.PRIME_VIDEO
                platformId = "SHOW1"
                enabled = true
            }
                .build()
            val showUnlinked = TrackedShowMockKBuilder {
                id = Uuid.random()
                platform = Platform.PRIME_VIDEO
                platformId = "SHOW2"
                label = "Pending"
                enabled = true
            }
                .build()
            val link = AnimePlatformMockKBuilder {
                this.animeId = animeId
                platform = Platform.PRIME_VIDEO
                platformId = "SHOW1"
            }
                .build()
            val anime = AnimeMockKBuilder {
                id = animeId
                normalizedTitle = "Frieren"
            }
                .build()
            val request = PageRequest(page = 1, size = 20)

            every { trackedShowRepository.findPage(request, Platform.PRIME_VIDEO, null) } returns
                Page(listOf(showLinked, showUnlinked), page = 1, size = 20, totalElements = 2L)
            every {
                animePlatformRepository.findAllByPlatformAndPlatformIds(
                    Platform.PRIME_VIDEO,
                    listOf("SHOW1", "SHOW2")
                )
            } returns listOf(link)
            every { animeRepository.findModelsByIds(listOf(animeId)) } returns mapOf(animeId to anime)

            // When
            val page = trackedShowService.findPage(request, Platform.PRIME_VIDEO, null)

            // Then
            assertEquals(2L, page.totalElements)
            assertEquals(animeId, page.data[0].animeId)
            assertEquals("Frieren", page.data[0].animeTitle)
            assertNull(page.data[1].animeId)
            assertNull(page.data[1].animeTitle)
            verify(exactly = 1) {
                animePlatformRepository.findAllByPlatformAndPlatformIds(
                    Platform.PRIME_VIDEO,
                    listOf("SHOW1", "SHOW2")
                )
            }
            verify(exactly = 1) { animeRepository.findModelsByIds(listOf(animeId)) }
        }
    }

    @Nested
    @DisplayName("tests for the 'seedIfEmpty' method")
    inner class SeedIfEmptyTests {
        @Test
        @DisplayName("should seed distinct non-blank identifiers when platform table is empty")
        fun `should seed distinct non-blank identifiers when platform table is empty`() {
            // Given
            every { trackedShowRepository.countByPlatform(Platform.PRIME_VIDEO) } returns 0L
            every { trackedShowRepository.save(any()) } answers { firstArg() }

            // When
            val inserted = trackedShowService.seedIfEmpty(
                Platform.PRIME_VIDEO,
                listOf(" ID1 ", "ID2", "ID1", "  ")
            )

            // Then
            assertEquals(2, inserted)
            verify(exactly = 2) { trackedShowRepository.save(any()) }
        }

        @Test
        @DisplayName("should skip seeding when platform already has tracked shows")
        fun `should skip seeding when platform already has tracked shows`() {
            // Given
            every { trackedShowRepository.countByPlatform(Platform.PRIME_VIDEO) } returns 5L

            // When
            val inserted = trackedShowService.seedIfEmpty(Platform.PRIME_VIDEO, listOf("ID1", "ID2"))

            // Then
            assertEquals(0, inserted)
            verify(exactly = 0) { trackedShowRepository.save(any()) }
        }
    }

    @Nested
    @DisplayName("tests for the 'deleteById' method")
    inner class DeleteByIdTests {
        @Test
        @DisplayName("should delegate deletion to repository")
        fun `should delegate deletion to repository`() {
            // Given
            val id = Uuid.random()
            every { trackedShowRepository.deleteById(id) } returns true

            // When
            val deleted = trackedShowService.deleteById(id)

            // Then
            assertTrue(deleted)
            verify(exactly = 1) { trackedShowRepository.deleteById(id) }
        }
    }
}
