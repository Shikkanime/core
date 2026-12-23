package fr.shikkanime.admin.controllers

import fr.shikkanime.admin.dtos.anime.AdminAnimeDetailDto
import fr.shikkanime.admin.dtos.anime.AdminAnimePlatformDto
import fr.shikkanime.admin.dtos.image.AdminImageDto
import fr.shikkanime.admin.dtos.localization.AdminLocalizationDto
import fr.shikkanime.admin.security.AdminPrincipal
import fr.shikkanime.admin.usecases.AnimeImageUseCase
import fr.shikkanime.admin.usecases.FindAnimeDetailUseCase
import fr.shikkanime.database.services.AnimeService
import fr.shikkanime.ktor.ControllerBinder
import fr.shikkanime.ktor.configureDefaultModules
import fr.shikkanime.ktor.defaultProtoBuf
import fr.shikkanime.ktor.security.SecurityPolicy
import fr.shikkanime.ktor.security.configureSecurity
import fr.shikkanime.models.Country
import fr.shikkanime.models.ImageType
import fr.shikkanime.models.Platform
import fr.shikkanime.models.UserRole
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.routing.*
import io.ktor.server.testing.*
import io.mockk.every
import io.mockk.impl.annotations.InjectMockKs
import io.mockk.impl.annotations.MockK
import io.mockk.junit5.MockKExtension
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.decodeFromByteArray
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.uuid.Uuid

@ExtendWith(MockKExtension::class)
@DisplayName("tests for the Admin anime controller")
class AnimeControllerTest {
    @MockK private lateinit var animeService: AnimeService
    @MockK private lateinit var findAnimeDetailUseCase: FindAnimeDetailUseCase
    @MockK private lateinit var animeImageUseCase: AnimeImageUseCase

    @InjectMockKs private lateinit var animeController: AnimeController

    private fun Application.registerControllers() {
        val adminId = Uuid.random()
        configureSecurity {
            defaultPolicy = SecurityPolicy.AUTHENTICATED
            defaultRoles = setOf(UserRole.ADMIN.name)
            custom("test") {
                authenticate {
                    AdminPrincipal(
                        subject = adminId.toString(),
                        roles = setOf(UserRole.ADMIN.name),
                        provider = "test",
                        userId = adminId,
                        username = "admin"
                    )
                }
            }
        }
        routing {
            ControllerBinder.register(this, listOf(animeController))
        }
    }

    @Nested
    @DisplayName("tests for the 'findById' method")
    inner class FindByIdTests {
        @OptIn(ExperimentalSerializationApi::class)
        @Test
        @DisplayName("should serialize anime detail with null optional fields as Protobuf")
        fun `should serialize anime detail with null optional fields as Protobuf`() =
            testApplication {
                // Given
                val animeId = Uuid.random()
                val detail = AdminAnimeDetailDto(
                    id = animeId,
                    normalizedTitle = "One Piece",
                    createdAt = null,
                    updatedAt = null,
                    localizations = listOf(
                        AdminLocalizationDto(
                            locale = Country.FR.defaultLocale,
                            title = "One Piece",
                            description = null
                        )
                    ),
                    platforms = listOf(
                        AdminAnimePlatformDto(
                            platform = Platform.CRUNCHYROLL,
                            platformId = "1000",
                            url = null
                        )
                    ),
                    images = listOf(
                        AdminImageDto(
                            type = ImageType.THUMBNAIL,
                            url = "https://cdn.example.test/thumb.png",
                            manual = false,
                            previewUrl = null
                        )
                    ),
                    metadataLinks = emptyList(),
                    ageRating = null,
                    genres = emptyList()
                )
                every { findAnimeDetailUseCase.findById(animeId) } returns detail

                application {
                    configureDefaultModules()
                    registerControllers()
                }

                // When
                val response = client.get("/v1/animes/$animeId") {
                    header(HttpHeaders.Accept, ContentType.Application.ProtoBuf.toString())
                }

                // Then
                assertEquals(HttpStatusCode.OK, response.status)
                assertEquals(
                    ContentType.Application.ProtoBuf,
                    response.contentType()
                        ?.withoutParameters()
                )
                val decoded = defaultProtoBuf.decodeFromByteArray<AdminAnimeDetailDto>(response.readRawBytes())
                assertEquals(animeId, decoded.id)
                assertEquals("One Piece", decoded.normalizedTitle)
                assertNull(decoded.ageRating)
                assertNull(decoded.platforms.single().url)
                assertNull(decoded.images.single().previewUrl)
            }
    }
}
