package fr.shikkanime.database.services.impl

import fr.shikkanime.core.pagination.Page
import fr.shikkanime.core.pagination.PageRequest
import fr.shikkanime.database.repositories.AnimePlatformRepository
import fr.shikkanime.database.repositories.AnimeRepository
import fr.shikkanime.database.repositories.TrackedShowRepository
import fr.shikkanime.database.services.TrackedShowService
import fr.shikkanime.models.AnimePlatform
import fr.shikkanime.models.Platform
import fr.shikkanime.models.TrackedShow
import fr.shikkanime.models.TrackedShowWithAnime
import kotlinx.datetime.LocalDateTime
import org.koin.core.annotation.Single
import kotlin.uuid.Uuid

@Suppress("unused")
@Single(binds = [TrackedShowService::class])
internal class TrackedShowServiceImpl(
    private val trackedShowRepository: TrackedShowRepository,
    private val animePlatformRepository: AnimePlatformRepository,
    private val animeRepository: AnimeRepository
) : TrackedShowService {

    /**
     * Resolves the stored anime linked to each tracked show using batch queries only.
     *
     * @param shows tracked shows to enrich.
     * @return projections pairing each show with its anime identifier and normalized title.
     */
    private fun attachAnimes(shows: List<TrackedShow>): List<TrackedShowWithAnime> {
        if (shows.isEmpty())
            return emptyList()

        val linksByKey = shows.groupBy(TrackedShow::platform, TrackedShow::platformId)
            .flatMap { (platform, platformIds) ->
                // Load all matching platform links for this platform in one query
                animePlatformRepository.findAllByPlatformAndPlatformIds(platform, platformIds.distinct())
            }
            .associateBy { it.platform to it.platformId }

        val animeIds = linksByKey.values
            .mapNotNull(AnimePlatform::animeId)
            .distinct()

        // Load all referenced anime identities in one batch query
        val animesById = animeRepository.findModelsByIds(animeIds)

        return shows.map { show ->
            val animeId = linksByKey[show.platform to show.platformId]?.animeId
            val anime = animeId?.let(animesById::get)
            TrackedShowWithAnime(
                trackedShow = show,
                animeId = anime?.id,
                animeTitle = anime?.normalizedTitle
            )
        }
    }

    override fun findAllEnabledByPlatform(platform: Platform): List<TrackedShow> =
        // Read active tracked identifiers for the requested platform
        trackedShowRepository.findAllByPlatformAndEnabled(platform, enabled = true)

    override fun findPage(
        request: PageRequest,
        platform: Platform?,
        search: String?
    ): Page<TrackedShowWithAnime> {
        // Load only the requested page before batch-resolving linked animes
        val page = trackedShowRepository.findPage(request, platform, search)
        return Page(
            data = attachAnimes(page.data),
            page = page.page,
            size = page.size,
            totalElements = page.totalElements
        )
    }

    override fun findById(id: Uuid): TrackedShowWithAnime? =
        // Resolve the tracked show row and attach its linked anime when present
        trackedShowRepository.findModelById(id)
            ?.let {
                attachAnimes(listOf(it))
                    .single()
            }

    override fun findByPlatformAndPlatformId(platform: Platform, platformId: String): TrackedShow? =
        // Check whether the platform identifier is already registered
        trackedShowRepository.findByPlatformAndPlatformId(platform, platformId)

    override fun save(trackedShow: TrackedShow): TrackedShow =
        // Persist the tracked show through change-gated upsert
        trackedShowRepository.save(trackedShow)

    override fun seedIfEmpty(platform: Platform, platformIds: Collection<String>): Int {
        if (platformIds.isEmpty())
            return 0

        // Only populate defaults when no row exists yet for this platform
        if (trackedShowRepository.countByPlatform(platform) > 0L)
            return 0

        val distinctIds = platformIds.map(String::trim)
            .filter(String::isNotEmpty)
            .distinct()

        distinctIds.forEach { platformId ->
            trackedShowRepository.save(
                TrackedShow(
                    id = null,
                    createdAt = null,
                    updatedAt = null,
                    platform = platform,
                    platformId = platformId,
                    enabled = true
                )
            )
        }

        return distinctIds.size
    }

    override fun updateLastDetectedAt(
        platform: Platform,
        platformIds: Collection<String>,
        detectedAt: LocalDateTime
    ): Int =
        // Stamp last detection timestamps for harvested shows in one batch statement
        trackedShowRepository.updateLastDetectedAt(platform, platformIds, detectedAt)

    override fun deleteById(id: Uuid): Boolean =
        // Remove the tracked show record without deleting any harvested anime
        trackedShowRepository.deleteById(id)
}
