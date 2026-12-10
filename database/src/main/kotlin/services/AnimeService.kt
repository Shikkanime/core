package fr.shikkanime.database.services

import fr.shikkanime.core.pagination.Page
import fr.shikkanime.core.pagination.PageRequest
import fr.shikkanime.exposed.Transactional
import fr.shikkanime.exposed.TransactionalProxy
import fr.shikkanime.models.Anime
import fr.shikkanime.models.AnimeLocalization
import fr.shikkanime.models.AnimePlatform
import fr.shikkanime.models.AnimeWithChildren
import fr.shikkanime.models.Image
import fr.shikkanime.models.ImageType
import fr.shikkanime.models.Platform
import fr.shikkanime.models.canonicalTitle
import kotlin.uuid.Uuid

/**
 * Application service persisting the anime aggregate.
 *
 * Each method runs inside a single database transaction and never recomputes editorial data:
 * what is saved is what is given. Consume it through [TransactionalProxy] or the Koin bindings so
 * the [Transactional] methods are actually intercepted.
 */
interface AnimeService {
    /**
     * Loads every anime of the database with its images, localizations and platforms.
     *
     * The public API still serves the whole catalog; the administration uses [findPage].
     *
     * @return every stored anime aggregate, in no particular order.
     * @see [AnimeWithChildren]
     */
    @Transactional
    fun findAll(): List<AnimeWithChildren>

    /**
     * Loads one page of the anime catalog with its images, localizations and platforms.
     *
     * @param request page and size to read.
     * @param search optional title or identifier; null, empty and blank terms keep every row.
     * @return the requested page of anime aggregates.
     * @see [AnimeWithChildren]
     */
    @Transactional
    fun findPage(request: PageRequest, search: String? = null): Page<AnimeWithChildren>

    /**
     * Loads the anime rows carrying these identifiers.
     *
     * @param ids identifiers of the animes to read.
     * @return the matching anime rows indexed by identifier.
     * @see [Anime]
     */
    @Transactional
    fun findAllByIds(ids: List<Uuid>): Map<Uuid, Anime>

    /**
     * Loads the anime aggregates matching these normalized titles, ignoring case.
     *
     * Matching is case-insensitive on `normalizedTitle` so titles differing only by casing resolve
     * to the same anime row. One grouped read answers them all, and a title matched by no anime is
     * simply absent from the result.
     *
     * @param titles normalized titles to look up, computed by [canonicalTitle].
     * @return the matching animes with their children, indexed by their stored normalized title.
     * @see [AnimeWithChildren]
     */
    @Transactional
    fun findAllByNormalizedTitles(titles: List<String>): Map<String, AnimeWithChildren>

    /**
     * Loads the anime aggregate matching this normalized title, ignoring case.
     *
     * Matching is case-insensitive on `normalizedTitle` so titles differing only by casing resolve
     * to the same anime row.
     *
     * @param normalizedTitle normalized title, computed by [canonicalTitle].
     * @return the single anime matching this title with its children, or `null`.
     * @see [AnimeWithChildren]
     */
    @Transactional
    fun findByNormalizedTitle(normalizedTitle: String): AnimeWithChildren?

    /**
     * Loads the anime aggregate linked to a streaming platform identifier.
     *
     * @param platform streaming platform owning the link.
     * @param platformId identifier of the anime on the streaming platform.
     * @return the linked anime with its children, or `null` when no anime carries this link.
     * @see [AnimeWithChildren]
     */
    @Transactional
    fun findByPlatformAndPlatformId(platform: Platform, platformId: String): AnimeWithChildren?

    /**
     * Loads an anime with its images, localizations and platforms.
     *
     * @param id identifier of the anime to load.
     * @return the anime aggregate, or `null` when no anime has this identifier.
     * @see [AnimeWithChildren]
     */
    @Transactional
    fun findById(id: Uuid): AnimeWithChildren?

    /**
     * Upserts an anime with its images, localizations and platforms.
     *
     * The saved anime owns its children: their owner identifier is written here, exactly once,
     * whatever owner the given [Image], [AnimeLocalization] and [AnimePlatform] instances carry.
     * When the anime row already exists and its normalized title changed, the stored title is
     * updated in place. Known localizations and images are refreshed in place and new ones are
     * appended; nothing is deleted and nothing is recomputed. The returned aggregate is composed
     * from the rows this call just persisted.
     *
     * @param anime aggregate to persist.
     * @return the anime with the images, localizations and platforms persisted by this call.
     * @see [Anime]
     * @see [AnimeWithChildren]
     */
    @Transactional
    fun save(anime: AnimeWithChildren): AnimeWithChildren

    /**
     * Overrides the artwork of an anime and marks it as manually managed.
     *
     * A manual image is never replaced by an automatic write, such as a platform harvest:
     * the given URL stays until another manual write or an explicit release through
     * [clearManualImage].
     *
     * @param animeId identifier of the anime owning the artwork.
     * @param type type of the artwork to override.
     * @param url URL of the replacement artwork.
     * @return the stored image, or `null` when no anime carries this identifier.
     * @see [Image]
     * @see [ImageType]
     */
    @Transactional
    fun saveManualImage(animeId: Uuid, type: ImageType, url: String): Image?

    /**
     * Releases the manual management of the artwork of an anime, keeping its current URL.
     *
     * The next automatic write owns the image again and may replace its URL.
     *
     * @param animeId identifier of the anime owning the artwork.
     * @param type type of the artwork to release.
     * @return the stored image, or `null` when the anime has no artwork of this type.
     * @see [Image]
     * @see [ImageType]
     */
    @Transactional
    fun clearManualImage(animeId: Uuid, type: ImageType): Image?
}
