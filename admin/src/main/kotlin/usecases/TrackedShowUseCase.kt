package fr.shikkanime.admin.usecases

import fr.shikkanime.admin.dtos.trackedshow.AdminTrackedShowDto
import fr.shikkanime.core.pagination.PageRequest
import fr.shikkanime.ktor.pagination.PageDto
import fr.shikkanime.models.Platform
import kotlin.uuid.Uuid

/**
 * Administration operations over streaming platform tracked shows.
 */
interface TrackedShowUseCase {
    /**
     * Lists one page of tracked shows, optionally filtered by platform and search term.
     *
     * @param request requested page index and size.
     * @param platform optional platform filter.
     * @param search optional substring matched against platform identifier, label or row ID.
     * @return one page of tracked show DTOs with pagination bounds.
     */
    fun findPage(request: PageRequest, platform: Platform?, search: String?): PageDto<AdminTrackedShowDto>

    /**
     * Registers a new tracked show after validating and normalizing its platform identifier.
     *
     * @param platform streaming platform owning the show.
     * @param rawPlatformId compact identifier or full platform URL.
     * @param label optional administrative label shown before the first harvest.
     * @param enabled whether the show should be harvested immediately.
     * @return the newly persisted tracked show DTO.
     * @throws IllegalArgumentException when the platform or identifier is invalid.
     * @throws DuplicateTrackedShowException when the show is already tracked.
     */
    fun create(
        platform: Platform,
        rawPlatformId: String,
        label: String?,
        enabled: Boolean
    ): AdminTrackedShowDto

    /**
     * Updates the label and enabled state of an existing tracked show.
     *
     * @param id identifier of the tracked show to update.
     * @param label optional updated label.
     * @param enabled whether the show should remain active for harvesting.
     * @return the updated tracked show DTO, or `null` when no row carries [id].
     * @throws IllegalArgumentException when the label exceeds the column limit.
     */
    fun update(id: Uuid, label: String?, enabled: Boolean): AdminTrackedShowDto?

    /**
     * Deletes a tracked show by identifier without removing any harvested anime.
     *
     * @param id identifier of the tracked show to delete.
     * @return `true` when deleted, `false` when no row carries [id].
     */
    fun delete(id: Uuid): Boolean
}
