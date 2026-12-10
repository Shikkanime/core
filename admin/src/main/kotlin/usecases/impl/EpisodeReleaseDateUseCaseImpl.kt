package fr.shikkanime.admin.usecases.impl

import fr.shikkanime.admin.dtos.episode.AdminBulkReleaseDatesResultDto
import fr.shikkanime.admin.dtos.episode.AdminEpisodeDetailDto
import fr.shikkanime.admin.usecases.EpisodeReleaseDateUseCase
import fr.shikkanime.admin.usecases.FindEpisodeDetailUseCase
import fr.shikkanime.database.services.EpisodeService
import kotlinx.datetime.LocalDateTime
import org.koin.core.annotation.Single
import kotlin.uuid.Uuid

@Single
class EpisodeReleaseDateUseCaseImpl(
    private val episodeService: EpisodeService,
    private val findEpisodeDetailUseCase: FindEpisodeDetailUseCase
) : EpisodeReleaseDateUseCase {
    companion object {
        const val MAX_BULK_UPDATES = 500
    }

    override fun update(episodeId: Uuid, releaseDateTime: LocalDateTime): AdminEpisodeDetailDto? {
        // Pin the broadcast date on the episode row before reloading its detail view
        episodeService.saveManualReleaseDate(episodeId, releaseDateTime) ?: return null

        // Reload the full detail view with the updated broadcast date
        return findEpisodeDetailUseCase.findById(episodeId)
    }

    override fun updateAll(
        updates: Map<Uuid, LocalDateTime>
    ): AdminBulkReleaseDatesResultDto? {
        if (updates.isEmpty())
            throw IllegalArgumentException("At least one episode must be provided.")
        if (updates.size > MAX_BULK_UPDATES)
            throw IllegalArgumentException("Cannot update more than $MAX_BULK_UPDATES episodes at once.")

        // Persist all pinned broadcast dates in one transaction
        val updated = episodeService.saveManualReleaseDates(updates)
        if (updated.isEmpty())
            return null

        return AdminBulkReleaseDatesResultDto(updatedCount = updated.size)
    }

    override fun reset(episodeId: Uuid): AdminEpisodeDetailDto? {
        // Release the manual override so harvests can update the broadcast date again
        episodeService.clearManualReleaseDate(episodeId) ?: return null

        // Reload the full detail view with the released manual flag
        return findEpisodeDetailUseCase.findById(episodeId)
    }
}
