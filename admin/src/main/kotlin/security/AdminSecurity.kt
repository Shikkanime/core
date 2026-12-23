package fr.shikkanime.admin.security

import com.auth0.jwt.algorithms.Algorithm
import fr.shikkanime.admin.dtos.user.AdminAuthDto
import fr.shikkanime.database.services.UserService
import fr.shikkanime.ktor.security.AuthPrincipal
import fr.shikkanime.ktor.security.DEFAULT_JWT_PROVIDER
import fr.shikkanime.ktor.security.JwtConfig
import fr.shikkanime.ktor.security.JwtTokenService
import fr.shikkanime.ktor.security.InMemoryRefreshTokenStore
import fr.shikkanime.ktor.security.RefreshTokenService
import fr.shikkanime.ktor.security.RefreshTokenStore
import fr.shikkanime.ktor.security.Secured
import fr.shikkanime.ktor.security.SecurityPolicy
import fr.shikkanime.ktor.security.TokenPair
import fr.shikkanime.ktor.security.TokenSources
import fr.shikkanime.ktor.security.VerifiedJwt
import fr.shikkanime.ktor.security.configureSecurity
import fr.shikkanime.models.UserRole
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.call
import io.ktor.server.request.path
import io.ktor.server.response.ApplicationSendPipeline
import io.ktor.util.date.GMTDate
import org.koin.core.annotation.Module
import org.koin.core.annotation.Single
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.uuid.Uuid

// Cookie name carrying an administrator session token when Bearer auth is omitted.
const val ADMIN_SESSION_COOKIE: String = "admin_session"

// Primary environment variable providing the HMAC signing secret for admin JWTs.
const val ADMIN_JWT_SECRET_ENV: String = "ADMIN_JWT_SECRET"

// Fallback environment variable providing the JWT signing secret.
const val JWT_SECRET_ENV: String = "JWT_SECRET"

// Environment variable overriding the admin JWT issuer claim.
const val ADMIN_JWT_ISSUER_ENV: String = "ADMIN_JWT_ISSUER"

// Environment variable overriding the admin JWT audience claim.
const val ADMIN_JWT_AUDIENCE_ENV: String = "ADMIN_JWT_AUDIENCE"

private const val DEFAULT_ADMIN_JWT_ISSUER = "https://admin.shikkanime.fr"
private const val DEFAULT_ADMIN_JWT_AUDIENCE = "shikkanime-admin"

/**
 * Restricts a controller class or endpoint method to authenticated administrators carrying `ADMIN`.
 */
@Secured(roles = ["ADMIN"])
@Target(AnnotationTarget.CLASS, AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
annotation class AdminOnly

/**
 * Enriched [AuthPrincipal] resolved from a verified admin JWT and checked against [UserService].
 *
 * @property subject string representation of [userId].
 * @property roles granted role names.
 * @property scopes granted permission scopes.
 * @property provider authenticating provider identifier.
 * @property attributes custom JWT attributes.
 * @property userId typed identifier of the authenticated administrator.
 * @property username administrator username loaded from persistence.
 */
data class AdminPrincipal(
    override val subject: String,
    override val roles: Set<String>,
    override val scopes: Set<String> = emptySet(),
    override val provider: String = DEFAULT_JWT_PROVIDER,
    override val attributes: Map<String, Any?> = emptyMap(),
    val userId: Uuid,
    val username: String
) : AuthPrincipal

/**
 * Koin module providing JWT issuance, verification, and refresh rotation services for `:admin`.
 */
@Suppress("unused")
@Module
class AdminSecurityModule {
    /**
     * Provides the [JwtTokenService] configured from environment variables.
     *
     * @return configured [JwtTokenService] for admin tokens.
     */
    @Single
    fun provideAdminJwtTokenService(): JwtTokenService =
        JwtTokenService(createAdminJwtConfig())

    /**
     * Provides the [RefreshTokenStore] backing admin refresh token rotation.
     *
     * @return thread-safe in-memory [RefreshTokenStore].
     */
    @Single
    fun provideAdminRefreshTokenStore(): RefreshTokenStore =
        InMemoryRefreshTokenStore()

    /**
     * Provides the [RefreshTokenService] managing admin token pairs and rotation.
     *
     * @param tokenService JWT issuance and verification service.
     * @param store refresh token lineage store.
     * @return configured [RefreshTokenService].
     */
    @Single
    fun provideAdminRefreshTokenService(
        tokenService: JwtTokenService,
        store: RefreshTokenStore
    ): RefreshTokenService =
        RefreshTokenService(tokenService, store)
}

/**
 * Builds the [JwtConfig] used by `:admin` from [envProvider] and fails fast if the secret is unset.
 *
 * @param envProvider environment variable lookup function (defaults to [System.getenv]).
 * @return pinned HMAC256 [JwtConfig] for administration tokens.
 */
fun createAdminJwtConfig(envProvider: (String) -> String? = System::getenv): JwtConfig {
    val secret = (envProvider(ADMIN_JWT_SECRET_ENV) ?: envProvider(JWT_SECRET_ENV))
        ?.trim()
    check(!secret.isNullOrEmpty()) {
        "Environment variable $ADMIN_JWT_SECRET_ENV (or $JWT_SECRET_ENV) is required and cannot be blank"
    }

    val issuer = envProvider(ADMIN_JWT_ISSUER_ENV)
        ?.trim()
        ?.takeIf(String::isNotEmpty)
        ?: DEFAULT_ADMIN_JWT_ISSUER
    val audience = envProvider(ADMIN_JWT_AUDIENCE_ENV)
        ?.trim()
        ?.takeIf(String::isNotEmpty)
        ?: DEFAULT_ADMIN_JWT_AUDIENCE

    return JwtConfig(
        algorithm = Algorithm.HMAC256(secret),
        issuer = issuer,
        audience = audience,
        realm = "Shikkanime Admin",
        accessTtl = 15.minutes,
        refreshTtl = 7.days
    )
}

/**
 * Configures secure-by-default JWT authentication requiring `ADMIN` on the admin Ktor server.
 *
 * @receiver Ktor [Application] receiving security configuration.
 * @param tokenService JWT verification service validating access tokens.
 * @param userService persistence port revalidating that the account still exists and holds `ADMIN`.
 */
fun Application.configureAdminSecurity(
    tokenService: JwtTokenService,
    userService: UserService
) {
    configureSecurity {
        defaultPolicy = SecurityPolicy.AUTHENTICATED
        defaultRoles = setOf(UserRole.ADMIN.name)
        jwt {
            this.tokenService = tokenService
            tokenExtractor = TokenSources.bearerOrCookie(ADMIN_SESSION_COOKIE)
            validate = { verified -> validateAdminPrincipal(verified, userService) }
        }
    }

    val accessTtlSeconds = tokenService.config.accessTtl.inWholeSeconds
    // Runs before ContentNegotiation so the HttpOnly cookie is set for JSON, Protobuf, and CBOR.
    sendPipeline.intercept(ApplicationSendPipeline.Before) { subject ->
        when (subject) {
            is AdminAuthDto -> call.appendSessionCookie(subject.accessToken, accessTtlSeconds)
            is TokenPair -> call.appendSessionCookie(subject.accessToken, accessTtlSeconds)
            else -> {
                if (call.request.path() == "/v1/users/logout" && call.response.status() == HttpStatusCode.NoContent)
                    call.clearSessionCookie()
            }
        }
    }
}

/**
 * Checks whether the incoming request originated over HTTPS or behind an HTTPS proxy.
 *
 * @receiver active Ktor [ApplicationCall].
 * @return `true` when the request scheme or `X-Forwarded-Proto` header is `https`.
 */
private fun ApplicationCall.isSecureOrigin(): Boolean =
    request.local.scheme.equals("https", ignoreCase = true) ||
        request.headers["X-Forwarded-Proto"].equals("https", ignoreCase = true)

/**
 * Appends the `HttpOnly` administrator session cookie carrying [token].
 *
 * @receiver active Ktor [ApplicationCall].
 * @param token signed JWT access token stored in the cookie.
 * @param maxAgeSeconds cookie lifetime in seconds, matching the access token TTL.
 * @return nothing; the `Set-Cookie` header is appended to the response.
 */
private fun ApplicationCall.appendSessionCookie(token: String, maxAgeSeconds: Long) {
    response.cookies.append(
        name = ADMIN_SESSION_COOKIE,
        value = token,
        maxAge = maxAgeSeconds,
        path = "/",
        httpOnly = true,
        secure = isSecureOrigin(),
        extensions = mapOf("SameSite" to "Lax")
    )
}

/**
 * Expires the administrator session cookie so the browser drops it immediately.
 *
 * @receiver active Ktor [ApplicationCall].
 * @return nothing; the expiring `Set-Cookie` header is appended to the response.
 */
private fun ApplicationCall.clearSessionCookie() {
    response.cookies.append(
        name = ADMIN_SESSION_COOKIE,
        value = "",
        maxAge = 0L,
        expires = GMTDate.START,
        path = "/",
        httpOnly = true,
        secure = isSecureOrigin(),
        extensions = mapOf("SameSite" to "Lax")
    )
}

/**
 * Revalidates a decoded JWT against stored user roles and builds an [AdminPrincipal].
 *
 * @param verified verified JWT claims from the access token.
 * @param userService persistence port used to check live account existence and admin role.
 * @return an [AdminPrincipal] when valid and still an administrator, or `null` to deny access.
 */
internal fun validateAdminPrincipal(
    verified: VerifiedJwt,
    userService: UserService
): AdminPrincipal? {
    val userId = Uuid.parseOrNull(verified.subject) ?: return null
    val user = userService.findById(userId) ?: return null
    val roles = user.roles
        .orEmpty()
    if (UserRole.ADMIN !in roles)
        return null

    return AdminPrincipal(
        subject = userId.toString(),
        roles = roles.map(UserRole::name)
            .toSet(),
        scopes = verified.scopes,
        attributes = verified.claims,
        userId = userId,
        username = user.username
            .orEmpty()
    )
}
