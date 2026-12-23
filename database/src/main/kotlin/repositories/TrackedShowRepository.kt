package fr.shikkanime.database.repositories

import fr.shikkanime.core.pagination.Page
import fr.shikkanime.core.pagination.PageRequest
import fr.shikkanime.database.entities.TrackedShowEntity
import fr.shikkanime.models.Platform
import fr.shikkanime.models.TrackedShow
import kotlinx.datetime.LocalDateTime
import kotlin.uuid.Uuid

/**
 * Persistence port of the streaming platform shows tracked for periodic harvesting.
 */
internal abstract class TrackedShowRepository :
    ModelRepository<Uuid, TrackedShowEntity, TrackedShow>(TrackedShowEntity) {
    /**
     * Loads every tracked show of a platform matching the requested enabled state.
     *
     * @param platform streaming platform to filter by.
     * @param enabled whether only enabled (`true`) or disabled (`false`) shows are returned.
     * @return the matching tracked shows ordered by platform identifier.
     */
    abstract fun findAllByPlatformAndEnabled(platform: Platform, enabled: Boolean): List<TrackedShow>

    /**
     * Loads one page of tracked shows, optionally filtered by platform and search term.
     *
     * @param request requested page index and size.
     * @param platform optional platform filter.
     * @param search optional substring matched against platform identifier, label or row ID.
     * @return one page of tracked shows with its pagination bounds.
     */
    abstract fun findPage(
        request: PageRequest,
        platform: Platform?,
        search: String?
    ): Page<TrackedShow>

    /**
     * Finds a tracked show by its platform and platform identifier.
     *
     * @param platform streaming platform owning the show.
     * @param platformId identifier of the show on the streaming platform.
     * @return the matching tracked show, or `null` when it is not tracked.
     */
    abstract fun findByPlatformAndPlatformId(platform: Platform, platformId: String): TrackedShow?

    /**
     * Counts the number of tracked shows stored for a platform.
     *
     * @param platform streaming platform to count.
     * @return total number of tracked show rows for [platform].
     */
    abstract fun countByPlatform(platform: Platform): Long

    /**
     * Inserts or updates a tracked show, skipping unchanged updates.
     *
     * @param trackedShow tracked show to persist.
     * @return the tracked show as stored in database.
     */
    abstract fun save(trackedShow: TrackedShow): TrackedShow

    /**
     * Stamps [lastDetectedAt] in one batch update for the given platform identifiers.
     *
     * @param platform streaming platform owning the shows.
     * @param platformIds platform identifiers detected in the harvest.
     * @param detectedAt UTC timestamp stamped on the matching rows.
     * @return number of rows updated.
     */
    abstract fun updateLastDetectedAt(
        platform: Platform,
        platformIds: Collection<String>,
        detectedAt: LocalDateTime
    ): Int

    /**
     * Deletes a tracked show by its identifier.
     *
     * @param id identifier of the tracked show to remove.
     * @return `true` when a row was deleted, `false` when no row matched [id].
     */
    abstract fun deleteById(id: Uuid): Boolean
}
