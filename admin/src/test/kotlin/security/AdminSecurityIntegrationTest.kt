package fr.shikkanime.admin.security

import com.auth0.jwt.algorithms.Algorithm
import fr.shikkanime.admin.controllers.AnimeController
import fr.shikkanime.admin.controllers.EpisodeController
import fr.shikkanime.admin.controllers.ImageController
import fr.shikkanime.admin.controllers.UserController
import fr.shikkanime.admin.dtos.user.AdminAuthDto
import fr.shikkanime.admin.dtos.user.AdminUserDto
import fr.shikkanime.admin.usecases.AnimeImageUseCase
import fr.shikkanime.admin.usecases.EpisodeReleaseDateUseCase
import fr.shikkanime.admin.usecases.FindAnimeDetailUseCase
import fr.shikkanime.admin.usecases.FindEpisodeDetailUseCase
import fr.shikkanime.admin.usecases.FindLatestEpisodesUseCase
import fr.shikkanime.admin.usecases.LoginAdminUserUseCase
import fr.shikkanime.admin.webApp
import fr.shikkanime.core.pagination.Page
import fr.shikkanime.database.builders.impl.ImageMockKBuilder
import fr.shikkanime.database.builders.impl.UserMockKBuilder
import fr.shikkanime.database.services.AnimeService
import fr.shikkanime.database.services.EpisodeService
import fr.shikkanime.database.services.ImageService
import fr.shikkanime.database.services.UserService
import fr.shikkanime.ktor.ControllerBinder
import fr.shikkanime.ktor.configureDefaultModules
import fr.shikkanime.ktor.configureSwaggerRoute
import fr.shikkanime.ktor.defaultJson
import fr.shikkanime.ktor.pagination.PageDto
import fr.shikkanime.ktor.security.InMemoryRefreshTokenStore
import fr.shikkanime.ktor.security.JwtConfig
import fr.shikkanime.ktor.security.JwtTokenService
import fr.shikkanime.ktor.security.RefreshTokenService
import fr.shikkanime.ktor.security.TokenPair
import fr.shikkanime.media.cache.ImageProxyConfig
import fr.shikkanime.media.cache.ImageProxyService
import fr.shikkanime.media.cache.ImageSourceFetcher
import fr.shikkanime.models.ImageType
import fr.shikkanime.models.UserRole
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.client.statement.readRawBytes
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.routing.routing
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import io.mockk.every
import io.mockk.impl.annotations.MockK
import io.mockk.junit5.MockKExtension
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.cbor.Cbor
import kotlinx.serialization.decodeFromByteArray
import kotlinx.serialization.protobuf.ProtoBuf
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.junit.jupiter.api.io.TempDir
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.nio.file.Path
import javax.imageio.ImageIO
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.uuid.Uuid

@ExtendWith(MockKExtension::class)
@DisplayName("end-to-end security integration tests for the admin application")
class AdminSecurityIntegrationTest {
    @MockK private lateinit var loginAdminUseCase: LoginAdminUserUseCase
    @MockK private lateinit var userService: UserService
    @MockK private lateinit var animeService: AnimeService
    @MockK private lateinit var findAnimeDetailUseCase: FindAnimeDetailUseCase
    @MockK private lateinit var animeImageUseCase: AnimeImageUseCase
    @MockK private lateinit var episodeService: EpisodeService
    @MockK private lateinit var findEpisodeDetailUseCase: FindEpisodeDetailUseCase
    @MockK private lateinit var findLatestEpisodesUseCase: FindLatestEpisodesUseCase
    @MockK private lateinit var episodeReleaseDateUseCase: EpisodeReleaseDateUseCase
    @MockK private lateinit var imageService: ImageService

    @TempDir
    lateinit var tempDir: Path

    private val indexHtml = "<!doctype html><html><body>Shikkanime Admin SPA</body></html>"
    private val mainScript = "console.log('shikkanime-admin');"

    private fun createTestJwtService(): JwtTokenService =
        JwtTokenService(
            JwtConfig(
                algorithm = Algorithm.HMAC256("admin-integration-secret-with-at-least-32-bytes"),
                issuer = "https://admin.shikkanime.test",
                audience = "shikkanime-admin",
                accessTtl = 15.minutes,
                refreshTtl = 7.days
            )
        )

    private fun createWebAppDir(): Path {
        val dir = tempDir.resolve("webapp")
        Files.createDirectories(dir)
        Files.writeString(dir.resolve("index.html"), indexHtml)
        Files.writeString(dir.resolve("main.dart.js"), mainScript)
        return dir
    }

    private fun samplePng(): ByteArray {
        val image = BufferedImage(32, 32, BufferedImage.TYPE_INT_RGB)
        val graphics = image.createGraphics()
        try {
            graphics.color = Color(40, 120, 200)
            graphics.fillRect(0, 0, 32, 32)
        } finally {
            graphics.dispose()
        }
        val out = ByteArrayOutputStream()
        ImageIO.write(image, "png", out)
        return out.toByteArray()
    }

    private fun ApplicationTestBuilder.setupFullAdminApp(
        tokenService: JwtTokenService = createTestJwtService(),
        refreshTokenService: RefreshTokenService = RefreshTokenService(
            tokenService,
            InMemoryRefreshTokenStore()
        )
    ) {
        val webAppDir = createWebAppDir()
        val imageCacheDir = tempDir.resolve("image-cache")
        val pngBytes = samplePng()
        val proxy = ImageProxyService(
            config = ImageProxyConfig(cacheDir = imageCacheDir),
            fetcher = ImageSourceFetcher { pngBytes },
            startCleanupScheduler = false
        )

        application {
            configureDefaultModules()
            configureAdminSecurity(tokenService, userService)
            routing {
                configureSwaggerRoute("Admin API", "1.0-SNAPSHOT")
                webApp(webAppDir.toFile())
                ControllerBinder.register(
                    this,
                    listOf(
                        UserController(loginAdminUseCase, refreshTokenService),
                        AnimeController(animeService, findAnimeDetailUseCase, animeImageUseCase),
                        EpisodeController(
                            episodeService,
                            findEpisodeDetailUseCase,
                            findLatestEpisodesUseCase,
                            episodeReleaseDateUseCase
                        ),
                        ImageController(imageService, proxy)
                    )
                )
            }
        }
    }

    @Nested
    @DisplayName("tests for public SPA, health, Swagger, and protected endpoints")
    inner class SurfaceProtectionTests {
        @Test
        @DisplayName("should serve SPA routes, static assets, health, and Swagger without authentication")
        fun `should serve SPA routes, static assets, health, and Swagger without authentication`() {
            testApplication {
                // Given
                setupFullAdminApp()

                // When / Then
                listOf("/", "/animes", "/login", "/episodes/123")
                    .forEach { path ->
                        val response = client.get(path)
                        assertEquals(HttpStatusCode.OK, response.status, "Expected 200 for $path")
                        assertContains(response.bodyAsText(), "Shikkanime Admin SPA")
                    }

                val jsAsset = client.get("/main.dart.js")
                assertEquals(HttpStatusCode.OK, jsAsset.status)
                assertEquals(mainScript, jsAsset.bodyAsText())

                assertEquals(HttpStatusCode.OK, client.get("/health").status)
                assertEquals(HttpStatusCode.OK, client.get("/swagger").status)
            }
        }

        @Test
        @DisplayName("should reject unauthenticated requests on every protected endpoint across all controllers")
        fun `should reject unauthenticated requests on every protected endpoint across all controllers`() {
            testApplication {
                // Given
                val id = Uuid.random()
                setupFullAdminApp()

                // When / Then: UserController
                assertEquals(HttpStatusCode.Unauthorized, client.get("/v1/users/me").status)
                assertEquals(HttpStatusCode.Unauthorized, client.post("/v1/users/logout").status)

                // AnimeController
                assertEquals(HttpStatusCode.Unauthorized, client.get("/v1/animes").status)
                assertEquals(HttpStatusCode.Unauthorized, client.get("/v1/animes/$id").status)
                assertEquals(
                    HttpStatusCode.Unauthorized,
                    client.patch("/v1/animes/$id/images/THUMBNAIL") {
                        header(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                        setBody("""{"url":"https://cdn.example.test/thumb.png"}""")
                    }.status
                )
                assertEquals(
                    HttpStatusCode.Unauthorized,
                    client.post("/v1/animes/$id/images/THUMBNAIL/reset").status
                )

                // EpisodeController
                assertEquals(
                    HttpStatusCode.Unauthorized,
                    client.get("/v1/episodes?animeId=$id").status
                )
                assertEquals(HttpStatusCode.Unauthorized, client.get("/v1/episodes/latest").status)
                assertEquals(HttpStatusCode.Unauthorized, client.get("/v1/episodes/$id").status)
                assertEquals(
                    HttpStatusCode.Unauthorized,
                    client.patch("/v1/episodes/$id/release-date") {
                        header(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                        setBody("""{"releaseDateTime":"2026-01-01T12:00:00"}""")
                    }.status
                )
                assertEquals(
                    HttpStatusCode.Unauthorized,
                    client.patch("/v1/episodes/release-dates") {
                        header(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                        setBody("""{"updates":[]}""")
                    }.status
                )
                assertEquals(
                    HttpStatusCode.Unauthorized,
                    client.post("/v1/episodes/$id/release-date/reset").status
                )

                // ImageController
                assertEquals(HttpStatusCode.Unauthorized, client.get("/v1/images/$id").status)
            }
        }
    }

    @Nested
    @DisplayName("tests for session cookie lifecycle across JSON, Protobuf, and CBOR")
    inner class SessionCookieLifecycleTests {
        @Test
        @DisplayName("should set, rotate, honor, and clear HttpOnly session cookie across login, refresh, and logout")
        fun `should set, rotate, honor, and clear HttpOnly session cookie across login, refresh, and logout`() {
            testApplication {
                // Given
                val adminId = Uuid.random()
                val imageId = Uuid.random()
                val adminUser = UserMockKBuilder {
                    id = adminId
                    username = "admin"
                    roles = setOf(UserRole.ADMIN)
                }
                    .build()
                val adminDto = AdminUserDto(
                    id = adminId,
                    username = "admin",
                    roles = setOf(UserRole.ADMIN)
                )
                val storedImage = ImageMockKBuilder {
                    id = imageId
                    type = ImageType.THUMBNAIL
                    url = "https://cdn.example.test/thumb.png"
                }
                    .build()

                every { loginAdminUseCase.login("admin", "secret") } returns adminDto
                every { userService.findById(adminId) } returns adminUser
                every { animeService.findPage(any(), any()) } returns Page(
                    data = emptyList(),
                    page = 1,
                    size = 20,
                    totalElements = 0L
                )
                every { findLatestEpisodesUseCase.findLatest(any()) } returns PageDto(
                    data = emptyList(),
                    page = 1,
                    size = 20,
                    totalPages = 0,
                    totalElements = 0L
                )
                every { imageService.findById(imageId) } returns storedImage

                setupFullAdminApp()

                // When: login over plain HTTP
                val loginResponse = client.post("/v1/users/login") {
                    header(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                    setBody("""{"username":"admin","password":"secret"}""")
                }

                // Then: JSON body + HttpOnly cookie without Secure flag
                assertEquals(HttpStatusCode.OK, loginResponse.status)
                val initialAuth = defaultJson.decodeFromString<AdminAuthDto>(loginResponse.bodyAsText())
                val loginCookie = loginResponse.headers.getAll(HttpHeaders.SetCookie)
                    ?.firstOrNull { it.startsWith("$ADMIN_SESSION_COOKIE=") }
                assertNotNull(loginCookie)
                assertContains(loginCookie, "$ADMIN_SESSION_COOKIE=${initialAuth.accessToken}")
                assertContains(loginCookie, "HttpOnly")
                assertContains(loginCookie, "SameSite=Lax")
                assertContains(loginCookie, "Path=/")
                assertFalse(loginCookie.contains("Secure"))

                // Bearer-authenticated API endpoints succeed
                assertEquals(
                    HttpStatusCode.OK,
                    client.get("/v1/users/me") {
                        header(HttpHeaders.Authorization, "Bearer ${initialAuth.accessToken}")
                    }.status
                )
                assertEquals(
                    HttpStatusCode.OK,
                    client.get("/v1/animes") {
                        header(HttpHeaders.Authorization, "Bearer ${initialAuth.accessToken}")
                    }.status
                )
                assertEquals(
                    HttpStatusCode.OK,
                    client.get("/v1/episodes/latest") {
                        header(HttpHeaders.Authorization, "Bearer ${initialAuth.accessToken}")
                    }.status
                )

                // Cookie-only request serves transcoded image bytes (same-origin Image.network)
                val imageResponse = client.get("/v1/images/$imageId") {
                    header(HttpHeaders.Cookie, "$ADMIN_SESSION_COOKIE=${initialAuth.accessToken}")
                }
                assertEquals(HttpStatusCode.OK, imageResponse.status)
                assertEquals(
                    ContentType.parse("image/webp"),
                    imageResponse.contentType()
                        ?.withoutParameters()
                )
                assertTrue(
                    imageResponse.readRawBytes()
                        .isNotEmpty()
                )

                // Refresh rotates tokens AND updates the HttpOnly session cookie
                val refreshResponse = client.post("/v1/users/refresh") {
                    header(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                    setBody("""{"refreshToken":"${initialAuth.refreshToken}"}""")
                }
                assertEquals(HttpStatusCode.OK, refreshResponse.status)
                val rotated = defaultJson.decodeFromString<TokenPair>(refreshResponse.bodyAsText())
                assertNotEquals(initialAuth.refreshToken, rotated.refreshToken)
                val refreshCookie = refreshResponse.headers.getAll(HttpHeaders.SetCookie)
                    ?.firstOrNull { it.startsWith("$ADMIN_SESSION_COOKIE=") }
                assertNotNull(refreshCookie)
                assertContains(refreshCookie, "$ADMIN_SESSION_COOKIE=${rotated.accessToken}")
                assertContains(refreshCookie, "HttpOnly")

                // Logout returns 204, clears cookie, and revokes the refresh family
                val logoutResponse = client.post("/v1/users/logout") {
                    header(HttpHeaders.Authorization, "Bearer ${rotated.accessToken}")
                }
                assertEquals(HttpStatusCode.NoContent, logoutResponse.status)
                val clearedCookie = logoutResponse.headers.getAll(HttpHeaders.SetCookie)
                    ?.firstOrNull { it.startsWith("$ADMIN_SESSION_COOKIE=") }
                assertNotNull(clearedCookie)
                assertContains(clearedCookie, "$ADMIN_SESSION_COOKIE=;")
                assertContains(clearedCookie, "Max-Age=0")
                assertContains(clearedCookie, "HttpOnly")

                val revokedRefresh = client.post("/v1/users/refresh") {
                    header(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                    setBody("""{"refreshToken":"${rotated.refreshToken}"}""")
                }
                assertEquals(HttpStatusCode.Unauthorized, revokedRefresh.status)
            }
        }

        @OptIn(ExperimentalSerializationApi::class)
        @Test
        @DisplayName("should set Secure flag on HTTPS proxy and set cookie for Protobuf and CBOR login")
        fun `should set Secure flag on HTTPS proxy and set cookie for Protobuf and CBOR login`() {
            testApplication {
                // Given
                val adminId = Uuid.random()
                val adminDto = AdminUserDto(
                    id = adminId,
                    username = "admin",
                    roles = setOf(UserRole.ADMIN)
                )
                every { loginAdminUseCase.login("admin", "secret") } returns adminDto
                setupFullAdminApp()

                // When: login behind HTTPS reverse proxy
                val httpsLogin = client.post("/v1/users/login") {
                    header(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                    header("X-Forwarded-Proto", "https")
                    setBody("""{"username":"admin","password":"secret"}""")
                }
                assertEquals(HttpStatusCode.OK, httpsLogin.status)
                val httpsCookie = httpsLogin.headers.getAll(HttpHeaders.SetCookie)
                    ?.firstOrNull { it.startsWith("$ADMIN_SESSION_COOKIE=") }
                assertNotNull(httpsCookie)
                assertContains(httpsCookie, "Secure")
                assertContains(httpsCookie, "HttpOnly")

                // When: login requesting Protobuf
                val protoLogin = client.post("/v1/users/login") {
                    header(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                    header(HttpHeaders.Accept, "application/protobuf")
                    setBody("""{"username":"admin","password":"secret"}""")
                }
                assertEquals(HttpStatusCode.OK, protoLogin.status)
                val protoAuth = ProtoBuf.decodeFromByteArray<AdminAuthDto>(protoLogin.readRawBytes())
                val protoCookie = protoLogin.headers.getAll(HttpHeaders.SetCookie)
                    ?.firstOrNull { it.startsWith("$ADMIN_SESSION_COOKIE=") }
                assertNotNull(protoCookie)
                assertContains(protoCookie, "$ADMIN_SESSION_COOKIE=${protoAuth.accessToken}")

                // When: login requesting CBOR
                val cborLogin = client.post("/v1/users/login") {
                    header(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                    header(HttpHeaders.Accept, "application/cbor")
                    setBody("""{"username":"admin","password":"secret"}""")
                }
                assertEquals(HttpStatusCode.OK, cborLogin.status)
                val cborAuth = Cbor.decodeFromByteArray<AdminAuthDto>(cborLogin.readRawBytes())
                val cborCookie = cborLogin.headers.getAll(HttpHeaders.SetCookie)
                    ?.firstOrNull { it.startsWith("$ADMIN_SESSION_COOKIE=") }
                assertNotNull(cborCookie)
                assertContains(cborCookie, "$ADMIN_SESSION_COOKIE=${cborAuth.accessToken}")
            }
        }
    }
}
