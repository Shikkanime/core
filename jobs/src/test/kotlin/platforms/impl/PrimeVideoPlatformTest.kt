package fr.shikkanime.jobs.platforms.impl

import fr.shikkanime.database.builders.impl.TrackedShowMockKBuilder
import fr.shikkanime.database.services.TrackedShowService
import fr.shikkanime.jobs.SmartHttpClient
import fr.shikkanime.jobs.platforms.models.PlatformEpisode
import fr.shikkanime.models.*
import io.ktor.client.*
import io.ktor.client.engine.mock.*
import io.ktor.client.plugins.contentnegotiation.*
import io.ktor.client.request.*
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import io.mockk.every
import io.mockk.impl.annotations.MockK
import io.mockk.junit5.MockKExtension
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import java.io.File
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlin.test.*
import kotlin.time.Duration

@ExtendWith(MockKExtension::class)
@DisplayName("tests for PrimeVideoPlatform")
class PrimeVideoPlatformTest {
    private companion object {
        const val SHOW_ID = "0SHOWCOMPACTID000000000000"
        const val SEASON_2_ID = "0SEASON2COMPACTID00000000000"
        const val EMPTY_PAGE = """{"body":{}}"""
        const val EMPTY_WIDGETS = """{"widgets":{}}"""

        val WIDGET_TOKEN_REGEX = Regex("""widgetToken%22%3A%22([^%]+)""")

        fun compactId(key: String): String =
            "0${key.uppercase()}COMPACTID000000000000"
    }

    @MockK(relaxed = true) private lateinit var trackedShowService: TrackedShowService

    /**
     * Builds a [SmartHttpClient] backed by a mock engine routing the Prime Video endpoints.
     *
     * The detail endpoint answers with the page payload registered for the requested compact
     * identifier and the `getDetailWidgets` endpoint with the widget payloads registered per
     * widget token.
     *
     * @param pages The page payloads indexed by compact detail identifier.
     * @param widgets The widget payloads indexed by widget token.
     * @param onRequest Callback observing every outgoing request before the answer is produced.
     * @return The [SmartHttpClient] under test.
     * @see [SmartHttpClient]
     */
    private fun smartHttpClient(
        pages: Map<String, String> = emptyMap(),
        widgets: Map<String, String> = emptyMap(),
        onRequest: (HttpRequestData) -> Unit = {}
    ): SmartHttpClient =
        SmartHttpClient(
            client = HttpClient(
                MockEngine { request ->
                    onRequest(request)
                    val url = request.url.toString()
                    val body = when {
                        "/api/getDetailWidgets" in url -> {
                            val token = WIDGET_TOKEN_REGEX.find(url)
                                ?.groupValues
                                ?.get(1)
                            widgets[token] ?: EMPTY_WIDGETS
                        }
                        "/detail/" in url -> {
                            val compactId = url.substringAfter("/detail/")
                                .substringBefore("?")
                            pages[compactId] ?: EMPTY_PAGE
                        }
                        else -> EMPTY_PAGE
                    }
                    respond(
                        content = body,
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "application/json")
                    )
                }
            ) {
                install(ContentNegotiation) {
                    json(Json { ignoreUnknownKeys = true })
                }
            },
            responseDumpDir = File("build/test-http-dumps")
        )

    /**
     * Builds the [PrimeVideoPlatform] under test.
     *
     * @param client The [SmartHttpClient] serving the Prime Video payloads.
     * @param countries The configured target countries of the platform.
     * @param showIds The tracked show identifiers of the platform.
     * @param thumbnails The configured portrait posters indexed by show identifier.
     * @return The [PrimeVideoPlatform] under test.
     * @see [PrimeVideoPlatform]
     */
    private fun platform(
        client: SmartHttpClient,
        countries: Set<Country> = setOf(Country.FR),
        showIds: Set<String>? = setOf(SHOW_ID),
        thumbnails: Map<String, String> = emptyMap()
    ): PrimeVideoPlatform =
        PrimeVideoPlatform(
            client = client,
            trackedShowService = trackedShowService,
            ttl = Duration.ZERO,
            countries = countries,
            showIdsOverride = showIds,
            thumbnails = thumbnails
        )

    /**
     * Harvests the episodes of the platform, leaving the change flag aside.
     *
     * @param client The [SmartHttpClient] serving the Prime Video payloads.
     * @param countries The configured target countries of the platform.
     * @param showIds The tracked show identifiers of the platform.
     * @param thumbnails The configured portrait posters indexed by show identifier.
     * @return The harvested [PlatformEpisode] list.
     * @see [PrimeVideoPlatform.fetchLatestEpisodes]
     */
    private suspend fun harvest(
        client: SmartHttpClient,
        countries: Set<Country> = setOf(Country.FR),
        showIds: Set<String> = setOf(SHOW_ID),
        thumbnails: Map<String, String> = emptyMap()
    ): List<PlatformEpisode> =
        platform(client, countries, showIds, thumbnails)
            .fetchLatestEpisodes()
            .data

    /**
     * Builds the JSON payload of a series detail page with two inline episodes.
     *
     * @param extraEpisode The key of an extra episode fixture to append, `null` for none.
     * @return The serialized page payload.
     */
    private fun seriesPage(
        extraEpisode: String? = null,
        header: String = seriesHeader()
    ): String =
        """{"body":{"atf":{"state":${atfState(header = header, seasons = "{}")}},"btf":{"state":${btfState(
            episodes = episodeEntities("episode1", "episode2") +
                (extraEpisode?.let { "," + episodeEntities(it) }
                    .orEmpty()),
            selves = selves("episode1", "episode2") +
                (extraEpisode?.let { "," + selves(it) }
                    .orEmpty()),
            metadatas = metadatas("episode1", "episode2") +
                (extraEpisode?.let { "," + metadatas(it) }
                    .orEmpty())
        )}}}}"""

    /**
     * Builds the JSON payload of a series detail page listing two seasons.
     *
     * @return The serialized page payload of the first season.
     */
    private fun seriesPageWithSeasons(): String =
        """{"body":{"atf":{"state":${atfState(
            seasons = """{"key":[${seasonEntry("amzn1.dv.gti.season1", SHOW_ID, 1, true)},""" +
                """${seasonEntry("amzn1.dv.gti.season2", SEASON_2_ID, 2, false)}]}"""
        )}},"btf":{"state":${btfState(
            episodes = episodeEntities("episode1"),
            selves = selves("episode1"),
            metadatas = metadatas("episode1")
        )}}}}"""

    /**
     * Builds the JSON payload of the second season detail page.
     *
     * @return The serialized page payload.
     */
    private fun seasonTwoPage(): String =
        """{"body":{"atf":{"state":${atfState(
            pageTitleId = "amzn1.dv.gti.season2",
            seasons = "{}"
        )}},"btf":{"state":${btfState(
            pageTitleId = "amzn1.dv.gti.season2",
            episodes = episodeEntities("season2episode"),
            selves = selves("season2episode", number = 2),
            metadatas = metadatas("season2episode")
        )}}}}"""

    /**
     * Builds the JSON payload of a series detail page with one paginated episode card.
     *
     * @return The serialized page payload.
     */
    private fun seriesPageWithPagination(): String =
        """{"body":{"atf":{"state":${atfState(seasons = "{}")}},"btf":{"state":${btfState(
            episodes = episodeEntities("episode1"),
            selves = selves("episode1"),
            metadatas = metadatas("episode1"),
            pagination = """[{"token":"NEXT_PAGE_TOKEN","tokenType":"NextPage","text":{"string":"Page suivante"}}]"""
        )}}}}"""

    /**
     * Builds the JSON payload of a `getDetailWidgets` response with two episode cards.
     *
     * @return The serialized widget payload.
     */
    private fun widgetsPage(): String =
        """{"widgets":{"episodeList":{"episodes":[${widgetItem("episode2")},""" +
            """${widgetItem("episode3", number = 3)}],"actions":{"pagination":[]}}}}"""

    /**
     * Builds the JSON payload of a movie detail page.
     *
     * @return The serialized page payload.
     */
    private fun moviePage(): String =
        """{"body":{"atf":{"state":${atfState(
            pageTitleId = "amzn1.dv.gti.movie1",
            header = movieHeader(),
            seasons = "{}"
        )}},"btf":{"state":${btfState(
            pageTitleId = "amzn1.dv.gti.movie1",
            episodes = "",
            selves = "",
            metadatas = ""
        )}}}}"""

    private fun atfState(
        pageTitleId: String = "amzn1.dv.gti.season1",
        header: String = seriesHeader(),
        seasons: String
    ): String =
        """{"pageTitleId":"$pageTitleId","detail":{"headerDetail":{"$pageTitleId":$header}},"seasons":$seasons}"""

    private fun seriesHeader(
        ratingBadgeId: String? = null,
        genres: List<Pair<String, String>> = emptyList()
    ): String {
        val ratingJson = ratingBadgeId?.let {
            ""","ratingBadge":{"id":"$it","displayText":"$it"}"""
        }
            .orEmpty()
        val genresJson = genres.joinToString(",") { (id, text) ->
            """{"id":"$id","text":"$text"}"""
        }
        return """{"title":"Boruto - Naruto Next Generations",""" +
            """"parentTitle":"Boruto - Naruto Next Generations",""" +
            """"synopsis":"La suite de Naruto.","entityType":"TV Show","titleType":"season",""" +
            """"seasonNumber":1,"genres":[$genresJson]$ratingJson,""" +
            """"images":{"covershot":"https://m.media-amazon.com/images/covershot.jpg",""" +
            """"heroshot":"https://m.media-amazon.com/images/heroshot.jpg",""" +
            """"packshot":"https://m.media-amazon.com/images/packshot.jpg",""" +
            """"titleLogo":"https://m.media-amazon.com/images/titlelogo.png"}}"""
    }

    private fun movieHeader(): String =
        """{"title":"One Piece Film : Red","synopsis":"Le film.","entityType":"Movie","titleType":"movie",""" +
            """"duration":6637,"releaseDate":"10 août 2022",""" +
            """"audioTracks":["Français","日本語"],"subtitles":["Français"],""" +
            """"images":{"covershot":"https://m.media-amazon.com/images/movie.png"}}"""

    private fun seasonEntry(
        seasonId: String,
        link: String,
        number: Int,
        selected: Boolean
    ): String =
        """{"seasonId":"$seasonId","seasonLink":"/-/fr/detail/$link?ref_=atv_dp_season_select_s$number",""" +
            """"displayName":"Saison $number","sequenceNumber":$number,"isSelected":$selected}"""

    private fun btfState(
        pageTitleId: String = "amzn1.dv.gti.season1",
        episodes: String,
        selves: String,
        metadatas: String,
        pagination: String = "[]"
    ): String =
        """{"pageTitleId":"$pageTitleId","detail":{"detail":{$episodes}},"self":{$selves},""" +
            """"metadata":{$metadatas},"episodeList":{"actions":{"pagination":$pagination}}}"""

    private fun episodeEntities(vararg keys: String): String =
        keys.joinToString(",") { "\"amzn1.dv.gti.$it\":${episodeEntity(it)}" }

    private fun selves(vararg keys: String, number: Int? = null): String =
        keys.joinToString(",") { key ->
            val episodeNumber = number ?: key.removePrefix("episode")
                .toIntOrNull() ?: 1
            """"amzn1.dv.gti.$key":{"compactGTI":"0${key.uppercase()}COMPACTID000000000000",""" +
                """"gti":"amzn1.dv.gti.$key","isLaunched":true,""" +
                """"link":"/-/fr/detail/0${key.uppercase()}COMPACTID000000000000?ref_=atv_dp",""" +
                """"sequenceNumber":$episodeNumber,"titleType":"episode"}"""
        }

    private fun metadatas(vararg keys: String): String =
        keys.joinToString(",") { key ->
            val metadata = when (key) {
                "upcomingEpisode" ->
                    """"traits":["Upcoming"],"upcomingSynopsis":"Bientôt disponible.""""
                else -> """"traits":[]"""
            }
            """"amzn1.dv.gti.$key":{$metadata}"""
        }

    private fun episodeEntity(key: String): String =
        when (key) {
            "germanOnlyEpisode" -> episodeJson(
                key, number = 3, audio = """["Deutsch","日本語"]""",
                subtitles = """["Deutsch"]"""
            )
            "subtitleOnlyEpisode" -> episodeJson(
                key, number = 3, audio = """["日本語"]""",
                subtitles = """["Français [CC]"]"""
            )
            "upcomingEpisode" -> episodeJson(key, number = 4)
            "badDateEpisode" -> episodeJson(key, number = 5, releaseDate = "date inconnue")
            "germanEpisode" -> episodeJson(
                key, number = 4, audio = """["Deutsch","日本語"]""",
                subtitles = """["Deutsch [CC]"]"""
            )
            "season2episode" -> episodeJson(key, number = 2, releaseDate = "4 juin 2018")
            else -> episodeJson(
                key,
                number = key.removePrefix("episode")
                    .toIntOrNull() ?: 1,
                releaseDate = if (key == "episode2")
                    "4 juin 2018"
                else
                    "28 mai 2018"
            )
        }

    private fun episodeJson(
        key: String,
        number: Int,
        releaseDate: String = "28 mai 2018",
        audio: String = """["Français","Français [Audiodescription]","日本語"]""",
        subtitles: String = """["Français [CC]","English [auto]"]"""
    ): String =
        """{"title":"Episode $number","synopsis":"Synopsis $number.","titleType":"episode",""" +
            """"episodeNumber":$number,"duration":1430,"releaseDate":"$releaseDate",""" +
            """"audioTracks":$audio,"subtitles":$subtitles,""" +
            """"images":{"covershot":"https://m.media-amazon.com/images/S/pv-target-images/$key.png"}}"""

    private fun widgetItem(key: String, number: Int = 2): String =
        """{"detail":{"catalogId":"amzn1.dv.gti.$key","titleType":"episode","title":"Episode $number",""" +
            """"synopsis":"Synopsis $number.","episodeNumber":$number,"duration":1430,""" +
            """"releaseDate":"4 juin 2018","audioTracks":["Français","日本語"],""" +
            """"subtitles":["Français [CC]"],"images":{"covershot":"https://m.media-amazon.com/images/$key.png"}},""" +
            """"self":{"compactGTI":"0${key.uppercase()}COMPACTID000000000000",""" +
            """"link":"/-/fr/detail/0${key.uppercase()}COMPACTID000000000000?ref_=atv_dp",""" +
            """"sequenceNumber":$number,"isLaunched":true},"metadata":{"traits":[]}}"""

    @Nested
    @DisplayName("series harvest")
    inner class SeriesHarvest {

        @Test
        @DisplayName("should map the episodes of a season page")
        fun `should map the episodes of a season page`() =
            runTest {
                // Given
                val client = smartHttpClient(pages = mapOf(SHOW_ID to seriesPage()))

                // When
                val episodes = harvest(client)

                // Then
                assertEquals(2, episodes.size)
                val episode = episodes.single { it.number == 1 }
                assertEquals(SHOW_ID, episode.anime.id)
                assertEquals(Platform.PRIME_VIDEO, episode.platform)
                assertEquals(compactId("episode1"), episode.id)
                assertEquals(1, episode.season)
                assertEquals(EpisodeType.EPISODE, episode.episodeType)
                assertEquals(1430L, episode.duration)
                assertEquals(
                    "https://www.primevideo.com/-/fr/detail/${compactId("episode1")}?autoplay=1&t=0",
                    episode.url
                )
                assertEquals(
                    listOf(Locale.FR_FR, Locale.JA_JP)
                        .toSet(),
                    episode.audioLocales.toSet()
                )
                assertFalse(episode.uncensored)
                assertEquals(
                    "https://m.media-amazon.com/images/S/pv-target-images/" +
                        "episode1._UR1920,1080_.png",
                    episode.image
                )
                assertEquals(
                    ZonedDateTime.of(2018, 5, 28, 0, 0, 0, 0, ZoneOffset.UTC),
                    episode.releaseDateTime
                )
                assertEquals("Episode 1", episode.localizations
                        .single()
                        .title)
                assertEquals(
                    "Synopsis 1.",
                    episode.localizations.single().description
                )
            }

        @Test
        @DisplayName("should map the show images and localization")
        fun `should map the show images and localization`() =
            runTest {
                // Given
                val client = smartHttpClient(pages = mapOf(SHOW_ID to seriesPage()))

                // When
                val episodes = harvest(client)

                // Then
                val anime = episodes.first()
                        .anime
                assertEquals(
                    listOf(
                        ImageType.BANNER to
                            "https://m.media-amazon.com/images/covershot._UR1920,1080_.jpg",
                        ImageType.THUMBNAIL to
                            "https://m.media-amazon.com/images/" +
                                "packshot._UR3120,2340_CR780,0,1560,2340_.jpg",
                        ImageType.CAROUSEL to
                            "https://m.media-amazon.com/images/heroshot._UR1920,1080_.jpg",
                        ImageType.TITLE to "https://m.media-amazon.com/images/titlelogo.png"
                    ),
                    anime.images
                    .map { it.type to it.url }
                )
                val localization = anime.localizations.single()
                assertEquals(Country.FR, localization.country)
                assertEquals(Locale.FR_FR, localization.locale)
                assertEquals("Boruto - Naruto Next Generations", localization.title)
                assertEquals("La suite de Naruto.", localization.description)
            }

        @Test
        @DisplayName("should normalize the image URLs to canonical CDN dimensions")
        fun `should normalize the image urls to canonical cdn dimensions`() =
            runTest {
                // Given
                val header = """{"title":"Show","synopsis":"S.","entityType":"TV Show",""" +
                    """"titleType":"season","seasonNumber":1,""" +
                    """"images":{"packshot":"https://m.media-amazon.com/images/S/""" +
                    """pv-target-images/poster4x3.jpg","titleshot":"",""" +
                    """"titleLogo":"https://m.media-amazon.com/images/S/pv-target-images/logo.png"}}"""
                val packshotEpisode = """{"title":"Episode 1","synopsis":"S.","titleType":"episode",""" +
                    """"episodeNumber":1,"duration":1430,"releaseDate":"28 mai 2018",""" +
                    """"audioTracks":["Français","日本語"],"subtitles":["Français [CC]"],""" +
                    """"images":{"packshot":"https://m.media-amazon.com/images/S/""" +
                    """pv-target-images/ep4x3.png","titleshot":"https://cdn.example.com/x.jpg"}}"""
                val page = """{"body":{"atf":{"state":${atfState(seasons = "{}", header = header)}}""" +
                    ""","btf":{"state":${btfState(
                        episodes = """"amzn1.dv.gti.packshotEpisode":$packshotEpisode""",
                        selves = selves("packshotEpisode"),
                        metadatas = metadatas("packshotEpisode")
                    )}}}}"""
                val client = smartHttpClient(pages = mapOf(SHOW_ID to page))

                // When
                val episodes = harvest(client)

                // Then
                val anime = episodes.first()
                        .anime
                assertEquals(
                    listOf(
                        ImageType.THUMBNAIL to
                            "https://m.media-amazon.com/images/S/pv-target-images/" +
                                "poster4x3._UR3120,2340_CR780,0,1560,2340_.jpg",
                        ImageType.TITLE to
                            "https://m.media-amazon.com/images/S/pv-target-images/logo.png"
                    ),
                    anime.images
                    .map { it.type to it.url }
                )
                assertEquals(
                    "https://m.media-amazon.com/images/S/pv-target-images/" +
                        "ep4x3._UR1920,1440_CR0,180,1920,1080_.png",
                    episodes.single().image
                )
            }

        @Test
        @DisplayName("should prefer the configured portrait poster over the packshot crop")
        fun `should prefer the configured portrait poster`() =
            runTest {
                // Given
                val client = smartHttpClient(pages = mapOf(SHOW_ID to seriesPage()))
                val thumbnails = mapOf(
                    SHOW_ID to "https://images-eu.ssl-images-amazon.com/images/S/" +
                        "pv-target-images/poster2x3.png"
                )

                // When
                val episodes = harvest(client, thumbnails = thumbnails)

                // Then
                assertEquals(
                    "https://images-eu.ssl-images-amazon.com/images/S/" +
                        "pv-target-images/poster2x3._UR1560,2340_.png",
                    episodes.first()
                        .anime
                        .images
                        .single { it.type == ImageType.THUMBNAIL }.url
                )
            }

        @Test
        @DisplayName("should leave non-Amazon and already transformed image URLs unchanged")
        fun `should leave foreign image urls unchanged`() =
            runTest {
                // Given
                val header = """{"title":"Show","synopsis":"S.","entityType":"TV Show",""" +
                    """"titleType":"season","seasonNumber":1,""" +
                    """"images":{"covershot":"https://cdn.example.com/cover.jpg",""" +
                    """"packshot":"https://m.media-amazon.com/images/S/pv-target-images/""" +
                    """poster._UR2000,3000_CLs%7C2000,3000%7C_.jpg"}}"""
                val page = """{"body":{"atf":{"state":${atfState(seasons = "{}", header = header)}}""" +
                    ""","btf":{"state":${btfState(
                        episodes = episodeEntities("episode1"),
                        selves = selves("episode1"),
                        metadatas = metadatas("episode1")
                    )}}}}"""
                val client = smartHttpClient(pages = mapOf(SHOW_ID to page))

                // When
                val episodes = harvest(client)

                // Then
                assertEquals(
                    listOf(
                        ImageType.BANNER to "https://cdn.example.com/cover.jpg",
                        ImageType.THUMBNAIL to
                            "https://m.media-amazon.com/images/S/pv-target-images/" +
                                "poster._UR2000,3000_CLs%7C2000,3000%7C_.jpg"
                    ),
                    episodes.first()
                        .anime
                        .images
                    .map { it.type to it.url }
                )
            }

        @Test
        @DisplayName("should harvest the episodes of every season")
        fun `should harvest the episodes of every season`() =
            runTest {
                // Given
                val client = smartHttpClient(
                    pages = mapOf(
                        SHOW_ID to seriesPageWithSeasons(),
                        SEASON_2_ID to seasonTwoPage()
                    )
                )

                // When
                val episodes = harvest(client)

                // Then
                assertEquals(setOf(1, 2), episodes.map(PlatformEpisode::season)
                        .toSet())
                assertEquals(2, episodes.size)
                assertEquals(
                    2,
                    episodes.single { it.season == 2 }.number
                )
            }

        @Test
        @DisplayName("should paginate the episode cards through getDetailWidgets")
        fun `should paginate the episode cards through get detail widgets`() =
            runTest {
                // Given
                val requestedUrls = mutableListOf<String>()
                val client = smartHttpClient(pages = mapOf(SHOW_ID to seriesPageWithPagination()))
                val platform = platform(client)
                platform.widgetClient = smartHttpClient(
                    widgets = mapOf("NEXT_PAGE_TOKEN" to widgetsPage()),
                    onRequest = { requestedUrls += it.url.toString() }
                )

                // When
                val episodes = platform.fetchLatestEpisodes().data

                // Then
                assertEquals(3, episodes.size)
                assertTrue(requestedUrls.any { "/api/getDetailWidgets" in it })
                assertTrue(
                    requestedUrls.any {
                        "/api/getDetailWidgets" in it && "titleID=" in it
                    }
                )
            }

        @Test
        @DisplayName("should report no change when the payloads are identical")
        fun `should report no change when the payloads are identical`() =
            runTest {
                // Given
                val client = smartHttpClient(pages = mapOf(SHOW_ID to seriesPage()))
                val platform = platform(client)

                // When
                val first = platform.fetchLatestEpisodes()
                val second = platform.fetchLatestEpisodes()

                // Then
                assertTrue(first.hasChanged)
                assertFalse(second.hasChanged)
                assertEquals(first.data, second.data)
            }
    }

    @Nested
    @DisplayName("movie harvest")
    inner class MovieHarvest {

        @Test
        @DisplayName("should map a movie as a single film episode")
        fun `should map a movie as a single film episode`() =
            runTest {
                // Given
                val client = smartHttpClient(pages = mapOf(SHOW_ID to moviePage()))

                // When
                val episodes = harvest(client)

                // Then
                assertEquals(1, episodes.size)
                val episode = episodes.single()
                assertEquals(EpisodeType.FILM, episode.episodeType)
                assertEquals(1, episode.season)
                assertEquals(1, episode.number)
                assertEquals(6637L, episode.duration)
                assertEquals(
                    "One Piece Film : Red",
                    episode.localizations
                        .single()
                        .title
                )
            }
    }

    @Nested
    @DisplayName("release filters")
    inner class ReleaseFilters {

        @Test
        @DisplayName("should drop episodes without audio nor subtitle for the country")
        fun `should drop episodes without audio nor subtitle for the country`() =
            runTest {
                // Given
                val client = smartHttpClient(
                    pages = mapOf(SHOW_ID to seriesPage(extraEpisode = "germanOnlyEpisode"))
                )

                // When
                val episodes = harvest(client)

                // Then
                assertEquals(listOf(1, 2), episodes.map(PlatformEpisode::number))
            }

        @Test
        @DisplayName("should keep an episode subtitled but not dubbed in the country language")
        fun `should keep an episode subtitled but not dubbed in the country language`() =
            runTest {
                // Given
                val client = smartHttpClient(
                    pages = mapOf(SHOW_ID to seriesPage(extraEpisode = "subtitleOnlyEpisode"))
                )

                // When
                val episodes = harvest(client)

                // Then
                val episode = episodes.single { it.number == 3 }
                assertEquals(listOf(Locale.JA_JP), episode.audioLocales)
            }

        @Test
        @DisplayName("should drop upcoming and unlaunched episodes")
        fun `should drop upcoming and unlaunched episodes`() =
            runTest {
                // Given
                val client = smartHttpClient(
                    pages = mapOf(SHOW_ID to seriesPage(extraEpisode = "upcomingEpisode"))
                )

                // When
                val episodes = harvest(client)

                // Then
                assertEquals(2, episodes.size)
            }

        @Test
        @DisplayName("should keep an episode with an unparseable release date out")
        fun `should keep an episode with an unparseable release date out`() =
            runTest {
                // Given
                val client = smartHttpClient(
                    pages = mapOf(SHOW_ID to seriesPage(extraEpisode = "badDateEpisode"))
                )

                // When
                val episodes = harvest(client)

                // Then
                assertEquals(2, episodes.size)
            }

        @Test
        @DisplayName("should resolve the German audio locale for the German distribution")
        fun `should resolve the german audio locale for the german distribution`() =
            runTest {
                // Given
                val client = smartHttpClient(
                    pages = mapOf(SHOW_ID to seriesPage(extraEpisode = "germanEpisode"))
                )

                // When
                val episodes = harvest(client, countries = setOf(Country.DE))

                // Then
                val episode = episodes.single { it.number == 4 }
                assertEquals(listOf(Locale.DE_DE, Locale.JA_JP)
                        .toSet(), episode.audioLocales.toSet())
                assertEquals(Country.DE, episode.localizations
                        .single()
                        .country)
            }

        @Test
        @DisplayName("should harvest age rating, genres, and url")
        fun `should harvest age rating genres and url`() =
            runTest {
                // Given
                val header = seriesHeader(
                    ratingBadgeId = "16+",
                    genres = listOf(
                        "av_genre_anime" to "Anime",
                        "av_genre_action" to "Action",
                        "av_genre_fantasy" to "Fantastique",
                        "av_genre_horror" to "Horreur"
                    )
                )
                val client = smartHttpClient(pages = mapOf(SHOW_ID to seriesPage(header = header)))

                // When
                val anime = harvest(client)
                        .first()
                        .anime

                // Then
                assertEquals(AgeRating.AGE_16, anime.ageRating)
                assertEquals("https://www.primevideo.com/-/fr/detail/$SHOW_ID", anime.url)
                assertEquals(setOf(Genre.ACTION, Genre.FANTASY, Genre.HORROR), anime.genres)
            }
    }

    @Nested
    @DisplayName("tests for database-backed tracked shows")
    inner class DatabaseTrackedShowsTests {
        @Test
        @DisplayName("should harvest newly added enabled show and stamp lastDetectedAt")
        fun `should harvest newly added enabled show and stamp lastDetectedAt`() =
            runTest {
                // Given
                val firstShow = TrackedShowMockKBuilder {
                    platform = Platform.PRIME_VIDEO
                    platformId = SHOW_ID
                    enabled = true
                }
                    .build()
                val secondShow = TrackedShowMockKBuilder {
                    platform = Platform.PRIME_VIDEO
                    platformId = SEASON_2_ID
                    enabled = true
                }
                    .build()
                var tracked = listOf(firstShow)
                every {
                    trackedShowService.findAllEnabledByPlatform(Platform.PRIME_VIDEO)
                } answers { tracked }
                every {
                    trackedShowService.updateLastDetectedAt(Platform.PRIME_VIDEO, any(), any())
                } returns 1

                val client = smartHttpClient(
                    pages = mapOf(
                        SHOW_ID to seriesPage(),
                        SEASON_2_ID to seasonTwoPage()
                    )
                )
                val platform = platform(client = client, showIds = null)

                // When
                val firstHarvest = platform.fetchLatestEpisodes()
                tracked = listOf(firstShow, secondShow)
                val secondHarvest = platform.fetchLatestEpisodes()

                // Then
                assertEquals(true, firstHarvest.hasChanged)
                assertEquals(2, firstHarvest.data.size)
                assertEquals(true, secondHarvest.hasChanged)
                assertEquals(3, secondHarvest.data.size)
                verify(atLeast = 1) {
                    trackedShowService.updateLastDetectedAt(
                        Platform.PRIME_VIDEO,
                        match { SHOW_ID in it && SEASON_2_ID in it },
                        any()
                    )
                }
            }

        @Test
        @DisplayName("should stop fetching disabled shows without flagging a change")
        fun `should stop fetching disabled shows without flagging a change`() =
            runTest {
                // Given
                val firstShow = TrackedShowMockKBuilder {
                    platform = Platform.PRIME_VIDEO
                    platformId = SHOW_ID
                    enabled = true
                }
                    .build()
                val secondShow = TrackedShowMockKBuilder {
                    platform = Platform.PRIME_VIDEO
                    platformId = SEASON_2_ID
                    enabled = true
                }
                    .build()
                var tracked = listOf(firstShow, secondShow)
                val requestedUrls = mutableListOf<String>()
                every {
                    trackedShowService.findAllEnabledByPlatform(Platform.PRIME_VIDEO)
                } answers { tracked }

                val client = smartHttpClient(
                    pages = mapOf(
                        SHOW_ID to seriesPage(),
                        SEASON_2_ID to seasonTwoPage()
                    ),
                    onRequest = { requestedUrls += it.url.toString() }
                )
                val platform = platform(client = client, showIds = null)

                // When
                platform.fetchLatestEpisodes()
                requestedUrls.clear()
                tracked = listOf(firstShow)
                val afterDisable = platform.fetchLatestEpisodes()

                // Then
                assertEquals(false, afterDisable.hasChanged)
                assertEquals(2, afterDisable.data.size)
                assertTrue(requestedUrls.none { SEASON_2_ID in it })
            }

        @Test
        @DisplayName("should skip HTTP requests when database has no enabled shows")
        fun `should skip HTTP requests when database has no enabled shows`() =
            runTest {
                // Given
                val requestedUrls = mutableListOf<String>()
                every {
                    trackedShowService.findAllEnabledByPlatform(Platform.PRIME_VIDEO)
                } returns emptyList()

                val client = smartHttpClient(onRequest = { requestedUrls += it.url.toString() })
                val platform = platform(client = client, showIds = null)

                // When
                val harvest = platform.fetchLatestEpisodes()

                // Then
                assertEquals(false, harvest.hasChanged)
                assertTrue(harvest.data.isEmpty())
                assertTrue(requestedUrls.isEmpty())
            }
    }

}
