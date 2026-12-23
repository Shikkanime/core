package fr.shikkanime.admin.dtos.trackedshow

import fr.shikkanime.models.Platform
import fr.shikkanime.models.TrackedShowWithAnime
import kotlinx.datetime.LocalDateTime
import kotlinx.serialization.Serializable
import kotlin.uuid.Uuid

/**
 * Administration view of a streaming platform show tracked for periodic harvesting.
 */
@Serializable
data class AdminTrackedShowDto(
    val id: Uuid,
    val platform: Platform,
    val platformId: String,
    val label: String?,
    val enabled: Boolean,
    val animeId: Uuid?,
    val animeTitle: String?,
    val lastDetectedAt: LocalDateTime?,
    val createdAt: LocalDateTime?,
    val updatedAt: LocalDateTime?
)

/**
 * Maps a tracked show projection to its administration DTO.
 *
 * @receiver tracked show paired with its resolved anime metadata when harvested.
 * @return the administration DTO of this tracked show.
 */
fun TrackedShowWithAnime.toAdminDto(): AdminTrackedShowDto =
    AdminTrackedShowDto(
        id = requireNotNull(id),
        platform = platform,
        platformId = platformId,
        label = label,
        enabled = enabled,
        animeId = animeId,
        animeTitle = animeTitle,
        lastDetectedAt = lastDetectedAt,
        createdAt = createdAt,
        updatedAt = updatedAt
    )
