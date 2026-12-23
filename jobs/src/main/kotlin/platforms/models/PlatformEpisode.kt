package fr.shikkanime.jobs.platforms.models

import fr.shikkanime.models.*
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import java.time.ZonedDateTime
import kotlin.time.Instant

/**
 * Normalized representation of an episode harvested from a streaming platform.
 */
data class PlatformEpisode(
    val anime: PlatformAnime,
    val id: String,
    val image: String,
    val releaseDateTime: ZonedDateTime,
    val season: Int,
    val episodeType: EpisodeType,
    val number: Int,
    val duration: Long,
    val url: String,
    val audioLocales: List<Locale>,
    val uncensored: Boolean,
    val localizations: List<PlatformEpisodeLocalization>,
    val isOriginal: Boolean = true
) {
    val platform: Platform
        get() =
            anime.platform

    val animeNormalizedTitle: String
        get() =
            anime.normalizedTitle

    /**
     * Maps this harvested episode to the releases to persist, one per audio track.
     *
     * A platform video may carry several audio tracks, and the persistence stores one row per
     * track: the identifier, the release date and the URL of a dubbed release differ from those of
     * a subtitled one, and a viewer follows one locale. The release is persisted whatever source
     * owns the episode's metadata: a lower priority platform still publishes its own video and must
     * be stored.
     *
     * @return the [EpisodeRelease] rows to pass to the persistence.
     */
    fun toReleaseModels(): List<EpisodeRelease> {
        val utcReleaseDateTime = releaseDateTime.toUtcLocalDateTime()

        return audioLocales.distinct()
            .map { audioLocale ->
                EpisodeRelease(
                    id = null,
                    createdAt = null,
                    updatedAt = null,
                    episodeId = null,
                    platform = platform,
                    platformId = id,
                    url = url,
                    audioLocale = audioLocale,
                    uncensored = uncensored,
                    releaseDateTime = utcReleaseDateTime
                )
            }
    }

    /**
     * Maps this harvested episode to the canonical aggregate to persist.
     *
     * The mapping is a total function of this harvest: it reads only the constructor state and
     * invents nothing. The row does not exist yet, so the identity and audit columns stay empty and
     * the persistence fills them; the owning anime is attached by the caller, which is the step that
     * saved it. The children carry no owner either: the persistence attaches them to the episode it
     * just saved.
     *
     * @return the [EpisodeWithChildren] to pass to the persistence.
     */
    fun toModel(): EpisodeWithChildren =
        EpisodeWithChildren(
            episode = Episode(
                id = null,
                createdAt = null,
                updatedAt = null,
                animeId = null,
                season = season,
                number = number,
                episodeType = episodeType,
                releaseDateTime = releaseDateTime.toUtcLocalDateTime(),
                duration = duration
            ),
            images = listOf(
                Image(
                    id = null,
                    createdAt = null,
                    updatedAt = null,
                    entityId = null,
                    type = ImageType.BANNER,
                    url = image
                )
            ),
            localizations = localizations.map(PlatformEpisodeLocalization::toModel),
            releases = toReleaseModels()
        )
}

/**
 * Compares two episode harvests ignoring the order of their entries.
 *
 * Remote feeds may reshuffle their entries or update fields the harvest does not read, so a
 * payload-level change does not always mean the harvested episodes changed. Platforms use this
 * comparison to report a change only when the normalized content actually differs.
 *
 * @param other the harvest to compare with.
 * @return `true` when both harvests carry the same episodes with the same multiplicities.
 */
internal fun List<PlatformEpisode>.hasSameContentAs(other: List<PlatformEpisode>): Boolean {
    val leftCounts = groupingBy { it }
        .eachCount()
    val rightCounts = other.groupingBy { it }
        .eachCount()
    return leftCounts == rightCounts
}

/**
 * Converts this release date to the UTC local date-time the persistence stores.
 *
 * The harvest dates carry the offset of their platform; the database keeps every date in UTC.
 *
 * @receiver release date of the harvest, with its platform offset.
 * @return the same instant, as a UTC local date-time.
 */
private fun ZonedDateTime.toUtcLocalDateTime(): LocalDateTime {
    val epochMillis = toInstant()
        .toEpochMilli()
    return Instant.fromEpochMilliseconds(epochMillis)
        .toLocalDateTime(TimeZone.UTC)
}
