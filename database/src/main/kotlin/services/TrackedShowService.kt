package fr.shikkanime.database.services

import fr.shikkanime.core.pagination.Page
import fr.shikkanime.core.pagination.PageRequest
import fr.shikkanime.exposed.Transactional
import fr.shikkanime.models.Platform
import fr.shikkanime.models.TrackedShow
import fr.shikkanime.models.TrackedShowWithAnime
import kotlinx.datetime.LocalDateTime
import kotlin.uuid.Uuid

/**
 * Business port of the streaming platform shows tracked for periodic harvesting.
 */
interface TrackedShowService {
    /**
     * Loads every enabled tracked show of the given platform.
     *
     * @param platform streaming platform to filter by.
     * @return enabled tracked shows ordered by platform identifier.
     */
    @Transactional
    fun findAllEnabledByPlatform(platform: Platform): List<TrackedShow>

    /**
     * Loads one page of tracked shows enriched with their resolved anime metadata.
     *
     * @param request requested page index and size.
     * @param platform optional platform filter.
     * @param search optional search term matching platform identifier, label or row ID.
     * @return one page of tracked shows paired with their resolved anime when harvested.
     */
    @Transactional
    fun findPage(
        request: PageRequest,
        platform: Platform? = null,
        search: String? = null
    ): Page<TrackedShowWithAnime>

    /**
     * Finds one tracked show with its resolved anime metadata by identifier.
     *
     * @param id identifier of the tracked show.
     * @return the tracked show paired with its resolved anime, or `null` when unknown.
     */
    @Transactional
    fun findById(id: Uuid): TrackedShowWithAnime?

    /**
     * Finds one tracked show by platform and platform identifier.
     *
     * @param platform streaming platform owning the show.
     * @param platformId identifier of the show on the streaming platform.
     * @return the tracked show, or `null` when not tracked.
     */
    @Transactional
    fun findByPlatformAndPlatformId(platform: Platform, platformId: String): TrackedShow?

    /**
     * Inserts or updates a tracked show.
     *
     * @param trackedShow tracked show to persist.
     * @return the persisted tracked show.
     */
    @Transactional
    fun save(trackedShow: TrackedShow): TrackedShow

    /**
     * Seeds default tracked show identifiers once when the platform has no row yet.
     *
     * @param platform streaming platform to seed.
     * @param platformIds default platform identifiers to insert as enabled rows.
     * @return number of rows inserted, or `0` when the platform already had tracked shows.
     */
    @Transactional
    fun seedIfEmpty(platform: Platform, platformIds: Collection<String>): Int

    /**
     * Stamps the last detection timestamp for shows whose episodes were harvested.
     *
     * @param platform streaming platform owning the shows.
     * @param platformIds platform identifiers detected in the harvest.
     * @param detectedAt UTC timestamp stamped on the matching rows.
     * @return number of rows updated.
     */
    @Transactional
    fun updateLastDetectedAt(
        platform: Platform,
        platformIds: Collection<String>,
        detectedAt: LocalDateTime
    ): Int

    /**
     * Deletes a tracked show by identifier.
     *
     * @param id identifier of the tracked show to delete.
     * @return `true` when deleted, `false` when not found.
     */
    @Transactional
    fun deleteById(id: Uuid): Boolean
}
