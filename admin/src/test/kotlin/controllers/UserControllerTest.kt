package fr.shikkanime.admin.controllers

import com.auth0.jwt.algorithms.Algorithm
import fr.shikkanime.admin.dtos.user.AdminAuthDto
import fr.shikkanime.admin.dtos.user.AdminUserDto
import fr.shikkanime.admin.security.ADMIN_SESSION_COOKIE
import fr.shikkanime.admin.security.configureAdminSecurity
import fr.shikkanime.admin.security.createAdminJwtConfig
import fr.shikkanime.admin.usecases.AnimeImageUseCase
import fr.shikkanime.admin.usecases.FindAnimeDetailUseCase
import fr.shikkanime.admin.usecases.LoginAdminUserUseCase
import fr.shikkanime.database.builders.impl.UserMockKBuilder
import fr.shikkanime.database.services.AnimeService
import fr.shikkanime.database.services.UserService
import fr.shikkanime.ktor.ControllerBinder
import fr.shikkanime.ktor.configureDefaultModules
import fr.shikkanime.ktor.defaultJson
import fr.shikkanime.ktor.security.InMemoryRefreshTokenStore
import fr.shikkanime.ktor.security.JwtConfig
import fr.shikkanime.ktor.security.JwtIdentity
import fr.shikkanime.ktor.security.JwtTokenService
import fr.shikkanime.ktor.security.RefreshTokenService
import fr.shikkanime.ktor.security.TokenPair
import fr.shikkanime.models.UserRole
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.routing.routing
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import io.mockk.every
import io.mockk.impl.annotations.MockK
import io.mockk.junit5.MockKExtension
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.extension.ExtendWith
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.uuid.Uuid

@ExtendWith(MockKExtension::class)
@DisplayName("tests for admin authentication and security configuration")
class UserControllerTest {
    @MockK private lateinit var loginAdminUseCase: LoginAdminUserUseCase
    @MockK private lateinit var userService: UserService
    @MockK private lateinit var animeService: AnimeService
    @MockK private lateinit var findAnimeDetailUseCase: FindAnimeDetailUseCase
    @MockK private lateinit var animeImageUseCase: AnimeImageUseCase

    private fun createTestJwtService(): JwtTokenService =
        JwtTokenService(
            JwtConfig(
                algorithm = Algorithm.HMAC256("admin-test-secret-key-with-32-bytes-min"),
                issuer = "https://admin.shikkanime.test",
                audience = "shikkanime-admin",
                accessTtl = 15.minutes,
                refreshTtl = 7.days
            )
        )

    private fun ApplicationTestBuilder.setupAdminApp(
        tokenService: JwtTokenService,
        refreshTokenService: RefreshTokenService = RefreshTokenService(
            tokenService,
            InMemoryRefreshTokenStore()
        )
    ) {
        application {
            configureDefaultModules()
            configureAdminSecurity(tokenService, userService)
            routing {
                ControllerBinder.register(
                    this,
                    listOf(
                        UserController(loginAdminUseCase, refreshTokenService),
                        AnimeController(animeService, findAnimeDetailUseCase, animeImageUseCase)
                    )
                )
            }
        }
    }

    @Nested
    @DisplayName("tests for admin login, refresh, logout, and me endpoints")
    inner class AuthFlowTests {
        @Test
        @DisplayName("should login via public endpoint and access me with Bearer or cookie")
        fun `should login via public endpoint and access me with Bearer or cookie`() {
            testApplication {
                // Given
                val adminId = Uuid.random()
                val adminUser = UserMockKBuilder {
                    id = adminId
                    username = "admin"
                    roles = setOf(UserRole.ADMIN)
                }
                    .build()
                val adminDto = AdminUserDto(id = adminId, username = "admin", roles = setOf(UserRole.ADMIN))
                every { loginAdminUseCase.login("admin", "secret") } returns adminDto
                every { userService.findById(adminId) } returns adminUser

                val jwtService = createTestJwtService()
                setupAdminApp(jwtService)

                // When
                val loginResponse = client.post("/v1/users/login") {
                    header(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                    setBody("""{"username":"admin","password":"secret"}""")
                }

                // Then
                assertEquals(HttpStatusCode.OK, loginResponse.status)
                val auth = defaultJson.decodeFromString<AdminAuthDto>(loginResponse.bodyAsText())
                assertEquals(adminId, auth.user.id)

                val meBearer = client.get("/v1/users/me") {
                    header(HttpHeaders.Authorization, "Bearer ${auth.accessToken}")
                }
                assertEquals(HttpStatusCode.OK, meBearer.status)
                val meDto = defaultJson.decodeFromString<AdminUserDto>(meBearer.bodyAsText())
                assertEquals("admin", meDto.username)

                val meCookie = client.get("/v1/users/me") {
                    header(HttpHeaders.Cookie, "$ADMIN_SESSION_COOKIE=${auth.accessToken}")
                }
                assertEquals(HttpStatusCode.OK, meCookie.status)
            }
        }

        @Test
        @DisplayName("should return 400 on invalid login credentials")
        fun `should return 400 on invalid login credentials`() {
            testApplication {
                // Given
                every {
                    loginAdminUseCase.login("admin", "wrong")
                } throws IllegalArgumentException("Invalid password")
                setupAdminApp(createTestJwtService())

                // When
                val response = client.post("/v1/users/login") {
                    header(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                    setBody("""{"username":"admin","password":"wrong"}""")
                }

                // Then
                assertEquals(HttpStatusCode.BadRequest, response.status)
            }
        }

        @Test
        @DisplayName("should rotate refresh token and revoke sessions on logout")
        fun `should rotate refresh token and revoke sessions on logout`() {
            testApplication {
                // Given
                val adminId = Uuid.random()
                val adminUser = UserMockKBuilder {
                    id = adminId
                    username = "admin"
                    roles = setOf(UserRole.ADMIN)
                }
                    .build()
                val adminDto = AdminUserDto(id = adminId, username = "admin", roles = setOf(UserRole.ADMIN))
                every { loginAdminUseCase.login("admin", "secret") } returns adminDto
                every { userService.findById(adminId) } returns adminUser

                setupAdminApp(createTestJwtService())

                val loginBody = client.post("/v1/users/login") {
                    header(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                    setBody("""{"username":"admin","password":"secret"}""")
                }
                    .bodyAsText()
                val initial = defaultJson.decodeFromString<AdminAuthDto>(loginBody)

                // When
                val refreshResponse = client.post("/v1/users/refresh") {
                    header(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                    setBody("""{"refreshToken":"${initial.refreshToken}"}""")
                }

                // Then
                assertEquals(HttpStatusCode.OK, refreshResponse.status)
                val rotated = defaultJson.decodeFromString<TokenPair>(refreshResponse.bodyAsText())
                assertNotEquals(initial.refreshToken, rotated.refreshToken)

                // Replaying consumed refresh token must fail
                val replayResponse = client.post("/v1/users/refresh") {
                    header(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                    setBody("""{"refreshToken":"${initial.refreshToken}"}""")
                }
                assertEquals(HttpStatusCode.Unauthorized, replayResponse.status)

                // Logout revokes remaining active session tokens
                val logoutResponse = client.post("/v1/users/logout") {
                    header(HttpHeaders.Authorization, "Bearer ${rotated.accessToken}")
                }
                assertEquals(HttpStatusCode.NoContent, logoutResponse.status)

                val afterLogoutRefresh = client.post("/v1/users/refresh") {
                    header(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                    setBody("""{"refreshToken":"${rotated.refreshToken}"}""")
                }
                assertEquals(HttpStatusCode.Unauthorized, afterLogoutRefresh.status)
            }
        }
    }

    @Nested
    @DisplayName("tests for live admin role enforcement and public health endpoint")
    inner class AuthorizationTests {
        @Test
        @DisplayName("should reject anonymous, non-admin, and demoted users while keeping health public")
        fun `should reject anonymous, non-admin, and demoted users while keeping health public`() {
            testApplication {
                // Given
                val nonAdminId = Uuid.random()
                val nonAdminUser = UserMockKBuilder {
                    id = nonAdminId
                    username = "viewer"
                    roles = emptySet()
                }
                    .build()
                val demotedAdminId = Uuid.random()
                val activeAdmin = UserMockKBuilder {
                    id = demotedAdminId
                    username = "admin"
                    roles = setOf(UserRole.ADMIN)
                }
                    .build()
                var currentUser = activeAdmin
                every { userService.findById(nonAdminId) } returns nonAdminUser
                every { userService.findById(demotedAdminId) } answers { currentUser }

                val jwtService = createTestJwtService()
                setupAdminApp(jwtService)

                val nonAdminToken = jwtService.createAccessToken(
                    JwtIdentity(subject = nonAdminId.toString(), roles = emptySet())
                )
                val adminToken = jwtService.createAccessToken(
                    JwtIdentity(subject = demotedAdminId.toString(), roles = setOf(UserRole.ADMIN.name))
                )

                // When / Then
                assertEquals(HttpStatusCode.OK, client.get("/health").status)
                assertEquals(HttpStatusCode.Unauthorized, client.get("/v1/users/me").status)
                assertEquals(HttpStatusCode.Unauthorized, client.get("/v1/animes").status)
                assertEquals(
                    HttpStatusCode.Unauthorized,
                    client.get("/v1/users/me") {
                        header(HttpHeaders.Authorization, "Bearer $nonAdminToken")
                    }.status
                )
                assertEquals(
                    HttpStatusCode.OK,
                    client.get("/v1/users/me") {
                        header(HttpHeaders.Authorization, "Bearer $adminToken")
                    }.status
                )

                // Revoking ADMIN role in DB rejects existing valid JWT immediately
                currentUser = UserMockKBuilder {
                    id = demotedAdminId
                    username = "admin"
                    roles = emptySet()
                }
                    .build()
                assertEquals(
                    HttpStatusCode.Unauthorized,
                    client.get("/v1/users/me") {
                        header(HttpHeaders.Authorization, "Bearer $adminToken")
                    }.status
                )
            }
        }

        @Test
        @DisplayName("should build admin JWT config from environment and fail fast when secret is blank")
        fun `should build admin JWT config from environment and fail fast when secret is blank`() {
            // Given
            val env = mapOf(
                "ADMIN_JWT_SECRET" to "admin-env-secret-key-with-at-least-32-bytes",
                "ADMIN_JWT_ISSUER" to "https://custom-admin.shikkanime.fr",
                "ADMIN_JWT_AUDIENCE" to "custom-admin-aud"
            )

            // When
            val config = createAdminJwtConfig(env::get)

            // Then
            assertEquals("https://custom-admin.shikkanime.fr", config.issuer)
            assertEquals("custom-admin-aud", config.audience)
            assertThrows<IllegalStateException> { createAdminJwtConfig { null } }
            assertThrows<IllegalStateException> { createAdminJwtConfig { "   " } }
        }
    }
}
