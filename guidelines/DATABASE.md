# Database Module Guidelines

The `:database` module encapsulates all persistence logic using Exposed and `DatabaseWrapper`.

## Entity & Table Encapsulation

- All Exposed tables (`UUIDTable`) and entities (`UUIDEntity`) **must be declared `internal`**.
- Entities **must never be returned** by public repository methods. Public methods must return domain models from `:models`.

```kotlin
// Internal table
internal object AnimeTable : UUIDTable("animes") {
    val name = varchar("name", 255)
    val description = text("description").nullable()
}

// Internal entity
internal class AnimeEntity(id: EntityID<UUID>) : UUIDEntity(id) {
    companion object : UUIDEntityClass<AnimeEntity>(AnimeTable)

    var name by AnimeTable.name
    var description by AnimeTable.description

    fun toModel(): Anime = Anime(id = id.value, name = name, description = description)
}
```

## Writing Repositories

Repositories encapsulate queries and entity mapping.

- **Order the class by kind: constructor and properties, then every non-override helper, then the
  overrides.** A reader meets the query/mapping helpers before the public operations that call them;
  a private helper buried between two overrides hides the shape of the read. This applies to every
  repository of the project, not only the one being edited.
- **A filter on a joined child table selects the parent columns, distinct, through `wrapRows`:**
  `ParentTable.leftJoin(ChildTable).select(ParentTable.columns).withDistinct(true)`. `selectAll()`
  repeats the child columns in the row, and no `distinct` returns one parent per matching child. Use
  `leftJoin` when the parent may legitimately have no child row: an `innerJoin` silently drops it
  even when the parent's own column matches the search.
- **Order a paged read explicitly.** A page without a deterministic `ORDER BY` can repeat or skip a
  row between two requests. Order by the identity column, or by `lowerCase()` when the display is
  case-insensitive, and keep the same order for every page of the same query.
- **Chain the mapping directly on the lookup:** `findById(id)?.toModel(...)` — never wrap a mapping
  in `?.let { entity -> entity.toModel(...) }` and never hold it in an intermediate variable. The
  lookup and the mapping read as one chain. The single accepted wrapper shape is a mapping that
  needs the matched row's own keys to resolve its children (`?.let { it.toModel(findBy(it.id)) }`):
  there, the wrapper is the chain.
- **A lookup by a column of a joined table joins, it never walks:** `AnimeEntity.wrapRows(join)`
  reads the anime in one round trip; finding the link rows and then re-fetching each target is an
  N+1 (see [PERFORMANCE.md](./PERFORMANCE.md)).
- **An entity never calls a repository or a service.** Entities only map rows; when a table cannot
  be reached by a relation (the shared image table), the repository resolves the rows and passes
  them to the mapping: `it.toModel(imageRepository.findAllByEntityId(it.id.value))`.

### Custom "Upsert" DSL (`EntityRepository`)

Internal repositories extend `EntityRepository<UUID, ENTITY>` which provides standard methods (`findById`, `findAllByIds`) and an upsert DSL: `ifExists`, `newIfNotExists`, and `applyFlush`. Concrete repositories must reuse these inherited `EntityRepository` finders (`findById`, `findAllByIds`, `findAll`) instead of duplicating raw `Entity.find { Table.id inList ... }` queries.

`ChangeAwareRepository` adds the change-gated upsert `ifExistsAndHasChanged(candidate, update)`:
the update block runs only when the overridable `hasChanged(stored, candidate)` accepts the
candidate, which keeps a save from rewriting an unchanged row. `hasChanged` defaults to `true` —
the safe fallback, since a forgotten override rewrites the row instead of dropping the write — so
only repositories that care override it; the override may be a plain field comparison or fold a
write guard into the same predicate (the manual-image rule in `ImageRepositoryImpl`, the pinned
broadcast date in `EpisodeRepositoryImpl`). `updatedAt`
is stamped inside the update block, never by the helper, so every written column stays visible at
the call site. `ModelRepository` extends it for the flat model repositories; the aggregate
repositories (`AnimeRepository`, `EpisodeRepository`) extend it directly with their flat model
type (`Anime`, `Episode`) because their `findModelById` returns a `*WithChildren` aggregate that
cannot fit `ModelRepository`'s `MODEL`.

```kotlin
internal class AnimeInternalRepository : EntityRepository<UUID, AnimeEntity>(AnimeEntity)

class AnimeRepository {
    private val repo = AnimeInternalRepository()

    fun findAnimeById(id: UUID): Anime? =
        repo.findById(id)?.toModel()

    fun saveAnime(anime: Anime): Anime {
        val existing = AnimeEntity.findById(anime.id)
        val entity = if (existing != null) {
            existing.apply {
                name = anime.name
                description = anime.description
            }
        } else {
            AnimeEntity.new(anime.id) {
                name = anime.name
                description = anime.description
            }
        }
        return entity.toModel()
    }
}
```

- Use `services/` (e.g. `SiteQueryService`, `AdminQueryService`) for module-specific complex queries.

## Manual overrides on the shared image table

The `image` table is shared by every entity owning artwork, and its rows are upserted by automatic
writes - platform harvests above all. A row carries a `manual` flag: when it is set, `ImageRepository.save`
never replaces the URL on an automatic write (`Image.manual = false`), while a manual write
(`Image.manual = true`) always applies and keeps the flag. This is how the administration pins an
artwork: `AnimeService.saveManualImage` writes the row flagged, `AnimeService.clearManualImage`
releases it so the next harvest owns it again. The flag lives on the `Image` model so the
administration can display which artworks are overridden; it defaults to `false`, so every
existing write path keeps its automatic behavior untouched.

## Manual broadcast date on the episode

The episode row carries the same idea one level up: `episode.manual_release_date` flags
`episode.release_date_time` as pinned by an administrator. `Episode.releaseDateTime` is the
single broadcast date every consumer reads — the public API, the site and the administration —
while `episode_release.release_date_time` keeps the date each platform publishes for its own
license. `EpisodeRepository.saveManualReleaseDate` writes the date flagged,
`EpisodeRepository.clearManualReleaseDate` releases it so the next harvest owns it again.
`EpisodeRepositoryImpl.hasChanged` skips the date comparison and its update block skips the
date assignment while the flag is set, so a harvest keeps refreshing every other episode field
— season, type, number, duration — without ever touching a pinned date. This is what lets a
re-licensed show keep its real broadcast date (Gintama aired in 2007) while its releases carry
the new platform dates.

## Anime identity
An anime is identified by its **normalized title**: `anime.normalized_title`, **unique**. The stored value is
exactly the output of `normalizeTitle` (the historical `getShortName` rules) on the winning localized title -
computed by `canonicalTitle`: the title shared by the most localizations, ties broken by `TITLE_LOCALE_PRIORITY`.
A harvest looks the anime up on that column case-insensitively (`AnimeTable.normalizedTitle.lowerCase()`, matching
`lowercase(Locale.ROOT)` in memory), so no derived lookup column is added to `anime` for case-insensitive matching:
one title, one anime, across platforms. A rename is a new title hence a new anime (both may be merged later), and a
title really shared by two animes is reported as an anomaly. The title is derived from the localized ones - never
entered by hand.

## Episode identity
An episode is identified by **`(anime, season, episode_type, number)`**, unique: a release harvested from two
platforms lands on the same row. A harvest resolves the release first (`episode_release`, unique on
`(episode, platform, platform_id, audio_locale)`), so a video whose numbering changed on its platform keeps
pointing at the same episode, and falls back to the identity for a release seen for the first time. The
localized text lives in `episode_localization` (one row per locale), the release - URL, audio locale,
censorship, release date - in `episode_release` (one row per platform video and audio track). A row carries
exactly one audio locale: a dubbed release and a subtitled one do not share their identifier, their release
date or their URL, and a viewer follows one locale - a video published with several tracks is therefore
stored as one row per track. The metadata of the episode - localized text, artwork, season, type, number,
release date and duration - belongs to the platform with the best `Platform.sortIndex`; every source still
stores its own releases. The release date is the exception: an administrator can pin it through
`manual_release_date`, after which harvests never overwrite it (see *Manual broadcast date on the
episode*).

## Statement cost
Exposed keeps no read cache: every lookup reaches the database, so a save path pays for what it
re-reads. Two rules follow, and the integration suite counts the statements of a creation and of an
update to keep them:

- **The audit columns are computed client-side** (`clientDefault`, never `defaultExpression`). A
  database default makes Exposed re-read the row it has just inserted, which costs one `SELECT` per
  insert.
- **An identity resolved by the caller is not resolved again by the service.** The aggregate
  carries the stored identifier when it updates a known row, and none when it inserts a new one; a
  service that looks the identity up again replays the same reads and can disagree with the caller.
