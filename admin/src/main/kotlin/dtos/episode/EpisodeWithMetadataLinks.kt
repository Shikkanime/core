package fr.shikkanime.admin.dtos.episode

import fr.shikkanime.models.EpisodeMetadataLink
import fr.shikkanime.models.EpisodeWithChildren

/**
 * An episode aggregate paired with its metadata platform links.
 *
 * The detail view joins two aggregates the persistence keeps apart, so the mapping receives
 * them composed here instead of through a parameter.
 *
 * @property episode stored episode with the rows it owns.
 * @property metadataLinks links of the episode to the external metadata platforms.
 */
data class EpisodeWithMetadataLinks(
    val episode: EpisodeWithChildren,
    val metadataLinks: List<EpisodeMetadataLink>
)
