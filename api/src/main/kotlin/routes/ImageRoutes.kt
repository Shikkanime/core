package fr.shikkanime.api.routes

import fr.shikkanime.core.LoggerFactory
import fr.shikkanime.database.services.ImageService
import fr.shikkanime.ktor.dtos.MessageDto
import fr.shikkanime.media.cache.ImageProxyService
import fr.shikkanime.media.cache.imageVersionHash
import io.ktor.http.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
 * Registers the on-demand image proxy endpoint `GET /v1/images/{id}`.
 *
 * Resolves the stored [fr.shikkanime.models.Image] metadata, validates `If-None-Match` ETags before
 * touching disk or upstream, and delegates cache misses to [imageProxyService].
 *
 * @receiver Ktor routing tree where the endpoint is mounted.
 * @param imageService Service resolving stored artwork metadata.
 * @param imageProxyService Cache-backed proxy transcoding source URLs on demand.
 * @see [ImageProxyService]
 * @see [ImageService]
 */
fun Route.imageRoutes(
    imageService: ImageService,
    imageProxyService: ImageProxyService
) {
    get("/v1/images/{id}") {
        val rawId = call.parameters["id"].orEmpty()
        val id = runCatching { Uuid.parse(rawId) }.getOrNull()
        if (id == null) {
            call.respond(HttpStatusCode.BadRequest, MessageDto.error("Invalid image identifier"))
            return@get
        }

        val image = imageService.findById(id)
        if (image == null) {
            call.respond(HttpStatusCode.NotFound, MessageDto.error("Image not found"))
            return@get
        }

        val format = imageProxyService.config.targetFormat
        val expectedEtag = "\"${imageVersionHash(image.url, image.type, format)}\""
        val hasVersion = call.request.queryParameters["v"]?.isNotBlank() == true
        val cacheControl = if (hasVersion)
            "public, max-age=31536000, immutable"
        else
            "public, max-age=86400"

        call.response.header(HttpHeaders.ETag, expectedEtag)
        call.response.header(HttpHeaders.CacheControl, cacheControl)

        if (matchesIfNoneMatch(call.request.headers[HttpHeaders.IfNoneMatch], expectedEtag)) {
            call.respond(HttpStatusCode.NotModified)
            return@get
        }

        val resolved = try {
            withContext(Dispatchers.IO) {
                imageProxyService.resolve(image)
            }
        } catch (e: IOException) {
            logger.warning("Failed to resolve image $id: ${e.message}")
            call.respond(HttpStatusCode.BadGateway, MessageDto.error("Unable to load image"))
            return@get
        }

        call.respondBytes(resolved.bytes, ContentType.parse(resolved.format.mimeType))
    }
}
