package fr.shikkanime.database.repositories.impl

import fr.shikkanime.core.TimeUtils
import fr.shikkanime.database.DatabaseManager
import fr.shikkanime.database.builders.impl.EpisodeReleaseMockKBuilder
import fr.shikkanime.database.builders.impl.savedAnime
import fr.shikkanime.database.builders.impl.savedEpisode
import fr.shikkanime.database.entities.EpisodeTable
import fr.shikkanime.database.repositories.EpisodeRepository
import fr.shikkanime.models.EpisodeRelease
import fr.shikkanime.models.Locale
import fr.shikkanime.models.Platform
import io.mockk.every
import io.mockk.impl.annotations.InjectMockKs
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
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

@ExtendWith(MockKExtension::class)
@DisplayName("tests for the episode release repository")
class EpisodeReleaseRepositoryImplTest {
    @MockK private lateinit var episodeRepository: EpisodeRepository

    @InjectMockKs private lateinit var releaseRepository: EpisodeReleaseRepositoryImpl

    @BeforeEach
    fun setUp() {
        val databaseManager = DatabaseManager("jdbc:h2:mem:${Uuid.random()};DB_CLOSE_DELAY=-1")
        databaseManager.databaseWrapper.connect()
        databaseManager.databaseWrapper.initializeSchema()

        every { episodeRepository.getReference(any()) } answers { EntityID(firstArg(), EpisodeTable) }
    }

    @Nested
    @DisplayName("tests for the 'findAllByEpisodeIds' method")
    inner class FindAllByEpisodeIdsTests {
        @Test
        @DisplayName("should load the releases of every given episode in one grouped read")
        fun `should load the releases of every given episode in one grouped read`() {
            // Given
            val episode = savedEpisode()
            transaction {
                releaseRepository.save(
                    EpisodeReleaseMockKBuilder {
                        id = Uuid.random()
                        episodeId = episode.id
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
                releaseRepository.findAllByEpisodeIds(listOf(requireNotNull(episode.id)))
            }

            // Then
            assertEquals("3001", found[episode.id]?.single()?.platformId)
        }
    }

    @Nested
    @DisplayName("tests for the 'save' method")
    inner class SaveTests {
        @Test
        @DisplayName("should insert a release for a new platform identifier")
        fun `should insert a release for a new platform identifier`() {
            // Given
            val episode = savedEpisode()
            val release = EpisodeReleaseMockKBuilder {
                id = Uuid.random()
                episodeId = episode.id
                platform = Platform.ANIMATION_DIGITAL_NETWORK
                platformId = "3001"
                url = "https://example.test/episodes/3001"
                audioLocale = Locale.FR_FR
                uncensored = true
                releaseDateTime = TimeUtils.now()
            }
                .build()

            // When
            val saved = transaction { releaseRepository.save(release) }

            // Then
            val found = assertNotNull(
                transaction { releaseRepository.findModelById(requireNotNull(saved.id)) }
            )
            assertEquals(Platform.ANIMATION_DIGITAL_NETWORK, found.platform)
            assertEquals("3001", found.platformId)
            assertEquals(Locale.FR_FR, found.audioLocale)
            assertEquals(true, found.uncensored)
        }

        @Test
        @DisplayName("should refresh the release in place when the same video and locale is saved twice")
        fun `should refresh the release in place when the same video and locale is saved twice`() {
            // Given
            val episode = savedEpisode()
            val first = transaction {
                releaseRepository.save(
                    EpisodeReleaseMockKBuilder {
                        id = Uuid.random()
                        episodeId = episode.id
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
            val changed = EpisodeReleaseMockKBuilder {
                id = Uuid.random()
                episodeId = episode.id
                platform = Platform.ANIMATION_DIGITAL_NETWORK
                platformId = "3001"
                url = "https://example.test/episodes/3001-uncensored"
                audioLocale = Locale.FR_FR
                uncensored = true
                releaseDateTime = TimeUtils.now()
            }
                .build()

            // When
            val saved = transaction { releaseRepository.save(changed) }

            // Then
            assertEquals(first.id, saved.id)
            assertEquals("https://example.test/episodes/3001-uncensored", saved.url)
            assertEquals(true, saved.uncensored)
        }

        @Test
        @DisplayName("should keep the audio tracks of one video side by side, each with its own date")
        fun `should keep the audio tracks of one video side by side, each with its own date`() {
            // Given: the same video publishes a subtitled and a dubbed release on different dates
            val episode = savedEpisode()
            val subtitledDate = LocalDateTime(2026, 1, 1, 12, 0)
            val dubbedDate = LocalDateTime(2026, 1, 8, 12, 0)
            val subtitled = transaction {
                releaseRepository.save(
                    EpisodeReleaseMockKBuilder {
                        id = Uuid.random()
                        episodeId = episode.id
                        platform = Platform.ANIMATION_DIGITAL_NETWORK
                        platformId = "3001"
                        url = "https://example.test/episodes/3001"
                        audioLocale = Locale.JA_JP
                        uncensored = false
                        releaseDateTime = subtitledDate
                    }
                        .build()
                )
            }

            // When
            val dubbed = transaction {
                releaseRepository.save(
                    EpisodeReleaseMockKBuilder {
                        id = Uuid.random()
                        episodeId = episode.id
                        platform = Platform.ANIMATION_DIGITAL_NETWORK
                        platformId = "3001"
                        url = "https://example.test/episodes/3001-vf"
                        audioLocale = Locale.FR_FR
                        uncensored = false
                        releaseDateTime = dubbedDate
                    }
                        .build()
                )
            }

            // Then: two rows of the same video, each one playing its own locale on its own date
            assertNotNull(transaction { releaseRepository.findModelById(requireNotNull(subtitled.id)) })
            assertNotNull(transaction { releaseRepository.findModelById(requireNotNull(dubbed.id)) })
            assertEquals(Locale.JA_JP, subtitled.audioLocale)
            assertEquals(subtitledDate, subtitled.releaseDateTime)
            assertEquals(Locale.FR_FR, dubbed.audioLocale)
            assertEquals(dubbedDate, dubbed.releaseDateTime)
        }

        @Test
        @DisplayName("should keep releases of different platform identifiers side by side")
        fun `should keep releases of different platform identifiers side by side`() {
            // Given
            val episode = savedEpisode()
            val first = transaction {
                releaseRepository.save(
                    EpisodeReleaseMockKBuilder {
                        id = Uuid.random()
                        episodeId = episode.id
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
            val second = transaction {
                releaseRepository.save(
                    EpisodeReleaseMockKBuilder {
                        id = Uuid.random()
                        episodeId = episode.id
                        platform = Platform.ANIMATION_DIGITAL_NETWORK
                        platformId = "3002"
                        url = "https://example.test/episodes/3002"
                        audioLocale = Locale.FR_FR
                        uncensored = false
                        releaseDateTime = TimeUtils.now()
                    }
                        .build()
                )
            }

            // Then
            assertNotNull(transaction { releaseRepository.findModelById(requireNotNull(first.id)) })
            assertNotNull(transaction { releaseRepository.findModelById(requireNotNull(second.id)) })
        }
    }

    @Nested
    @DisplayName("tests for the 'findModelById' method")
    inner class FindModelByIdTests {
        @Test
        @DisplayName("should return null when the release does not exist")
        fun `should return null when the release does not exist`() {
            // Given
            val unknown = Uuid.random()

            // When
            val found = transaction { releaseRepository.findModelById(unknown) }

            // Then
            assertNull(found)
        }

        @Test
        @DisplayName("should return the stored release")
        fun `should return the stored release`() {
            // Given
            val episode = savedEpisode()
            val saved = transaction {
                releaseRepository.save(
                    EpisodeReleaseMockKBuilder {
                        id = Uuid.random()
                        episodeId = episode.id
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
            val found = assertNotNull(
                transaction { releaseRepository.findModelById(requireNotNull(saved.id)) }
            )

            // Then
            assertEquals(episode.id, found.episodeId)
            assertEquals("3001", found.platformId)
            assertEquals(Locale.FR_FR, found.audioLocale)
        }
    }

    @Nested
    @DisplayName("tests for the 'existsByEpisodeId' method")
    inner class ExistsByEpisodeIdTests {
        @Test
        @DisplayName("should return false when the episode has no releases")
        fun `should return false when the episode has no releases`() {
            // Given
            val episode = savedEpisode()

            // When
            val exists = transaction {
                releaseRepository.existsByEpisodeId(requireNotNull(episode.id))
            }

            // Then
            assertFalse(exists)
        }

        @Test
        @DisplayName("should return true when the episode owns at least one release")
        fun `should return true when the episode owns at least one release`() {
            // Given
            val episode = savedEpisode()
            transaction {
                releaseRepository.save(
                    EpisodeReleaseMockKBuilder {
                        id = Uuid.random()
                        episodeId = episode.id
                        platform = Platform.CRUNCHYROLL
                        platformId = "GE00375153JAJP"
                        url = "https://www.crunchyroll.com/fr/watch/GE00375153JAJP"
                        audioLocale = Locale.JA_JP
                        uncensored = false
                        releaseDateTime = TimeUtils.now()
                    }
                        .build()
                )
            }

            // When
            val exists = transaction {
                releaseRepository.existsByEpisodeId(requireNotNull(episode.id))
            }

            // Then
            assertTrue(exists)
        }
    }

    @Nested
    @DisplayName("tests for the 'reassignPlatformReleases' method")
    inner class ReassignPlatformReleasesTests {
        @Test
        @DisplayName("should move matching releases to target while keeping other releases on source")
        fun `should move matching releases to target while keeping other releases on source`() {
            // Given: season 1 owns the Japanese release and season 2 owns the Chinese release plus
            // another platform release
            val anime = savedAnime()
            val targetEpisode = savedEpisode(anime = anime, season = 1, number = 13)
            val sourceEpisode = savedEpisode(anime = anime, season = 2, number = 13)
            val targetId = requireNotNull(targetEpisode.id)
            val sourceId = requireNotNull(sourceEpisode.id)
            transaction {
                releaseRepository.save(
                    EpisodeReleaseMockKBuilder {
                        id = Uuid.random()
                        episodeId = targetId
                        platform = Platform.CRUNCHYROLL
                        platformId = "GE00375153JAJP"
                        url = "https://www.crunchyroll.com/fr/watch/GE00375153JAJP"
                        audioLocale = Locale.JA_JP
                        uncensored = false
                        releaseDateTime = TimeUtils.now()
                    }
                        .build()
                )
                releaseRepository.save(
                    EpisodeReleaseMockKBuilder {
                        id = Uuid.random()
                        episodeId = sourceId
                        platform = Platform.CRUNCHYROLL
                        platformId = "GE00385727ZHCN"
                        url = "https://www.crunchyroll.com/fr/watch/GE00385727ZHCN"
                        audioLocale = Locale.ZH_CN
                        uncensored = false
                        releaseDateTime = TimeUtils.now()
                    }
                        .build()
                )
                releaseRepository.save(
                    EpisodeReleaseMockKBuilder {
                        id = Uuid.random()
                        episodeId = sourceId
                        platform = Platform.ANIMATION_DIGITAL_NETWORK
                        platformId = "9999"
                        url = "https://example.test/9999"
                        audioLocale = Locale.JA_JP
                        uncensored = false
                        releaseDateTime = TimeUtils.now()
                    }
                        .build()
                )
            }

            // When
            val moved = transaction {
                releaseRepository.reassignPlatformReleases(
                    sourceId,
                    targetId,
                    Platform.CRUNCHYROLL,
                    "GE00385727ZHCN"
                )
            }

            // Then: the Chinese release moved onto season 1 while the ADN release stayed on season 2
            assertEquals(1, moved)
            val byEpisode = transaction {
                releaseRepository.findAllByEpisodeIds(listOf(targetId, sourceId))
            }
            assertEquals(
                setOf("GE00375153JAJP", "GE00385727ZHCN"),
                byEpisode[targetId].orEmpty()
                    .map(EpisodeRelease::platformId)
                    .toSet()
            )
            assertEquals(
                setOf("9999"),
                byEpisode[sourceId].orEmpty()
                    .map(EpisodeRelease::platformId)
                    .toSet()
            )
        }

        @Test
        @DisplayName("should deduplicate a release already owned by the target episode")
        fun `should deduplicate a release already owned by the target episode`() {
            // Given: both episodes already carry the same video and audio locale
            val anime = savedAnime()
            val targetEpisode = savedEpisode(anime = anime, season = 1, number = 13)
            val sourceEpisode = savedEpisode(anime = anime, season = 2, number = 13)
            val targetId = requireNotNull(targetEpisode.id)
            val sourceId = requireNotNull(sourceEpisode.id)
            transaction {
                releaseRepository.save(
                    EpisodeReleaseMockKBuilder {
                        id = Uuid.random()
                        episodeId = targetId
                        platform = Platform.CRUNCHYROLL
                        platformId = "GE00385727ZHCN"
                        url = "https://www.crunchyroll.com/fr/watch/GE00385727ZHCN"
                        audioLocale = Locale.ZH_CN
                        uncensored = false
                        releaseDateTime = TimeUtils.now()
                    }
                        .build()
                )
                releaseRepository.save(
                    EpisodeReleaseMockKBuilder {
                        id = Uuid.random()
                        episodeId = sourceId
                        platform = Platform.CRUNCHYROLL
                        platformId = "GE00385727ZHCN"
                        url = "https://www.crunchyroll.com/fr/watch/GE00385727ZHCN"
                        audioLocale = Locale.ZH_CN
                        uncensored = false
                        releaseDateTime = TimeUtils.now()
                    }
                        .build()
                )
            }

            // When
            val processed = transaction {
                releaseRepository.reassignPlatformReleases(
                    sourceId,
                    targetId,
                    Platform.CRUNCHYROLL,
                    "GE00385727ZHCN"
                )
            }

            // Then: the duplicate source row is deleted and the target keeps its single row
            assertEquals(1, processed)
            assertFalse(transaction { releaseRepository.existsByEpisodeId(sourceId) })
            assertEquals(
                1,
                transaction {
                    releaseRepository.findAllByEpisodeIds(listOf(targetId))[targetId]
                        .orEmpty()
                        .size
                }
            )
        }

        @Test
        @DisplayName("should return zero when the source episode owns no matching platform release")
        fun `should return zero when the source episode owns no matching platform release`() {
            // Given
            val anime = savedAnime()
            val targetEpisode = savedEpisode(anime = anime, season = 1, number = 1)
            val sourceEpisode = savedEpisode(anime = anime, season = 2, number = 1)

            // When
            val moved = transaction {
                releaseRepository.reassignPlatformReleases(
                    requireNotNull(sourceEpisode.id),
                    requireNotNull(targetEpisode.id),
                    Platform.CRUNCHYROLL,
                    "MISSING"
                )
            }

            // Then
            assertEquals(0, moved)
        }
    }
}
