package fr.shikkanime.admin.controllers

import fr.shikkanime.admin.dtos.requests.CreateTrackedShowRequest
import fr.shikkanime.admin.dtos.requests.UpdateTrackedShowRequest
import fr.shikkanime.admin.dtos.trackedshow.AdminTrackedShowDto
import fr.shikkanime.admin.security.AdminOnly
import fr.shikkanime.admin.usecases.DuplicateTrackedShowException
import fr.shikkanime.admin.usecases.TrackedShowUseCase
import fr.shikkanime.ktor.*
import fr.shikkanime.ktor.dtos.ErrorMessageDto
import fr.shikkanime.ktor.dtos.MessageDto
import fr.shikkanime.ktor.pagination.PageDto
import fr.shikkanime.ktor.pagination.PageQuery
import fr.shikkanime.models.Platform
import io.ktor.http.HttpStatusCode
import org.koin.core.annotation.Single
import kotlin.uuid.Uuid

/**
 * Administration API for managing streaming platform tracked shows.
 */
@Suppress("unused")
@AdminOnly
@RestController("/v1/tracked-shows")
@Single(binds = [IController::class])
class TrackedShowController(
    private val trackedShowUseCase: TrackedShowUseCase
) : IController {
    /**
     * Lists one page of tracked shows.
     *
     * @param query requested page and size, validated before the endpoint runs.
     * @param platform optional platform filter.
     * @param search optional search term matched against platform identifier, label or row ID.
     * @return one page of tracked shows with pagination bounds.
     */
    @GetMapping
    @Operation(
        "List tracked shows",
        description = "Returns one page of streaming platform tracked shows, optionally filtered by " +
            "platform and search term.",
        tags = ["TrackedShows"]
    )
    @ApiResponses([
        ApiResponse(200, "One page of tracked shows", PageDto::class, [AdminTrackedShowDto::class])
    ])
    fun findAll(
        @Valid @ModelAttribute query: PageQuery,
        @QueryParam(name = "platform", required = false) platform: Platform?,
        @QueryParam(name = "search", required = false) search: String?
    ): PageDto<AdminTrackedShowDto> =
        trackedShowUseCase.findPage(query.toPageRequest(), platform, search)

    /**
     * Registers a new tracked show.
     *
     * @param request payload carrying the platform, compact ID or URL, optional label and flag.
     * @return the created tracked show, or an error response on invalid input or duplicate entry.
     */
    @PostMapping
    @Operation(
        "Create a tracked show",
        description = "Adds a Prime Video show identifier (or detail URL) to the database-backed " +
            "tracking list so the jobs scheduler harvests it automatically.",
        tags = ["TrackedShows"]
    )
    @ApiResponses([
        ApiResponse(201, "The created tracked show", AdminTrackedShowDto::class),
        ApiResponse(400, "The platform or identifier is invalid", ErrorMessageDto::class),
        ApiResponse(409, "The show is already tracked", ErrorMessageDto::class)
    ])
    fun create(
        @RequestBody @Valid request: CreateTrackedShowRequest
    ): ResponseEntity<*> =
        try {
            val created = trackedShowUseCase.create(
                platform = request.platform,
                rawPlatformId = request.platformId,
                label = request.label,
                enabled = request.enabled
            )
            ResponseEntity.created(created)
        } catch (e: DuplicateTrackedShowException) {
            ResponseEntity.conflict(MessageDto.error(e.message ?: "This show is already tracked"))
        } catch (e: IllegalArgumentException) {
            ResponseEntity.badRequest(MessageDto.error(e.message ?: "Invalid tracked show request"))
        }

    /**
     * Updates the label or enabled state of a tracked show.
     *
     * @param id identifier of the tracked show to update.
     * @param request payload carrying the updated label and enabled state.
     * @return the updated tracked show, or an error response when invalid or missing.
     */
    @PatchMapping("/{id}")
    @Operation(
        "Update a tracked show",
        description = "Updates the optional label or enabled flag of a tracked show.",
        tags = ["TrackedShows"]
    )
    @ApiResponses([
        ApiResponse(200, "The updated tracked show", AdminTrackedShowDto::class),
        ApiResponse(400, "The update payload is invalid", ErrorMessageDto::class),
        ApiResponse(404, "No tracked show carries this identifier", ErrorMessageDto::class)
    ])
    fun update(
        @PathParam("id") id: Uuid,
        @RequestBody @Valid request: UpdateTrackedShowRequest
    ): ResponseEntity<*> =
        try {
            trackedShowUseCase.update(id, request.label, request.enabled)
                ?.let(ResponseEntity.Companion::ok)
                ?: ResponseEntity.notFound(MessageDto.error("Tracked show not found"))
        } catch (e: IllegalArgumentException) {
            ResponseEntity.badRequest(MessageDto.error(e.message ?: "Invalid tracked show update"))
        }

    /**
     * Deletes a tracked show by identifier.
     *
     * @param id identifier of the tracked show to remove.
     * @return HTTP 204 when removed, or HTTP 404 when no tracked show carries [id].
     */
    @PostMapping("/{id}/delete")
    @Operation(
        "Delete a tracked show",
        description = "Removes a tracked show from the database list without deleting harvested animes.",
        tags = ["TrackedShows"]
    )
    @ApiResponses([
        ApiResponse(204, "Tracked show deleted", Unit::class),
        ApiResponse(404, "No tracked show carries this identifier", ErrorMessageDto::class)
    ])
    fun delete(
        @PathParam("id") id: Uuid
    ): ResponseEntity<*> =
        if (trackedShowUseCase.delete(id))
            ResponseEntity(null, HttpStatusCode.NoContent)
        else
            ResponseEntity.notFound(MessageDto.error("Tracked show not found"))
}
