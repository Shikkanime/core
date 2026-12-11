package fr.shikkanime.database.services

import fr.shikkanime.exposed.Transactional
import fr.shikkanime.exposed.TransactionalProxy
import fr.shikkanime.models.Image
import kotlin.uuid.Uuid

/**
 * Application service resolving stored artwork rows.
 *
 * Each method runs inside a single database transaction. Consume it through
 * [TransactionalProxy] or the Koin bindings so the [Transactional] methods are actually
 * intercepted.
 *
 * @see [Image]
 */
interface ImageService {
    /**
     * Finds one stored image row by its identifier.
     *
     * @param id identifier of the image row.
     * @return the stored [Image], or `null` when no image carries [id].
     * @see [Image]
     */
    @Transactional
    fun findById(id: Uuid): Image?
}
