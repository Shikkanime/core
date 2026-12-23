package fr.shikkanime.jobs.platforms.impl

import fr.shikkanime.jobs.platforms.models.PlatformAnime
import fr.shikkanime.jobs.platforms.models.PlatformAnimeLocalization
import fr.shikkanime.jobs.platforms.models.PlatformImage
import fr.shikkanime.jobs.platforms.sanitizeText
import fr.shikkanime.jobs.platforms.sanitizeUrl
import fr.shikkanime.models.AgeRating
import fr.shikkanime.models.Country
import fr.shikkanime.models.Genre
import fr.shikkanime.models.ImageType
import fr.shikkanime.models.Platform
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.text.Normalizer

internal const val PRIME_VIDEO_BASE_URL = "https://www.primevideo.com"
internal const val PRIME_VIDEO_CDN_BANNER = "UR1920,1080"
internal const val PRIME_VIDEO_CDN_BANNER_FROM_4X3 = "UR1920,1440_CR0,180,1920,1080"
internal const val PRIME_VIDEO_CDN_THUMBNAIL = "UR1560,2340"
internal const val PRIME_VIDEO_CDN_THUMBNAIL_FROM_4X3 = "UR3120,2340_CR780,0,1560,2340"

/**
 * Raw catalog data of one tracked Prime Video show.
 *
 * @param compactId The compact GTI of the show, published as the platform identifier.
 * @param title The title of the show as rendered on the entry page.
 * @param parentTitle The parent title of the show, preferred over [title] when present.
 * @param synopsis The synopsis of the show.
 * @param bannerImage The landscape key art of the show.
 * @param carouselImage The wide backdrop artwork of the show.
 * @param thumbnailImage The portrait poster of the show.
 * @param logoImage The transparent title logo of the show.
 * @param ageRating The normalized maturity rating of the show.
 * @param genres The normalized genres of the show.
 * @param isMovie Whether the show is a movie rather than a series.
 * @param seasons The harvested seasons of the show.
 */
internal data class PvShowData(
    val compactId: String,
    val title: String?,
    val parentTitle: String?,
    val synopsis: String?,
    val bannerImage: String?,
    val carouselImage: String?,
    val thumbnailImage: String?,
    val logoImage: String?,
    val ageRating: AgeRating? = null,
    val genres: Set<Genre> = emptySet(),
    val isMovie: Boolean,
    val seasons: List<PvSeasonData> = emptyList()
)

/**
 * Raw catalog data of one season of a tracked Prime Video show.
 *
 * @param number The sequence number of the season.
 * @param episodes The harvested episode cards of the season.
 */
internal data class PvSeasonData(
    val number: Int,
    val episodes: List<PvEpisodeCard>
)

/**
 * Raw catalog data of one Prime Video episode card.
 *
 * @param gti The GTI of the episode entity.
 * @param compactGti The compact GTI of the episode, published as the platform identifier.
 * @param url The watch URL of the episode.
 * @param title The title of the episode.
 * @param synopsis The synopsis of the episode.
 * @param episodeNumber The episode number within its season, `null` when unnumbered.
 * @param durationSeconds The runtime of the episode in seconds.
 * @param releaseDate The localized release date of the episode.
 * @param audioTracks The raw audio track names of the episode.
 * @param subtitles The raw subtitle track names of the episode.
 * @param imageUrl The landscape image of the episode.
 * @param isUpcoming Whether the card announces an episode that is not out yet.
 * @param isLaunched Whether the episode is already available.
 */
internal data class PvEpisodeCard(
    val gti: String,
    val compactGti: String?,
    val url: String?,
    val title: String?,
    val synopsis: String?,
    val episodeNumber: Int?,
    val durationSeconds: Long?,
    val releaseDate: String?,
    val audioTracks: List<String>,
    val subtitles: List<String>,
    val imageUrl: String?,
    val isUpcoming: Boolean,
    val isLaunched: Boolean
)

@Serializable
internal data class PrimeVideoPageResponse(
    val body: PrimeVideoPageBody = PrimeVideoPageBody()
)

@Serializable
internal data class PrimeVideoPageBody(
    val atf: PrimeVideoStateWrapper = PrimeVideoStateWrapper(),
    val btf: PrimeVideoStateWrapper = PrimeVideoStateWrapper()
)

@Serializable
internal data class PrimeVideoStateWrapper(
    val state: PrimeVideoState? = null
)

@Serializable
internal data class PrimeVideoState(
    val pageTitleId: String? = null,
    val detail: PrimeVideoDetailState = PrimeVideoDetailState(),
    val seasons: Map<String, List<PrimeVideoSeason>> = emptyMap(),
    val self: Map<String, PrimeVideoEpisodeSelf> = emptyMap(),
    val metadata: Map<String, PrimeVideoEpisodeMetadata> = emptyMap(),
    val episodeList: PrimeVideoEpisodeList = PrimeVideoEpisodeList()
)

@Serializable
internal data class PrimeVideoDetailState(
    val headerDetail: Map<String, PrimeVideoHeader> = emptyMap(),
    @SerialName("detail")
    val episodes: Map<String, PrimeVideoEpisodeEntity> = emptyMap()
)

@Serializable
internal data class PrimeVideoHeader(
    val title: String? = null,
    val parentTitle: String? = null,
    val synopsis: String? = null,
    val entityType: String? = null,
    val titleType: String? = null,
    val seasonNumber: Int? = null,
    val duration: Long? = null,
    val releaseDate: String? = null,
    val audioTracks: List<String> = emptyList(),
    val subtitles: List<String> = emptyList(),
    val images: PrimeVideoImages? = null,
    val ratingBadge: PrimeVideoRatingBadge? = null,
    val genres: List<PrimeVideoGenre> = emptyList()
)

@Serializable
internal data class PrimeVideoRatingBadge(
    val id: String? = null,
    val displayText: String? = null
)

@Serializable
internal data class PrimeVideoGenre(
    val id: String? = null,
    val text: String? = null
)

@Serializable
internal data class PrimeVideoEpisodeEntity(
    val catalogId: String? = null,
    val title: String? = null,
    val synopsis: String? = null,
    val entityType: String? = null,
    val titleType: String? = null,
    val episodeNumber: Int? = null,
    val duration: Long? = null,
    val releaseDate: String? = null,
    val audioTracks: List<String> = emptyList(),
    val subtitles: List<String> = emptyList(),
    val images: PrimeVideoImages? = null
)

@Serializable
internal data class PrimeVideoImages(
    val covershot: String? = null,
    val heroshot: String? = null,
    val packshot: String? = null,
    val titleshot: String? = null,
    val titleLogo: String? = null
)

@Serializable
internal data class PrimeVideoEpisodeSelf(
    val compactGTI: String? = null,
    val gti: String? = null,
    val link: String? = null,
    val sequenceNumber: Int? = null,
    val titleType: String? = null,
    val isLaunched: Boolean? = null
)

@Serializable
internal data class PrimeVideoEpisodeMetadata(
    val traits: List<String> = emptyList(),
    val upcomingSynopsis: String? = null
)

@Serializable
internal data class PrimeVideoSeason(
    val seasonId: String? = null,
    val seasonLink: String? = null,
    val sequenceNumber: Int? = null,
    val isSelected: Boolean? = null
)

@Serializable
internal data class PrimeVideoEpisodeList(
    val actions: PrimeVideoEpisodeActions? = null
)

@Serializable
internal data class PrimeVideoEpisodeActions(
    val pagination: List<PrimeVideoPageAction> = emptyList()
)

@Serializable
internal data class PrimeVideoPageAction(
    val token: String? = null,
    val tokenType: String? = null
)

@Serializable
internal data class PrimeVideoWidgetsResponse(
    val widgets: PrimeVideoWidgets? = null
)

@Serializable
internal data class PrimeVideoWidgets(
    val episodeList: PrimeVideoWidgetEpisodeList? = null
)

@Serializable
internal data class PrimeVideoWidgetEpisodeList(
    val episodes: List<PrimeVideoWidgetEpisode> = emptyList(),
    val actions: PrimeVideoEpisodeActions? = null
)

@Serializable
internal data class PrimeVideoWidgetEpisode(
    val detail: PrimeVideoEpisodeEntity? = null,
    val self: PrimeVideoEpisodeSelf? = null,
    val metadata: PrimeVideoEpisodeMetadata? = null,
    val titleID: String? = null
)

/**
 * Converts a harvested show into the platform anime domain entity.
 *
 * @param country Target country distribution, used as the key of the produced localization.
 * @param language Page language segment used in the canonical Prime Video detail URL.
 * @return The normalized [PlatformAnime], or `null` when the show carries no usable title.
 */
internal fun PvShowData.toPlatformAnime(
    country: Country,
    language: String
): PlatformAnime? {
    val animeTitle = (parentTitle ?: title)
        ?.sanitizeText()
        ?: return null

    return PlatformAnime(
        id = compactId,
        platform = Platform.PRIME_VIDEO,
        images = listOfNotNull(
            bannerImage?.let { PlatformImage(ImageType.BANNER, it) },
            thumbnailImage?.let { PlatformImage(ImageType.THUMBNAIL, it) },
            carouselImage?.let { PlatformImage(ImageType.CAROUSEL, it) },
            logoImage?.let { PlatformImage(ImageType.TITLE, it) }
        ),
        localizations = listOf(
            PlatformAnimeLocalization(
                country = country,
                locale = country.defaultLocale,
                title = animeTitle,
                description = synopsis.sanitizeText()
            )
        ),
        url = sanitizeUrl("$PRIME_VIDEO_BASE_URL/-/$language/detail/$compactId"),
        ageRating = ageRating,
        genres = genres
    )
}

/**
 * Converts a header entity into an episode card, used for movies harvested as a single film.
 *
 * @param gti The GTI published as the episode identifier fallback.
 * @param compactGti The compact GTI published as the episode identifier.
 * @param fallbackUrl The watch URL used when no link is available.
 * @return The harvested [PvEpisodeCard].
 */
internal fun PrimeVideoHeader.toEpisodeCard(
    gti: String,
    compactGti: String?,
    fallbackUrl: String
): PvEpisodeCard =
    PvEpisodeCard(
        gti = gti,
        compactGti = compactGti,
        url = fallbackUrl,
        title = title,
        synopsis = synopsis,
        episodeNumber = null,
        durationSeconds = duration,
        releaseDate = releaseDate,
        audioTracks = audioTracks,
        subtitles = subtitles,
        imageUrl = images.bannerImageUrl(),
        isUpcoming = false,
        isLaunched = true
    )

/**
 * Converts an episode entity into an episode card.
 *
 * @param language The page language of the country.
 * @param gti The GTI of the episode entity.
 * @param self The `self` entry carrying the watch link and launch state.
 * @param metadata The `metadata` entry carrying the release traits.
 * @param fallbackUrl The watch URL used when neither link nor compact GTI is available.
 * @return The harvested [PvEpisodeCard].
 */
internal fun PrimeVideoEpisodeEntity.toEpisodeCard(
    language: String,
    gti: String,
    self: PrimeVideoEpisodeSelf?,
    metadata: PrimeVideoEpisodeMetadata?,
    fallbackUrl: String? = null
): PvEpisodeCard {
    val compactGti = self?.compactGTI
    val link = self?.link
    val url = link?.let { "$PRIME_VIDEO_BASE_URL${it.substringBefore('?')}?autoplay=1&t=0" }
        ?: compactGti?.let { "$PRIME_VIDEO_BASE_URL/-/$language/detail/$it?autoplay=1&t=0" }
        ?: fallbackUrl

    return PvEpisodeCard(
        gti = gti,
        compactGti = compactGti,
        url = url,
        title = title,
        synopsis = synopsis,
        episodeNumber = episodeNumber ?: self?.sequenceNumber,
        durationSeconds = duration,
        releaseDate = releaseDate,
        audioTracks = audioTracks,
        subtitles = subtitles,
        imageUrl = images.bannerImageUrl(),
        isUpcoming = metadata?.traits?.isNotEmpty() == true &&
            !metadata.upcomingSynopsis.isNullOrBlank(),
        isLaunched = self?.isLaunched != false
    )
}

/**
 * Selects the landscape image of an episode card and normalizes it to the banner dimensions.
 *
 * Covershots are 16:9 rasters resized directly; packshots and titleshots are 4:3 rasters
 * cropped to 16:9 first so the result is not stretched.
 *
 * @return The normalized image URL, or `null` when the card carries no usable image.
 */
internal fun PrimeVideoImages?.bannerImageUrl(): String? {
    this ?: return null
    covershot?.takeIf(String::isNotBlank)
        ?.let { return cdnImage(it, PRIME_VIDEO_CDN_BANNER) }
    val fallback = packshot?.takeIf(String::isNotBlank)
        ?: titleshot?.takeIf(String::isNotBlank)
    return fallback?.let { cdnImage(it, PRIME_VIDEO_CDN_BANNER_FROM_4X3) }
}

/**
 * Rewrites a raw Amazon image URL into canonical dimensions through CDN operations.
 *
 * Prime Video detail payloads carry unresized `pv-target-images` assets whose aspect
 * ratio varies by role. Amazon's image service applies chained `._<op>_` operations
 * before the file extension, so the [operations] string is inserted there. URLs that
 * are not served by the Amazon image CDN, or that already carry operations, are
 * returned unchanged.
 *
 * @param url The raw image URL found in a Prime Video payload.
 * @param operations The CDN operations to append, joined by `_` without surrounding
 * underscores (e.g. `UR1920,1080`).
 * @return The normalized image URL, or `null` when [url] is null or blank.
 */
internal fun cdnImage(url: String?, operations: String): String? {
    val trimmed = url?.takeIf(String::isNotBlank) ?: return null
    if (!trimmed.contains("amazon.com/images/"))
        return trimmed
    val extensionDot = trimmed.lastIndexOf('.')
    if (extensionDot <= 0)
        return trimmed
    val base = trimmed.substring(0, extensionDot)
    if (base.contains("._"))
        return trimmed
    return "$base._${operations}_.${trimmed.substring(extensionDot + 1)}"
}

/**
 * Normalizes a Prime Video track name for the language lookup.
 *
 * @param raw raw audio or subtitle track name.
 * @return the lowercase, accent-free base name of the track.
 */
internal fun normalizeTrackName(raw: String): String =
    Normalizer.normalize(raw, Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "")
        .lowercase()
        .substringBefore('[')
        .substringBefore("dialogue boost")
        .substringBefore("audio description")
        .substringBefore("descriptive audio")
        .trim()
