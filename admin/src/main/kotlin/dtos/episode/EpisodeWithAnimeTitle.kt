package fr.shikkanime.admin.dtos.episode

import fr.shikkanime.models.EpisodeWithChildren

/**
 * An episode of the release list paired with the normalized title of its anime.
 *
 * The title comes from another aggregate than the episode, so the mapping receives it composed
 * here instead of through a parameter.
 *
 * @property episode stored episode with the rows it owns.
 * @property animeTitle normalized title of the anime owning the episode.
 */
data class EpisodeWithAnimeTitle(
    val episode: EpisodeWithChildren,
    val animeTitle: String
)
