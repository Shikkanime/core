package fr.shikkanime.jobs.platforms.impl

import fr.shikkanime.core.LoggerFactory
import fr.shikkanime.jobs.SmartHttpClient
import fr.shikkanime.jobs.SmartResponse
import fr.shikkanime.jobs.platforms.StreamingPlatform
import fr.shikkanime.jobs.platforms.exceptions.MissingAudioLocaleException
import fr.shikkanime.jobs.platforms.exceptions.TeaserEpisodeException
import fr.shikkanime.jobs.platforms.models.PlatformAnime
import fr.shikkanime.jobs.platforms.models.PlatformEpisode
import fr.shikkanime.jobs.platforms.models.hasSameContentAs
import fr.shikkanime.models.Country
import fr.shikkanime.models.Platform
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.koin.core.annotation.Single
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.uuid.Uuid

private val SERIES_ID_REGEX = Regex("""^[A-Za-z0-9]+$""")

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

    override val platform: Platform = Platform.CRUNCHYROLL

    private val logger = LoggerFactory.getLogger()
    private var cachedEpisodes: List<PlatformEpisode> = emptyList()
    private val cachedEpisodesByCountry = mutableMapOf<Country, List<PlatformEpisode>>()
    private val deviceId = Uuid.random()
        .toString()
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
     */
    private suspend fun fetchEpisodesForCountry(
        country: Country
    ): Pair<List<PlatformEpisode>, Boolean> {
        val locale = country.defaultLocale.code
        val response = client.get<CrunchyrollBrowseResponse>(
            url = "$CRUNCHYROLL_BASE_URL/content/v2/discover/browse" +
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
     */
    private suspend fun convertBrowseObjects(
        browseObjects: List<CrunchyrollBrowseObject>,
        country: Country
    ): List<PlatformEpisode> {
        val episodeEntries = browseObjects.filter { it.id.isNotBlank() }
            .mapNotNull { browseObject ->
                browseObject.episodeMetadata?.let { metadata -> browseObject to metadata }
            }

        if (episodeEntries.isEmpty())
            return emptyList()

        val seriesIds = episodeEntries.mapNotNull {
            it.second.seriesId
                ?.takeIf(String::isNotBlank)
        }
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
     */
    private suspend fun fetchSeriesObjects(
        country: Country,
        seriesIds: Set<String>
    ): Map<String, CrunchyrollBrowseObject> {
        if (seriesIds.isEmpty())
            return emptyMap()

        val locale = country.defaultLocale.code
        val ids = seriesIds.filter(SERIES_ID_REGEX::matches)
            .sorted()
            .joinToString(",")
        if (ids.isEmpty())
            return emptyMap()

        return client.get<CrunchyrollBrowseResponse>(
            url = "$CRUNCHYROLL_BASE_URL/content/v2/cms/objects/$ids?images=true&locale=$locale",
            cacheKey = "crunchyroll:objects:$locale:$ids",
            ttl = ttl,
            headers = authorizationHeaders()
        )
            .data
            .data
            .associateBy(CrunchyrollBrowseObject::id)
    }

    /**
     * Builds the bearer authorization headers of the Crunchyroll content API.
     *
     * @return The authorization headers carrying the current anonymous access token.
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
     */
    private suspend fun accessToken(): String =
        accessTokenMutex.withLock {
            val cached = cachedAccessToken
            val nowMillis = Clock.System.now()
                .toEpochMilliseconds()
            if (cached != null && nowMillis < cached.expiresAtMillis)
                return cached.token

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
     */
    private suspend fun fetchAccessToken(): CachedAccessToken {
        client.cache.remove("crunchyroll:token:$deviceId")
        val response = mintTokenRequest()
        val nowMillis = Clock.System.now()
            .toEpochMilliseconds()

        return CachedAccessToken(
            token = response.data.accessToken,
            expiresAtMillis = response.expiresAtMillis()
                ?: (nowMillis + response.tokenLifetimeMillis())
        )
    }

    /**
     * Computes the absolute expiry timestamp of a token response.
     *
     * The expiry is the fetch timestamp of the payload plus its usable lifetime; it stays
     * `null` when the HTTP layer cannot date the payload.
     *
     * @return The expiry timestamp in epoch milliseconds, or `null` when unknown.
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
     */
    private suspend fun mintTokenRequest(): SmartResponse<CrunchyrollTokenResponse> =
        client.post<CrunchyrollTokenResponse>(
            url = "$CRUNCHYROLL_BASE_URL/auth/v1/token",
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
}
