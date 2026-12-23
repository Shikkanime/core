package fr.shikkanime.admin.controllers

import fr.shikkanime.admin.security.AdminPrincipal
import fr.shikkanime.database.builders.impl.ImageMockKBuilder
import fr.shikkanime.database.services.ImageService
import fr.shikkanime.ktor.ControllerBinder
import fr.shikkanime.ktor.configureDefaultModules
import fr.shikkanime.ktor.security.SecurityPolicy
import fr.shikkanime.ktor.security.configureSecurity
import fr.shikkanime.media.ImageFormat
import fr.shikkanime.media.cache.ImageProxyConfig
import fr.shikkanime.media.cache.ImageProxyService
import fr.shikkanime.media.cache.ImageSourceFetcher
import fr.shikkanime.media.cache.imageVersionHash
import fr.shikkanime.models.ImageType
import fr.shikkanime.models.UserRole
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.routing.*
import io.ktor.server.testing.*
import io.mockk.every
import io.mockk.impl.annotations.MockK
import io.mockk.junit5.MockKExtension
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.junit.jupiter.api.io.TempDir
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.file.Path
import javax.imageio.ImageIO
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

@ExtendWith(MockKExtension::class)
@DisplayName("tests for the Admin image controller")
class ImageControllerTest {
    @MockK private lateinit var imageService: ImageService

    @TempDir
    lateinit var tempDir: Path

    private fun Application.registerController(proxy: ImageProxyService) {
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
            ControllerBinder.register(this, listOf(ImageController(imageService, proxy)))
        }
    }

    private fun samplePng(): ByteArray {
        val image = BufferedImage(64, 48, BufferedImage.TYPE_INT_RGB)
        val graphics = image.createGraphics()
        try {
            graphics.color = Color(200, 80, 40)
            graphics.fillRect(0, 0, 64, 48)
        } finally {
            graphics.dispose()
        }
        val out = ByteArrayOutputStream()
        ImageIO.write(image, "png", out)
        return out.toByteArray()
    }

    @Test
    @DisplayName("should serve transcoded WebP bytes on admin endpoint")
    fun `should serve transcoded WebP bytes on admin endpoint`() =
        testApplication {
            // Given
            val imageId = Uuid.random()
            val stored = ImageMockKBuilder {
                id = imageId
                type = ImageType.THUMBNAIL
                url = "https://cdn.example.test/thumb.png"
            }
                .build()
            every { imageService.findById(imageId) } returns stored
            val pngBytes = samplePng()
            val proxy = ImageProxyService(
                config = ImageProxyConfig(cacheDir = tempDir),
                fetcher = ImageSourceFetcher { pngBytes },
                startCleanupScheduler = false
            )
            val version = imageVersionHash(stored.url, stored.type, ImageFormat.WEBP)

            application {
                configureDefaultModules()
                registerController(proxy)
            }

            // When
            val response = client.get("/v1/images/$imageId?v=$version")
            val decoded = ImageIO.read(ByteArrayInputStream(response.readRawBytes()))

            // Then
            assertEquals(HttpStatusCode.OK, response.status)
            assertEquals(
                ContentType.parse("image/webp"),
                response.contentType()
                    ?.withoutParameters()
            )
            assertEquals("\"$version\"", response.headers[HttpHeaders.ETag])
            assertTrue(response.headers[HttpHeaders.CacheControl]?.contains("immutable") == true)
            assertNotNull(decoded)
            assertEquals(1560, decoded.width)
            assertEquals(2340, decoded.height)
        }

    @Test
    @DisplayName("should return 304, 400 and 404 appropriately on admin endpoint")
    fun `should return 304, 400 and 404 appropriately on admin endpoint`() =
        testApplication {
            // Given
            val imageId = Uuid.random()
            val unknown = Uuid.random()
            val stored = ImageMockKBuilder {
                id = imageId
                type = ImageType.BANNER
                url = "https://cdn.example.test/banner.png"
            }
                .build()
            every { imageService.findById(imageId) } returns stored
            every { imageService.findById(unknown) } returns null
            val proxy = ImageProxyService(
                config = ImageProxyConfig(cacheDir = tempDir),
                fetcher = ImageSourceFetcher { error("Should not fetch on 304") },
                startCleanupScheduler = false
            )
            val version = imageVersionHash(stored.url, stored.type, ImageFormat.WEBP)

            application {
                configureDefaultModules()
                registerController(proxy)
            }

            // When & Then
            val notModified = client.get("/v1/images/$imageId?v=$version") {
                header(HttpHeaders.IfNoneMatch, "\"$version\"")
            }
            assertEquals(HttpStatusCode.NotModified, notModified.status)
            assertEquals("\"$version\"", notModified.headers[HttpHeaders.ETag])
            assertEquals(HttpStatusCode.BadRequest, client.get("/v1/images/bad-uuid").status)
            assertEquals(HttpStatusCode.NotFound, client.get("/v1/images/$unknown").status)
        }

    @Test
    @DisplayName("should return 502 Bad Gateway when upstream image fetch fails")
    fun `should return 502 Bad Gateway when upstream image fetch fails`() =
        testApplication {
            // Given
            val imageId = Uuid.random()
            val stored = ImageMockKBuilder {
                id = imageId
                type = ImageType.THUMBNAIL
                url = "https://cdn.example.test/fail.png"
            }
                .build()
            every { imageService.findById(imageId) } returns stored
            val proxy = ImageProxyService(
                config = ImageProxyConfig(cacheDir = tempDir),
                fetcher = ImageSourceFetcher { throw IOException("Upstream timeout") },
                startCleanupScheduler = false
            )

            application {
                configureDefaultModules()
                registerController(proxy)
            }

            // When
            val response = client.get("/v1/images/$imageId")

            // Then
            assertEquals(HttpStatusCode.BadGateway, response.status)
        }

    @Test
    @DisplayName("should snap requested width onto per-type tiers and reject non-positive width")
    fun `should snap requested width onto per-type tiers and reject non-positive width`() =
        testApplication {
            // Given
            val bannerId = Uuid.random()
            val thumbnailId = Uuid.random()
            val banner = ImageMockKBuilder {
                id = bannerId
                type = ImageType.BANNER
                url = "https://cdn.example.test/banner.png"
            }
                .build()
            val thumbnail = ImageMockKBuilder {
                id = thumbnailId
                type = ImageType.THUMBNAIL
                url = "https://cdn.example.test/thumb.png"
            }
                .build()
            every { imageService.findById(bannerId) } returns banner
            every { imageService.findById(thumbnailId) } returns thumbnail
            val pngBytes = samplePng()
            val proxy = ImageProxyService(
                config = ImageProxyConfig(cacheDir = tempDir),
                fetcher = ImageSourceFetcher { pngBytes },
                startCleanupScheduler = false
            )
            val canonicalHash = imageVersionHash(banner.url, banner.type, ImageFormat.WEBP)
            val tierHash = imageVersionHash(banner.url, banner.type, ImageFormat.WEBP, 160)

            application {
                configureDefaultModules()
                registerController(proxy)
            }

            // When & Then
            val bannerResized = client.get("/v1/images/$bannerId?v=$canonicalHash&w=160")
            val decodedBanner = ImageIO.read(ByteArrayInputStream(bannerResized.readRawBytes()))
            assertEquals(HttpStatusCode.OK, bannerResized.status)
            assertNotEquals(canonicalHash, tierHash)
            assertEquals("\"$tierHash\"", bannerResized.headers[HttpHeaders.ETag])
            assertNotNull(decodedBanner)
            assertEquals(320, decodedBanner.width)
            assertEquals(180, decodedBanner.height)

            val thumbResized = client.get("/v1/images/$thumbnailId?w=80")
            val decodedThumb = ImageIO.read(ByteArrayInputStream(thumbResized.readRawBytes()))
            assertEquals(HttpStatusCode.OK, thumbResized.status)
            assertNotNull(decodedThumb)
            assertEquals(200, decodedThumb.width)
            assertEquals(300, decodedThumb.height)

            val tier304 = client.get("/v1/images/$bannerId?v=$canonicalHash&w=160") {
                header(HttpHeaders.IfNoneMatch, "\"$tierHash\"")
            }
            assertEquals(HttpStatusCode.NotModified, tier304.status)

            val wrongEtag = client.get("/v1/images/$bannerId?v=$canonicalHash&w=160") {
                header(HttpHeaders.IfNoneMatch, "\"$canonicalHash\"")
            }
            assertEquals(HttpStatusCode.OK, wrongEtag.status)

            assertEquals(HttpStatusCode.BadRequest, client.get("/v1/images/$bannerId?w=0").status)
            assertEquals(HttpStatusCode.BadRequest, client.get("/v1/images/$bannerId?w=-10").status)
        }
}
