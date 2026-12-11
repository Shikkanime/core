package fr.shikkanime.database.services.impl

import fr.shikkanime.database.repositories.ImageRepository
import fr.shikkanime.database.services.ImageService
import fr.shikkanime.models.Image
import org.koin.core.annotation.Single
import kotlin.uuid.Uuid

@Suppress("unused")
@Single(binds = [ImageService::class])
internal class ImageServiceImpl(
    private val imageRepository: ImageRepository
) : ImageService {
    override fun findById(id: Uuid): Image? =
        // Resolve the stored artwork metadata before fetching or transcoding bytes
        imageRepository.findModelById(id)
}
