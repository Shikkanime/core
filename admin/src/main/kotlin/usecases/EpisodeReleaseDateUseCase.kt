package fr.shikkanime.admin.usecases

import fr.shikkanime.admin.dtos.episode.AdminBulkReleaseDatesResultDto
import fr.shikkanime.admin.dtos.episode.AdminEpisodeDetailDto
import kotlinx.datetime.LocalDateTime
import kotlin.uuid.Uuid

/**
 * Manages the broadcast date of a stored episode for the administration API.
 *
 * An overridden date is flagged as manually managed, so a platform harvest never replaces
 * it; releasing it hands the date back to the harvests.
 */
interface EpisodeReleaseDateUseCase {
    /**
     * Overrides the broadcast date of an episode.
     *
     * @param episodeId identifier of the episode to update.
     * @param releaseDateTime broadcast date pinned by the administrator.
     * @return the updated episode view, or `null` when no episode carries this identifier.
     * @see [AdminEpisodeDetailDto]
     */
    fun update(episodeId: Uuid, releaseDateTime: LocalDateTime): AdminEpisodeDetailDto?

    /**
     * Overrides the broadcast dates of several episodes in one transaction.
     *
     * Rejects empty batches and batches exceeding the maximum size with an
     * [IllegalArgumentException]. Unknown episode identifiers are ignored; when none of
     * the requested episodes exist, `null` is returned.
     *
     * @param updates map associating each episode identifier with its pinned broadcast date.
     * @return the bulk update summary, or `null` when none of the provided episodes exist.
     * @see [AdminBulkReleaseDatesResultDto]
     */
    fun updateAll(updates: Map<Uuid, LocalDateTime>): AdminBulkReleaseDatesResultDto?

    /**
     * Releases the manual management of the broadcast date of an episode.
     *
     * The current date is kept until a platform harvest replaces it.
     *
     * @param episodeId identifier of the episode to release.
     * @return the updated episode view, or `null` when no episode carries this identifier.
     * @see [AdminEpisodeDetailDto]
     */
    fun reset(episodeId: Uuid): AdminEpisodeDetailDto?
}
