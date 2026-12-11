# Architecture Guide

Respect the multi-module project layers and responsibilities:

```text
               +-----------------------------------+
               |              :models              |
               | (Pure Domain Objects & Enums)     |
               +--------+-----------------+--------+
                        ^                 ^
                        |                 |
         +--------------+----+     +------+----------------------------+
         |      :media       |     |             :database             |
         | (Native ImageIO   |     | (Exposed Entities, Tables, Repos) |
         |  Codecs & Resize) |     +-----------------+-----------------+
         +--------------+----+                       ^
                        ^                            |
        +---------------+--------+-------------------+----+----------------+
        |                        |                        |                |
  +-----+----+             +-----+----+            +------+---+     +------+----+
  |   :api   |             |  :site   |            |  :admin  |     |   :jobs   |
  |  (Ktor)  |             |  (Web)   |            |  (Admin) |     |  (Worker) |
  +----------+             +----------+            +----------+     +-----------+
```

## Module Responsibilities

### `:models` (Domain Layer)
- Pure Kotlin module with **zero external framework dependencies**.
- Contains domain models (`Anime`, `Episode`, `Metadata`), domain enums (`LangType`, `PlatformType`), and projection classes.
- Models must be immutable (`data class` with `val`).

### `:media` (Image Processing & Codecs)
- Native image transcoding and proxy module with zero third-party image/codec libraries, built on JDK 25 FFM (`java.lang.foreign`), Java2D, and `javax.imageio.spi`.
- Registers native codecs (currently WebP via `libwebp`, extensible to AVIF) with `ImageIO` via `META-INF/services/` and provides `ImageResizer` and `ImageConverter` against `:models`'s `ImageType`.
- Exposes `MediaModule` (`@Module @ComponentScan("fr.shikkanime.media")`) for Koin injection in application modules (same pattern as `DatabaseModule`).

### `:database` (Persistence Layer)
- Manages database access using Exposed and `DatabaseWrapper`.
- Defines Exposed tables (`UUIDTable`) and entities (`UUIDEntity`).
- Entities and tables **must be `internal`** to `:database` and **never leak** to application modules.
- Repositories extend `EntityRepository` and expose functions returning pure `:models` domain objects.

### Application Modules (`:api`, `:site`, `:admin`, `:jobs`)
- Independent application entry points, runnable in separate Docker containers.
- Depend on `:models` and `:database`.
- **Must remain independent of each other** (e.g., `:api` does not depend on `:site` or `:admin`).
- **Controllers / Routes** expose HTTP endpoints and delegate business logic to services.
- **Services** orchestrate business rules.

## Source Directory Structure and Packaging

Kotlin allows package declarations to be decoupled from the physical folder tree. To keep the project structure clean and concise, **do not** mirror the full package prefix in directories:

- **Root directory**: Place source files directly under `src/main/kotlin/`, `src/test/kotlin/`, or `src/testFixtures/kotlin/` without prefix directories such as `fr/shikkanime/<module>/`.
- **Package declarations**: Every Kotlin file **must** still declare its full package (e.g., `package fr.shikkanime.<module>...`).
- **Subdirectories**: Folders under `kotlin/` should only be used to organize logical layers or sub-packages (e.g., `entities/`, `repositories/`, `services/`, `usecases/`, `controllers/`, `builders/`).

## Core Technologies
- **Language**: Kotlin (JVM Toolchain 21)
- **Frameworks**: `shikkanime-framework` (`core`, `exposed`, `ktor`, `validator`)
- **Web**: Ktor (CIO engine), Swagger / OpenAPI
- **Database**: Exposed, HikariCP, H2 / PostgreSQL
- **Build System**: Gradle Kotlin DSL with Version Catalog
