package fr.shikkanime.database.repositories.impl

import fr.shikkanime.database.DatabaseManager
import fr.shikkanime.database.builders.impl.AnimePlatformMockKBuilder
import fr.shikkanime.database.builders.impl.savedAnime
import fr.shikkanime.database.entities.AnimeTable
import fr.shikkanime.database.repositories.AnimeRepository
import fr.shikkanime.models.Platform
import io.mockk.every
import io.mockk.impl.annotations.InjectMockKs
import io.mockk.impl.annotations.MockK
import io.mockk.junit5.MockKExtension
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
import kotlin.uuid.Uuid

@ExtendWith(MockKExtension::class)
@DisplayName("tests for the anime platform repository")
class AnimePlatformRepositoryImplTest {
    @MockK private lateinit var animeRepository: AnimeRepository

    @InjectMockKs private lateinit var platformRepository: AnimePlatformRepositoryImpl

    @BeforeEach
    fun setUp() {
        val databaseManager = DatabaseManager("jdbc:h2:mem:${Uuid.random()};DB_CLOSE_DELAY=-1")
        databaseManager.databaseWrapper.connect()
        databaseManager.databaseWrapper.initializeSchema()

        every { animeRepository.getReference(any()) } answers { EntityID(firstArg(), AnimeTable) }
    }

    @Nested
    @DisplayName("tests for the 'findAllByAnimeIds' method")
    inner class FindAllByAnimeIdsTests {
        @Test
        @DisplayName("should load the platform links of every given anime in one grouped read")
        fun `should load the platform links of every given anime in one grouped read`() {
            // Given
            val anime = savedAnime()
            transaction {
                platformRepository.save(
                    AnimePlatformMockKBuilder {
                        id = Uuid.random()
                        animeId = anime.id
                        platform = Platform.ANIMATION_DIGITAL_NETWORK
                        platformId = "123"
                    }
                        .build()
                )
            }

            // When
            val found = transaction {
                platformRepository.findAllByAnimeIds(listOf(requireNotNull(anime.id)))
            }

            // Then
            assertEquals("123", found[anime.id]?.single()?.platformId)
        }
    }

    @Nested
    @DisplayName("tests for the 'findAllByPlatformAndPlatformIds' method")
    inner class FindAllByPlatformAndPlatformIdsTests {
        @Test
        @DisplayName("should return only links matching the platform and requested identifiers")
        fun `should return only links matching the platform and requested identifiers`() {
            // Given
            val anime = savedAnime()
            transaction {
                platformRepository.save(
                    AnimePlatformMockKBuilder {
                        id = Uuid.random()
                        animeId = anime.id
                        platform = Platform.PRIME_VIDEO
                        platformId = "PV1"
                    }
                        .build()
                )
                platformRepository.save(
                    AnimePlatformMockKBuilder {
                        id = Uuid.random()
                        animeId = anime.id
                        platform = Platform.NETFLIX
                        platformId = "PV1"
                    }
                        .build()
                )
            }

            // When
            val found = transaction {
                platformRepository.findAllByPlatformAndPlatformIds(Platform.PRIME_VIDEO, listOf("PV1"))
            }
            val empty = transaction {
                platformRepository.findAllByPlatformAndPlatformIds(Platform.PRIME_VIDEO, emptyList())
            }

            // Then
            assertEquals(1, found.size)
            assertEquals(Platform.PRIME_VIDEO, found.single().platform)
            assertEquals("PV1", found.single().platformId)
            assertEquals(0, empty.size)
        }
    }

    @Nested
    @DisplayName("tests for the 'save' method")
    inner class SaveTests {
        @Test
        @DisplayName("should insert a link for a new platform identifier")
        fun `should insert a link for a new platform identifier`() {
            // Given
            val anime = savedAnime()
            val link = AnimePlatformMockKBuilder {
                id = Uuid.random()
                animeId = anime.id
                platform = Platform.ANIMATION_DIGITAL_NETWORK
                platformId = "123"
            }
                .build()

            // When
            val saved = transaction { platformRepository.save(link) }

            // Then
            val found = assertNotNull(
                transaction { platformRepository.findModelById(requireNotNull(saved.id)) }
            )
            assertEquals(Platform.ANIMATION_DIGITAL_NETWORK, found.platform)
            assertEquals("123", found.platformId)
        }

        @Test
        @DisplayName("should keep the same row when the platform link is saved twice")
        fun `should keep the same row when the platform link is saved twice`() {
            // Given
            val anime = savedAnime()
            val first = transaction {
                platformRepository.save(
                    AnimePlatformMockKBuilder {
                        id = Uuid.random()
                        animeId = anime.id
                        platform = Platform.ANIMATION_DIGITAL_NETWORK
                        platformId = "123"
                    }
                        .build()
                )
            }

            // When
            val second = transaction {
                platformRepository.save(
                    AnimePlatformMockKBuilder {
                        id = Uuid.random()
                        animeId = anime.id
                        platform = Platform.ANIMATION_DIGITAL_NETWORK
                        platformId = "123"
                    }
                        .build()
                )
            }

            // Then
            assertEquals(first.id, second.id)
            assertEquals(first.updatedAt, second.updatedAt)
        }

        @Test
        @DisplayName("should persist and update the platform url when changed")
        fun `should persist and update the platform url when changed`() {
            // Given
            val anime = savedAnime()
            val first = transaction {
                platformRepository.save(
                    AnimePlatformMockKBuilder {
                        id = Uuid.random()
                        animeId = anime.id
                        platform = Platform.CRUNCHYROLL
                        platformId = "GP5HJ84D2"
                        url = "https://www.crunchyroll.com/fr/series/GP5HJ84D2"
                    }
                        .build()
                )
            }

            // When
            val unchanged = transaction {
                platformRepository.save(
                    AnimePlatformMockKBuilder {
                        id = Uuid.random()
                        animeId = anime.id
                        platform = Platform.CRUNCHYROLL
                        platformId = "GP5HJ84D2"
                        url = "https://www.crunchyroll.com/fr/series/GP5HJ84D2"
                    }
                        .build()
                )
            }
            val updated = transaction {
                platformRepository.save(
                    AnimePlatformMockKBuilder {
                        id = Uuid.random()
                        animeId = anime.id
                        platform = Platform.CRUNCHYROLL
                        platformId = "GP5HJ84D2"
                        url = "https://www.crunchyroll.com/fr/series/GP5HJ84D2/tougen-anki"
                    }
                        .build()
                )
            }

            // Then
            assertEquals(first.id, unchanged.id)
            assertEquals(first.updatedAt, unchanged.updatedAt)
            assertEquals(first.id, updated.id)
            assertEquals(
                "https://www.crunchyroll.com/fr/series/GP5HJ84D2/tougen-anki",
                updated.url
            )
        }

        @Test
        @DisplayName("should keep links of different platform identifiers side by side")
        fun `should keep links of different platform identifiers side by side`() {
            // Given
            val anime = savedAnime()
            val first = transaction {
                platformRepository.save(
                    AnimePlatformMockKBuilder {
                        id = Uuid.random()
                        animeId = anime.id
                        platform = Platform.ANIMATION_DIGITAL_NETWORK
                        platformId = "123"
                    }
                        .build()
                )
            }

            // When
            val second = transaction {
                platformRepository.save(
                    AnimePlatformMockKBuilder {
                        id = Uuid.random()
                        animeId = anime.id
                        platform = Platform.ANIMATION_DIGITAL_NETWORK
                        platformId = "456"
                    }
                        .build()
                )
            }

            // Then
            assertNotNull(transaction { platformRepository.findModelById(requireNotNull(first.id)) })
            assertNotNull(transaction { platformRepository.findModelById(requireNotNull(second.id)) })
        }
    }

    @Nested
    @DisplayName("tests for the 'findModelById' method")
    inner class FindModelByIdTests {
        @Test
        @DisplayName("should return null when the platform link does not exist")
        fun `should return null when the platform link does not exist`() {
            // Given
            val unknown = Uuid.random()

            // When
            val found = transaction { platformRepository.findModelById(unknown) }

            // Then
            assertNull(found)
        }

        @Test
        @DisplayName("should return the stored platform link")
        fun `should return the stored platform link`() {
            // Given
            val anime = savedAnime()
            val saved = transaction {
                platformRepository.save(
                    AnimePlatformMockKBuilder {
                        id = Uuid.random()
                        animeId = anime.id
                        platform = Platform.ANIMATION_DIGITAL_NETWORK
                        platformId = "123"
                    }
                        .build()
                )
            }

            // When
            val found = assertNotNull(
                transaction { platformRepository.findModelById(requireNotNull(saved.id)) }
            )

            // Then
            assertEquals(anime.id, found.animeId)
            assertEquals("123", found.platformId)
        }
    }
}
