package fr.shikkanime.jobs.platforms.impl

import fr.shikkanime.core.LoggerFactory
import fr.shikkanime.jobs.SmartHttpClient
import fr.shikkanime.jobs.SmartResponse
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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.koin.core.annotation.Single
import java.time.ZonedDateTime
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.uuid.Uuid


private val SEASON_REGEX = Regex(""" Saison (\d+)""")
private val SEASON_SLUG_REGEX = Regex("""(?:^|-)season-(\d+)(?:-|$)""", RegexOption.IGNORE_CASE)
private val SEASON_TITLE_REGEX =
    Regex("""\b(?:saison|season|staffel|sezon|temporada)\s+(\d+)\b""", RegexOption.IGNORE_CASE)
private val TEASER_REGEX = Regex("""\b(?:teaser|pv|trailer)\b""", RegexOption.IGNORE_CASE)
private val SPECIAL_EPISODE_REGEX = Regex("""^SP(\d+)$""")
private val IDENTIFIER_REGEX = Regex("""^[^|]+\|([^|]+)\|[^|]+$""")
private val SERIES_ID_REGEX = Regex("""^[A-Za-z0-9]+$""")

private const val MOVIE_MIN_DURATION_MS = 3_600_000L
private const val SENTINEL_RELEASE_YEAR = 9000

/**
 * Returns the first candidate that is neither `null` nor blank.
 *
 * @param candidates the raw values to pick from, in priority order.
 * @return the first non-blank candidate, or `null` when every candidate is blank.
 */
private fun firstNonBlank(vararg candidates: String?): String? =
    candidates.firstOrNull { it.isNotNullOrBlank() }

private const val BASE_URL = "https://www.crunchyroll.com"

/**
 * Streaming platform connector for Crunchyroll.
 *
 * This implementation connects to the Crunchyroll public content API: it mints an anonymous
 * access token with the Android TV basic auth credentials, browses the latest episode releases
 * per configured country, resolves the parent series objects for their artwork and editorial
 * metadata, and normalizes everything into [PlatformEpisode] instances. The series objects of
 * a browse page are resolved in a single batched request so a harvest costs one browse call and
 * one objects call per country.
 *
 * Only the latest published episodes are harvested: the upcoming episode prediction of the
 * legacy implementation is intentionally not ported.
 *
 * @param client The [SmartHttpClient] instance used to execute every cached HTTP request of
 * the platform, including the token endpoint POST.
 * @param ttl The cache time-to-live [Duration] for browse and series responses. It defaults to
 * [Duration.ZERO] — no cache — matching the production behavior of this connector.
 * @param countries The target countries enabled for this platform connector.
 * @see [StreamingPlatform]
 * @see [PlatformEpisode]
 * @see [PlatformAnime]
 * @see [Platform.CRUNCHYROLL]
 */
@Single(binds = [StreamingPlatform::class])
class CrunchyrollPlatform(
    private val client: SmartHttpClient,
    private val ttl: Duration = Duration.ZERO,
    override val countries: Set<Country> = setOf(Country.FR)
) : StreamingPlatform {
    private data class CachedAccessToken(
        val token: String,
        val expiresAtMillis: Long
    )

    override val platform: Platform = Platform.CRUNCHYROLL

    private val logger = LoggerFactory.getLogger()
    private var cachedEpisodes: List<PlatformEpisode> = emptyList()
    private val cachedEpisodesByCountry = mutableMapOf<Country, List<PlatformEpisode>>()
    private val deviceId = Uuid.random().toString()
    private var cachedAccessToken: CachedAccessToken? = null
    private val accessTokenMutex = Mutex()

    /**
     * Retrieves the latest episodes published on Crunchyroll across configured countries.
     *
     * For every country declared in [countries], queries the discover browse endpoint sorted by
     * newly added episodes, resolves the series of every candidate and maps valid releases into
     * [PlatformEpisode] instances.
     *
     * In-memory cache is returned while [SmartHttpClient] reports that the remote payloads have
     * not changed. A payload change that leaves the harvested episodes untouched, like a reshuffle
     * of the feed entries, is not reported as a change. A Crunchyroll identifier is unique to an
     * audio locale, so episodes harvested for several countries are kept as distinct entries.
     *
     * @return A [SmartResponse] carrying the normalized [PlatformEpisode] objects and the change
     * flag of the harvested episodes.
     * @see [SmartResponse]
     * @see [PlatformEpisode]
     * @see [CrunchyrollBrowseObject.toPlatformEpisode]
     */
    override suspend fun fetchLatestEpisodes(): SmartResponse<List<PlatformEpisode>> {
        if (countries.isEmpty())
            return SmartResponse(emptyList(), hasChanged = false)

        var hasChanged = false

        val episodesByCountry = countries.flatMap { country ->
            val (episodes, changed) = fetchEpisodesForCountry(country)
            if (changed)
                hasChanged = true
            episodes
        }

        if (hasChanged)
            cachedEpisodes = episodesByCountry

        return SmartResponse(cachedEpisodes, hasChanged)
    }

    /**
     * Fetches and maps the latest Crunchyroll episode releases for a specific country.
     *
     * @param country Target country distribution.
     * @return The mapped [PlatformEpisode] list of the country and whether the payload changed.
     * @see [Country]
     * @see [PlatformEpisode]
     */
    private suspend fun fetchEpisodesForCountry(
        country: Country
    ): Pair<List<PlatformEpisode>, Boolean> {
        val locale = country.defaultLocale.code
        val response = client.get<CrunchyrollBrowseResponse>(
            url = "$BASE_URL/content/v2/discover/browse" +
                "?sort_by=newly_added&type=episode&n=$BROWSE_PAGE_SIZE&start=0&locale=$locale",
            cacheKey = "crunchyroll:browse:$locale",
            ttl = ttl,
            headers = authorizationHeaders()
        )

        val cached = cachedEpisodesByCountry[country]
        if (!response.hasChanged && cached != null)
            return cached to false

        val episodes = convertBrowseObjects(response.data.data, country)

        // The feed may reshuffle its entries without changing the episodes they carry: the
        // change flag must reflect the harvested episodes, not the raw payload order.
        if (cached != null && episodes.hasSameContentAs(cached))
            return cached to false

        cachedEpisodesByCountry[country] = episodes
        return episodes to true
    }

    /**
     * Converts a page of Crunchyroll browse objects into domain [PlatformEpisode] objects.
     *
     * Resolves the series objects of every episode through batched requests, caches the produced
     * [PlatformAnime] per series so episodes of a same show share the same instance, and drops
     * teasers, releases without audio or subtitles for the target country.
     *
     * @param browseObjects The raw browse objects of the discover endpoint.
     * @param country Target country distribution.
     * @return The normalized [PlatformEpisode] objects of the page.
     * @see [PlatformEpisode]
     * @see [CrunchyrollBrowseObject.toPlatformEpisode]
     */
    private suspend fun convertBrowseObjects(
        browseObjects: List<CrunchyrollBrowseObject>,
        country: Country
    ): List<PlatformEpisode> {
        val episodeEntries = browseObjects
            .filter { it.id.isNotBlank() }
            .mapNotNull { browseObject ->
                browseObject.episodeMetadata?.let { metadata -> browseObject to metadata }
            }

        if (episodeEntries.isEmpty())
            return emptyList()

        val seriesIds = episodeEntries
            .mapNotNull { it.second.seriesId?.takeIf(String::isNotBlank) }
            .toSet()
        val seriesById = fetchSeriesObjects(country, seriesIds)
        val animes = mutableMapOf<String, PlatformAnime>()

        return episodeEntries.mapNotNull { (browseObject, metadata) ->
            convertBrowseEntry(browseObject, metadata, seriesById, animes, country)
        }
    }

    /**
     * Converts a single browse entry and its episode metadata into a [PlatformEpisode].
     *
     * Validates the parent series, resolves or reuses the cached [PlatformAnime], and shields
     * the harvest from per-episode mapping errors while propagating coroutine cancellations.
     *
     * @param browseObject The raw browse object of the episode.
     * @param metadata The episode metadata carried by [browseObject].
     * @param seriesById The batched series browse objects indexed by identifier.
     * @param animes Mutable per-page cache mapping series identifiers to [PlatformAnime].
     * @param country Target country distribution.
     * @return The normalized [PlatformEpisode], or `null` when skipped or filtered out.
     * @see [PlatformEpisode]
     * @see [CrunchyrollBrowseObject.toPlatformEpisode]
     */
    private fun convertBrowseEntry(
        browseObject: CrunchyrollBrowseObject,
        metadata: CrunchyrollEpisode,
        seriesById: Map<String, CrunchyrollBrowseObject>,
        animes: MutableMap<String, PlatformAnime>,
        country: Country
    ): PlatformEpisode? {
        val seriesId = metadata.seriesId?.takeIf(String::isNotBlank)
            ?: return null
        val series = seriesById[seriesId]
        if (series == null) {
            logger.warning(
                "Skipping Crunchyroll episode ${browseObject.id}: series $seriesId not found"
            )
            return null
        }

        val anime = resolveAnime(
            series,
            seriesId,
            browseObject.id,
            metadata.seriesTitle,
            animes,
            country
        ) ?: return null

        return try {
            val episode = browseObject.toPlatformEpisode(metadata, anime, series, country)
            if (episode == null)
                logger.fine("Crunchyroll episode ${browseObject.id} filtered out")
            episode
        } catch (e: TeaserEpisodeException) {
            logger.fine(e.message)
            null
        } catch (e: MissingAudioLocaleException) {
            logger.warning(e.message)
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.warning("Skipping Crunchyroll episode ${browseObject.id}: ${e.message}")
            null
        }
    }

    /**
     * Resolves and caches the [PlatformAnime] for a series identifier.
     *
     * Reuses an existing entry from [animes] when available, otherwise maps [series] into a
     * [PlatformAnime] and caches it for subsequent episodes of the same show.
     *
     * @param series The series browse object resolved from the CMS endpoint.
     * @param seriesId The non-blank series identifier.
     * @param episodeId The episode identifier, used for diagnostic logging when skipped.
     * @param seriesTitle The raw series title carried by the episode metadata.
     * @param animes Mutable per-page cache mapping series identifiers to [PlatformAnime].
     * @param country Target country distribution.
     * @return The resolved [PlatformAnime], or `null` when the series carries no usable title.
     * @see [PlatformAnime]
     * @see [CrunchyrollBrowseObject.toPlatformAnime]
     */
    private fun resolveAnime(
        series: CrunchyrollBrowseObject,
        seriesId: String,
        episodeId: String,
        seriesTitle: String?,
        animes: MutableMap<String, PlatformAnime>,
        country: Country
    ): PlatformAnime? {
        val cached = animes[seriesId]
        if (cached != null)
            return cached

        val resolved = series.toPlatformAnime(seriesId, seriesTitle, country)
        if (resolved == null) {
            logger.fine("Skipping Crunchyroll episode $episodeId: series $seriesId has no title")
            return null
        }

        animes[seriesId] = resolved
        return resolved
    }

    /**
     * Fetches the series browse objects of the given identifiers for a country.
     *
     * Every identifier is requested in a single batched call, like the legacy implementation
     * did with its chunks: the browse page only carries a handful of series, so one request
     * resolves them all. The cache key is built from the sorted identifiers, so it stays stable
     * as long as the catalog does not change.
     *
     * @param country Target country distribution.
     * @param seriesIds The series identifiers to resolve.
     * @return The fetched browse objects indexed by their identifier.
     * @see [Country]
     * @see [CrunchyrollBrowseObject]
     */
    private suspend fun fetchSeriesObjects(
        country: Country,
        seriesIds: Set<String>
    ): Map<String, CrunchyrollBrowseObject> {
        if (seriesIds.isEmpty())
            return emptyMap()

        val locale = country.defaultLocale.code
        val ids = seriesIds.filter { SERIES_ID_REGEX.matches(it) }.sorted().joinToString(",")
        if (ids.isEmpty())
            return emptyMap()

        return client.get<CrunchyrollBrowseResponse>(
            url = "$BASE_URL/content/v2/cms/objects/$ids?images=true&locale=$locale",
            cacheKey = "crunchyroll:objects:$locale:$ids",
            ttl = ttl,
            headers = authorizationHeaders()
        ).data.data.associateBy(CrunchyrollBrowseObject::id)
    }

    /**
     * Builds the bearer authorization headers of the Crunchyroll content API.
     *
     * @return The authorization headers carrying the current anonymous access token.
     * @see [accessToken]
     */
    private suspend fun authorizationHeaders(): Map<String, String> =
        mapOf(HttpHeaders.Authorization to "Bearer ${accessToken()}")

    /**
     * Returns a valid anonymous access token for the Crunchyroll content API.
     *
     * The token is minted once per [CrunchyrollPlatform] instance and reused until shortly
     * before its expiry: the [deviceId] identifies this client across the whole lifetime of
     * the token, and the token endpoint is only queried again once the cached token expires.
     * The POST itself goes through [SmartHttpClient], which additionally serves a stale token
     * while it is still valid when the endpoint is failing.
     *
     * @return The anonymous access token of the Crunchyroll API.
     * @see [SmartHttpClient]
     */
    private suspend fun accessToken(): String = accessTokenMutex.withLock {
        val cached = cachedAccessToken
        if (cached != null &&
            Clock.System.now().toEpochMilliseconds() < cached.expiresAtMillis
        ) {
            return cached.token
        }

        fetchAccessToken()
            .also { cachedAccessToken = it }
            .token
    }

    /**
     * Mints a fresh anonymous access token through the token endpoint.
     *
     * Any cached token payload is dropped first so the endpoint is actually queried: the
     * in-memory token outlives the HTTP cache entry, so a stale payload would otherwise be
     * served instead of a fresh mint. The real expiry of the token is derived from the
     * timestamp at which the HTTP layer fetched it, so cached, revalidated and stale-served
     * responses are all handled the same way.
     *
     * @return The minted [CachedAccessToken].
     * @see [mintTokenRequest]
     */
    private suspend fun fetchAccessToken(): CachedAccessToken {
        client.cache.remove("crunchyroll:token:$deviceId")
        val response = mintTokenRequest()

        return CachedAccessToken(
            token = response.data.accessToken,
            expiresAtMillis = response.expiresAtMillis()
                ?: (Clock.System.now().toEpochMilliseconds() + response.tokenLifetimeMillis())
        )
    }

    /**
     * Computes the absolute expiry timestamp of a token response.
     *
     * The expiry is the fetch timestamp of the payload plus its usable lifetime; it stays
     * `null` when the HTTP layer cannot date the payload.
     *
     * @return The expiry timestamp in epoch milliseconds, or `null` when unknown.
     * @see [SmartResponse.fetchedAtMillis]
     */
    private fun SmartResponse<CrunchyrollTokenResponse>.expiresAtMillis(): Long? =
        fetchedAtMillis?.let { it + tokenLifetimeMillis() }

    /**
     * Computes the usable lifetime of a token in milliseconds, minus the safety margin.
     *
     * @return The lifetime in milliseconds, never negative.
     */
    private fun SmartResponse<CrunchyrollTokenResponse>.tokenLifetimeMillis(): Long =
        (data.expiresIn - TOKEN_EXPIRY_MARGIN_SECONDS).coerceAtLeast(0) * 1000

    /**
     * Queries the Crunchyroll token endpoint through the shared HTTP client.
     *
     * @return The [SmartResponse] carrying the minted token payload.
     * @see [SmartHttpClient]
     */
    private suspend fun mintTokenRequest(): SmartResponse<CrunchyrollTokenResponse> =
        client.post<CrunchyrollTokenResponse>(
            url = "$BASE_URL/auth/v1/token",
            body = "grant_type=client_id&client_id=offline_access" +
                "&device_id=$deviceId&device_type=Chrome+on+Linux",
            cacheKey = "crunchyroll:token:$deviceId",
            ttl = TOKEN_TTL,
            contentType = ContentType.Application.FormUrlEncoded,
            headers = mapOf(
                HttpHeaders.Authorization to "Basic $CRUNCHYROLL_BASIC_AUTH_TOKEN",
                "ETP-Anonymous-ID" to deviceId
            )
        )

    private companion object {
        const val BROWSE_PAGE_SIZE = 25
        const val TOKEN_EXPIRY_MARGIN_SECONDS = 60L
        val TOKEN_TTL = 25.minutes

        // Read by the update-credentials GitHub Actions workflow to detect a newer Android TV
        // APK; the token itself is kept in sync by the same workflow.
        @Suppress("unused")
        const val CRUNCHYROLL_APK_VERSION = "3.76.0_22366"

        // Same token as AbstractCrunchyrollWrapper.CRUNCHYROLL_BASIC_AUTH_TOKEN_DEFAULT of the
        // legacy implementation, kept in sync by the update-credentials GitHub Actions workflow.
        const val CRUNCHYROLL_BASIC_AUTH_TOKEN =
            "ZXI5bmdnMmtvNW9oaXJsYTUxaTI6VmwxVDBQbjhRWko2d3o0NnhYRGxIekRGUDV0Wlgxb3E="
    }
}

/**
 * Cleans a Crunchyroll series title and extracts the forced season it carries.
 *
 * Series titles may embed a season suffix such as `"Series Saison 2"`; the suffix is removed
 * from the returned title and reported as the forced season of the episode.
 *
 * @param title The raw series title of the episode metadata.
 * @return A pair of the cleaned title and the forced season, `null` when no suffix is present.
 * @see [SEASON_REGEX]
 */
private fun cleanAnimeTitle(title: String?): Pair<String, Int?> {
    val raw = title.orEmpty()
    val season = SEASON_REGEX.find(raw)?.groupValues?.get(1)?.toIntOrNull()
    return raw.replace(SEASON_REGEX, "").trim() to season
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
        get() = "https://imgsrv.crunchyroll.com/cdn-cgi/image/format=png,quality=100," +
            "width=1920/keyart/$id-backdrop_wide"

    val fullHDTitle: String
        get() = "https://imgsrv.crunchyroll.com/cdn-cgi/image/format=png,quality=100," +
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
     * @see [PlatformAnime]
     * @see [cleanAnimeTitle]
     */
    fun toPlatformAnime(
        seriesId: String,
        rawTitle: String?,
        country: Country
    ): PlatformAnime? {
        val animeTitle = cleanAnimeTitle(
            firstNonBlank(rawTitle, seriesMetadata?.title, title)
        ).first.sanitizeText()
            ?: return null
        val artwork = images ?: seriesMetadata?.images
        val seriesSlug = slugTitle?.takeIf(String::isNotBlank)
        val seriesUrl = if (seriesSlug != null)
            "$BASE_URL/${country.code.lowercase()}/series/$seriesId/$seriesSlug"
        else
            "$BASE_URL/${country.code.lowercase()}/series/$seriesId"

        return PlatformAnime(
            id = seriesId,
            platform = Platform.CRUNCHYROLL,
            images = listOfNotNull(
                artwork?.fullHDImage?.let { PlatformImage(ImageType.THUMBNAIL, it) },
                artwork?.fullHDBanner?.let { PlatformImage(ImageType.BANNER, it) },
                fullHDCarousel.takeIf { id.isNotBlank() }?.let { PlatformImage(ImageType.CAROUSEL, it) },
                fullHDTitle.takeIf { id.isNotBlank() }?.let { PlatformImage(ImageType.TITLE, it) }
            ),
            localizations = listOf(
                PlatformAnimeLocalization(
                    country = country,
                    locale = country.defaultLocale,
                    title = animeTitle,
                    description = normalizeDescription(
                        firstNonBlank(description, seriesMetadata?.description)
                    ).sanitizeText()
                )
            ),
            url = sanitizeUrl(seriesUrl),
            ageRating = seriesMetadata?.resolveAgeRating(),
            studio = null,
            genres = seriesMetadata?.resolveGenres().orEmpty()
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
     * @see [PlatformEpisode]
     * @see [Locale]
     */
    fun toPlatformEpisode(
        metadata: CrunchyrollEpisode,
        anime: PlatformAnime,
        series: CrunchyrollBrowseObject,
        country: Country
    ): PlatformEpisode? {
        val releaseDateTime = metadata.releaseDateTime ?: return null

        val isTeaser = listOfNotNull(slugTitle, metadata.slugTitle)
            .any { it.contains(TEASER_REGEX) } ||
            releaseDateTime.toInstant().toEpochMilli() == 0L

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
            locale?.substringBefore('-')?.equals(countryLanguage, ignoreCase = true) == true
        }
        val isDubbed = matchesCountryLanguage(metadata.audioLocale)
        val hasSubtitle = metadata.subtitleLocales.orEmpty().any(matchesCountryLanguage)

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

        return PlatformEpisode(
            anime = anime,
            id = id,
            image = images?.fullHDThumbnail.orEmpty(),
            releaseDateTime = releaseDateTime,
            season = metadata.resolveSeason(forcedSeason),
            number = number,
            episodeType = episodeType,
            duration = (metadata.durationMs ?: 0L) / 1000L,
            url = "$BASE_URL/${country.code.lowercase()}/watch/$id/${slugTitle.orEmpty()}",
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
     * @see [CrunchyrollBrowseObject.toPlatformAnime]
     */
    private fun normalizeDescription(description: String?): String? =
        description?.split(Regex("""\r?\n\r?\n"""))?.let { lines ->
            when {
                lines.size == 2 -> lines[1]
                lines.size > 2 -> lines.subList(1, lines.size - 1).joinToString(" ")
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
        get() = widestSource(thumbnail)
    val fullHDImage: String?
        get() = widestSource(posterTall)
    val fullHDBanner: String?
        get() = widestSource(posterWide)

    /**
     * Picks the widest source of the first image group of a Crunchyroll image block.
     *
     * @param images The image groups of the block, `null` when the platform sent none.
     * @return The source URL of the widest image, or `null` when the block is empty.
     * @see [CrunchyrollMediaImage]
     */
    private fun widestSource(images: List<List<CrunchyrollMediaImage>>?): String? =
        images.orEmpty().firstOrNull()?.maxByOrNull(CrunchyrollMediaImage::width)?.source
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
        get() = listOfNotNull(premiumAvailableDate, availabilityStarts)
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
     * @see [SEASON_SLUG_REGEX]
     * @see [SEASON_TITLE_REGEX]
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
     * @see [CrunchyrollVersion]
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
     * @see [resolveSeason]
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
     * @see [EpisodeType]
     */
    fun getNumberAndEpisodeType(): Pair<Int, EpisodeType> {
        val trimmedNumberString = numberString?.trim()
        var episodeNumber = number ?: trimmedNumberString?.toIntOrNull() ?: -1

        var episodeType = detectEpisodeType(episodeNumber)

        specialEpisodeNumber(trimmedNumberString)?.let {
            episodeType = EpisodeType.SPECIAL
            episodeNumber = it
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
     * @see [EpisodeType]
     * @see [isMovieRelease]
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
     * @see [EpisodeType.FILM]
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
     * @see [SPECIAL_EPISODE_REGEX]
     */
    private fun specialEpisodeNumber(trimmedNumberString: String?): Int? =
        SPECIAL_EPISODE_REGEX.find(trimmedNumberString.orEmpty())
            ?.groupValues?.get(1)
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
     * @see [IDENTIFIER_REGEX]
     */
    private fun isOadRelease(): Boolean =
        identifier?.let {
            IDENTIFIER_REGEX.find(it)?.groupValues?.get(1) == "OAD"
        } == true
}
