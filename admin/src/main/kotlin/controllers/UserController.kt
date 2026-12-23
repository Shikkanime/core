package fr.shikkanime.admin.controllers

import fr.shikkanime.admin.dtos.requests.RefreshTokenRequest
import fr.shikkanime.admin.dtos.requests.UserLoginDtoRequest
import fr.shikkanime.admin.dtos.user.AdminAuthDto
import fr.shikkanime.admin.dtos.user.AdminUserDto
import fr.shikkanime.admin.security.AdminOnly
import fr.shikkanime.admin.security.AdminPrincipal
import fr.shikkanime.admin.usecases.LoginAdminUserUseCase
import fr.shikkanime.core.LoggerFactory
import fr.shikkanime.ktor.*
import fr.shikkanime.ktor.dtos.ErrorMessageDto
import fr.shikkanime.ktor.dtos.MessageDto
import fr.shikkanime.ktor.security.CurrentPrincipal
import fr.shikkanime.ktor.security.JwtIdentity
import fr.shikkanime.ktor.security.Public
import fr.shikkanime.ktor.security.RefreshTokenService
import fr.shikkanime.ktor.security.TokenPair
import fr.shikkanime.models.UserRole
import io.ktor.http.HttpStatusCode
import org.koin.core.annotation.Single
import java.util.logging.Level

/**
 * Administration authentication and session management controller.
 */
@Suppress("unused") // Bound by Koin and routed from its annotations
@Single(binds = [IController::class])
@RestController("/v1/users")
class UserController(
    private val loginAdminUseCase: LoginAdminUserUseCase,
    private val refreshTokenService: RefreshTokenService
) : IController {
    private val logger = LoggerFactory.getLogger()

    /**
     * Logs an admin user in and issues an access/refresh JWT token pair.
     *
     * @param request login request carrying the username and password of the admin user.
     * @return the authenticated administrator and token pair, or HTTP 400 on invalid credentials.
     */
    @Public
    @PostMapping("/login")
    @Operation(
        summary = "Login an admin user",
        description = "Login an admin user with the provided username and password",
        tags = ["User"]
    )
    @ApiResponses([
        ApiResponse(200, "Successfully logged in", AdminAuthDto::class),
        ApiResponse(400, "Invalid username or password", ErrorMessageDto::class)
    ])
    suspend fun login(
        @RequestBody @Valid request: UserLoginDtoRequest
    ): ResponseEntity<*> {
        return try {
            val user = loginAdminUseCase.login(
                username = request.username,
                password = request.password
            )
            val roles = user.roles
                .orEmpty()
                .map(UserRole::name)
                .toSet()
            val pair = refreshTokenService.issueTokenPair(
                JwtIdentity(
                    subject = user.id.toString(),
                    roles = roles
                )
            )
            ResponseEntity.ok(
                AdminAuthDto(
                    user = user,
                    accessToken = pair.accessToken,
                    refreshToken = pair.refreshToken
                )
            )
        } catch (e: IllegalArgumentException) {
            logger.log(Level.SEVERE, "Login failed for user ${request.username}: ${e.message}", e)
            ResponseEntity.badRequest(MessageDto.error("Invalid username or password"))
        }
    }

    /**
     * Rotates a valid refresh token into a new access and refresh token pair.
     *
     * @param request payload carrying the current refresh token.
     * @return fresh [TokenPair], or HTTP 401 when the token is invalid, expired, or reused.
     */
    @Public
    @PostMapping("/refresh")
    @Operation(
        summary = "Refresh admin tokens",
        description = "Exchanges a valid single-use refresh token for a fresh access/refresh pair.",
        tags = ["User"]
    )
    @ApiResponses([
        ApiResponse(200, "Rotated token pair", TokenPair::class),
        ApiResponse(401, "Invalid or expired refresh token", ErrorMessageDto::class)
    ])
    suspend fun refresh(
        @RequestBody @Valid request: RefreshTokenRequest
    ): ResponseEntity<*> =
        refreshTokenService.rotate(request.refreshToken)
            ?.let(ResponseEntity.Companion::ok)
            ?: ResponseEntity(MessageDto.error("Invalid refresh token"), HttpStatusCode.Unauthorized)

    /**
     * Revokes all active refresh token families belonging to the current administrator.
     *
     * @param admin authenticated administrator resolved from the request credentials.
     * @return HTTP 204 once all refresh sessions have been invalidated.
     */
    @AdminOnly
    @PostMapping("/logout")
    @Operation(
        summary = "Logout admin user",
        description = "Revokes all refresh token sessions for the authenticated administrator.",
        tags = ["User"]
    )
    @ApiResponses([
        ApiResponse(204, "Sessions revoked", Unit::class)
    ])
    suspend fun logout(
        @CurrentPrincipal admin: AdminPrincipal
    ): ResponseEntity<Any?> {
        refreshTokenService.revokeAll(admin.subject)
        return ResponseEntity(null, HttpStatusCode.NoContent)
    }

    /**
     * Returns the profile of the currently authenticated administrator.
     *
     * @param admin authenticated administrator resolved from the request credentials.
     * @return the current [AdminUserDto].
     */
    @AdminOnly
    @GetMapping("/me")
    @Operation(
        summary = "Get current admin user",
        description = "Returns the identity and roles of the authenticated administrator.",
        tags = ["User"]
    )
    @ApiResponses([
        ApiResponse(200, "Current administrator", AdminUserDto::class)
    ])
    fun me(
        @CurrentPrincipal admin: AdminPrincipal
    ): ResponseEntity<AdminUserDto> {
        val roles = admin.roles
            .mapNotNull { name ->
                runCatching { UserRole.valueOf(name) }
                    .getOrNull()
            }
            .toSet()

        return ResponseEntity.ok(
            AdminUserDto(
                id = admin.userId,
                username = admin.username,
                roles = roles
            )
        )
    }
}
