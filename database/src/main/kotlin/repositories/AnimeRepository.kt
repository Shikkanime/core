package fr.shikkanime.database.repositories

import fr.shikkanime.core.pagination.Page
import fr.shikkanime.core.pagination.PageRequest
import fr.shikkanime.database.entities.AnimeEntity
import fr.shikkanime.models.Anime
import fr.shikkanime.models.AnimeWithChildren
import fr.shikkanime.models.Platform
import kotlin.uuid.Uuid

/**
 * Persistence port of the anime aggregate, read as [AnimeWithChildren].
 *
 * Only the identity row is written here and [save] returns that flat [Anime] row: children are
 * persisted by [AnimeLocalizationRepository], [AnimePlatformRepository] and [ImageRepository], and
 * the caller composes the aggregate from those fresh rows. Every read is composed with one batch
 * read per relation, never with a lazy walk.
 */
internal abstract class AnimeRepository : ChangeAwareRepository<Uuid, AnimeEntity, Anime>(AnimeEntity) {
    /**
     * Loads every anime of the database with its children.
     *
     * The public API still serves the whole catalog; the administration reads it page by page
     * through [findPage]. Keeping the unbounded read here avoids changing the public contract in a
     * change scoped to the administration.
     *
     * @return every stored anime aggregate, in no particular order.
     * @see [AnimeWithChildren]
     */
    abstract fun findAllModels(): List<AnimeWithChildren>

    /**
     * Loads one page of the anime catalog with its children.
     *
     * The page is read in broadcast order, by normalized title, and composed with one batch read
     * per relation: the database only returns the rows the administration displays.
     *
     * @param request page and size to read.
     * @param search optional title or identifier; null, empty and blank terms keep every row.
     * @return the requested page of anime aggregates.
     * @see [AnimeWithChildren]
     */
    abstract fun findPage(request: PageRequest, search: String? = null): Page<AnimeWithChildren>

    /**
     * Loads the anime rows carrying these identifiers.
     *
     * One grouped read answers a whole page of display rows, which is what keeps a list of episodes
     * from resolving its anime one row at a time.
     *
     * @param ids identifiers of the animes to read.
     * @return the matching anime rows indexed by identifier, empty when [ids] is empty.
     * @see [Anime]
     */
    abstract fun findModelsByIds(ids: List<Uuid>): Map<Uuid, Anime>

    /**
     * Loads the anime aggregates matching these normalized titles, ignoring case.
     *
     * Matching is case-insensitive on `normalizedTitle` so titles differing only by casing resolve
     * to the same anime row. Every row is read in one query and composed with the same
     * one-batch-read-per-relation strategy as the other finders; a title matched by no anime is
     * simply absent from the result.
     *
     * @param titles normalized titles to look up.
     * @return the matching animes with their children, indexed by their stored normalized title.
     * @see [AnimeWithChildren]
     */
    abstract fun findAllByNormalizedTitles(titles: List<String>): Map<String, AnimeWithChildren>

    /**
     * Loads one anime aggregate by its identifier.
     *
     * @param id identifier of the anime to load.
     * @return the matching anime with its children, or `null` when it does not exist.
     * @see [AnimeWithChildren]
     */
    abstract fun findModelById(id: Uuid): AnimeWithChildren?

    /**
     * Loads the anime aggregate matching this normalized title, ignoring case.
     *
     * Matching is case-insensitive on `normalizedTitle` so titles differing only by casing resolve
     * to the same anime row. A title really shared by two animes (a film named like its series) is
     * an anomaly the ingestion reports, never a legal case.
     *
     * @param normalizedTitle normalized title to look up.
     * @return the single anime matching this title with its children, or `null`.
     * @see [AnimeWithChildren]
     */
    abstract fun findByNormalizedTitle(normalizedTitle: String): AnimeWithChildren?

    /**
     * Loads the anime aggregate linked to a streaming platform identifier.
     *
     * @param platform streaming platform owning the link.
     * @param platformId identifier of the anime on the streaming platform.
     * @return the linked anime with its children, or `null` when no anime carries this link.
     * @see [AnimeWithChildren]
     */
    abstract fun findByPlatformAndPlatformId(platform: Platform, platformId: String): AnimeWithChildren?

    /**
     * Persists the anime identity row and returns that row.
     *
     * When an already stored anime is saved with a different `normalizedTitle` (for example when a
     * higher priority source upgrades the casing), the stored `normalizedTitle` and `updatedAt`
     * are refreshed in place; an unchanged row is left untouched. The children are upserted right
     * after by the caller, which composes the aggregate from those fresh rows: composing them here
     * would query what the caller immediately replaces.
     *
     * @param anime anime row to persist; its children are not written here.
     * @return the stored anime row.
     * @see [Anime]
     */
    abstract fun save(anime: Anime): Anime
}
