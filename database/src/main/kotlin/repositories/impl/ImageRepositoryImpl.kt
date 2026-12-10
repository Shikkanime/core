package fr.shikkanime.database.repositories.impl

import fr.shikkanime.core.TimeUtils
import fr.shikkanime.database.entities.ImageEntity
import fr.shikkanime.database.entities.ImageTable
import fr.shikkanime.database.repositories.ImageRepository
import fr.shikkanime.models.Image
import fr.shikkanime.models.ImageType
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.jdbc.deleteWhere
import org.koin.core.annotation.Single
import kotlin.uuid.Uuid

@Suppress("unused")
@Single(binds = [ImageRepository::class])
internal class ImageRepositoryImpl : ImageRepository() {

    /**
     * Finds one image row of an entity by its type.
     *
     * @param entityId identifier of the entity owning the image.
     * @param type type of the image to load.
     * @return the matching entity, or `null` when this image type is not set yet.
     * @see [Image]
     */
    private fun findByIdAndType(entityId: Uuid, type: ImageType): ImageEntity? =
        ImageEntity.find {
            (ImageTable.entityId eq entityId) and
                (ImageTable.type eq type)
        }
            .limit(1)
            .firstOrNull()

    /**
     * Tells whether [candidate] carries a change the stored artwork may take.
     *
     * An automatic write never replaces a manually managed image, while a manual write always
     * applies; the row is rewritten only when a stored field actually differs.
     *
     * @param stored artwork as currently stored in database.
     * @param candidate artwork to persist.
     * @return `true` when the write is allowed and one field changed.
     * @see [Image]
     */
    override fun hasChanged(stored: ImageEntity, candidate: Image): Boolean =
        (!stored.manual || candidate.manual) &&
            (stored.url != candidate.url || stored.manual != candidate.manual)

    override fun findAllByEntityId(entityId: Uuid): List<Image> =
        ImageEntity.find { ImageTable.entityId eq entityId }
            .map(ImageEntity::toModel)

    override fun findAllByEntityIds(entityIds: List<Uuid>): Map<Uuid?, List<Image>> =
        ImageEntity.find { ImageTable.entityId inList entityIds }
            .map(ImageEntity::toModel)
            .groupBy(Image::entityId)

    override fun save(image: Image): Image =
        findByIdAndType(requireNotNull(image.entityId), image.type)
            .ifExistsAndHasChanged(image) { candidate ->
                url = candidate.url
                manual = candidate.manual
                updatedAt = TimeUtils.now()
            }
            .newIfNotExists(image.id) {
                entityId = requireNotNull(image.entityId)
                type = image.type
                url = image.url
                manual = image.manual
            }
            .applyFlush()
            .toModel()

    override fun clearManual(entityId: Uuid, type: ImageType): Image? =
        findByIdAndType(entityId, type)
            .ifExists {
                if (manual) {
                    manual = false
                    updatedAt = TimeUtils.now()
                }
            }
            ?.applyFlush()
            ?.toModel()

    override fun deleteAllByEntityId(entityId: Uuid): Int =
        ImageTable.deleteWhere { ImageTable.entityId eq entityId }
}
