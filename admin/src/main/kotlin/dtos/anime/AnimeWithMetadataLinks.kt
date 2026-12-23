package fr.shikkanime.admin.dtos.anime

import fr.shikkanime.models.AnimeMetadataLink
import fr.shikkanime.models.AnimeWithChildren

/**
 * An anime aggregate paired with its metadata platform links.
 *
 * The detail view joins two aggregates the persistence keeps apart, so the mapping receives
 * them composed here instead of through a parameter.
 *
 * @property anime stored anime with the rows it owns.
 * @property metadataLinks links of the anime to the external metadata platforms.
 */
data class AnimeWithMetadataLinks(
    val anime: AnimeWithChildren,
    val metadataLinks: List<AnimeMetadataLink>
)
