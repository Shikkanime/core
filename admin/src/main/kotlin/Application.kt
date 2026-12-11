package fr.shikkanime.admin

import fr.shikkanime.admin.usecases.CreateAdminUserUseCase
import fr.shikkanime.core.LoggerFactory
import fr.shikkanime.database.DatabaseManager
import fr.shikkanime.database.DatabaseModule
import fr.shikkanime.framework.koin.applyTransactionalProxies
import fr.shikkanime.ktor.ControllerBinder
import fr.shikkanime.ktor.IController
import fr.shikkanime.ktor.configureDefaultModules
import fr.shikkanime.ktor.configureSwaggerRoute
import fr.shikkanime.media.cache.ImageProxyService
import io.ktor.server.application.*
import io.ktor.server.cio.*
import io.ktor.server.engine.*
import io.ktor.server.routing.*
import org.koin.core.annotation.ComponentScan
import org.koin.core.annotation.KoinApplication
import org.koin.core.annotation.Module
import org.koin.core.annotation.Single
import org.koin.plugin.module.dsl.startKoin

@Module
@ComponentScan("fr.shikkanime.admin")
class AppModule {
    /**
     * Provides the shared on-demand image proxy service to controllers.
     *
     * @return the process-wide [ImageProxyService] configured from environment variables.
     * @see [ImageProxyService]
     */
    @Suppress("unused")
    @Single
    fun imageProxyService(): ImageProxyService = ImageProxyService()
}

@KoinApplication(modules = [AppModule::class, DatabaseModule::class])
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
 * @see [MyApp]
 * @see [DatabaseManager]
 */
fun main() {
    logger.info("Starting Admin Application...")
    requireWebApp()
    DatabaseManager.connect()

    val koin = startKoin<MyApp>().koin
    applyTransactionalProxies(koin)
    koin.get<CreateAdminUserUseCase>().execute()

    val imageProxyService = koin.get<ImageProxyService>()
    val port = System.getenv("PORT")?.toIntOrNull() ?: 8081
    logger.info("Starting Admin HTTP Server on port $port...")

    embeddedServer(CIO, port = port) {
        configureDefaultModules()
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
    }.start(wait = true)
}
