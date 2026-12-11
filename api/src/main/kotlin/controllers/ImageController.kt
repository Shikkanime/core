package fr.shikkanime.api.controllers

import fr.shikkanime.core.LoggerFactory
import fr.shikkanime.database.services.ImageService
import fr.shikkanime.ktor.*
import fr.shikkanime.ktor.dtos.ErrorMessageDto
import fr.shikkanime.ktor.dtos.MessageDto
import fr.shikkanime.media.cache.ImageProxyService
import fr.shikkanime.media.cache.imageVersionHash
import io.ktor.http.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koin.core.annotation.Single
import java.io.IOException
import kotlin.uuid.Uuid

private val logger = LoggerFactory.getLogger()

/**
 * Checks whether an HTTP `If-None-Match` header carries [expectedEtag].
 *
 * @param header Raw `If-None-Match` request header value.
 * @param expectedEtag Quoted ETag computed for the current artwork variant.
 * @return `true` when any entity tag in [header] matches [expectedEtag].
 */
private fun matchesIfNoneMatch(header: String?, expectedEtag: String): Boolean =
    header != null && header.split(",").any { it.trim() == expectedEtag }

/**
 * On-demand image proxy controller serving artwork converted to the target cache format.
 */
@Suppress("unused")
@RestController("/v1/images")
@Single(binds = [IController::class])
class ImageController(
    private val imageService: ImageService,
    private val imageProxyService: ImageProxyService
) : IController {
    /**
     * Resolves and serves one stored image converted on demand.
     *
     * Validates `If-None-Match` ETags before touching disk or upstream, snaps any optional
     * `w` query width onto role-specific tiers, and delegates cache misses to [imageProxyService].
     *
     * @param id Identifier of the stored image to serve.
     * @param version Optional deterministic version query token enabling immutable caching.
     * @param width Optional desired display width snapped onto role-specific tiers.
     * @param ifNoneMatch Optional `If-None-Match` header sent by the client.
     * @return the converted image bytes, HTTP 304 when unchanged, or an error payload.
     * @see [ImageProxyService.resolve]
     * @see [ImageService.findById]
     */
    @GetMapping("/{id}")
    @Operation(
        "Get a stored image",
        description = "Serves a stored artwork image converted on demand, optionally snapped " +
            "to role-specific width tiers via `w`, with HTTP caching headers.",
        tags = ["Images"]
    )
    @ApiResponses([
        ApiResponse(200, "The converted image bytes", ByteArray::class),
        ApiResponse(304, "The cached image is still current", Unit::class),
        ApiResponse(400, "The image identifier or requested width is invalid", ErrorMessageDto::class),
        ApiResponse(404, "No image carries this identifier", ErrorMessageDto::class),
        ApiResponse(502, "Unable to load or convert the upstream image", ErrorMessageDto::class)
    ])
    suspend fun findById(
        @PathParam("id") id: Uuid,
        @QueryParam(name = "v", required = false) version: String?,
        @QueryParam(name = "w", required = false) width: Int?,
        @HttpHeader(name = HttpHeaders.IfNoneMatch, required = false) ifNoneMatch: String?
    ): ResponseEntity<*> {
        if (width != null && width <= 0)
            return ResponseEntity.badRequest(MessageDto.error("Invalid image width"))

        val image = imageService.findById(id)
            ?: return ResponseEntity.notFound(MessageDto.error("Image not found"))

        val versionHash = imageVersionHash(
            image.url,
            image.type,
            imageProxyService.config.targetFormat,
            width
        )
        if (matchesIfNoneMatch(ifNoneMatch, "\"$versionHash\""))
            return ResponseEntity.notModified(versionHash)

        val resolved = try {
            withContext(Dispatchers.IO) {
                imageProxyService.resolve(image, width)
            }
        } catch (e: IOException) {
            logger.warning("Failed to resolve image $id: ${e.message}")
            return ResponseEntity(MessageDto.error("Unable to load image"), HttpStatusCode.BadGateway)
        }

        val cacheControl = if (version.isNullOrBlank())
            "public, max-age=86400"
        else
            "public, max-age=31536000, immutable"

        return ResponseEntity.binary(
            payload = resolved.bytes,
            contentType = ContentType.parse(resolved.format.mimeType),
            etag = versionHash,
            cacheControl = cacheControl
        )
    }
}
