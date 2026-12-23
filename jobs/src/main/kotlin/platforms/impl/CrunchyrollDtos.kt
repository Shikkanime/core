package fr.shikkanime.jobs.platforms.impl

import fr.shikkanime.jobs.platforms.exceptions.MissingAudioLocaleException
import fr.shikkanime.jobs.platforms.exceptions.TeaserEpisodeException
import fr.shikkanime.jobs.platforms.models.PlatformAnime
import fr.shikkanime.jobs.platforms.models.PlatformAnimeLocalization
import fr.shikkanime.jobs.platforms.models.PlatformEpisode
import fr.shikkanime.jobs.platforms.models.PlatformEpisodeLocalization
import fr.shikkanime.jobs.platforms.models.PlatformImage
import fr.shikkanime.jobs.platforms.parseAgeRating
import fr.shikkanime.jobs.platforms.parseGenres
import fr.shikkanime.jobs.platforms.sanitizeText
import fr.shikkanime.jobs.platforms.sanitizeUrl
import fr.shikkanime.models.AgeRating
import fr.shikkanime.models.Country
import fr.shikkanime.models.EpisodeType
import fr.shikkanime.models.Genre
import fr.shikkanime.models.ImageType
import fr.shikkanime.models.Locale
import fr.shikkanime.models.Platform
import fr.shikkanime.models.isNotNullOrBlank
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.ZonedDateTime

internal const val CRUNCHYROLL_BASE_URL = "https://www.crunchyroll.com"
private val SEASON_REGEX = Regex(""" Saison (\d+)""")
private val SEASON_SLUG_REGEX = Regex("""(?:^|-)season-(\d+)(?:-|$)""", RegexOption.IGNORE_CASE)
private val SEASON_TITLE_REGEX =
    Regex("""\b(?:saison|season|staffel|sezon|temporada)\s+(\d+)\b""", RegexOption.IGNORE_CASE)
private val TEASER_REGEX = Regex("""\b(?:teaser|pv|trailer)\b""", RegexOption.IGNORE_CASE)
private val SPECIAL_EPISODE_REGEX = Regex("""^SP(\d+)$""")
private val IDENTIFIER_REGEX = Regex("""^[^|]+\|([^|]+)\|[^|]+$""")
private const val MOVIE_MIN_DURATION_MS = 3_600_000L
private const val SENTINEL_RELEASE_YEAR = 9000

/**
 * Returns the first candidate that is neither `null` nor blank.
 *
 * @param candidates the raw values to pick from, in priority order.
 * @return the first non-blank candidate, or `null` when every candidate is blank.
 */
private fun firstNonBlank(vararg candidates: String?): String? =
    candidates.firstOrNull(String?::isNotNullOrBlank)

/**
 * Cleans a Crunchyroll series title and extracts the forced season it carries.
 *
 * Series titles may embed a season suffix such as `"Series Saison 2"`; the suffix is removed
 * from the returned title and reported as the forced season of the episode.
 *
 * @param title The raw series title of the episode metadata.
 * @return A pair of the cleaned title and the forced season, `null` when no suffix is present.
 */
private fun cleanAnimeTitle(title: String?): Pair<String, Int?> {
    val raw = title.orEmpty()
    val season = SEASON_REGEX.find(raw)
        ?.groupValues
        ?.get(1)
        ?.toIntOrNull()
    return raw.replace(SEASON_REGEX, "")
        .trim() to season
}

@Serializable
internal data class CrunchyrollTokenResponse(
    @SerialName("access_token")
    val accessToken: String,
    @SerialName("expires_in")
    val expiresIn: Long = 1800L
)

@Serializable
internal data class CrunchyrollBrowseResponse(
    val data: List<CrunchyrollBrowseObject> = emptyList()
)

@Serializable
internal data class CrunchyrollBrowseObject(
    val id: String = "",
    val title: String? = null,
    val description: String? = null,
    @SerialName("slug_title")
    val slugTitle: String? = null,
    val images: CrunchyrollImages? = null,
    @SerialName("series_metadata")
    val seriesMetadata: CrunchyrollSeries? = null,
    @SerialName("episode_metadata")
    val episodeMetadata: CrunchyrollEpisode? = null
) {
    val fullHDCarousel: String
        get() =
            "https://imgsrv.crunchyroll.com/cdn-cgi/image/format=png,quality=100," +
                "width=1920/keyart/$id-backdrop_wide"

    val fullHDTitle: String
        get() =
            "https://imgsrv.crunchyroll.com/cdn-cgi/image/format=png,quality=100," +
                "width=1920/keyart/$id-title_logo-en-us"

    /**
     * Maps a Crunchyroll series browse object into the platform anime domain entity.
     *
     * Sanitizes the harvested texts with [sanitizeText], cleans redundant season suffixes from
     * the title with [cleanAnimeTitle], resolves the poster artwork and keys the localized
     * texts by the target [country].
     *
     * @param seriesId The series identifier published as the platform identifier.
     * @param rawTitle The raw series title carried by the episode metadata.
     * @param country Target country distribution, used as the key of the produced localization.
     * @return The normalized [PlatformAnime] domain entity, or `null` when the series carries
     * no usable title.
     */
    fun toPlatformAnime(
        seriesId: String,
        rawTitle: String?,
        country: Country
    ): PlatformAnime? {
        val rawAnimeTitle = firstNonBlank(rawTitle, seriesMetadata?.title, title)
        val animeTitle = cleanAnimeTitle(rawAnimeTitle)
            .first
            .sanitizeText()
            ?: return null
        val artwork = images ?: seriesMetadata?.images
        val seriesSlug = slugTitle?.takeIf(String::isNotBlank)
        val countryCode = country.code.lowercase()
        val seriesUrl = if (seriesSlug != null)
            "$CRUNCHYROLL_BASE_URL/$countryCode/series/$seriesId/$seriesSlug"
        else
            "$CRUNCHYROLL_BASE_URL/$countryCode/series/$seriesId"
        val normalizedDescription = normalizeDescription(
            firstNonBlank(description, seriesMetadata?.description)
        )
            .sanitizeText()

        return PlatformAnime(
            id = seriesId,
            platform = Platform.CRUNCHYROLL,
            images = listOfNotNull(
                artwork?.fullHDImage?.let { PlatformImage(ImageType.THUMBNAIL, it) },
                artwork?.fullHDBanner?.let { PlatformImage(ImageType.BANNER, it) },
                fullHDCarousel.takeIf { id.isNotBlank() }
                    ?.let { PlatformImage(ImageType.CAROUSEL, it) },
                fullHDTitle.takeIf { id.isNotBlank() }
                    ?.let { PlatformImage(ImageType.TITLE, it) }
            ),
            localizations = listOf(
                PlatformAnimeLocalization(
                    country = country,
                    locale = country.defaultLocale,
                    title = animeTitle,
                    description = normalizedDescription
                )
            ),
            url = sanitizeUrl(seriesUrl),
            ageRating = seriesMetadata?.resolveAgeRating(),
            genres = seriesMetadata?.resolveGenres()
                .orEmpty()
        )
    }

    /**
     * Maps a Crunchyroll episode browse object into a platform episode representation.
     *
     * Applies the release filters of the platform: teasers and epoch-dated entries are rejected
     * with a [TeaserEpisodeException], releases are kept only when they are dubbed or subtitled
     * in the language of the target [country]. The audio locale of the release must resolve to a
     * known [Locale].
     *
     * @param metadata The episode metadata of the browse object.
     * @param anime The parent [PlatformAnime] instance resolved for this episode.
     * @param series The series browse object the episode belongs to.
     * @param country Target country distribution.
     * @return The normalized [PlatformEpisode], or `null` when the release is filtered out.
     * @throws TeaserEpisodeException If the release is a teaser or a promotional video.
     * @throws MissingAudioLocaleException If the audio locale of the release cannot be mapped.
     */
    fun toPlatformEpisode(
        metadata: CrunchyrollEpisode,
        anime: PlatformAnime,
        series: CrunchyrollBrowseObject,
        country: Country
    ): PlatformEpisode? {
        val releaseDateTime = metadata.releaseDateTime ?: return null
        val epochMillis = releaseDateTime.toInstant()
            .toEpochMilli()

        val isTeaser = listOfNotNull(slugTitle, metadata.slugTitle)
            .any { it.contains(TEASER_REGEX) } ||
            epochMillis == 0L

        if (isTeaser)
            throw TeaserEpisodeException(
                episodeId = id,
                episodeName = title ?: metadata.title,
                reason = "teaser or promotional video"
            )

        // The dub/subtitle match runs on the language prefix of the country default locale;
        // countries whose default locale has no Crunchyroll counterpart simply match nothing.
        val countryLanguage = country.defaultLocale.code.substringBefore('-')
        val matchesCountryLanguage = { locale: String? ->
            locale?.substringBefore('-')
                ?.equals(countryLanguage, ignoreCase = true) == true
        }
        val isDubbed = matchesCountryLanguage(metadata.audioLocale)
        val hasSubtitle = metadata.subtitleLocales
            .orEmpty()
            .any(matchesCountryLanguage)

        if (!isDubbed && !hasSubtitle)
            return null

        val audioLocale = Locale.fromCode(metadata.audioLocale.orEmpty())
            ?: throw MissingAudioLocaleException(
                episodeId = id,
                episodeName = title ?: metadata.title,
                languages = listOfNotNull(metadata.audioLocale),
                country = country
            )

        val (number, episodeType) = metadata.getNumberAndEpisodeType()

        val (_, forcedSeason) = cleanAnimeTitle(
            firstNonBlank(metadata.seriesTitle, series.seriesMetadata?.title, series.title)
        )

        val countryCode = country.code.lowercase()
        return PlatformEpisode(
            anime = anime,
            id = id,
            image = images?.fullHDThumbnail.orEmpty(),
            releaseDateTime = releaseDateTime,
            season = metadata.resolveSeason(forcedSeason),
            number = number,
            episodeType = episodeType,
            duration = (metadata.durationMs ?: 0L) / 1000L,
            url = "$CRUNCHYROLL_BASE_URL/$countryCode/watch/$id/${slugTitle.orEmpty()}",
            audioLocales = listOf(audioLocale),
            uncensored = metadata.matureBlocked == true,
            localizations = listOf(
                PlatformEpisodeLocalization(
                    country = country,
                    title = title.sanitizeText(),
                    description = description.sanitizeText()
                )
            ),
            isOriginal = metadata.isOriginalRelease(id)
        )
    }

    /**
     * Extracts the editorial description of a Crunchyroll text.
     *
     * Crunchyroll descriptions may embed several paragraphs separated by double line breaks;
     * the normalized form keeps only the editorial part of the text.
     *
     * @param description The raw description harvested from the platform.
     * @return The normalized description, or `null` when absent.
     */
    private fun normalizeDescription(description: String?): String? =
        description?.split(Regex("""\r?\n\r?\n"""))
            ?.let { lines ->
                when {
                    lines.size == 2 -> lines[1]
                    lines.size > 2 -> lines.subList(1, lines.size - 1)
                        .joinToString(" ")
                    else -> lines.firstOrNull()
                }
            }
}

@Serializable
internal data class CrunchyrollImages(
    val thumbnail: List<List<CrunchyrollMediaImage>>? = null,
    @SerialName("poster_tall")
    val posterTall: List<List<CrunchyrollMediaImage>>? = null,
    @SerialName("poster_wide")
    val posterWide: List<List<CrunchyrollMediaImage>>? = null
) {
    val fullHDThumbnail: String?
        get() =
            widestSource(thumbnail)
    val fullHDImage: String?
        get() =
            widestSource(posterTall)
    val fullHDBanner: String?
        get() =
            widestSource(posterWide)

    /**
     * Picks the widest source of the first image group of a Crunchyroll image block.
     *
     * @param images The image groups of the block, `null` when the platform sent none.
     * @return The source URL of the widest image, or `null` when the block is empty.
     */
    private fun widestSource(images: List<List<CrunchyrollMediaImage>>?): String? =
        images.orEmpty()
            .firstOrNull()
            ?.maxByOrNull(CrunchyrollMediaImage::width)
            ?.source
}

@Serializable
internal data class CrunchyrollMediaImage(
    val source: String,
    val width: Int = 0
)

@Serializable
internal data class CrunchyrollMaturityRating(
    val rating: String? = null,
    val level: String? = null
)

@Serializable
internal data class CrunchyrollSeries(
    val title: String? = null,
    val description: String? = null,
    val images: CrunchyrollImages? = null,
    @SerialName("extended_maturity_rating")
    val extendedMaturityRating: CrunchyrollMaturityRating? = null,
    @SerialName("maturity_ratings")
    val maturityRatings: List<String> = emptyList(),
    @SerialName("tenant_categories")
    val tenantCategories: List<String> = emptyList(),
    val keywords: List<String> = emptyList()
) {
    /**
     * Resolves the canonical [AgeRating] from the structured CR rating first, falling back to
     * legacy US TV ratings (`maturity_ratings`).
     *
     * @return the normalized [AgeRating], or `null` when absent.
     */
    fun resolveAgeRating(): AgeRating? =
        parseAgeRating(extendedMaturityRating?.rating)
            ?: parseAgeRating(extendedMaturityRating?.level)
            ?: maturityRatings.firstNotNullOfOrNull(::parseAgeRating)

    /**
     * Resolves canonical genres from Crunchyroll's categories and descriptive keywords.
     *
     * Seasonal tags such as `summer-2025` are ignored by [parseGenres].
     *
     * @return deduplicated canonical [Genre] set.
     */
    fun resolveGenres(): Set<Genre> =
        parseGenres(tenantCategories + keywords)
}

@Serializable
internal data class CrunchyrollVersion(
    val guid: String? = null,
    val original: Boolean? = null
)

@Serializable
internal data class CrunchyrollEpisode(
    @SerialName("series_id")
    val seriesId: String? = null,
    @SerialName("series_title")
    val seriesTitle: String? = null,
    @SerialName("series_slug_title")
    val seriesSlugTitle: String? = null,
    @SerialName("audio_locale")
    val audioLocale: String? = null,
    @SerialName("subtitle_locales")
    val subtitleLocales: List<String>? = null,
    @SerialName("premium_available_date")
    val premiumAvailableDate: String? = null,
    @SerialName("availability_starts")
    val availabilityStarts: String? = null,
    @SerialName("season_number")
    val seasonNumber: Int? = null,
    @SerialName("season_title")
    val seasonTitle: String? = null,
    @SerialName("season_slug_title")
    val seasonSlugTitle: String? = null,
    @SerialName("episode")
    val numberString: String? = null,
    @SerialName("episode_number")
    val number: Int? = null,
    val title: String? = null,
    @SerialName("slug_title")
    val slugTitle: String? = null,
    val images: CrunchyrollImages? = null,
    @SerialName("duration_ms")
    val durationMs: Long? = null,
    @SerialName("mature_blocked")
    val matureBlocked: Boolean? = null,
    @SerialName("identifier")
    val identifier: String? = null,
    val roles: List<String>? = null,
    val versions: List<CrunchyrollVersion>? = null
) {
    val releaseDateTime: ZonedDateTime?
        get() =
            listOfNotNull(premiumAvailableDate, availabilityStarts)
                .firstNotNullOfOrNull { raw ->
                    runCatching { ZonedDateTime.parse(raw) }
                        .getOrNull()
                        ?.takeIf { parsed -> parsed.year < SENTINEL_RELEASE_YEAR }
                }

    /**
     * Resolves the editorial season number of the episode.
     *
     * Crunchyroll assigns an auto-incrementing positional `season_number` to each season object
     * under a series, so language-split seasons (such as `season-1-japanese` and
     * `season-1-chinese`) receive distinct `season_number` values (`1` and `2`) despite both
     * belonging to season `1`. Explicit season numbers are therefore prioritized in order: a
     * season suffix extracted from the series title, then the language-independent season slug,
     * then the localized season title, and finally `season_number` (defaulting to `1`).
     *
     * @param forcedSeason season extracted from the series title suffix, or `null` when absent.
     * @return the resolved positive season number.
     */
    fun resolveSeason(forcedSeason: Int?): Int =
        forcedSeason
            ?: extractSeasonNumber(seasonSlugTitle, SEASON_SLUG_REGEX)
            ?: extractSeasonNumber(seasonTitle, SEASON_TITLE_REGEX)
            ?: (seasonNumber ?: 1)

    /**
     * Tells whether this browse entry represents the original audio version rather than a dub.
     *
     * Checks the matching entry in `versions` first, then falls back to `roles` (`"dub"` marks a
     * dubbed release), and defaults to `true` when neither field is populated.
     *
     * @param episodeId Crunchyroll identifier of the episode browse object.
     * @return `true` when the entry is the original audio release.
     */
    fun isOriginalRelease(episodeId: String): Boolean =
        versions?.firstOrNull { it.guid == episodeId }
            ?.original
            ?: roles?.takeIf(List<String>::isNotEmpty)
                ?.none { it.equals("dub", ignoreCase = true) }
            ?: true

    /**
     * Extracts a positive season number from [value] using [regex].
     *
     * @param value raw season slug or localized season title.
     * @param regex pattern whose first capture group carries the season number.
     * @return the parsed positive season number, or `null` when absent or non-positive.
     */
    private fun extractSeasonNumber(value: String?, regex: Regex): Int? =
        value?.let(regex::find)
            ?.groupValues
            ?.get(1)
            ?.toIntOrNull()
            ?.takeIf { it > 0 }

    /**
     * Resolves the number and the editorial type of the episode.
     *
     * Detection rules prioritize films (movie slugs or unnumbered releases longer than one
     * hour), then specials (`SP` numbering, `OAD` identifiers, special season slugs, any
     * unnumbered release, or any non-numeric episode label overriding a recycled numeric
     * `episode_number`), and fall back to standard episodes.
     *
     * @return A pair of the episode number (`-1` when unnumbered) and the [EpisodeType].
     */
    fun getNumberAndEpisodeType(): Pair<Int, EpisodeType> {
        val trimmedNumberString = numberString?.trim()
        var episodeNumber = number ?: trimmedNumberString?.toIntOrNull() ?: -1

        var episodeType = detectEpisodeType(episodeNumber)

        val specialNumber = specialEpisodeNumber(trimmedNumberString)
        if (specialNumber != null) {
            episodeType = EpisodeType.SPECIAL
            episodeNumber = specialNumber
        }

        // A non-numeric episode label (recap, OVA...) is never a standard episode: the numeric
        // episode_number field may be recycled, so the label wins over it.
        if (episodeType == EpisodeType.EPISODE && hasNonNumericEpisodeLabel(trimmedNumberString))
            episodeType = EpisodeType.SPECIAL

        if (isOadRelease())
            episodeType = EpisodeType.SPECIAL

        return episodeNumber to episodeType
    }

    /**
     * Detects the editorial type of the release before the special overrides apply.
     *
     * Detection rules prioritize films (movie slugs or unnumbered releases longer than one
     * hour), then specials (unnumbered releases or special season slugs), and fall back to
     * standard episodes.
     *
     * @param episodeNumber The resolved episode number, `-1` when unnumbered.
     * @return The detected [EpisodeType].
     */
    private fun detectEpisodeType(episodeNumber: Int): EpisodeType =
        when {
            isMovieRelease(episodeNumber) -> EpisodeType.FILM
            episodeNumber == -1 || isSpecialSeason() -> EpisodeType.SPECIAL
            else -> EpisodeType.EPISODE
        }

    /**
     * Checks whether the release is a film: a movie slug on the season or the series, or an
     * unnumbered release running longer than [MOVIE_MIN_DURATION_MS].
     *
     * @param episodeNumber The resolved episode number, `-1` when unnumbered.
     * @return `true` when the release is a film.
     */
    private fun isMovieRelease(episodeNumber: Int): Boolean =
        hasMovieSlug() || isUnnumberedLongRelease(episodeNumber)

    /**
     * Checks whether the season or series slug announces a movie.
     *
     * @return `true` when a slug contains the `movie` keyword.
     */
    private fun hasMovieSlug(): Boolean =
        seasonSlugTitle?.contains("movie", ignoreCase = true) == true ||
            seriesSlugTitle?.contains("movie", ignoreCase = true) == true

    /**
     * Checks whether the release is unnumbered and runs longer than a standard episode.
     *
     * @param episodeNumber The resolved episode number, `-1` when unnumbered.
     * @return `true` when the release is unnumbered and longer than [MOVIE_MIN_DURATION_MS].
     */
    private fun isUnnumberedLongRelease(episodeNumber: Int): Boolean =
        episodeNumber == -1 && (durationMs ?: 0L) > MOVIE_MIN_DURATION_MS

    /**
     * Checks whether the season slug announces a specials season.
     *
     * @return `true` when the season slug contains the `special` keyword.
     */
    private fun isSpecialSeason(): Boolean =
        seasonSlugTitle?.contains("special", ignoreCase = true) == true

    /**
     * Extracts the number carried by an `SP` episode label.
     *
     * @param trimmedNumberString The trimmed raw episode label.
     * @return The special episode number, or `null` when the label is not an `SP` label.
     */
    private fun specialEpisodeNumber(trimmedNumberString: String?): Int? =
        SPECIAL_EPISODE_REGEX.find(trimmedNumberString.orEmpty())
            ?.groupValues
            ?.get(1)
            ?.toIntOrNull()

    /**
     * Checks whether the episode label is present but not numeric (recap, OVA...).
     *
     * @param trimmedNumberString The trimmed raw episode label.
     * @return `true` when a non-blank label cannot be parsed as a number.
     */
    private fun hasNonNumericEpisodeLabel(trimmedNumberString: String?): Boolean =
        trimmedNumberString.isNotNullOrBlank() && trimmedNumberString?.toIntOrNull() == null

    /**
     * Checks whether the Crunchyroll identifier marks the release as an OAD.
     *
     * @return `true` when the middle segment of the identifier is `OAD`.
     */
    private fun isOadRelease(): Boolean =
        identifier?.let {
            IDENTIFIER_REGEX.find(it)
                ?.groupValues
                ?.get(1) == "OAD"
        } == true
}
