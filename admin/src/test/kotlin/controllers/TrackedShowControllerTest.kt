package fr.shikkanime.admin.controllers

import fr.shikkanime.admin.dtos.trackedshow.AdminTrackedShowDto
import fr.shikkanime.admin.security.AdminPrincipal
import fr.shikkanime.admin.usecases.DuplicateTrackedShowException
import fr.shikkanime.admin.usecases.TrackedShowUseCase
import fr.shikkanime.ktor.ControllerBinder
import fr.shikkanime.ktor.configureDefaultModules
import fr.shikkanime.ktor.defaultProtoBuf
import fr.shikkanime.ktor.pagination.PageDto
import fr.shikkanime.ktor.security.SecurityPolicy
import fr.shikkanime.ktor.security.configureSecurity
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
@DisplayName("tests for the Admin tracked show controller")
class TrackedShowControllerTest {
    @MockK private lateinit var trackedShowUseCase: TrackedShowUseCase

    @InjectMockKs private lateinit var controller: TrackedShowController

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
            ControllerBinder.register(this, listOf(controller))
        }
    }

    @Nested
    @DisplayName("tests for the 'findAll' method")
    inner class FindAllTests {
        @OptIn(ExperimentalSerializationApi::class)
        @Test
        @DisplayName("should serialize tracked show page with null optional fields as Protobuf")
        fun `should serialize tracked show page with null optional fields as Protobuf`() =
            testApplication {
                // Given
                val showId = Uuid.random()
                val dto = AdminTrackedShowDto(
                    id = showId,
                    platform = Platform.PRIME_VIDEO,
                    platformId = "0FHCA8284A4JP1BGB6EZM1UHXM",
                    label = null,
                    enabled = true,
                    animeId = null,
                    animeTitle = null,
                    lastDetectedAt = null,
                    createdAt = null,
                    updatedAt = null
                )
                every { trackedShowUseCase.findPage(any(), Platform.PRIME_VIDEO, null) } returns
                    PageDto(
                        data = listOf(dto),
                        page = 1,
                        size = 20,
                        totalPages = 1,
                        totalElements = 1L
                    )
                application {
                    configureDefaultModules()
                    registerControllers()
                }

                // When
                val response = client.get("/v1/tracked-shows?page=1&size=20&platform=PRIME_VIDEO") {
                    header(HttpHeaders.Accept, ContentType.Application.ProtoBuf.toString())
                }

                // Then
                assertEquals(HttpStatusCode.OK, response.status)
                val decoded = defaultProtoBuf.decodeFromByteArray<PageDto<AdminTrackedShowDto>>(
                    response.readRawBytes()
                )
                assertEquals(1L, decoded.totalElements)
                assertEquals(showId, decoded.data.single().id)
                assertNull(decoded.data.single().label)
                assertNull(decoded.data.single().animeTitle)
            }
    }

    @Nested
    @DisplayName("tests for the 'create' method")
    inner class CreateTests {
        @Test
        @DisplayName("should return 201 when creating a valid tracked show")
        fun `should return 201 when creating a valid tracked show`() =
            testApplication {
                // Given
                val showId = Uuid.random()
                val dto = AdminTrackedShowDto(
                    id = showId,
                    platform = Platform.PRIME_VIDEO,
                    platformId = "0FHCA8284A4JP1BGB6EZM1UHXM",
                    label = "Frieren",
                    enabled = true,
                    animeId = null,
                    animeTitle = null,
                    lastDetectedAt = null,
                    createdAt = null,
                    updatedAt = null
                )
                every {
                    trackedShowUseCase.create(
                        Platform.PRIME_VIDEO,
                        "0FHCA8284A4JP1BGB6EZM1UHXM",
                        "Frieren",
                        true
                    )
                } returns dto
                application {
                    configureDefaultModules()
                    registerControllers()
                }

                // When
                val response = client.post("/v1/tracked-shows") {
                    contentType(ContentType.Application.Json)
                    setBody(
                        """{"platform":"PRIME_VIDEO","platformId":"0FHCA8284A4JP1BGB6EZM1UHXM",""" +
                            """"label":"Frieren","enabled":true}"""
                    )
                }

                // Then
                assertEquals(HttpStatusCode.Created, response.status)
            }

        @Test
        @DisplayName("should return 409 when creating a duplicate tracked show")
        fun `should return 409 when creating a duplicate tracked show`() =
            testApplication {
                // Given
                every {
                    trackedShowUseCase.create(
                        Platform.PRIME_VIDEO,
                        "0FHCA8284A4JP1BGB6EZM1UHXM",
                        null,
                        true
                    )
                } throws DuplicateTrackedShowException("This show is already tracked")
                application {
                    configureDefaultModules()
                    registerControllers()
                }

                // When
                val response = client.post("/v1/tracked-shows") {
                    contentType(ContentType.Application.Json)
                    setBody(
                        """{"platform":"PRIME_VIDEO","platformId":"0FHCA8284A4JP1BGB6EZM1UHXM",""" +
                            """"label":null,"enabled":true}"""
                    )
                }

                // Then
                assertEquals(HttpStatusCode.Conflict, response.status)
            }

        @Test
        @DisplayName("should return 400 when identifier is rejected by use case")
        fun `should return 400 when identifier is rejected by use case`() =
            testApplication {
                // Given
                every {
                    trackedShowUseCase.create(Platform.PRIME_VIDEO, "invalid", null, true)
                } throws IllegalArgumentException("Invalid Prime Video show identifier or URL")
                application {
                    configureDefaultModules()
                    registerControllers()
                }

                // When
                val response = client.post("/v1/tracked-shows") {
                    contentType(ContentType.Application.Json)
                    setBody("""{"platform":"PRIME_VIDEO","platformId":"invalid","label":null,"enabled":true}""")
                }

                // Then
                assertEquals(HttpStatusCode.BadRequest, response.status)
            }
    }

    @Nested
    @DisplayName("tests for the 'update' method")
    inner class UpdateTests {
        @Test
        @DisplayName("should return 404 when updating an unknown tracked show")
        fun `should return 404 when updating an unknown tracked show`() =
            testApplication {
                // Given
                val id = Uuid.random()
                every { trackedShowUseCase.update(id, "Label", false) } returns null
                application {
                    configureDefaultModules()
                    registerControllers()
                }

                // When
                val response = client.patch("/v1/tracked-shows/$id") {
                    contentType(ContentType.Application.Json)
                    setBody("""{"label":"Label","enabled":false}""")
                }

                // Then
                assertEquals(HttpStatusCode.NotFound, response.status)
            }

        @Test
        @DisplayName("should return 200 when updating an existing tracked show")
        fun `should return 200 when updating an existing tracked show`() =
            testApplication {
                // Given
                val id = Uuid.random()
                val dto = AdminTrackedShowDto(
                    id = id,
                    platform = Platform.PRIME_VIDEO,
                    platformId = "0FHCA8284A4JP1BGB6EZM1UHXM",
                    label = "Updated",
                    enabled = false,
                    animeId = null,
                    animeTitle = null,
                    lastDetectedAt = null,
                    createdAt = null,
                    updatedAt = null
                )
                every { trackedShowUseCase.update(id, "Updated", false) } returns dto
                application {
                    configureDefaultModules()
                    registerControllers()
                }

                // When
                val response = client.patch("/v1/tracked-shows/$id") {
                    contentType(ContentType.Application.Json)
                    setBody("""{"label":"Updated","enabled":false}""")
                }

                // Then
                assertEquals(HttpStatusCode.OK, response.status)
            }
    }

    @Nested
    @DisplayName("tests for the 'delete' method")
    inner class DeleteTests {
        @Test
        @DisplayName("should return 204 when deleting an existing tracked show and 404 otherwise")
        fun `should return 204 when deleting an existing tracked show and 404 otherwise`() =
            testApplication {
                // Given
                val existingId = Uuid.random()
                val missingId = Uuid.random()
                every { trackedShowUseCase.delete(existingId) } returns true
                every { trackedShowUseCase.delete(missingId) } returns false
                application {
                    configureDefaultModules()
                    registerControllers()
                }

                // When
                val deleted = client.post("/v1/tracked-shows/$existingId/delete")
                val missing = client.post("/v1/tracked-shows/$missingId/delete")

                // Then
                assertEquals(HttpStatusCode.NoContent, deleted.status)
                assertEquals(HttpStatusCode.NotFound, missing.status)
            }
    }
}
