package fr.shikkanime.jobs

import fr.shikkanime.core.TimeUtils
import fr.shikkanime.core.pagination.PageRequest
import fr.shikkanime.database.DatabaseManager
import fr.shikkanime.database.services.TrackedShowService
import fr.shikkanime.jobs.platforms.impl.PrimeVideoPlatform
import fr.shikkanime.models.Platform
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.koin.core.context.GlobalContext
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.uuid.Uuid

/**
 * Integration tests verifying tracked show persistence through the real Koin graph and H2.
 */
@DisplayName("integration tests for tracked show service wiring")
class TrackedShowIntegrationTest {

    companion object {
        private val koin by lazy {
            GlobalContext.getOrNull() ?: bootstrap()
        }
    }

    @Test
    @DisplayName("should seed, read, update detection time and page tracked shows via bootstrap")
    fun `should seed, read, update detection time and page tracked shows via bootstrap`() {
        // Given
        freshDatabase()
        val service = koin.get<TrackedShowService>()

        // When
        val seeded = service.seedIfEmpty(Platform.PRIME_VIDEO, PrimeVideoPlatform.DEFAULT_SHOW_IDS)
        val seededAgain = service.seedIfEmpty(Platform.PRIME_VIDEO, listOf("EXTRAID1234"))
        val enabled = service.findAllEnabledByPlatform(Platform.PRIME_VIDEO)
        val updated = service.updateLastDetectedAt(
            Platform.PRIME_VIDEO,
            listOf(enabled.first().platformId),
            TimeUtils.now()
        )
        val page = service.findPage(PageRequest(page = 1, size = 10), Platform.PRIME_VIDEO, null)

        // Then
        assertEquals(PrimeVideoPlatform.DEFAULT_SHOW_IDS.size, seeded)
        assertEquals(0, seededAgain)
        assertEquals(PrimeVideoPlatform.DEFAULT_SHOW_IDS.size, enabled.size)
        assertEquals(1, updated)
        assertNotNull(
            service.findByPlatformAndPlatformId(Platform.PRIME_VIDEO, enabled.first().platformId)
                ?.lastDetectedAt
        )
        assertEquals(PrimeVideoPlatform.DEFAULT_SHOW_IDS.size.toLong(), page.totalElements)
        assertEquals(10, page.data.size)
    }

    /**
     * Boots one fresh in-memory database for a single test.
     *
     * @return the connected database manager, with its schema initialized.
     * @see [DatabaseManager]
     */
    private fun freshDatabase(): DatabaseManager =
        DatabaseManager("jdbc:h2:mem:${Uuid.random()};DB_CLOSE_DELAY=-1")
            .apply {
                databaseWrapper.connect()
                databaseWrapper.initializeSchema()
            }
}
