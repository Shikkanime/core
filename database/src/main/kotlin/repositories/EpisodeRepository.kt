package fr.shikkanime.database.repositories

import fr.shikkanime.core.pagination.Page
import fr.shikkanime.core.pagination.PageRequest
import fr.shikkanime.database.entities.EpisodeEntity
import fr.shikkanime.models.Episode
import fr.shikkanime.models.EpisodeType
import fr.shikkanime.models.EpisodeWithChildren
import fr.shikkanime.models.Platform
import kotlinx.datetime.LocalDateTime
import kotlin.uuid.Uuid

/**
 * Persistence port of the episode aggregate, read as [EpisodeWithChildren].
 *
 * Only the identity row is written here and [save] returns that flat [Episode] row: children are
 * persisted by [EpisodeLocalizationRepository], [EpisodeReleaseRepository] and [ImageRepository],
 * and the caller composes the aggregate from those fresh rows. Every read is composed with one
 * batch read per relation, never with a lazy walk.
 *
 * @see [EpisodeWithChildren]
 */
internal abstract class EpisodeRepository :
    ChangeAwareRepository<Uuid, EpisodeEntity, Episode>(EpisodeEntity) {
    /**
     * Loads every episode of an anime with its children.
     *
     * The episodes are ordered by season then number, the broadcast order of an anime.
     *
     * @param animeId identifier of the anime owning the episodes.
     * @return the episodes of the anime with their children, in broadcast order.
     * @see [EpisodeWithChildren]
     */
    abstract fun findAllByAnimeId(animeId: Uuid): List<EpisodeWithChildren>

    /**
     * Loads one page of the episodes of an anime with their children.
     *
     * The episodes are ordered by season, type then number: the identity of an episode is unique,
     * so two pages never overlap or skip a row. The page is composed with one batch read per
     * relation, which keeps a catalog of tens of thousands of episodes cheap to browse.
     *
     * @param animeId identifier of the anime owning the episodes.
     * @param request page and size to read.
     * @return the requested page of episode aggregates.
     * @see [EpisodeWithChildren]
     */
    abstract fun findPageByAnimeId(animeId: Uuid, request: PageRequest): Page<EpisodeWithChildren>

    /**
     * Loads one page of every episode, newest release first.
     *
     * The sort runs in the database on the broadcast date of the episode itself - never on the
     * date of its platform releases - so one page is read instead of the table being ordered in
     * memory. The date and the identifier order the rows: two episodes released at the same
     * instant never overlap between pages.
     *
     * @param request page and size to read.
     * @return the requested page of episode aggregates, newest release first.
     * @see [EpisodeWithChildren]
     */
    abstract fun findPageByReleaseDate(request: PageRequest): Page<EpisodeWithChildren>

    /**
     * Loads one episode aggregate by its identifier.
     *
     * @param id identifier of the episode to load.
     * @return the matching episode with its children, or `null` when it does not exist.
     * @see [EpisodeWithChildren]
     */
    abstract fun findModelById(id: Uuid): EpisodeWithChildren?

    /**
     * Loads the episode aggregate carrying this identity.
     *
     * An episode is identified by its anime, its season, its type and its number: a release
     * harvested from two platforms resolves to the same row.
     *
     * @param animeId identifier of the anime owning the episode.
     * @param season season of the episode.
     * @param episodeType editorial category of the episode.
     * @param number number of the episode in its season.
     * @return the matching episode with its children, or `null` when it does not exist.
     * @see [EpisodeWithChildren]
     */
    abstract fun findByAnimeIdSeasonEpisodeTypeAndNumber(
        animeId: Uuid,
        season: Int,
        episodeType: EpisodeType,
        number: Int
    ): EpisodeWithChildren?

    /**
     * Loads the episode aggregate carrying a release.
     *
     * A video published in several audio locales carries several releases, all owned by the same
     * episode: the first one answers.
     *
     * @param platform streaming platform owning the release.
     * @param platformId identifier of the video on the streaming platform.
     * @return the episode released under this platform identifier, or `null` when none carries it.
     * @see [EpisodeWithChildren]
     */
    abstract fun findByPlatformAndPlatformId(platform: Platform, platformId: String): EpisodeWithChildren?

    /**
     * Persists the episode identity row and returns that row.
     *
     * A known episode takes the metadata of the given row - season, type, number, release date and
     * duration - because the caller decides which source owns them. The children are upserted right
     * after by the caller, which composes the aggregate from those fresh rows.
     *
     * @param episode episode row to persist; its children are not written here.
     * @return the stored episode row.
     * @see [Episode]
     */
    abstract fun save(episode: Episode): Episode

    /**
     * Overrides the broadcast date of a stored episode.
     *
     * The date is flagged as manually managed, so the next platform harvest keeps updating the
     * other episode fields but never overwrites it again — like a manual artwork on the shared
     * image table.
     *
     * @param episodeId identifier of the episode to update.
     * @param releaseDateTime broadcast date pinned by the administrator.
     * @return the stored episode row, or `null` when no episode carries this identifier.
     * @see [Episode.manualReleaseDate]
     */
    abstract fun saveManualReleaseDate(episodeId: Uuid, releaseDateTime: LocalDateTime): Episode?

    /**
     * Overrides the broadcast dates of several stored episodes in one batch.
     *
     * Each matching episode is flagged as manually managed, so subsequent platform harvests keep
     * updating the other episode fields without overwriting its date again. Unknown identifiers
     * are ignored.
     *
     * @param updates map associating each episode identifier with the broadcast date pinned by
     * the administrator.
     * @return the stored episode rows that matched and were updated.
     * @see [Episode.manualReleaseDate]
     */
    abstract fun saveManualReleaseDates(updates: Map<Uuid, LocalDateTime>): List<Episode>

    /**
     * Releases the manual management of the broadcast date of an episode.
     *
     * The current date is kept until a platform harvest replaces it.
     *
     * @param episodeId identifier of the episode to release.
     * @return the stored episode row, or `null` when no episode carries this identifier.
     * @see [Episode.manualReleaseDate]
     */
    abstract fun clearManualReleaseDate(episodeId: Uuid): Episode?

    /**
     * Deletes an episode row by its identifier.
     *
     * Every child row referencing the episode must be removed or reassigned first so foreign key
     * constraints stay satisfied.
     *
     * @param id identifier of the episode to delete.
     * @return `true` when an episode carried this identifier and was deleted.
     * @see [Episode]
     */
    abstract fun deleteById(id: Uuid): Boolean
}
