package fr.shikkanime.api.security

import com.auth0.jwt.algorithms.Algorithm
import fr.shikkanime.api.controllers.AnimeController
import fr.shikkanime.api.controllers.EpisodeController
import fr.shikkanime.api.controllers.ImageController
import fr.shikkanime.database.services.AnimeService
import fr.shikkanime.database.services.EpisodeService
import fr.shikkanime.database.services.ImageService
import fr.shikkanime.ktor.ControllerBinder
import fr.shikkanime.ktor.GetMapping
import fr.shikkanime.ktor.IController
import fr.shikkanime.ktor.RestController
import fr.shikkanime.ktor.configureDefaultModules
import fr.shikkanime.ktor.security.CurrentPrincipal
import fr.shikkanime.ktor.security.JwtConfig
import fr.shikkanime.ktor.security.JwtIdentity
import fr.shikkanime.ktor.security.JwtTokenService
import fr.shikkanime.ktor.security.Secured
import fr.shikkanime.media.cache.ImageProxyConfig
import fr.shikkanime.media.cache.ImageProxyService
import fr.shikkanime.media.cache.ImageSourceFetcher
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.routing.routing
import io.ktor.server.testing.testApplication
import io.mockk.every
import io.mockk.impl.annotations.MockK
import io.mockk.junit5.MockKExtension
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.extension.ExtendWith
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.uuid.Uuid

@ExtendWith(MockKExtension::class)
@DisplayName("tests for public API security configuration")
class ApiSecurityTest {
    @RestController("/v1/sample")
    class SampleProtectedController : IController {
        @Secured(optional = true)
        @GetMapping("/optional")
        fun optionalEndpoint(
            @CurrentPrincipal memberId: Uuid?
        ): String =
            memberId?.toString() ?: "anonymous"

        @Secured
        @GetMapping("/required")
        fun requiredEndpoint(
            @CurrentPrincipal memberId: Uuid
        ): String =
            memberId.toString()
    }

    @MockK private lateinit var animeService: AnimeService
    @MockK private lateinit var episodeService: EpisodeService
    @MockK private lateinit var imageService: ImageService

    @TempDir
    lateinit var tempDir: Path

    private fun createTestJwtService(): JwtTokenService =
        JwtTokenService(
            JwtConfig(
                algorithm = Algorithm.HMAC256("api-test-secret-key-with-at-least-32-bytes"),
                issuer = "https://api.shikkanime.test",
                audience = "shikkanime-api",
                accessTtl = 15.minutes,
                refreshTtl = 30.days
            )
        )

    @Nested
    @DisplayName("tests for public catalog and JWT-protected routes")
    inner class ApiRouteSecurityTests {
        @Test
        @DisplayName("should keep catalog and health routes public while enforcing JWT on secured routes")
        fun `should keep catalog and health routes public while enforcing JWT on secured routes`() {
            testApplication {
                // Given
                val animeId = Uuid.random()
                val unknownImageId = Uuid.random()
                every { animeService.findAll() } returns emptyList()
                every { episodeService.findAllByAnimeId(animeId) } returns emptyList()
                every { imageService.findById(unknownImageId) } returns null
                val imageProxy = ImageProxyService(
                    config = ImageProxyConfig(cacheDir = tempDir),
                    fetcher = ImageSourceFetcher { error("Should not fetch for missing image") },
                    startCleanupScheduler = false
                )
                val jwtService = createTestJwtService()
                val memberId = Uuid.random()
                val token = jwtService.createAccessToken(JwtIdentity(subject = memberId.toString()))

                application {
                    configureDefaultModules()
                    configureApiSecurity(jwtService)
                    routing {
                        ControllerBinder.register(
                            this,
                            listOf(
                                AnimeController(animeService),
                                EpisodeController(episodeService),
                                ImageController(imageService, imageProxy),
                                SampleProtectedController()
                            )
                        )
                    }
                }

                // When / Then: public routes remain open
                assertEquals(HttpStatusCode.OK, client.get("/health").status)
                assertEquals(HttpStatusCode.OK, client.get("/v1/animes").status)
                assertEquals(
                    HttpStatusCode.OK,
                    client.get("/v1/episodes?animeId=$animeId").status
                )
                assertEquals(
                    HttpStatusCode.NotFound,
                    client.get("/v1/images/$unknownImageId").status
                )

                // Optional auth allows anonymous and authenticates valid Bearer JWT
                val anonOptional = client.get("/v1/sample/optional")
                assertEquals(HttpStatusCode.OK, anonOptional.status)
                assertEquals("anonymous", anonOptional.bodyAsText())

                val authOptional = client.get("/v1/sample/optional") {
                    header(HttpHeaders.Authorization, "Bearer $token")
                }
                assertEquals(HttpStatusCode.OK, authOptional.status)
                assertEquals(memberId.toString(), authOptional.bodyAsText())

                // Required auth rejects anonymous and invalid tokens
                assertEquals(HttpStatusCode.Unauthorized, client.get("/v1/sample/required").status)
                assertEquals(
                    HttpStatusCode.Unauthorized,
                    client.get("/v1/sample/required") {
                        header(HttpHeaders.Authorization, "Bearer invalid.jwt.token")
                    }.status
                )

                val authRequired = client.get("/v1/sample/required") {
                    header(HttpHeaders.Authorization, "Bearer $token")
                }
                assertEquals(HttpStatusCode.OK, authRequired.status)
                assertEquals(memberId.toString(), authRequired.bodyAsText())
            }
        }

        @Test
        @DisplayName("should build API JWT config from environment and fail fast when secret is blank")
        fun `should build API JWT config from environment and fail fast when secret is blank`() {
            // Given
            val env = mapOf(
                "API_JWT_SECRET" to "api-env-secret-key-with-at-least-32-bytes",
                "API_JWT_ISSUER" to "https://custom-api.shikkanime.fr",
                "API_JWT_AUDIENCE" to "custom-api-aud"
            )

            // When
            val config = createApiJwtConfig(env::get)

            // Then
            assertEquals("https://custom-api.shikkanime.fr", config.issuer)
            assertEquals("custom-api-aud", config.audience)
            assertThrows<IllegalStateException> { createApiJwtConfig { null } }
            assertThrows<IllegalStateException> { createApiJwtConfig { "   " } }
        }
    }
}
