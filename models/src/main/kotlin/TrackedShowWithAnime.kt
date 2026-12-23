package fr.shikkanime.models

import kotlinx.datetime.LocalDateTime
import kotlin.uuid.Uuid

/**
 * Projection pairing a [TrackedShow] with the stored anime it resolved to, when harvested.
 */
data class TrackedShowWithAnime(
    val trackedShow: TrackedShow,
    val animeId: Uuid?,
    val animeTitle: String?
) {
    val id: Uuid?
        get() =
            trackedShow.id

    val createdAt: LocalDateTime?
        get() =
            trackedShow.createdAt

    val updatedAt: LocalDateTime?
        get() =
            trackedShow.updatedAt

    val platform: Platform
        get() =
            trackedShow.platform

    val platformId: String
        get() =
            trackedShow.platformId

    val label: String?
        get() =
            trackedShow.label

    val enabled: Boolean
        get() =
            trackedShow.enabled

    val lastDetectedAt: LocalDateTime?
        get() =
            trackedShow.lastDetectedAt
}
