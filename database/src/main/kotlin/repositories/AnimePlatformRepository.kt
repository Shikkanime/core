package fr.shikkanime.database.repositories

import fr.shikkanime.database.entities.AnimePlatformEntity
import fr.shikkanime.models.AnimePlatform
import fr.shikkanime.models.Platform
import kotlin.uuid.Uuid

/**
 * Persistence port of the [AnimePlatform] source links of an anime, keyed by platform identifier.
 */
internal abstract class AnimePlatformRepository :
    ModelRepository<Uuid, AnimePlatformEntity, AnimePlatform>(AnimePlatformEntity) {
    /**
     * Loads every platform source link of several animes with one query, grouped by owner.
     *
     * The aggregate composition must not run one lookup per anime: a whole page resolves its links
     * through this single call.
     *
     * @param animeIds identifiers of the animes owning the links.
     * @return the platform links of each anime, an empty list for an anime without link.
     */
    abstract fun findAllByAnimeIds(animeIds: List<Uuid>): Map<Uuid?, List<AnimePlatform>>

    /**
     * Loads every platform source link matching a platform and a set of platform identifiers.
     *
     * @param platform streaming platform owning the links.
     * @param platformIds identifiers of the shows on the streaming platform.
     * @return the matching platform source links.
     */
    abstract fun findAllByPlatformAndPlatformIds(
        platform: Platform,
        platformIds: List<String>
    ): List<AnimePlatform>

    /**
     * Upserts one platform source link of an anime, keyed by platform and platform identifier.
     *
     * An already known link is left untouched and a new one is inserted with the supplied
     * identifier. Nothing is deleted.
     *
     * @param animePlatform platform link to persist; its `animeId` must reference the anime.
     * @return the link as stored in database.
     */
    abstract fun save(animePlatform: AnimePlatform): AnimePlatform
}
