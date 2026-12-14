package fr.shikkanime.jobs.platforms.impl

import fr.shikkanime.core.LoggerFactory
import fr.shikkanime.core.TimeUtils
import fr.shikkanime.jobs.SmartHttpClient
import fr.shikkanime.jobs.SmartResponse
import fr.shikkanime.jobs.ZonedDateTimeSerializer
import fr.shikkanime.jobs.platforms.StreamingPlatform
import fr.shikkanime.jobs.platforms.exceptions.MissingAudioLocaleException
import fr.shikkanime.jobs.platforms.exceptions.TeaserEpisodeException
import fr.shikkanime.jobs.platforms.models.*
import fr.shikkanime.jobs.platforms.parseAgeRating
import fr.shikkanime.jobs.platforms.parseGenres
import fr.shikkanime.jobs.platforms.sanitizeText
import fr.shikkanime.jobs.platforms.sanitizeUrl
import fr.shikkanime.models.*
import io.ktor.http.*
import kotlinx.coroutines.CancellationException
import kotlinx.datetime.LocalDate
import kotlinx.datetime.format
import kotlinx.serialization.Serializable
import org.koin.core.annotation.Single
import java.time.ZonedDateTime
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes


private const val ADN_API_BASE_URL = "https://gw.api.animationdigitalnetwork.com"
private const val ADN_MEDIA_HOST = "https://media.animationdigitalnetwork.com/"
private const val SHOW_DETAIL_QUERY =
    "withMicrodata=true&withSeo=true&withLogo=true&withCarouselImages=true"
private val DIMENSION_REGEX = Regex("""\d+x\d+""")
private val ADN_MEDIA_OPTIONS_REGEX = Regex("""\.width=\d+(?:,[^/]+)*$""")
private val VIDEO_EPS_REGEX = Regex("""/eps$""")
private val LANDSCAPE_WITH_LOGO_REGEX = Regex("""/landscape-with-logo(?:\..*)?$""")
private val THUMBNAIL_REGEX = Regex("""/thumbnail(?:\..*)?$""")
private val SHOW_PORTRAIT_LOGO_REGEX = Regex("""/portrait-with-logo(?:\..*)?$""")
private val MOVIE_REGEX = Regex("""Film(?: (\d*))?""")
private val SPECIAL_EPISODE_REGEX = Regex("""(?:Épisode spécial|OAV)(?: (\d*))?""")
private val NUMBER_CLEANUP_REGEX = Regex("""\(.*\)""")
private val STATIC_ANIME_NAME_CLEANUP_REGEX = Regex("""(?: -)? Saison \d+|Part .*| [IVXLCDM]+$""")
private val TRAILER_INDICATORS = listOf(
    "Bande-annonce",
    "Bande annonce",
    "Court-métrage",
    "Opening",
    "Making-of"
)
private val SPECIAL_SHOW_TYPES = setOf(AdnType.PV, AdnType.BONUS)
private const val WIDTH_1080_HEIGHT_1543_QUALITY_100 = "width=1080,height=1543,quality=100"
private const val WIDTH_1920_HEIGHT_1080_QUALITY_100 = "width=1920,height=1080,quality=100"
private const val WIDTH_1920_QUALITY_100 = "width=1920,quality=100"

/**
 * Checks whether this URL points directly to the ADN media CDN.
 *
 * URLs hosted on [ADN_MEDIA_HOST] expose per-role, per-locale paths (e.g. `.../portrait-with-logo.fr`)
 * that accept `.width=...,height=...,quality=...` suffixes directly after the locale segment.
 *
 * @receiver candidate ADN image URL.
 * @return `true` when the URL targets [ADN_MEDIA_HOST], `false` otherwise.
 */
private fun String.isDirectMediaUrl(): Boolean =
    startsWith(ADN_MEDIA_HOST)

/**
 * Applies CDN dimension/quality [options] to an ADN media URL while preserving any locale suffix
 * (e.g. `.fr`), replacing an existing `.width=...` suffix if already present.
 *
 * @receiver direct ADN media URL (`https://media.animationdigitalnetwork.com/...`).
 * @param options CDN options suffix without leading dot (e.g. `width=1920,height=1080,quality=100`).
 * @return the URL with [options] appended.
 */
private fun String.withMediaOptions(options: String): String =
    "${replace(ADN_MEDIA_OPTIONS_REGEX, "")}.$options"

/**
 * Resolves an explicit ADN show image URL when present with [mediaOptions], or falls back to a
 * legacy derivation.
 *
 * @param direct optional explicit image URL from the `/show/{id}` detail payload.
 * @param mediaOptions CDN options suffix applied when [direct] targets [ADN_MEDIA_HOST].
 * @param fallback legacy URL derivation used when [direct] is absent or blank.
 * @return the resolved image URL.
 */
private inline fun resolveAdnShowImage(
    direct: String?,
    mediaOptions: String,
    fallback: () -> String
): String {
    val candidate = direct?.takeIf(String::isNotBlank)
    if (candidate != null)
        return if (candidate.isDirectMediaUrl())
            candidate.withMediaOptions(mediaOptions)
        else
            candidate.replace(DIMENSION_REGEX, "1920x1080")
    return fallback()
}

/**
 * Resolves the canonical audio locale for a release given the target country and ADN language code.
 *
 * For Francophone countries (FR, BE, LU, CH, MC, AD), maps `"vostf"` to [Locale.JA_JP]
 * and `"vf"` to [Locale.FR_FR].
 * For Germany (DE), maps `"vostde"` to [Locale.JA_JP] and `"vde"` to [Locale.DE_DE].
 *
 * Any language code unsupported or outside the target country distribution returns `null`.
 *
 * @param country Target distribution country.
 * @param language ADN language identifier tag (e.g. "vostf", "vf", "vostde", "vde").
 * @return Canonical [Locale] instance, or `null` if unmapped for the country.
 * @see [Country]
 * @see [Locale]
 */
internal fun getAudioLocale(country: Country, language: String): Locale? =
    when (country) {
        Country.DE -> when (language) {
            "vostde" -> Locale.JA_JP
            "vde" -> Country.DE.defaultLocale
            else -> null
        }
        else -> when (language) {
            "vostf" -> Locale.JA_JP
            "vf" -> Country.FR.defaultLocale
            else -> null
        }
    }

/**
 * Sanitizes and normalizes an anime show title by removing redundant season tags, part labels,
 * trailing season numbers, and Roman numerals.
 *
 * This normalization ensures consistent grouping of episodes under a unified [PlatformAnime] title,
 * regardless of platform-specific naming variations (e.g. "My Hero Academia Saison 6" -> "My Hero Academia").
 *
 * @param title The raw anime title string provided by the platform (e.g. from [AdnShow.title]).
 * @param season The broadcast season number extracted for the episode, used to trim trailing numbers.
 * @return The cleaned and trimmed anime title suitable for [PlatformAnimeLocalization.title].
 * @see [PlatformAnime]
 * @see [AdnShow.toPlatformAnime]
 */
internal fun cleanAnimeName(title: String, season: Int): String {
    val withoutStatic = title.replace(STATIC_ANIME_NAME_CLEANUP_REGEX, "")
    val withoutSeason = if (season > 0)
        withoutStatic.removeSuffix(" $season")
    else
        withoutStatic
    return withoutSeason.trim()
}

/**
 * Evaluates whether a video entry represents a feature film or movie release.
 *
 * Checks both explicit title regex matching and platform metadata types ([AdnType.MOV]).
 *
 * @param movieMatch The optional regex [MatchResult] obtained by searching for movie indicators in title.
 * @param videoType The [AdnType] declared directly on the [AdnVideo].
 * @param showType The [AdnType] declared on the parent [AdnShow].
 * @return `true` if the media should be classified as a film, `false` otherwise.
 * @see [AdnType]
 * @see [EpisodeType.FILM]
 */
private fun isMovie(
    movieMatch: MatchResult?,
    videoType: AdnType,
    showType: AdnType
): Boolean =
    movieMatch != null || videoType == AdnType.MOV || showType == AdnType.MOV

/**
 * Evaluates whether a video entry represents a special episode, OVA, or recap release.
 *
 * Checks explicit regex match results, platform metadata types ([AdnType.OAV]), or non-integer
 * fractional episode numbering strings (e.g. "12.5").
 *
 * @param specialMatch The optional regex [MatchResult] for special episode keywords.
 * @param videoType The [AdnType] declared directly on the [AdnVideo].
 * @param showType The [AdnType] declared on the parent [AdnShow].
 * @param rawEpisodeString The raw episode order string from [AdnVideo.shortNumber].
 * @return `true` if the media should be classified as a special episode or OVA, `false` otherwise.
 * @see [AdnType]
 * @see [EpisodeType.SPECIAL]
 */
private fun isSpecial(
    specialMatch: MatchResult?,
    videoType: AdnType,
    showType: AdnType,
    rawEpisodeString: String?
): Boolean =
    specialMatch != null
        || videoType == AdnType.OAV
        || showType == AdnType.OAV
        || rawEpisodeString?.contains(".") == true

/**
 * Checks whether an ADN title announces an uncensored release.
 *
 * Recognizes the `(NC)` suffix and the French `Non censuré` label alike.
 *
 * @param title title of the video, as published by ADN.
 * @return `true` when the title announces an uncensored release, `false` otherwise.
 * @see [AdnVideo.isUncensored]
 */
private fun hasUncensoredMarker(title: String): Boolean =
    title.contains("(NC)", ignoreCase = true) || title.contains("Non censuré", ignoreCase = true)

/**
 * Analyzes the raw episode identifier string and platform types to determine the numerical sequence
 * number and categorize the release into an [EpisodeType].
 *
 * Detection rules prioritize:
 * 1. Films ([EpisodeType.FILM]): via regex match or [AdnType.MOV] on video or parent show.
 * 2. Specials ([EpisodeType.SPECIAL]): via regex match, [AdnType.OAV], or decimal numbering.
 * 3. Standard episodes ([EpisodeType.EPISODE]): fallback when neither film nor special rules apply.
 *
 * @param rawEpisodeString The raw sequence string (e.g. "12", "Film 2", "OAV 1", "12.5").
 * @param videoType The [AdnType] declared on the individual [AdnVideo].
 * @param showType The [AdnType] declared on the parent [AdnShow].
 * @return A [Pair] containing the resolved episode sequence number (-1 if unnumbered) and [EpisodeType].
 * @see [EpisodeType]
 * @see [AdnType]
 * @see [parseInitialNumber]
 */
internal fun getNumberAndEpisodeType(
    rawEpisodeString: String?,
    videoType: AdnType,
    showType: AdnType
): Pair<Int, EpisodeType> {
    val initialNumber = parseInitialNumber(rawEpisodeString)
    val movieMatch = rawEpisodeString?.let(MOVIE_REGEX::find)

    if (isMovie(movieMatch, videoType, showType)) {
        val filmNumber = movieMatch?.groupValues
            ?.getOrNull(1)
            ?.toIntOrNull()
        return (filmNumber ?: initialNumber) to EpisodeType.FILM
    }

    val specialMatch = rawEpisodeString?.let(SPECIAL_EPISODE_REGEX::find)

    if (isSpecial(specialMatch, videoType, showType, rawEpisodeString)) {
        val specialNumber = specialMatch?.groupValues
            ?.getOrNull(1)
            ?.toIntOrNull()
        return (specialNumber ?: initialNumber) to EpisodeType.SPECIAL
    }

    return initialNumber to EpisodeType.EPISODE
}

/**
 * Extracts the primary numerical sequence number from a raw episode string, ignoring bracketed qualifiers.
 *
 * For example, strings such as `"12 (vostf)"` or `"5"` will yield `12` and `5` respectively.
 * If the string cannot be parsed into an integer, `-1` is returned to indicate an unnumbered entry.
 *
 * @param rawString The raw string representation of the episode number from [AdnVideo.shortNumber].
 * @return The parsed positive integer sequence number, or `-1` if absent, blank, or non-numeric.
 * @see [getNumberAndEpisodeType]
 */
internal fun parseInitialNumber(rawString: String?): Int =
    rawString?.replace(NUMBER_CLEANUP_REGEX, "")
        ?.trim()
        ?.toIntOrNull() ?: -1

/**
 * Streaming platform connector for Animation Digital Network (ADN).
 *
 * This implementation connects to the ADN public calendar REST API, retrieves daily video releases,
 * filters out non-animation and promotional content, normalizes metadata into domain representations,
 * and handles multi-language audio track fan-out (VOSTFR as `ja-JP` and VF as `fr-FR`).
 *
 * @param client The [SmartHttpClient] instance used to execute cached HTTP requests against the ADN API.
 * @param ttl The cache time-to-live [Duration] for release calendar responses (defaults to 1 minute).
 * @param countries The target countries enabled for this platform connector.
 * @see [StreamingPlatform]
 * @see [PlatformEpisode]
 * @see [PlatformAnime]
 * @see [Platform.ANIMATION_DIGITAL_NETWORK]
 */
@Single(binds = [StreamingPlatform::class])
class AnimationDigitalNetworkPlatform(
    private val client: SmartHttpClient,
    private val ttl: Duration = 5.minutes,
    override val countries: Set<Country> = setOf(Country.FR)
) : StreamingPlatform {
    override val platform: Platform = Platform.ANIMATION_DIGITAL_NETWORK

    private val logger = LoggerFactory.getLogger()
    private var cachedEpisodes: List<PlatformEpisode> = emptyList()
    private val cachedEpisodesByCountry = mutableMapOf<Country, List<PlatformEpisode>>()

    /**
     * Retrieves the latest episodes released today on the ADN platform across configured countries.
     *
     * Constructs the current date in UTC ISO-8601 format, queries the ADN video calendar endpoint
     * for each country declared in [countries], and maps valid releases into [PlatformEpisode] instances.
     *
     * In-memory cache is returned if [SmartHttpClient] reports that the remote payload has not changed.
     * A payload change that leaves the harvested episodes untouched, like a reshuffle of the
     * calendar entries, is not reported as a change.
     *
     * @return A [SmartResponse] carrying the normalized [PlatformEpisode] objects representing
     * today's releases and the change flag of the harvested episodes.
     * @throws io.ktor.client.plugins.ResponseException If the ADN API responds with an unhandled HTTP error.
     * @see [SmartResponse]
     * @see [PlatformEpisode]
     * @see [AdnVideo.toPlatformEpisode]
     */
    override suspend fun fetchLatestEpisodes(): SmartResponse<List<PlatformEpisode>> {
        if (countries.isEmpty())
            return SmartResponse(emptyList(), hasChanged = false)

        val now = TimeUtils.now().date.format(LocalDate.Formats.ISO)

        var hasChanged = false

        val episodesByCountry = countries.flatMap { country ->
            val (episodes, changed) = fetchEpisodesForCountry(now, country)
            if (changed)
                hasChanged = true
            episodes
        }

        if (hasChanged) {
            cachedEpisodes = episodesByCountry
                .groupBy(PlatformEpisode::id)
                .values
                .map { group ->
                    val first = group.first()
                    val allAudioLocales = group.flatMap(PlatformEpisode::audioLocales).distinct()
                    val allLocalizations = group.flatMap(PlatformEpisode::localizations).distinct()
                    first.copy(
                        audioLocales = allAudioLocales,
                        localizations = allLocalizations
                    )
                }
        }

        return SmartResponse(cachedEpisodes, hasChanged)
    }

    /**
     * Converts a list of [AdnVideo] entries into domain [PlatformEpisode] objects for a given [country].
     *
     * Applies filtering against promotional and invalid content, resolves parent anime instances
     * (preferring enriched payloads from [detailedShows] when available), and maps localized audio
     * tracks and descriptions.
     *
     * @param videos The raw ADN video list from the calendar response.
     * @param country Target country distribution.
     * @param detailedShows Optional show payloads fetched from `/show/{id}`, keyed by ADN show ID.
     * @return A mapped list of [PlatformEpisode] objects.
     * @see [AdnVideo]
     * @see [PlatformEpisode]
     * @see [Country]
     */
    internal fun convertVideos(
        videos: List<AdnVideo>,
        country: Country,
        detailedShows: Map<Int, AdnShow> = emptyMap()
    ): List<PlatformEpisode> {
        val animes = mutableMapOf<Int, PlatformAnime>()
        val invalidShowIds = mutableSetOf<Int>()

        return videos.mapNotNull { video ->
            try {
                if (video.isTeaser)
                    throw TeaserEpisodeException(
                        episodeId = video.id.toString(),
                        episodeName = video.title ?: video.name,
                        reason = "promotional video"
                    )
                if (!video.isValid)
                    return@mapNotNull null
                val anime = resolveAnime(
                    video.show,
                    detailedShows,
                    animes,
                    invalidShowIds,
                    video.parsedSeason,
                    country
                )
                    ?: return@mapNotNull null

                video.toPlatformEpisode(anime, country)
            } catch (e: TeaserEpisodeException) {
                logger.fine(e.message)
                null
            } catch (e: MissingAudioLocaleException) {
                logger.warning(e.message)
                null
            } catch (e: Exception) {
                logger.warning("Skipping ADN video ${video.id}: ${e.message}")
                null
            }
        }
    }

    /**
     * Fetches and maps ADN calendar releases for a specific country.
     *
     * Injects localization headers ([HttpHeaders.AcceptLanguage], `X-Source`, and `X-Target-Distribution`)
     * matching the country distribution, queries the video calendar, enriches each distinct animation
     * show via `/show/{id}` to obtain direct media artwork URLs, and maps all valid releases.
     *
     * @param now Current date in ISO-8601 format.
     * @param country Target country distribution.
     * @return Cached or freshly mapped list of [PlatformEpisode] instances for this country and changed flag.
     * @see [Country]
     * @see [PlatformEpisode]
     */
    private suspend fun fetchEpisodesForCountry(
        now: String,
        country: Country
    ): Pair<List<PlatformEpisode>, Boolean> {
        val distribution = country.code.lowercase()
        val language = country.defaultLocale.code
            .substringBefore('-')
            .lowercase()
        val headers = mapOf(
            HttpHeaders.AcceptLanguage to language,
            "X-Source" to "Web",
            "X-Target-Distribution" to distribution,
        )
        val cacheKey = "animation_digital_network:calendar:$now:$distribution"

        val response = client.get<AdnCalendarResponse>(
            "$ADN_API_BASE_URL/video/calendar?date=$now",
            cacheKey,
            ttl,
            headers = headers,
        )

        val cached = cachedEpisodesByCountry[country]
        if (!response.hasChanged && cached != null)
            return cached to false

        val detailedShows = fetchDetailedShows(response.data.videos, distribution, headers)
        val episodes = convertVideos(response.data.videos, country, detailedShows)

        // The calendar may reshuffle its entries without changing the episodes they carry: the
        // change flag must reflect the harvested episodes, not the raw payload order.
        if (cached != null && episodes.hasSameContentAs(cached))
            return cached to false

        cachedEpisodesByCountry[country] = episodes
        return episodes to true
    }

    /**
     * Fetches detailed show metadata once per distinct valid animation show in [videos].
     *
     * The calendar payload still returns legacy `image.animationdigitalnetwork.com` paths and omits
     * carousel/logo fields; `/show/{id}` exposes the direct `media.animationdigitalnetwork.com` URLs.
     *
     * @param videos Raw calendar videos for the current harvest.
     * @param distribution Lowercase country distribution code used for cache keying.
     * @param headers Localization headers forwarded to ADN.
     * @return Map of ADN show ID to its enriched [AdnShow] payload.
     * @see [fetchShowDetail]
     */
    private suspend fun fetchDetailedShows(
        videos: List<AdnVideo>,
        distribution: String,
        headers: Map<String, String>
    ): Map<Int, AdnShow> {
        val showIds = videos.asSequence()
            .filter { it.isValid && it.show.isAnimation }
            .map { it.show.id }
            .distinct()
            .toList()

        if (showIds.isEmpty())
            return emptyMap()

        return buildMap(showIds.size) {
            for (showId in showIds) {
                fetchShowDetail(showId, distribution, headers)?.let { put(showId, it) }
            }
        }
    }

    /**
     * Queries `/show/{showId}` for full show metadata and direct artwork URLs.
     *
     * Returns `null` on failure or empty payload so the caller falls back to the calendar show.
     *
     * @param showId Identifier of the ADN show to fetch.
     * @param distribution Lowercase country distribution code used for cache keying.
     * @param headers Localization headers forwarded to ADN.
     * @return The enriched [AdnShow], or `null` when unavailable.
     * @see [AdnShowResponse]
     */
    private suspend fun fetchShowDetail(
        showId: Int,
        distribution: String,
        headers: Map<String, String>
    ): AdnShow? =
        try {
            client.get<AdnShowResponse>(
                url = "$ADN_API_BASE_URL/show/$showId?$SHOW_DETAIL_QUERY",
                cacheKey = "animation_digital_network:show:$showId:$distribution",
                ttl = ttl,
                headers = headers
            ).data.show
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.warning("Falling back to calendar show metadata for ADN show $showId: ${e.message}")
            null
        }

    /**
     * Resolves and caches the [PlatformAnime] instance corresponding to an [AdnShow], skipping non-animation.
     *
     * Maintains a local cache ([animes]) across the current calendar batch to prevent duplicate show
     * conversions, and tracks invalid non-animation IDs ([invalidShowIds]) to short-circuit lookups.
     *
     * @param show The raw [AdnShow] metadata from the calendar response.
     * @param detailedShows Enriched show payloads fetched from `/show/{id}`, keyed by ADN show ID.
     * @param animes Mutable cache mapping ADN show IDs to already resolved [PlatformAnime] instances.
     * @param invalidShowIds Set of show IDs identified as non-animation or invalid during the current batch.
     * @param season The broadcast season index associated with the current video release.
     * @param country Target country distribution, used as the key of the anime localization.
     * @return The resolved [PlatformAnime] instance, or `null` if the show is not an animation title.
     * @see [PlatformAnime]
     * @see [AdnShow.toPlatformAnime]
     */
    private fun resolveAnime(
        show: AdnShow,
        detailedShows: Map<Int, AdnShow>,
        animes: MutableMap<Int, PlatformAnime>,
        invalidShowIds: MutableSet<Int>,
        season: Int,
        country: Country
    ): PlatformAnime? {
        if (show.id in invalidShowIds)
            return null

        return animes[show.id] ?: run {
            if (!show.isAnimation) {
                invalidShowIds.add(show.id)
                return null
            }

            (detailedShows[show.id] ?: show)
                .toPlatformAnime(season, country)
                .also { animes[show.id] = it }
        }
    }
}

@Serializable
internal data class AdnCalendarResponse(
    val videos: List<AdnVideo>
)

@Serializable
internal data class AdnShowResponse(
    val show: AdnShow? = null
)

internal enum class AdnType {
    EPS,
    MOV,
    OAV,
    PV,
    BONUS
}

@Serializable
internal data class AdnVideo(
    val id: Int,
    val name: String,
    val title: String?,
    val shortNumber: String,
    val season: String?,
    val type: AdnType,
    private val image2x: String,
    val summary: String?,
    @Serializable(with = ZonedDateTimeSerializer::class)
    val releaseDate: ZonedDateTime,
    val duration: Long,
    val url: String,
    val languages: List<String>,
    val show: AdnShow
) {
    val image: String by lazy(LazyThreadSafetyMode.NONE) {
        if (image2x.isDirectMediaUrl())
            image2x.withMediaOptions(WIDTH_1920_HEIGHT_1080_QUALITY_100)
        else
            image2x.replace(DIMENSION_REGEX, "1920x1080")
                .replace(VIDEO_EPS_REGEX, "/eps.$WIDTH_1920_HEIGHT_1080_QUALITY_100")
                .replace(LANDSCAPE_WITH_LOGO_REGEX, "/landscape-with-logo.$WIDTH_1920_HEIGHT_1080_QUALITY_100")
                .replace(THUMBNAIL_REGEX, "/thumbnail.fr.$WIDTH_1920_HEIGHT_1080_QUALITY_100")
    }

    val isTeaser: Boolean
        get() =
            type == AdnType.PV || TRAILER_INDICATORS.any { shortNumber.startsWith(it) }

    val isValid: Boolean
        get() =
            type !in SPECIAL_SHOW_TYPES && !isTeaser

    val isUncensored: Boolean
        get() =
            title?.let(::hasUncensoredMarker) ?: false

    val parsedSeason: Int
        get() =
            season?.toIntOrNull() ?: 1

    /**
     * Converts an ADN video and its parent show into a platform episode representation.
     *
     * Resolves audio locales dynamically for [country]. Produces a [PlatformEpisode] with its
     * localized metadata for the given [country].
     *
     * @param anime The parent [PlatformAnime] instance previously resolved for this episode.
     * @param country Target country distribution.
     * @return The normalized [PlatformEpisode].
     * @throws MissingAudioLocaleException If no audio locales can be resolved for [country].
     * @see [PlatformEpisode]
     * @see [PlatformAnime]
     * @see [getNumberAndEpisodeType]
     */
    fun toPlatformEpisode(
        anime: PlatformAnime,
        country: Country
    ): PlatformEpisode {
        val (number, episodeType) = getNumberAndEpisodeType(shortNumber, type, show.type)
        val audioLocales = languages.mapNotNull { getAudioLocale(country, it) }
            .distinct()

        if (audioLocales.isEmpty())
            throw MissingAudioLocaleException(
                episodeId = id.toString(),
                episodeName = title,
                languages = languages,
                country = country
            )

        return PlatformEpisode(
            anime = anime,
            id = id.toString(),
            image = image,
            releaseDateTime = releaseDate,
            season = parsedSeason,
            number = number,
            episodeType = episodeType,
            duration = duration,
            url = url,
            audioLocales = audioLocales,
            uncensored = isUncensored,
            localizations = listOf(
                PlatformEpisodeLocalization(
                    country = country,
                    // The video name is empty until the episode is published; the title always is
                    title = name.sanitizeText()
                        ?: title.sanitizeText(),
                    description = summary.sanitizeText()
                )
            )
        )
    }
}

@Serializable
internal data class AdnShow(
    val id: Int,
    val title: String,
    val shortTitle: String?,
    val originalTitle: String?,
    val summary: String?,
    private val image2x: String? = null,
    private val imageHorizontal2x: String? = null,
    val type: AdnType,
    val genres: List<String>,
    val age: String? = null,
    val url: String? = null,
    private val image: String? = null,
    private val imageHorizontal: String? = null,
    private val carouselLandscape: String? = null,
    private val logo: String? = null
) {
    private val portraitSource: String
        get() = image2x?.takeIf(String::isNotBlank) ?: image.orEmpty()

    private val landscapeSource: String
        get() = imageHorizontal2x?.takeIf(String::isNotBlank) ?: imageHorizontal.orEmpty()

    val thumbnail: String by lazy(LazyThreadSafetyMode.NONE) {
        val source = portraitSource
        if (source.isDirectMediaUrl())
            source.withMediaOptions(WIDTH_1080_HEIGHT_1543_QUALITY_100)
        else
            source.replace(DIMENSION_REGEX, "1080x1543")
                .replace(SHOW_PORTRAIT_LOGO_REGEX, "/portrait-with-logo.$WIDTH_1080_HEIGHT_1543_QUALITY_100")
    }

    val banner: String by lazy(LazyThreadSafetyMode.NONE) {
        val source = landscapeSource
        if (source.isDirectMediaUrl())
            source.withMediaOptions(WIDTH_1920_HEIGHT_1080_QUALITY_100)
        else
            source.replace(DIMENSION_REGEX, "1920x1080")
                .replace(LANDSCAPE_WITH_LOGO_REGEX, "/landscape-with-logo.$WIDTH_1920_HEIGHT_1080_QUALITY_100")
    }

    val carousel: String by lazy(LazyThreadSafetyMode.NONE) {
        resolveAdnShowImage(carouselLandscape, WIDTH_1920_HEIGHT_1080_QUALITY_100) {
            val source = landscapeSource
            if (source.isDirectMediaUrl())
                source.replace("/landscape-with-logo", "/landscape")
                    .withMediaOptions(WIDTH_1920_HEIGHT_1080_QUALITY_100)
            else
                source.replace("license_", "carousel169_")
                    .replace(DIMENSION_REGEX, "1920x1080")
                    .replace(LANDSCAPE_WITH_LOGO_REGEX, "/landscape.$WIDTH_1920_HEIGHT_1080_QUALITY_100")
        }
    }

    val titleLogo: String by lazy(LazyThreadSafetyMode.NONE) {
        resolveAdnShowImage(logo, WIDTH_1920_QUALITY_100) {
            val source = landscapeSource
            if (source.isDirectMediaUrl())
                source.replace("/landscape-with-logo", "/logo")
                    .withMediaOptions(WIDTH_1920_QUALITY_100)
            else
                source.replace("license_", "title_")
                    .replace(DIMENSION_REGEX, "1920x1080")
                    .replace(LANDSCAPE_WITH_LOGO_REGEX, "/logo.$WIDTH_1920_QUALITY_100")
        }
    }

    val isAnimation: Boolean
        get() =
            genres.any { it.contains("Animation") }

    /**
     * Maps an ADN show into the platform anime domain entity.
     *
     * Sanitizes the harvested texts with [sanitizeText], cleans redundant season suffixes and part
     * labels from the title using [cleanAnimeName], resolves high-resolution artwork, and keys the
     * localized texts by the target [country].
     *
     * @param season The broadcast season index used to clean trailing season numbers from the title.
     * @param country Target country distribution, used as the key of the produced localization.
     * @return The normalized [PlatformAnime] domain entity.
     * @see [PlatformAnime]
     * @see [cleanAnimeName]
     */
    fun toPlatformAnime(season: Int, country: Country): PlatformAnime {
        val rawTitle = shortTitle.sanitizeText() ?: title.sanitizeText().orEmpty()
        val cleanedTitle = cleanAnimeName(rawTitle, season)
        val images = buildList {
            thumbnail.takeIf(String::isNotBlank)
                ?.let { add(PlatformImage(type = ImageType.THUMBNAIL, url = it)) }
            banner.takeIf(String::isNotBlank)
                ?.let { add(PlatformImage(type = ImageType.BANNER, url = it)) }
            carousel.takeIf(String::isNotBlank)
                ?.let { add(PlatformImage(type = ImageType.CAROUSEL, url = it)) }
            titleLogo.takeIf(String::isNotBlank)
                ?.let { add(PlatformImage(type = ImageType.TITLE, url = it)) }
        }

        return PlatformAnime(
            id = id.toString(),
            platform = Platform.ANIMATION_DIGITAL_NETWORK,
            images = images,
            localizations = listOf(
                PlatformAnimeLocalization(
                    country = country,
                    locale = country.defaultLocale,
                    title = cleanedTitle,
                    description = summary.sanitizeText()
                )
            ),
            url = sanitizeUrl(url),
            ageRating = parseAgeRating(age),
            genres = parseGenres(genres)
        )
    }
}
