package fr.shikkanime.jobs.platforms.impl

import fr.shikkanime.core.LoggerFactory
import fr.shikkanime.core.TimeUtils
import fr.shikkanime.database.services.TrackedShowService
import fr.shikkanime.jobs.SmartHttpClient
import fr.shikkanime.jobs.SmartResponse
import fr.shikkanime.jobs.platforms.StreamingPlatform
import fr.shikkanime.jobs.platforms.exceptions.MissingAudioLocaleException
import fr.shikkanime.jobs.platforms.models.PlatformAnime
import fr.shikkanime.jobs.platforms.models.PlatformEpisode
import fr.shikkanime.jobs.platforms.models.PlatformEpisodeLocalization
import fr.shikkanime.jobs.platforms.models.hasSameContentAs
import fr.shikkanime.jobs.platforms.parseAgeRating
import fr.shikkanime.jobs.platforms.parseGenres
import fr.shikkanime.jobs.platforms.sanitizeText
import fr.shikkanime.ktor.defaultJson
import fr.shikkanime.models.Country
import fr.shikkanime.models.EpisodeType
import fr.shikkanime.models.Platform
import fr.shikkanime.models.TrackedShow
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CancellationException
import org.koin.core.annotation.Single
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours

private const val CLIENT_VERSION = "1.0.132106.0"
private const val MAX_WIDGET_PAGES = 40

// The Prime Video frontend rejects requests carrying the default HTTP client user agent with
// redirect loops on its API endpoints; a desktop browser agent is required to negotiate the
// JSON representations of the detail pages and widget payloads.
private const val USER_AGENT =
    "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) " +
        "Chrome/120.0.0.0 Safari/537.36"

/**
 * Streaming platform connector for Prime Video.
 *
 * This implementation scrapes the public Prime Video web detail pages: every tracked show is
 * fetched once per page language as a JSON payload (`dvWebAppClientVersion` negotiation), its
 * seasons are resolved through their `seasonLink` pages, and the episode cards past the inline
 * page are paginated through the `getDetailWidgets` endpoint. Movies are harvested as a single
 * [EpisodeType.FILM] release; series produce one [EpisodeType.EPISODE] per card.
 *
 * A release is kept only when it is dubbed or subtitled in the language of the target country,
 * upcoming and unlaunched cards are rejected, and every resolvable audio track becomes an
 * audio locale of the release, so a subtitled-only episode still carries its Japanese audio track.
 *
 * @param client The [SmartHttpClient] instance used to execute the cached HTTP requests of
 * the platform, the detail pages included. The widget pagination calls go through a dedicated
 * [SmartHttpClient] whose Ktor client never follows redirects: the endpoint's bot check sends
 * the shared client into a redirect loop.
 * @param trackedShowService persistence service supplying enabled Prime Video shows.
 * @param ttl The cache time-to-live [Duration] for detail and widget responses. It defaults to
 * one hour: Prime Video detail pages embed per-request tokens, so the HTTP change detection
 * almost always reports a change and the in-memory episode comparison is what actually gates
 * the harvest.
 * @param countries The target countries enabled for this platform connector.
 * @param showIdsOverride Optional explicit show IDs used by tests instead of the database.
 * @param thumbnails Curated portrait poster URLs indexed by compact show ID.
 */
@Single(binds = [StreamingPlatform::class])
class PrimeVideoPlatform(
    private val client: SmartHttpClient,
    private val trackedShowService: TrackedShowService,
    private val ttl: Duration = 1.hours,
    override val countries: Set<Country> = setOf(Country.FR),
    private val showIdsOverride: Set<String>? = null,
    private val thumbnails: Map<String, String> = DEFAULT_PRIME_VIDEO_THUMBNAILS
) : StreamingPlatform {
    companion object {
        internal val DEFAULT_SHOW_IDS = DEFAULT_PRIME_VIDEO_SHOW_IDS
    }

    override val platform: Platform = Platform.PRIME_VIDEO

    private val logger = LoggerFactory.getLogger()
    private var cachedEpisodes: List<PlatformEpisode> = emptyList()
    private val cachedEpisodesByCountry = mutableMapOf<Country, List<PlatformEpisode>>()
    private var lastShowIds: Set<String> = emptySet()
    private val releaseDateFormatters = ConcurrentHashMap<String, List<DateTimeFormatter>>()

    // The widget endpoint sits behind a bot check that redirects the shared Ktor client into a
    // redirect loop; disabling redirect following negotiates the JSON payload directly, and the
    // SmartHttpClient wrapper keeps the caching, change detection and stale fallback.
    internal var widgetClient: SmartHttpClient = SmartHttpClient(
        client = HttpClient(OkHttp) {
            followRedirects = false
            install(HttpTimeout) {
                requestTimeoutMillis = 30_000
                connectTimeoutMillis = 10_000
                socketTimeoutMillis = 30_000
            }
            install(ContentNegotiation) {
                json(defaultJson)
            }
        }
    )

    /**
     * Retrieves the episodes of the tracked Prime Video catalog across configured countries.
     *
     * For every country declared in [countries], every show of the active catalog is fetched in
     * the page language of the country, its seasons and paginated episode cards are harvested,
     * and valid releases are mapped into [PlatformEpisode] instances.
     *
     * In-memory cache is returned while [SmartHttpClient] reports that the remote payloads have
     * not changed. A payload change that leaves the harvested episodes untouched, like a reshuffle
     * of the embedded state, is not reported as a change.
     *
     * @return A [SmartResponse] carrying the normalized [PlatformEpisode] objects and the change
     * flag of the harvested episodes.
     */
    override suspend fun fetchLatestEpisodes(): SmartResponse<List<PlatformEpisode>> {
        val activeShowIds = resolveShowIds()
        if (countries.isEmpty() || activeShowIds.isEmpty()) {
            cachedEpisodes = emptyList()
            cachedEpisodesByCountry.clear()
            lastShowIds = emptySet()
            return SmartResponse(emptyList(), hasChanged = false)
        }

        val showIdsChanged = activeShowIds != lastShowIds
        var hasChanged = false

        val episodesByCountry = countries.flatMap { country ->
            val (episodes, changed) = fetchEpisodesForCountry(country, activeShowIds, showIdsChanged)
            if (changed)
                hasChanged = true
            episodes
        }

        lastShowIds = activeShowIds

        if (hasChanged || showIdsChanged)
            cachedEpisodes = episodesByCountry

        if (hasChanged && showIdsOverride == null) {
            val detectedIds = episodesByCountry.map { it.anime.id }
                .distinct()
            if (detectedIds.isNotEmpty())
                // Stamp detection timestamps for harvested shows in one batch update
                trackedShowService.updateLastDetectedAt(
                    Platform.PRIME_VIDEO,
                    detectedIds,
                    TimeUtils.now()
                )
        }

        return SmartResponse(cachedEpisodes, hasChanged)
    }

    /**
     * Resolves the Prime Video show identifiers to harvest for the current run.
     *
     * Uses [showIdsOverride] when supplied by tests, otherwise reads the enabled shows stored in
     * the database so additions and toggles from the administration take effect immediately.
     *
     * @return set of active Prime Video compact show identifiers.
     */
    private fun resolveShowIds(): Set<String> =
        showIdsOverride
            ?: trackedShowService.findAllEnabledByPlatform(Platform.PRIME_VIDEO)
                .mapTo(linkedSetOf(), TrackedShow::platformId)

    /**
     * Checks whether [current] introduces any new episode or changes an existing one relative to
     * [previous], ignoring pure removals when a tracked show is disabled.
     *
     * @param current episodes harvested on the latest run.
     * @param previous episodes cached from the previous run.
     * @return `true` when at least one episode was added or modified.
     */
    private fun hasNewOrUpdatedEpisodes(
        current: List<PlatformEpisode>,
        previous: List<PlatformEpisode>
    ): Boolean {
        val previousCounts = previous.groupingBy { it }
            .eachCount()
        val currentCounts = current.groupingBy { it }
            .eachCount()
        return currentCounts.any { (episode, count) ->
            count > (previousCounts[episode] ?: 0)
        }
    }

    /**
     * Fetches and maps the Prime Video releases of the tracked catalog for a specific country.
     *
     * Every show is harvested in the page language of the country; countries sharing a language
     * share the same cached HTTP payloads but produce their own localizations.
     *
     * @param country Target country distribution.
     * @param activeShowIds Active Prime Video show identifiers for this run.
     * @param showIdsChanged Whether the active show identifier set changed since the previous run.
     * @return The mapped [PlatformEpisode] list of the country and whether the harvest gained new
     * or updated episodes.
     */
    private suspend fun fetchEpisodesForCountry(
        country: Country,
        activeShowIds: Set<String>,
        showIdsChanged: Boolean
    ): Pair<List<PlatformEpisode>, Boolean> {
        val language = primeVideoPageLanguage(country)
        var payloadChanged = false

        val shows = activeShowIds.mapNotNull { showId ->
            try {
                val (show, changed) = harvestShow(language, showId)
                payloadChanged = payloadChanged || changed
                show
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger.warning("Skipping Prime Video show $showId ($language): ${e.message}")
                null
            }
        }

        val cached = cachedEpisodesByCountry[country]
        if (!payloadChanged && !showIdsChanged && cached != null)
            return cached to false

        val episodes = shows.flatMap { show -> convertShow(show, country, language) }

        // The embedded state may reshuffle its entries without changing the episodes they carry:
        // the change flag must reflect the harvested episodes, not the raw payload order.
        if (cached != null && episodes.hasSameContentAs(cached))
            return cached to false

        cachedEpisodesByCountry[country] = episodes

        if (cached != null && !hasNewOrUpdatedEpisodes(episodes, cached))
            return episodes to false

        return episodes to true
    }

    /**
     * Harvests the raw catalog data of one show: its header, its seasons and every episode card.
     *
     * The entry detail page is fetched first; when the show is a series, every other season is
     * resolved through its `seasonLink` page and the episode cards past the inline page are
     * paginated through the `getDetailWidgets` endpoint.
     *
     * @param language The page language of the country, used in the detail URL and the headers.
     * @param showId The Prime Video detail identifier of the show.
     * @return The harvested [PvShowData], or `null` when the page carries no usable state, and
     * whether any fetched payload changed.
     */
    private suspend fun harvestShow(
        language: String,
        showId: String
    ): Pair<PvShowData?, Boolean> {
        val entry = fetchPage(language, showId)
        var changed = entry.hasChanged

        val atf = entry.data.body.atf.state
        val btf = entry.data.body.btf.state
        if (atf == null || btf == null) {
            logger.warning("Prime Video page $showId ($language) carries no state")
            return null to changed
        }

        val pageTitleId = atf.pageTitleId ?: return null to changed
        val header = atf.detail.headerDetail[pageTitleId]
            ?: return null to changed

        val showImages = header.images
        val baseShow = PvShowData(
            compactId = showId,
            title = header.title,
            parentTitle = header.parentTitle,
            synopsis = header.synopsis,
            bannerImage = showImages?.covershot
                ?.let { cdnImage(it, PRIME_VIDEO_CDN_BANNER) },
            carouselImage = showImages?.heroshot
                ?.let { cdnImage(it, PRIME_VIDEO_CDN_BANNER) },
            thumbnailImage = thumbnails[showId]
                ?.let { cdnImage(it, PRIME_VIDEO_CDN_THUMBNAIL) }
                ?: listOfNotNull(showImages?.packshot, showImages?.titleshot)
                    .firstOrNull(String::isNotBlank)
                    ?.let { cdnImage(it, PRIME_VIDEO_CDN_THUMBNAIL_FROM_4X3) },
            logoImage = showImages?.titleLogo?.takeIf(String::isNotBlank),
            ageRating = parseAgeRating(header.ratingBadge?.id)
                ?: parseAgeRating(header.ratingBadge?.displayText),
            genres = parseGenres(header.genres.flatMap { listOfNotNull(it.id, it.text) }),
            isMovie = header.entityType == "Movie" || header.titleType == "movie"
        )

        if (baseShow.isMovie) {
            val card = header.toEpisodeCard(
                gti = pageTitleId,
                compactGti = showId,
                fallbackUrl = "$PRIME_VIDEO_BASE_URL/-/$language/detail/$showId?autoplay=1&t=0"
            )
            return baseShow.copy(seasons = listOf(PvSeasonData(1, listOf(card)))) to changed
        }

        val seasonEntries = atf.seasons.values
            .flatten()
            .sortedBy { it.sequenceNumber ?: Int.MAX_VALUE }

        if (seasonEntries.isEmpty()) {
            val (cards, seasonChanged) = harvestSeasonEpisodes(language, pageTitleId, btf)
            changed = changed || seasonChanged
            return baseShow.copy(
                seasons = listOf(PvSeasonData(1, cards))
            ) to changed
        }

        var entryPageConsumed = false
        val seasons = seasonEntries.mapNotNull { seasonEntry ->
            val seasonId = seasonEntry.seasonId ?: return@mapNotNull null
            val seasonNumber = seasonEntry.sequenceNumber ?: 1
            val seasonBtf: PrimeVideoState
            val seasonPageTitleId: String

            if (seasonId == pageTitleId || seasonEntry.isSelected == true) {
                seasonBtf = btf
                seasonPageTitleId = pageTitleId
                entryPageConsumed = true
            } else {
                val link = seasonEntry.seasonLink ?: return@mapNotNull null
                val compactId = link.substringAfter("/detail/")
                    .substringBefore("?")
                val seasonPage = fetchPage(language, compactId)
                changed = changed || seasonPage.hasChanged
                seasonBtf = seasonPage.data.body.btf.state
                    ?: return@mapNotNull null
                seasonPageTitleId = seasonPage.data.body.atf.state?.pageTitleId
                    ?: seasonId
            }

            val (cards, seasonChanged) = harvestSeasonEpisodes(
                language, seasonPageTitleId, seasonBtf
            )
            changed = changed || seasonChanged
            PvSeasonData(seasonNumber, cards)
        }

        // The entry page always describes one season: when the seasons selector does not list it,
        // its episodes would otherwise be lost.
        val allSeasons = if (entryPageConsumed) {
            seasons
        } else {
            val (cards, seasonChanged) = harvestSeasonEpisodes(language, pageTitleId, btf)
            changed = changed || seasonChanged
            val fallbackNumber = header.seasonNumber ?: 1
            listOf(PvSeasonData(fallbackNumber, cards)) + seasons
        }

        return baseShow.copy(seasons = allSeasons) to changed
    }

    /**
     * Harvests every episode card of one season page, inline cards first then paginated ones.
     *
     * @param language The page language of the country.
     * @param pageTitleId The GTI of the season page, sent as `titleID` of the widget requests.
     * @param btf The state of the season page.
     * @return The harvested [PvEpisodeCard] list and whether any fetched payload changed.
     */
    private suspend fun harvestSeasonEpisodes(
        language: String,
        pageTitleId: String,
        btf: PrimeVideoState
    ): Pair<List<PvEpisodeCard>, Boolean> {
        val cards = LinkedHashMap<String, PvEpisodeCard>()
        var changed = false

        extractInlineEpisodes(language, btf)
            .forEach { cards[it.gti] = it }

        var token = nextPageToken(btf.episodeList.actions)
        var pages = 0
        while (token != null && pages < MAX_WIDGET_PAGES) {
            val episodeList = try {
                val response = fetchWidgets(language, pageTitleId, pages, token)
                changed = changed || response.hasChanged
                response.data.widgets?.episodeList
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // A challenged widget request must not discard the inline cards already harvested.
                logger.warning(
                    "Prime Video widget pagination stopped for $pageTitleId ($language): ${e.message}"
                )
                break
            } ?: break
            extractWidgetEpisodes(language, episodeList)
                .forEach { cards[it.gti] = it }
            token = nextPageToken(episodeList.actions)
            pages++
        }

        return cards.values.toList() to changed
    }

    /**
     * Extracts the episode cards embedded in the `detail`, `self` and `metadata` maps of a
     * season page.
     *
     * @param language The page language of the country.
     * @param btf The state of the season page.
     * @return The harvested [PvEpisodeCard] list of the page.
     */
    private fun extractInlineEpisodes(
        language: String,
        btf: PrimeVideoState
    ): List<PvEpisodeCard> =
        btf.detail.episodes.mapNotNull { (gti, entity) ->
            if (entity.titleType != "episode")
                return@mapNotNull null
            entity.toEpisodeCard(
                language = language,
                gti = gti,
                self = btf.self[gti],
                metadata = btf.metadata[gti]
            )
        }

    /**
     * Extracts the episode cards of a `getDetailWidgets` episode list payload.
     *
     * @param language The page language of the country.
     * @param episodeList The `episodeList` object of the widget response.
     * @return The harvested [PvEpisodeCard] list of the widget page.
     */
    private fun extractWidgetEpisodes(
        language: String,
        episodeList: PrimeVideoWidgetEpisodeList
    ): List<PvEpisodeCard> =
        episodeList.episodes.mapNotNull { item ->
            val detail = item.detail ?: return@mapNotNull null
            if (detail.titleType != "episode")
                return@mapNotNull null
            val gti = detail.catalogId ?: item.titleID
                ?: return@mapNotNull null
            detail.toEpisodeCard(
                language = language,
                gti = gti,
                self = item.self,
                metadata = item.metadata
            )
        }

    /**
     * Converts a harvested show into [PlatformEpisode] objects for a specific country.
     *
     * @param show The harvested [PvShowData] of the show.
     * @param country Target country distribution.
     * @param language The page language the show was harvested in.
     * @return The normalized [PlatformEpisode] objects of the show.
     */
    private fun convertShow(
        show: PvShowData,
        country: Country,
        language: String
    ): List<PlatformEpisode> {
        val anime = show.toPlatformAnime(country, language) ?: return emptyList()

        return show.seasons.flatMap { season ->
            season.episodes.mapNotNull { card ->
                try {
                    card.toPlatformEpisode(anime, show, season.number, country, language)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: MissingAudioLocaleException) {
                    logger.warning(e.message)
                    null
                } catch (e: Exception) {
                    logger.warning(
                        "Skipping Prime Video episode ${card.gti}: ${e.message}"
                    )
                    null
                }
            }
        }
    }

    /**
     * Fetches one Prime Video detail page as a JSON payload.
     *
     * The `dvWebAppClientVersion` query parameter and the `WebAppSPA` marker negotiate the JSON
     * representation of the page instead of the HTML document.
     *
     * @param language The page language segment of the detail URL (`fr`, `de`, `pl`...).
     * @param compactId The compact GTI of the detail page.
     * @return The [SmartResponse] carrying the parsed page payload.
     */
    private suspend fun fetchPage(
        language: String,
        compactId: String
    ): SmartResponse<PrimeVideoPageResponse> =
        client.get(
            url = "$PRIME_VIDEO_BASE_URL/-/$language/detail/$compactId" +
                "?dvWebAppClientVersion=$CLIENT_VERSION",
            cacheKey = "prime_video:detail:$language:$compactId",
            ttl = ttl,
            headers = pageHeaders(language)
        )

    /**
     * Fetches one page of episode cards through the `getDetailWidgets` endpoint.
     *
     * The request goes through [widgetClient], whose Ktor client never follows redirects:
     * the endpoint's bot check answers the shared client with a redirect loop, while the
     * redirect-free client negotiates the JSON payload. The cache key carries the page index
     * rather than the rotating token so the stale fallback can serve the last good page.
     *
     * @param language The page language of the country.
     * @param pageTitleId The GTI of the season page, sent as `titleID`.
     * @param pageIndex The index of the widget page within the season pagination.
     * @param token The `NextPage` widget token of the previous page.
     * @return The [SmartResponse] carrying the widget payload.
     */
    private suspend fun fetchWidgets(
        language: String,
        pageTitleId: String,
        pageIndex: Int,
        token: String
    ): SmartResponse<PrimeVideoWidgetsResponse> {
        val widgets = "[{\"widgetType\":\"EpisodeList\",\"widgetToken\":\"$token\"}]"
        return widgetClient.get(
            url = "$PRIME_VIDEO_BASE_URL/api/getDetailWidgets?titleID=$pageTitleId" +
                "&widgets=${URLEncoder.encode(widgets, StandardCharsets.UTF_8)}",
            cacheKey = "prime_video:widgets:$language:$pageTitleId:$pageIndex",
            ttl = ttl,
            headers = pageHeaders(language)
        )
    }

    /**
     * Builds the headers of the Prime Video web endpoints.
     *
     * @param language The page language sent as `Accept-Language`.
     * @return The request headers of the platform.
     */
    private fun pageHeaders(language: String): Map<String, String> =
        mapOf(
            HttpHeaders.Accept to ContentType.Application.Json.toString(),
            HttpHeaders.AcceptLanguage to language,
            HttpHeaders.UserAgent to USER_AGENT,
            "x-requested-with" to "WebAppSPA"
        )

    /**
     * Finds the `NextPage` widget token of an episode list actions block.
     *
     * @param actions The `actions` object carrying the pagination entries.
     * @return The next page token, or `null` when the list is exhausted.
     */
    private fun nextPageToken(actions: PrimeVideoEpisodeActions?): String? =
        actions?.pagination
            ?.firstOrNull { it.tokenType == "NextPage" }
            ?.token

    /**
     * Parses a localized Prime Video release date into a UTC [ZonedDateTime].
     *
     * The date is rendered in the page language (`28 mai 2018`, `May 28, 2018`...), so the
     * formatters of that language are tried first, then the formatters of the other supported
     * languages as a fallback.
     *
     * @param raw The raw release date string of the platform.
     * @param language The page language the date was rendered in.
     * @return The parsed date at midnight UTC, or `null` when it cannot be parsed.
     */
    private fun parseReleaseDate(raw: String?, language: String): ZonedDateTime? {
        val value = raw?.trim()
            ?.takeIf(String::isNotEmpty)
            ?: return null
        return releaseDateFormatters(language)
            .firstNotNullOfOrNull { formatter ->
                runCatching { LocalDate.parse(value, formatter) }
                    .getOrNull()
                    ?.atStartOfDay(ZoneOffset.UTC)
            }
    }

    /**
     * Returns the release date formatters of a page language, completed by the fallback ones.
     *
     * @param language The page language the dates are rendered in.
     * @return The [DateTimeFormatter] list to try, in order.
     */
    private fun releaseDateFormatters(language: String): List<DateTimeFormatter> =
        releaseDateFormatters.getOrPut(language) {
            val locale = when (language) {
                "fr" -> java.util.Locale.FRENCH
                "de" -> java.util.Locale.GERMAN
                "pl" -> java.util.Locale.forLanguageTag("pl")
                "ca" -> java.util.Locale.forLanguageTag("ca")
                else -> java.util.Locale.ENGLISH
            }
            val patterns = when (language) {
                "fr" -> listOf("d MMMM uuuu", "d MMM uuuu")
                "de" -> listOf("d. MMMM uuuu", "d. MMM uuuu", "d MMMM uuuu")
                "pl" -> listOf("d MMMM uuuu", "d MMM uuuu", "dd.MM.yyyy", "d.MM.yyyy")
                else -> listOf("MMMM d, uuuu", "MMM d, uuuu", "d MMMM uuuu", "d MMM uuuu")
            }
            patterns.map { DateTimeFormatter.ofPattern(it, locale) } +
                PRIME_VIDEO_FALLBACK_DATE_FORMATTERS
        }

    /**
     * Converts a harvested episode card into a platform episode representation.
     *
     * Applies the release filters of the platform: upcoming and unlaunched cards are rejected,
     * releases are kept only when they are dubbed or subtitled in the language of the target
     * [country], and every resolvable audio track becomes an audio locale of the release.
     *
     * @param anime The parent [PlatformAnime] instance resolved for this episode.
     * @param show The harvested [PvShowData] the episode belongs to.
     * @param seasonNumber The number of the season the card was harvested from.
     * @param country Target country distribution.
     * @param language The page language the show was harvested in.
     * @return The normalized [PlatformEpisode], or `null` when the release is filtered out.
     * @throws MissingAudioLocaleException If the release carries no resolvable audio locale.
     */
    private fun PvEpisodeCard.toPlatformEpisode(
        anime: PlatformAnime,
        show: PvShowData,
        seasonNumber: Int,
        country: Country,
        language: String
    ): PlatformEpisode? {
        if (isUpcoming || !isLaunched)
            return null

        val releaseDateTime = parseReleaseDate(releaseDate, language) ?: return null
        val episodeUrl = url ?: return null

        val audioLanguages = audioTracks.mapNotNull(::primeVideoTrackLanguage)
        val audioLocales = audioLanguages.mapNotNull { primeVideoAudioLocale(it, country) }
            .distinct()
        val targetLanguage = primeVideoPageLanguage(country)
        val hasCountryAudio = audioLanguages.contains(targetLanguage)
        val hasCountrySubtitle = subtitles.mapNotNull(::primeVideoTrackLanguage)
            .contains(targetLanguage)

        if (!hasCountryAudio && !hasCountrySubtitle)
            return null

        if (audioLocales.isEmpty())
            throw MissingAudioLocaleException(
                episodeId = gti,
                episodeName = title,
                languages = audioTracks,
                country = country
            )

        val number = episodeNumber ?: if (show.isMovie)
            1
        else
            -1
        val episodeType = when {
            show.isMovie -> EpisodeType.FILM
            number < 0 -> EpisodeType.SPECIAL
            else -> EpisodeType.EPISODE
        }

        val resolvedSeason = if (show.isMovie)
            1
        else
            seasonNumber

        return PlatformEpisode(
            anime = anime,
            id = compactGti ?: gti,
            image = imageUrl ?: show.bannerImage.orEmpty(),
            releaseDateTime = releaseDateTime,
            season = resolvedSeason,
            number = number,
            episodeType = episodeType,
            duration = durationSeconds ?: 0L,
            url = episodeUrl,
            audioLocales = audioLocales,
            uncensored = false,
            localizations = listOf(
                PlatformEpisodeLocalization(
                    country = country,
                    title = title.sanitizeText(),
                    description = synopsis.sanitizeText()
                )
            )
        )
    }
}
