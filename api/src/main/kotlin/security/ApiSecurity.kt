package fr.shikkanime.api.security

import com.auth0.jwt.algorithms.Algorithm
import fr.shikkanime.ktor.security.JwtConfig
import fr.shikkanime.ktor.security.JwtTokenService
import fr.shikkanime.ktor.security.SecurityPolicy
import fr.shikkanime.ktor.security.TokenSources
import fr.shikkanime.ktor.security.configureSecurity
import io.ktor.server.application.Application
import org.koin.core.annotation.Module
import org.koin.core.annotation.Single
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes

// Primary environment variable providing the HMAC signing secret for public API JWTs.
const val API_JWT_SECRET_ENV: String = "API_JWT_SECRET"

// Fallback environment variable providing the JWT signing secret.
const val JWT_SECRET_ENV: String = "JWT_SECRET"

// Environment variable overriding the API JWT issuer claim.
const val API_JWT_ISSUER_ENV: String = "API_JWT_ISSUER"

// Environment variable overriding the API JWT audience claim.
const val API_JWT_AUDIENCE_ENV: String = "API_JWT_AUDIENCE"

private const val DEFAULT_API_JWT_ISSUER = "https://api.shikkanime.fr"
private const val DEFAULT_API_JWT_AUDIENCE = "shikkanime-api"

/**
 * Koin module providing the JWT token verification service for `:api`.
 */
@Suppress("unused")
@Module
class ApiSecurityModule {
    /**
     * Provides the [JwtTokenService] configured from environment variables.
     *
     * @return configured [JwtTokenService] for public API tokens.
     */
    @Single
    fun provideApiJwtTokenService(): JwtTokenService =
        JwtTokenService(createApiJwtConfig())
}

/**
 * Builds the [JwtConfig] used by `:api` from [envProvider] and fails fast if the secret is unset.
 *
 * @param envProvider environment variable lookup function (defaults to [System.getenv]).
 * @return pinned HMAC256 [JwtConfig] for public API tokens.
 */
fun createApiJwtConfig(envProvider: (String) -> String? = System::getenv): JwtConfig {
    val secret = (envProvider(API_JWT_SECRET_ENV) ?: envProvider(JWT_SECRET_ENV))
        ?.trim()
    check(!secret.isNullOrEmpty()) {
        "Environment variable $API_JWT_SECRET_ENV (or $JWT_SECRET_ENV) is required and cannot be blank"
    }

    val issuer = envProvider(API_JWT_ISSUER_ENV)
        ?.trim()
        ?.takeIf(String::isNotEmpty)
        ?: DEFAULT_API_JWT_ISSUER
    val audience = envProvider(API_JWT_AUDIENCE_ENV)
        ?.trim()
        ?.takeIf(String::isNotEmpty)
        ?: DEFAULT_API_JWT_AUDIENCE

    return JwtConfig(
        algorithm = Algorithm.HMAC256(secret),
        issuer = issuer,
        audience = audience,
        realm = "Shikkanime API",
        accessTtl = 15.minutes,
        refreshTtl = 30.days
    )
}

/**
 * Configures public-by-default Bearer JWT authentication on the `:api` Ktor server.
 *
 * Catalog endpoints remain anonymous (`SecurityPolicy.PUBLIC`) while `@Secured` endpoints enforce
 * JWT Bearer verification.
 *
 * @receiver Ktor [Application] receiving security configuration.
 * @param tokenService JWT verification service validating Bearer access tokens.
 */
fun Application.configureApiSecurity(tokenService: JwtTokenService) {
    configureSecurity {
        defaultPolicy = SecurityPolicy.PUBLIC
        jwt {
            this.tokenService = tokenService
            tokenExtractor = TokenSources.bearer()
        }
    }
}
