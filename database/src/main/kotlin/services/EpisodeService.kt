package fr.shikkanime.database.services

import fr.shikkanime.core.pagination.Page
import fr.shikkanime.core.pagination.PageRequest
import fr.shikkanime.exposed.Transactional
import fr.shikkanime.exposed.TransactionalProxy
import fr.shikkanime.models.Episode
import fr.shikkanime.models.EpisodeLocalization
import fr.shikkanime.models.EpisodeRelease
import fr.shikkanime.models.EpisodeType
import fr.shikkanime.models.EpisodeWithChildren
import fr.shikkanime.models.Image
import fr.shikkanime.models.Platform
import kotlinx.datetime.LocalDateTime
import kotlin.uuid.Uuid

/**
 * Application service persisting the episode aggregate.
 *
 * Each method runs inside a single database transaction and never recomputes editorial data:
 * what is saved is what is given. Consume it through [TransactionalProxy] or the Koin bindings so
 * the [Transactional] methods are actually intercepted.
 *
 * @see [EpisodeWithChildren]
 */
interface EpisodeService {
    /**
     * Loads every episode of an anime with its images, localizations and releases.
     *
     * @param animeId identifier of the anime owning the episodes.
     * @return the episodes of the anime with their children, in broadcast order.
     * @see [EpisodeWithChildren]
     */
    @Transactional
    fun findAllByAnimeId(animeId: Uuid): List<EpisodeWithChildren>

    /**
     * Loads one page of the episodes of an anime with their images, localizations and releases.
     *
     * @param animeId identifier of the anime owning the episodes.
     * @param request page and size to read.
     * @return the requested page of episode aggregates, in broadcast order.
     * @see [EpisodeWithChildren]
     */
    @Transactional
    fun findPageByAnimeId(animeId: Uuid, request: PageRequest): Page<EpisodeWithChildren>

    /**
     * Loads one page of every episode, newest release first.
     *
     * The order follows the broadcast date of the episode, not the date of its platform releases.
     *
     * @param request page and size to read.
     * @return the requested page of episode aggregates, newest release first.
     * @see [EpisodeWithChildren]
     */
    @Transactional
    fun findPageByReleaseDate(request: PageRequest): Page<EpisodeWithChildren>

    /**
     * Loads an episode with its images, localizations and releases.
     *
     * @param id identifier of the episode to load.
     * @return the episode aggregate, or `null` when no episode has this identifier.
     * @see [EpisodeWithChildren]
     */
    @Transactional
    fun findById(id: Uuid): EpisodeWithChildren?

    /**
     * Loads the episode carrying an identity under an anime.
     *
     * @param animeId identifier of the anime owning the episode.
     * @param season season of the episode.
     * @param episodeType editorial category of the episode.
     * @param number number of the episode in its season.
     * @return the matching episode aggregate, or `null` when it does not exist.
     * @see [EpisodeWithChildren]
     */
    @Transactional
    fun findByAnimeIdSeasonEpisodeTypeAndNumber(
        animeId: Uuid,
        season: Int,
        episodeType: EpisodeType,
        number: Int
    ): EpisodeWithChildren?

    /**
     * Loads the episode released under a platform identifier.
     *
     * A video published in several audio locales carries several releases, all owned by the same
     * episode: the first one answers.
     *
     * @param platform streaming platform owning the release.
     * @param platformId identifier of the video on the streaming platform.
     * @return the episode released under this identifier, or `null` when none carries it.
     * @see [EpisodeWithChildren]
     */
    @Transactional
    fun findByPlatformAndPlatformId(platform: Platform, platformId: String): EpisodeWithChildren?

    /**
     * Upserts an episode with its images, localizations and releases.
     *
     * The identity is resolved by the caller, never recomputed here: the aggregate carries the
     * stored episode identifier when it updates a known row, and no identifier when it inserts a new
     * one. Resolving it twice would replay the same lookups, and Exposed has no read cache to absorb
     * them. The saved episode owns its children: their owner identifier is written here, exactly
     * once, whatever owner the given [Image], [EpisodeLocalization] and [EpisodeRelease] instances
     * carry. Known localizations and releases are refreshed in place and new ones are appended;
     * nothing is deleted and nothing is recomputed.
     *
     * @param episode aggregate to persist.
     * @return the episode with the images, localizations and releases persisted by this call.
     * @see [Episode]
     * @see [EpisodeWithChildren]
     */
    @Transactional
    fun save(episode: EpisodeWithChildren): EpisodeWithChildren

    /**
     * Overrides the broadcast date of a stored episode.
     *
     * The date is flagged as manually managed, so the next platform harvest keeps updating the
     * other episode fields but never overwrites it again — like a manual artwork on the shared
     * image table.
     *
     * @param episodeId identifier of the episode to update.
     * @param releaseDateTime broadcast date pinned by the administrator.
     * @return the episode aggregate with its rows, or `null` when no episode carries this identifier.
     * @see [Episode.manualReleaseDate]
     */
    @Transactional
    fun saveManualReleaseDate(episodeId: Uuid, releaseDateTime: LocalDateTime): EpisodeWithChildren?

    /**
     * Overrides the broadcast dates of several stored episodes in one transaction.
     *
     * Each matching episode is flagged as manually managed, so subsequent platform harvests keep
     * updating the other episode fields without overwriting its date again. Unknown identifiers
     * are ignored and flat episode rows are returned without loading child relations.
     *
     * @param updates map associating each episode identifier with the broadcast date pinned by
     * the administrator.
     * @return the stored episode rows that matched and were updated.
     * @see [Episode.manualReleaseDate]
     */
    @Transactional
    fun saveManualReleaseDates(updates: Map<Uuid, LocalDateTime>): List<Episode>

    /**
     * Releases the manual management of the broadcast date of an episode.
     *
     * The current date is kept until a platform harvest replaces it.
     *
     * @param episodeId identifier of the episode to release.
     * @return the episode aggregate with its rows, or `null` when no episode carries this identifier.
     * @see [Episode.manualReleaseDate]
     */
    @Transactional
    fun clearManualReleaseDate(episodeId: Uuid): EpisodeWithChildren?

    /**
     * Moves every release of a platform video from one stored episode to another, removing the
     * source episode and its dependent rows when no release remains on it.
     *
     * Used when a platform release changes canonical identity (for instance after a season parsing
     * fix) and the target identity already exists: moving the release first avoids colliding on
     * the unique episode identity index while preventing orphaned duplicate rows.
     *
     * @param sourceEpisodeId identifier of the episode currently owning the platform releases.
     * @param targetEpisodeId identifier of the canonical episode receiving the releases.
     * @param platform streaming platform of the releases to move.
     * @param platformId identifier of the video on the streaming platform.
     * @return `true` when the source episode became empty and was deleted.
     * @see [EpisodeRelease]
     */
    @Transactional
    fun reassignPlatformReleases(
        sourceEpisodeId: Uuid,
        targetEpisodeId: Uuid,
        platform: Platform,
        platformId: String
    ): Boolean
}
