package fr.shikkanime.admin.usecases.impl

import fr.shikkanime.admin.dtos.trackedshow.AdminTrackedShowDto
import fr.shikkanime.admin.dtos.trackedshow.toAdminDto
import fr.shikkanime.admin.usecases.DuplicateTrackedShowException
import fr.shikkanime.admin.usecases.TrackedShowUseCase
import fr.shikkanime.core.pagination.PageRequest
import fr.shikkanime.database.services.TrackedShowService
import fr.shikkanime.ktor.pagination.PageDto
import fr.shikkanime.ktor.pagination.toDto
import fr.shikkanime.models.Platform
import fr.shikkanime.models.TrackedShow
import fr.shikkanime.models.TrackedShowWithAnime
import org.koin.core.annotation.Single
import kotlin.uuid.Uuid

private val PRIME_VIDEO_ID_REGEX = Regex("^[A-Z0-9]{10,40}$")
private const val MAX_LABEL_LENGTH = 255

@Single
class TrackedShowUseCaseImpl(
    private val trackedShowService: TrackedShowService
) : TrackedShowUseCase {

    /**
     * Validates that the target platform supports database-managed tracked shows.
     *
     * @param platform platform requested by the administrator.
     * @return nothing.
     * @throws IllegalArgumentException when the platform uses a global feed instead.
     */
    private fun requireSupportedPlatform(platform: Platform) {
        require(platform == Platform.PRIME_VIDEO) {
            "Tracked shows are only supported for Prime Video"
        }
    }

    /**
     * Extracts and validates the compact Prime Video identifier from either a raw ID or a detail URL.
     *
     * @param rawPlatformId raw identifier or Prime Video / Amazon detail URL.
     * @return the normalized uppercase compact identifier.
     * @throws IllegalArgumentException when the input does not yield a valid identifier.
     */
    private fun normalizePrimeVideoId(rawPlatformId: String): String {
        val trimmed = rawPlatformId.trim()
        val extracted = if ("/detail/" in trimmed)
            trimmed.substringAfter("/detail/")
                .substringBefore('/')
                .substringBefore('?')
                .substringBefore('#')
        else
            trimmed

        val normalized = extracted.trim()
            .uppercase()
        require(PRIME_VIDEO_ID_REGEX.matches(normalized)) {
            "Invalid Prime Video show identifier or URL"
        }
        return normalized
    }

    /**
     * Trims an optional label, converting blanks to `null` and enforcing the column length limit.
     *
     * @param rawLabel raw label submitted by the administrator.
     * @return sanitized label, or `null` when absent or blank.
     * @throws IllegalArgumentException when the trimmed label exceeds [MAX_LABEL_LENGTH].
     */
    private fun sanitizeLabel(rawLabel: String?): String? {
        val trimmed = rawLabel?.trim()
            ?.takeIf(String::isNotEmpty) ?: return null
        require(trimmed.length <= MAX_LABEL_LENGTH) {
            "Label cannot exceed $MAX_LABEL_LENGTH characters"
        }
        return trimmed
    }

    override fun findPage(
        request: PageRequest,
        platform: Platform?,
        search: String?
    ): PageDto<AdminTrackedShowDto> =
        // Delegate paging and anime resolution to the database layer
        trackedShowService.findPage(request, platform, search)
            .toDto(TrackedShowWithAnime::toAdminDto)

    override fun create(
        platform: Platform,
        rawPlatformId: String,
        label: String?,
        enabled: Boolean
    ): AdminTrackedShowDto {
        requireSupportedPlatform(platform)
        val normalizedId = normalizePrimeVideoId(rawPlatformId)
        val sanitizedLabel = sanitizeLabel(label)

        // Reject duplicate platform identifiers with an explicit conflict error
        if (trackedShowService.findByPlatformAndPlatformId(platform, normalizedId) != null)
            throw DuplicateTrackedShowException("This show is already tracked")

        // Persist the new tracked show record
        val saved = trackedShowService.save(
            TrackedShow(
                id = null,
                createdAt = null,
                updatedAt = null,
                platform = platform,
                platformId = normalizedId,
                label = sanitizedLabel,
                enabled = enabled
            )
        )

        val savedId = requireNotNull(saved.id)
        // Re-read with anime enrichment so already harvested shows link immediately
        return trackedShowService.findById(savedId)
            ?.toAdminDto()
            ?: TrackedShowWithAnime(saved, animeId = null, animeTitle = null)
                .toAdminDto()
    }

    override fun update(id: Uuid, label: String?, enabled: Boolean): AdminTrackedShowDto? {
        val sanitizedLabel = sanitizeLabel(label)
        // Load the existing tracked show before updating editable fields
        val existing = trackedShowService.findById(id) ?: return null

        // Persist the updated label and enabled state
        val saved = trackedShowService.save(
            existing.trackedShow.copy(
                label = sanitizedLabel,
                enabled = enabled
            )
        )

        return existing.copy(trackedShow = saved)
            .toAdminDto()
    }

    override fun delete(id: Uuid): Boolean =
        // Remove the tracked show entry while leaving harvested catalog rows intact
        trackedShowService.deleteById(id)
}
