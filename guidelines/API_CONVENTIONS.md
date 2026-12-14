# API and Contract Conventions

Applied to `:api`, `:site`, `:admin` application modules.

## Types and Contracts

- **Prefer immutable `data class` DTOs** with `val` properties for request/response payloads.
- **Never give nullable DTO properties a `= null` default value.** The framework registers Protobuf
  content negotiation with `encodeDefaults = true`, and `kotlinx.serialization.protobuf` rejects
  `null` on optional properties (`'null' is not supported for optional properties in ProtoBuf`).
  Declare nullable fields as `val foo: Bar?` without a default so Protobuf omits them cleanly on
  the wire.
- **Keep persistence entities and domain models separate** from API contract DTOs when necessary.
- **Document business rules on interfaces** rather than implementations.

```kotlin
data class AnimeDto(
    val id: UUID,
    val name: String,
    val description: String?
)
```

## DTO Mapping

A DTO field has the **same type as its model field**: a `Uuid` stays a `Uuid`, a nested model gets its own
DTO with the equivalent types. No identifier is stringified - the transport carries the domain types.

- **One DTO per file.** A file never holds several DTOs: `AnimeDto.kt` carries `AnimeDto` only.
- **Group the DTO package by entity.** `dtos/` is split into `anime/`, `episode/`, `image/`,
  `localization/`, `requests/`; a DTO lives in the package of the entity it describes, not in one
  flat list. Shared children (`AdminImageDto`, `AdminLocalizationDto`) sit in their own package and
  are imported by the parent DTOs, so the tree tells which aggregate owns which payload.
- **One DTO for both transports.** REST controllers and GraphQL queries return the very same DTO
  type: a GraphQL-specific duplicate DTO is forbidden. GraphQL queries live in
  `graphql/queries/`, DTOs stay in `dtos/`.
- **A mapping is an extension function on the source model, declared in the DTO file it builds:**
  `fun Anime.toDto(): AnimeDto`, `fun AnimeLocalization.toDto(): AnimeLocalizationDto` — never a
  companion factory, never a top-level function without receiver.
- **Map lists with method references, never with lambdas:** `animes.map(Anime::toDto)`.
- **Error responses use `MessageDto.error(...)`** (framework `fr.shikkanime.ktor.dtos`), never a raw
  `String`; the OpenAPI response type is `ErrorMessageDto::class`.
- **A controller parameter is typed with its real domain type, never with `String` to re-parse it:**
  `@PathParam("id") id: Uuid`. The framework resolver converts textual parameters and answers an
  HTTP 400 carrying a `MessageDto` error when a non-nullable parameter's value does not match its
  type. A nullable parameter is optional by nature: a missing or unconvertible value resolves to
  `null`, it never refuses the request.

```kotlin
@Serializable
data class AnimeDto(
    val id: Uuid,
    val localizations: List<AnimeLocalizationDto>
)

fun Anime.toDto(): AnimeDto =
    AnimeDto(
        id = requireNotNull(id),
        localizations = localizations.map(AnimeLocalization::toDto)
    )
```

## Controllers and Routes

- **Every HTTP endpoint must be a `@RestController`** implementing `IController`, bound through
  `ControllerBinder.register(...)` — never a raw Ktor `Route` extension (`get(...)`, `post(...)`).
- **Prefer one return type** per controller method when possible.
- **Use `ResponseEntity`** when an endpoint needs multiple response types or custom status codes.
- **Use `ResponseEntity.binary`, `ResponseEntity.notModified`, and `ResponseEntity.redirect`** for
  raw binary payloads, cache revalidation, and redirects without leaving the controller pipeline.
  `BinaryContent` and `NotModifiedContent` wrap the `etag` argument in double quotes automatically,
  so pass the raw validator token rather than pre-quoted text.
- **Read request headers with `@HttpHeader`** (e.g. `@HttpHeader(name = HttpHeaders.IfNoneMatch, required = false)`)
  so the parameter participates in binding and OpenAPI documentation.
- **Every exposed API route should include `@Operation` and `@ApiResponses` OpenAPI documentation.**
- **Reuse Ktor modules** (`configureDefaultModules()`, `configureSwaggerRoute()`) provided by `shikkanime-framework:ktor`.

```kotlin
@RestController("/v1/animes")
@Single(binds = [IController::class])
class AnimeController(private val animeService: AnimeService) : IController {
    @GetMapping
    @Operation("List stored animes", tags = ["Animes"])
    @ApiResponses([ApiResponse(200, "The stored animes", List::class, [AnimeDto::class])])
    fun findAll(): List<AnimeDto> = animeService.findAll().map(AnimeWithChildren::toDto)
}
```
