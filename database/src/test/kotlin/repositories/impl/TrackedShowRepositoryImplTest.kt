package fr.shikkanime.database.repositories.impl

import fr.shikkanime.core.TimeUtils
import fr.shikkanime.core.pagination.PageRequest
import fr.shikkanime.database.DatabaseManager
import fr.shikkanime.database.builders.impl.TrackedShowMockKBuilder
import fr.shikkanime.models.Platform
import fr.shikkanime.models.TrackedShow
import io.mockk.impl.annotations.InjectMockKs
import io.mockk.junit5.MockKExtension
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.extension.ExtendWith
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

@ExtendWith(MockKExtension::class)
@DisplayName("tests for the tracked show repository")
class TrackedShowRepositoryImplTest {
    @InjectMockKs private lateinit var trackedShowRepository: TrackedShowRepositoryImpl

    @BeforeEach
    fun setUp() {
        val databaseManager = DatabaseManager("jdbc:h2:mem:${Uuid.random()};DB_CLOSE_DELAY=-1")
        databaseManager.databaseWrapper.connect()
        databaseManager.databaseWrapper.initializeSchema()
    }

    @Nested
    @DisplayName("tests for the 'findAllByPlatformAndEnabled' method")
    inner class FindAllByPlatformAndEnabledTests {
        @Test
        @DisplayName("should return only enabled shows for the requested platform sorted by platform id")
        fun `should return only enabled shows for the requested platform sorted by platform id`() {
            // Given
            transaction {
                trackedShowRepository.save(
                    TrackedShowMockKBuilder {
                        id = Uuid.random()
                        platform = Platform.PRIME_VIDEO
                        platformId = "SHOWB"
                        enabled = true
                    }
                        .build()
                )
                trackedShowRepository.save(
                    TrackedShowMockKBuilder {
                        id = Uuid.random()
                        platform = Platform.PRIME_VIDEO
                        platformId = "SHOWA"
                        enabled = true
                    }
                        .build()
                )
                trackedShowRepository.save(
                    TrackedShowMockKBuilder {
                        id = Uuid.random()
                        platform = Platform.PRIME_VIDEO
                        platformId = "SHOWC"
                        enabled = false
                    }
                        .build()
                )
                trackedShowRepository.save(
                    TrackedShowMockKBuilder {
                        id = Uuid.random()
                        platform = Platform.NETFLIX
                        platformId = "SHOWD"
                        enabled = true
                    }
                        .build()
                )
            }

            // When
            val found = transaction {
                trackedShowRepository.findAllByPlatformAndEnabled(Platform.PRIME_VIDEO, enabled = true)
            }

            // Then
            assertEquals(listOf("SHOWA", "SHOWB"), found.map(TrackedShow::platformId))
        }
    }

    @Nested
    @DisplayName("tests for the 'findPage' method")
    inner class FindPageTests {
        @Test
        @DisplayName("should paginate and filter tracked shows by platform and search term")
        fun `should paginate and filter tracked shows by platform and search term`() {
            // Given
            val targetId = Uuid.random()
            transaction {
                trackedShowRepository.save(
                    TrackedShowMockKBuilder {
                        id = targetId
                        platform = Platform.PRIME_VIDEO
                        platformId = "0ALPHA123456"
                        label = "Frieren"
                        enabled = true
                    }
                        .build()
                )
                trackedShowRepository.save(
                    TrackedShowMockKBuilder {
                        id = Uuid.random()
                        platform = Platform.PRIME_VIDEO
                        platformId = "0BETA123456"
                        label = "Dandadan"
                        enabled = false
                    }
                        .build()
                )
                trackedShowRepository.save(
                    TrackedShowMockKBuilder {
                        id = Uuid.random()
                        platform = Platform.NETFLIX
                        platformId = "0GAMMA123456"
                        label = "Frieren Netflix"
                        enabled = true
                    }
                        .build()
                )
            }

            // When
            val byLabel = transaction {
                trackedShowRepository.findPage(
                    PageRequest(page = 1, size = 10),
                    Platform.PRIME_VIDEO,
                    "frie"
                )
            }
            val byUuid = transaction {
                trackedShowRepository.findPage(
                    PageRequest(page = 1, size = 10),
                    null,
                    targetId.toString()
                )
            }
            val paged = transaction {
                trackedShowRepository.findPage(
                    PageRequest(page = 1, size = 1),
                    Platform.PRIME_VIDEO,
                    null
                )
            }

            // Then
            assertEquals(1L, byLabel.totalElements)
            assertEquals("0ALPHA123456", byLabel.data.single().platformId)
            assertEquals(1L, byUuid.totalElements)
            assertEquals(targetId, byUuid.data.single().id)
            assertEquals(2L, paged.totalElements)
            assertEquals(1, paged.data.size)
        }
    }

    @Nested
    @DisplayName("tests for the 'save' method")
    inner class SaveTests {
        @Test
        @DisplayName("should insert a tracked show and skip rewriting when unchanged")
        fun `should insert a tracked show and skip rewriting when unchanged`() {
            // Given
            val showId = Uuid.random()
            val candidate = TrackedShowMockKBuilder {
                id = showId
                platform = Platform.PRIME_VIDEO
                platformId = "0SAVE123456"
                label = "Initial"
                enabled = true
            }
                .build()

            // When
            val inserted = transaction { trackedShowRepository.save(candidate) }
            val unchanged = transaction { trackedShowRepository.save(candidate) }

            // Then
            assertEquals(showId, inserted.id)
            assertEquals("Initial", inserted.label)
            assertEquals(inserted.updatedAt, unchanged.updatedAt)
        }

        @Test
        @DisplayName("should update label and enabled state when matching by platform and platform id")
        fun `should update label and enabled state when matching by platform and platform id`() {
            // Given
            val showId = Uuid.random()
            transaction {
                trackedShowRepository.save(
                    TrackedShowMockKBuilder {
                        id = showId
                        platform = Platform.PRIME_VIDEO
                        platformId = "0UPD1234567"
                        label = "Before"
                        enabled = true
                    }
                        .build()
                )
            }

            // When
            val updated = transaction {
                trackedShowRepository.save(
                    TrackedShowMockKBuilder {
                        id = null
                        platform = Platform.PRIME_VIDEO
                        platformId = "0UPD1234567"
                        label = "After"
                        enabled = false
                    }
                        .build()
                )
            }

            // Then
            assertEquals(showId, updated.id)
            assertEquals("After", updated.label)
            assertFalse(updated.enabled)
        }
    }

    @Nested
    @DisplayName("tests for the 'countByPlatform' method")
    inner class CountByPlatformTests {
        @Test
        @DisplayName("should count tracked shows for the requested platform only")
        fun `should count tracked shows for the requested platform only`() {
            // Given
            transaction {
                trackedShowRepository.save(
                    TrackedShowMockKBuilder {
                        id = Uuid.random()
                        platform = Platform.PRIME_VIDEO
                        platformId = "0CNT1234567"
                        enabled = true
                    }
                        .build()
                )
                trackedShowRepository.save(
                    TrackedShowMockKBuilder {
                        id = Uuid.random()
                        platform = Platform.NETFLIX
                        platformId = "0CNT7654321"
                        enabled = true
                    }
                        .build()
                )
            }

            // When
            val primeCount = transaction { trackedShowRepository.countByPlatform(Platform.PRIME_VIDEO) }
            val disneyCount = transaction { trackedShowRepository.countByPlatform(Platform.DISNEY_PLUS) }

            // Then
            assertEquals(1L, primeCount)
            assertEquals(0L, disneyCount)
        }
    }

    @Nested
    @DisplayName("tests for the 'updateLastDetectedAt' method")
    inner class UpdateLastDetectedAtTests {
        @Test
        @DisplayName("should stamp lastDetectedAt only on matching shows in one batch update")
        fun `should stamp lastDetectedAt only on matching shows in one batch update`() {
            // Given
            val detectedAt = TimeUtils.now()
            transaction {
                trackedShowRepository.save(
                    TrackedShowMockKBuilder {
                        id = Uuid.random()
                        platform = Platform.PRIME_VIDEO
                        platformId = "0DET1234567"
                        enabled = true
                    }
                        .build()
                )
                trackedShowRepository.save(
                    TrackedShowMockKBuilder {
                        id = Uuid.random()
                        platform = Platform.PRIME_VIDEO
                        platformId = "0DET7654321"
                        enabled = true
                    }
                        .build()
                )
            }

            // When
            val updatedCount = transaction {
                trackedShowRepository.updateLastDetectedAt(
                    Platform.PRIME_VIDEO,
                    listOf("0DET1234567"),
                    detectedAt
                )
            }
            val hit = transaction {
                trackedShowRepository.findByPlatformAndPlatformId(Platform.PRIME_VIDEO, "0DET1234567")
            }
            val untouched = transaction {
                trackedShowRepository.findByPlatformAndPlatformId(Platform.PRIME_VIDEO, "0DET7654321")
            }

            // Then
            assertEquals(1, updatedCount)
            assertNotNull(hit?.lastDetectedAt)
            assertNull(untouched?.lastDetectedAt)
        }

        @Test
        @DisplayName("should return zero without updating when platform id list is empty")
        fun `should return zero without updating when platform id list is empty`() {
            // Given
            val detectedAt = TimeUtils.now()

            // When
            val updatedCount = transaction {
                trackedShowRepository.updateLastDetectedAt(Platform.PRIME_VIDEO, emptyList(), detectedAt)
            }

            // Then
            assertEquals(0, updatedCount)
        }
    }

    @Nested
    @DisplayName("tests for the 'deleteById' method")
    inner class DeleteByIdTests {
        @Test
        @DisplayName("should delete an existing tracked show and return false for an unknown id")
        fun `should delete an existing tracked show and return false for an unknown id`() {
            // Given
            val showId = Uuid.random()
            transaction {
                trackedShowRepository.save(
                    TrackedShowMockKBuilder {
                        id = showId
                        platform = Platform.PRIME_VIDEO
                        platformId = "0DEL1234567"
                        enabled = true
                    }
                        .build()
                )
            }

            // When
            val deleted = transaction { trackedShowRepository.deleteById(showId) }
            val deletedAgain = transaction { trackedShowRepository.deleteById(showId) }
            val found = transaction {
                trackedShowRepository.findByPlatformAndPlatformId(Platform.PRIME_VIDEO, "0DEL1234567")
            }

            // Then
            assertTrue(deleted)
            assertFalse(deletedAgain)
            assertNull(found)
        }
    }
}
