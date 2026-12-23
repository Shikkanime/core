package fr.shikkanime.admin

import fr.shikkanime.admin.security.AdminSecurityModule
import fr.shikkanime.admin.security.configureAdminSecurity
import fr.shikkanime.admin.usecases.CreateAdminUserUseCase
import fr.shikkanime.core.LoggerFactory
import fr.shikkanime.database.DatabaseManager
import fr.shikkanime.database.DatabaseModule
import fr.shikkanime.database.services.UserService
import fr.shikkanime.framework.koin.applyTransactionalProxies
import fr.shikkanime.ktor.ControllerBinder
import fr.shikkanime.ktor.IController
import fr.shikkanime.ktor.configureDefaultModules
import fr.shikkanime.ktor.configureSwaggerRoute
import fr.shikkanime.ktor.security.JwtTokenService
import fr.shikkanime.media.MediaModule
import fr.shikkanime.media.cache.ImageProxyService
import io.ktor.server.application.*
import io.ktor.server.cio.*
import io.ktor.server.engine.*
import io.ktor.server.routing.*
import org.koin.core.annotation.ComponentScan
import org.koin.core.annotation.KoinApplication
import org.koin.core.annotation.Module
import org.koin.plugin.module.dsl.startKoin

@Module
@ComponentScan("fr.shikkanime.admin")
class AppModule

@KoinApplication(
    modules = [AppModule::class, AdminSecurityModule::class, DatabaseModule::class, MediaModule::class]
)
class MyApp

private val logger = LoggerFactory.getLogger()

/**
 * Starts the administration application.
 *
 * Connects the database, creates the initial admin account when none exists, then serves the
 * administration API and the compiled Flutter interface on the `PORT` environment variable
 * (8081 when unset) until the process is stopped.
 *
 * @return nothing; the embedded server blocks the calling thread until it is stopped.
 */
fun main() {
    logger.info("Starting Admin Application...")
    requireWebApp()
    DatabaseManager.connect()

    val koin = startKoin<MyApp>().koin
    applyTransactionalProxies(koin)
    koin.get<CreateAdminUserUseCase>()
        .execute()

    val imageProxyService = koin.get<ImageProxyService>()
    val jwtTokenService = koin.get<JwtTokenService>()
    val userService = koin.get<UserService>()
    val port = System.getenv("PORT")
        ?.toIntOrNull() ?: 8081
    logger.info("Starting Admin HTTP Server on port $port...")

    embeddedServer(CIO, port = port) {
        configureDefaultModules()
        configureAdminSecurity(jwtTokenService, userService)
        monitor.subscribe(ApplicationStopped) { imageProxyService.close() }

        routing {
            configureSwaggerRoute("Admin API", "1.0-SNAPSHOT")

            // The administration interface is served by the same origin as its API
            webApp()

            ControllerBinder.register(
                this@routing,
                koin.getAll<IController>()
            )
        }
    }
        .start(wait = true)
}
