package fr.shikkanime.database.services.impl

import fr.shikkanime.core.pagination.Page
import fr.shikkanime.core.pagination.PageRequest
import fr.shikkanime.database.repositories.EpisodeLocalizationRepository
import fr.shikkanime.database.repositories.EpisodeMetadataLinkRepository
import fr.shikkanime.database.repositories.EpisodeReleaseRepository
import fr.shikkanime.database.repositories.EpisodeRepository
import fr.shikkanime.database.repositories.ImageRepository
import fr.shikkanime.database.services.EpisodeService
import fr.shikkanime.models.Episode
import fr.shikkanime.models.EpisodeType
import fr.shikkanime.models.EpisodeWithChildren
import fr.shikkanime.models.Platform
import kotlinx.datetime.LocalDateTime
import org.koin.core.annotation.Single
import kotlin.uuid.Uuid

@Suppress("unused")
@Single(binds = [EpisodeService::class])
internal class EpisodeServiceImpl(
    private val episodeRepository: EpisodeRepository,
    private val localizationRepository: EpisodeLocalizationRepository,
    private val releaseRepository: EpisodeReleaseRepository,
    private val imageRepository: ImageRepository,
    private val metadataLinkRepository: EpisodeMetadataLinkRepository
) : EpisodeService {

    override fun findAllByAnimeId(animeId: Uuid): List<EpisodeWithChildren> =
        // Load every episode of the anime with its texts, releases and artwork
        episodeRepository.findAllByAnimeId(animeId)

    override fun findPageByAnimeId(animeId: Uuid, request: PageRequest): Page<EpisodeWithChildren> =
        // Read one page in broadcast order, never the whole episode catalog
        episodeRepository.findPageByAnimeId(animeId, request)

    override fun findPageByReleaseDate(request: PageRequest): Page<EpisodeWithChildren> =
        // Let the database order the whole table and return one page of it
        episodeRepository.findPageByReleaseDate(request)

    override fun findById(id: Uuid): EpisodeWithChildren? =
        // Load the aggregate with its localized texts, releases and artwork
        episodeRepository.findModelById(id)

    override fun findByAnimeIdSeasonEpisodeTypeAndNumber(
        animeId: Uuid,
        season: Int,
        episodeType: EpisodeType,
        number: Int
    ): EpisodeWithChildren? =
        // Resolve the episode carrying an identity under its anime
        episodeRepository.findByAnimeIdSeasonEpisodeTypeAndNumber(
            animeId,
            season,
            episodeType,
            number
        )

    override fun findByPlatformAndPlatformId(
        platform: Platform,
        platformId: String
    ): EpisodeWithChildren? =
        // Resolve the aggregate owning a platform release
        episodeRepository.findByPlatformAndPlatformId(platform, platformId)

    override fun save(episode: EpisodeWithChildren): EpisodeWithChildren {
        // The caller resolved the identity: a null identifier inserts a new episode, never duplicates
        val saved = episodeRepository.save(episode.episode)

        return EpisodeWithChildren(
            episode = saved,
            // The saved episode owns its artwork: the owner is written here, exactly once
            images = episode.images.map { imageRepository.save(it.copy(entityId = saved.id)) },
            // Refresh known locales in place and append the new ones, without deleting anything
            localizations = episode.localizations.map {
                localizationRepository.save(it.copy(episodeId = saved.id))
            },
            // Keep the releases in sync with the aggregate
            releases = episode.releases.map {
                releaseRepository.save(it.copy(episodeId = saved.id))
            }
        )
    }

    override fun saveManualReleaseDate(
        episodeId: Uuid,
        releaseDateTime: LocalDateTime
    ): EpisodeWithChildren? {
        // The flag lives on the identity row: the children are untouched by the override
        episodeRepository.saveManualReleaseDate(episodeId, releaseDateTime) ?: return null

        return findById(episodeId)
    }

    override fun saveManualReleaseDates(updates: Map<Uuid, LocalDateTime>): List<Episode> =
        // Pin all requested broadcast dates in one transaction without loading episode children
        episodeRepository.saveManualReleaseDates(updates)

    override fun clearManualReleaseDate(episodeId: Uuid): EpisodeWithChildren? {
        episodeRepository.clearManualReleaseDate(episodeId) ?: return null

        return findById(episodeId)
    }

    override fun reassignPlatformReleases(
        sourceEpisodeId: Uuid,
        targetEpisodeId: Uuid,
        platform: Platform,
        platformId: String
    ): Boolean {
        if (sourceEpisodeId == targetEpisodeId)
            return false

        // Move the conflicting platform releases onto the canonical episode before any update runs
        releaseRepository.reassignPlatformReleases(sourceEpisodeId, targetEpisodeId, platform, platformId)

        // Keep the source episode when other platform releases still depend on it
        if (releaseRepository.existsByEpisodeId(sourceEpisodeId))
            return false

        // Remove every dependent row of the orphaned episode before deleting the episode itself
        metadataLinkRepository.deleteAllByEpisodeId(sourceEpisodeId)
        localizationRepository.deleteAllByEpisodeId(sourceEpisodeId)
        imageRepository.deleteAllByEntityId(sourceEpisodeId)

        return episodeRepository.deleteById(sourceEpisodeId)
    }
}
