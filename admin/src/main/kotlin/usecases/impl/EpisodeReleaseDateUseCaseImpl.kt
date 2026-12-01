package fr.shikkanime.admin.usecases.impl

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
    override fun update(episodeId: Uuid, releaseDateTime: LocalDateTime): AdminEpisodeDetailDto? {
        episodeService.saveManualReleaseDate(episodeId, releaseDateTime) ?: return null

        return findEpisodeDetailUseCase.findById(episodeId)
    }

    override fun reset(episodeId: Uuid): AdminEpisodeDetailDto? {
        episodeService.clearManualReleaseDate(episodeId) ?: return null

        return findEpisodeDetailUseCase.findById(episodeId)
    }
}
