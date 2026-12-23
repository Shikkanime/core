package fr.shikkanime.admin.usecases

import fr.shikkanime.admin.usecases.impl.TrackedShowUseCaseImpl
import fr.shikkanime.core.pagination.Page
import fr.shikkanime.core.pagination.PageRequest
import fr.shikkanime.database.builders.impl.TrackedShowMockKBuilder
import fr.shikkanime.database.builders.impl.TrackedShowWithAnimeMockKBuilder
import fr.shikkanime.database.services.TrackedShowService
import fr.shikkanime.models.Platform
import fr.shikkanime.models.TrackedShow
import io.mockk.every
import io.mockk.impl.annotations.InjectMockKs
import io.mockk.impl.annotations.MockK
import io.mockk.junit5.MockKExtension
import io.mockk.slot
import io.mockk.verify
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.extension.ExtendWith
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

@ExtendWith(MockKExtension::class)
@DisplayName("tests for the tracked show use case")
class TrackedShowUseCaseTest {
    @MockK private lateinit var trackedShowService: TrackedShowService

    @InjectMockKs private lateinit var useCase: TrackedShowUseCaseImpl

    @Nested
    @DisplayName("tests for the 'findPage' method")
    inner class FindPageTests {
        @Test
        @DisplayName("should map paged tracked shows with anime metadata to DTOs")
        fun `should map paged tracked shows with anime metadata to DTOs`() {
            // Given
            val id = Uuid.random()
            val animeId = Uuid.random()
            val request = PageRequest(page = 1, size = 20)
            val show = TrackedShowMockKBuilder {
                this.id = id
                platform = Platform.PRIME_VIDEO
                platformId = "0FHCA8284A4JP1BGB6EZM1UHXM"
                label = "Frieren"
                enabled = true
            }
                .build()
            val projection = TrackedShowWithAnimeMockKBuilder {
                trackedShow = show
                this.animeId = animeId
                animeTitle = "Frieren"
            }
                .build()
            every { trackedShowService.findPage(request, Platform.PRIME_VIDEO, "fri") } returns
                Page(listOf(projection), page = 1, size = 20, totalElements = 1L)

            // When
            val result = useCase.findPage(request, Platform.PRIME_VIDEO, "fri")

            // Then
            assertEquals(1L, result.totalElements)
            assertEquals(id, result.data.single().id)
            assertEquals(animeId, result.data.single().animeId)
            assertEquals("Frieren", result.data.single().animeTitle)
        }
    }

    @Nested
    @DisplayName("tests for the 'create' method")
    inner class CreateTests {
        @Test
        @DisplayName("should extract compact identifier from a Prime Video detail URL")
        fun `should extract compact identifier from a Prime Video detail URL`() {
            // Given
            val expectedId = "0FHCA8284A4JP1BGB6EZM1UHXM"
            val savedId = Uuid.random()
            val captured = slot<TrackedShow>()
            val persisted = TrackedShowMockKBuilder {
                id = savedId
                platform = Platform.PRIME_VIDEO
                platformId = expectedId
                label = "New show"
                enabled = true
            }
                .build()
            val projection = TrackedShowWithAnimeMockKBuilder {
                trackedShow = persisted
            }
                .build()

            every {
                trackedShowService.findByPlatformAndPlatformId(Platform.PRIME_VIDEO, expectedId)
            } returns null
            every { trackedShowService.save(capture(captured)) } returns persisted
            every { trackedShowService.findById(savedId) } returns projection

            // When
            val created = useCase.create(
                platform = Platform.PRIME_VIDEO,
                rawPlatformId = " https://www.primevideo.com/-/fr/detail/0fhca8284a4jp1bgb6ezm1uhxm?ref=123 ",
                label = "  New show  ",
                enabled = true
            )

            // Then
            assertEquals(expectedId, captured.captured.platformId)
            assertEquals("New show", captured.captured.label)
            assertEquals(savedId, created.id)
            assertEquals(expectedId, created.platformId)
        }

        @Test
        @DisplayName("should extract compact identifier from an Amazon detail URL with trailing path")
        fun `should extract compact identifier from an Amazon detail URL with trailing path`() {
            // Given
            val expectedId = "0MNO6WKB8I3016041RSOV5NKH4"
            val savedId = Uuid.random()
            val persisted = TrackedShowMockKBuilder {
                id = savedId
                platform = Platform.PRIME_VIDEO
                platformId = expectedId
                enabled = true
            }
                .build()

            every {
                trackedShowService.findByPlatformAndPlatformId(Platform.PRIME_VIDEO, expectedId)
            } returns null
            every { trackedShowService.save(any()) } returns persisted
            every { trackedShowService.findById(savedId) } returns null

            // When
            val created = useCase.create(
                platform = Platform.PRIME_VIDEO,
                rawPlatformId = "https://www.amazon.fr/gp/video/detail/$expectedId/ref=atv_dp#top",
                label = "   ",
                enabled = true
            )

            // Then
            assertEquals(expectedId, created.platformId)
            assertNull(created.label)
        }

        @Test
        @DisplayName("should reject unsupported platforms")
        fun `should reject unsupported platforms`() {
            // Given / When / Then
            assertThrows<IllegalArgumentException> {
                useCase.create(Platform.CRUNCHYROLL, "0FHCA8284A4JP1BGB6EZM1UHXM", null, true)
            }
        }

        @Test
        @DisplayName("should reject malformed Prime Video identifiers")
        fun `should reject malformed Prime Video identifiers`() {
            // Given / When / Then
            assertThrows<IllegalArgumentException> {
                useCase.create(Platform.PRIME_VIDEO, "bad-id!", null, true)
            }
        }

        @Test
        @DisplayName("should throw DuplicateTrackedShowException when show already exists")
        fun `should throw DuplicateTrackedShowException when show already exists`() {
            // Given
            val existingId = "0FHCA8284A4JP1BGB6EZM1UHXM"
            val existing = TrackedShowMockKBuilder {
                id = Uuid.random()
                platform = Platform.PRIME_VIDEO
                platformId = existingId
                enabled = true
            }
                .build()
            every {
                trackedShowService.findByPlatformAndPlatformId(Platform.PRIME_VIDEO, existingId)
            } returns existing

            // When / Then
            assertThrows<DuplicateTrackedShowException> {
                useCase.create(Platform.PRIME_VIDEO, existingId, null, true)
            }
            verify(exactly = 0) { trackedShowService.save(any()) }
        }
    }

    @Nested
    @DisplayName("tests for the 'update' method")
    inner class UpdateTests {
        @Test
        @DisplayName("should return null when updating an unknown tracked show")
        fun `should return null when updating an unknown tracked show`() {
            // Given
            val id = Uuid.random()
            every { trackedShowService.findById(id) } returns null

            // When
            val updated = useCase.update(id, "Label", false)

            // Then
            assertNull(updated)
        }

        @Test
        @DisplayName("should update label and enabled state of an existing tracked show")
        fun `should update label and enabled state of an existing tracked show`() {
            // Given
            val id = Uuid.random()
            val stored = TrackedShow(
                id = id,
                createdAt = null,
                updatedAt = null,
                platform = Platform.PRIME_VIDEO,
                platformId = "0FHCA8284A4JP1BGB6EZM1UHXM",
                label = "Old",
                enabled = true
            )
            val projection = TrackedShowWithAnimeMockKBuilder {
                trackedShow = stored
                animeId = Uuid.random()
                animeTitle = "Frieren"
            }
                .build()
            every { trackedShowService.findById(id) } returns projection
            every { trackedShowService.save(any()) } answers { firstArg() }

            // When
            val updated = useCase.update(id, "  New label  ", false)

            // Then
            assertEquals("New label", updated?.label)
            assertFalse(requireNotNull(updated).enabled)
            assertEquals("Frieren", updated.animeTitle)
        }
    }

    @Nested
    @DisplayName("tests for the 'delete' method")
    inner class DeleteTests {
        @Test
        @DisplayName("should delegate deletion to tracked show service")
        fun `should delegate deletion to tracked show service`() {
            // Given
            val id = Uuid.random()
            every { trackedShowService.deleteById(id) } returns true

            // When
            val deleted = useCase.delete(id)

            // Then
            assertTrue(deleted)
            verify(exactly = 1) { trackedShowService.deleteById(id) }
        }
    }
}
