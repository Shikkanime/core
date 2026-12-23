package fr.shikkanime.models

import kotlinx.datetime.LocalDateTime
import kotlin.uuid.Uuid

/**
 * Streaming platform show tracked for periodic harvesting.
 *
 * Allows catalog-based platforms such as Prime Video to be managed from the database and
 * administration interface without modifying hardcoded identifiers.
 */
data class TrackedShow(
    override val id: Uuid?,
    override val createdAt: LocalDateTime?,
    override val updatedAt: LocalDateTime?,
    val platform: Platform,
    val platformId: String,
    val label: String? = null,
    val enabled: Boolean = true,
    val lastDetectedAt: LocalDateTime? = null
) : ShikkModel(id, createdAt, updatedAt)
