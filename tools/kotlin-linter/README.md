# Kotlin Linter Gradle Plugin

Ultra-fast, standalone, zero-dependency Gradle plugin for linting Kotlin codebases in a single
buffered streaming pass (~20–40 ms on typical multi-module projects, < 100 ms on 1,000 files):

- **Cognitive Complexity (`kotlin:S3776`)**: pure Kotlin streaming lexer & recursive-descent
  complexity scorer running directly in the warm Gradle daemon (zero external dependencies,
  O(1) buffer memory even on multi-megabyte files).
- **Code Line Length**: O(1)-memory streaming scan executed simultaneously on every 16 KiB chunk
  as files are read once from disk, ignoring leading indentation, comments, and KDoc.
- **Unused Imports**: zero-allocation bitmask tracking across code, string templates (`$ident`),
  and KDoc links (`[Type]`, `@see Type`), ignoring wildcards (`*`) and Kotlin operator conventions.
- **Unused Functions**: detects dead `private` functions (including self-recursive dead functions)
  as well as cross-file unreferenced `internal`/`public` functions, excluding overrides, operators,
  abstract/interface contracts, `main`, test/framework entrypoints, and `@Suppress`.
- **Complete Function KDoc**: ensures every non-`override`, non-test function carries KDoc with a
  summary, `@param` for every parameter, `@return`, and `@see`.
- **Constant Placement**: ensures constants (`const val`, `UPPER_SNAKE_CASE` `val`, and
  constant-bearing `companion object` blocks) are placed at the beginning of their class or object.

Designed to be embedded via Gradle `includeBuild` or extracted into its own Git repository and
mounted as a Git submodule across multiple projects.

## Usage in Any Gradle Project

### 1. Include the build (`settings.gradle.kts`)

```kotlin
pluginManagement {
    if (file("tools/kotlin-linter/settings.gradle.kts").isFile)
        includeBuild("tools/kotlin-linter")
}
```

### 2. Apply the plugin (`build.gradle.kts`)

```kotlin
plugins {
    id("kotlin-linter")
}
```

Optional configuration:

```kotlin
kotlinLinter {
    excludedDirectories.addAll("generated", "guidelines")
    failOnViolation.set(true)
    // sourcePaths.from("src/main/kotlin") // optional, defaults to project root

    complexity {
        enabled.set(true)
        maxComplexity.set(15)
        suffixes.set(setOf(".kt"))
    }

    lineLength {
        enabled.set(true)
        maxLength.set(110)
        suffixes.set(setOf(".kt", ".kts"))
    }

    unusedImports {
        enabled.set(true)
        suffixes.set(setOf(".kt"))
    }

    unusedFunctions {
        enabled.set(true)
        checkPublic.set(true)
        suffixes.set(setOf(".kt"))
        // excludedPaths.addAll("models/src/main/kotlin")
    }

    kdoc {
        enabled.set(true)
        includePrivate.set(true)
        requireReturn.set(true)
        requireSee.set(true)
        excludeTestFiles.set(true)
        suffixes.set(setOf(".kt"))
    }

    constantOrder {
        enabled.set(true)
        suffixes.set(setOf(".kt"))
    }
}
```

### 3. Run the tasks

```bash
# Unified single-pass linter (all 6 rules, 1 disk read per file)
./gradlew lintKotlin
./gradlew -q lintKotlin --paths=jobs --explain
./gradlew -q lintKotlin --json --no-fail

# Individual rules
./gradlew checkComplexity --paths=jobs/src/main/kotlin/MyFile.kt --explain
./gradlew checkLineLength --paths=jobs,models --max-length=110
./gradlew checkUnusedImports
./gradlew checkUnusedFunctions --private-only
./gradlew checkKDoc
./gradlew checkConstantOrder
```

## Extracting as a Standalone Git Submodule

This directory has zero runtime dependencies and zero references to any parent project:

```bash
git submodule add <your-repo-url> tools/kotlin-linter
```

## Portability & Testing

- **Zero runtime dependencies**: pure Kotlin stdlib — no Kotlin compiler version coupling and no
  classloader conflicts with `buildSrc`, KGP, AGP, or KSP.
- **Single-pass streaming I/O**: reads every file strictly once in 16 KiB chunks (handles
  multi-megabyte files without loading full file text into memory).
- **JVM compatibility**: bytecode targets JVM 17 (runs on JDK 17, 21, 25+).
- **Gradle Configuration Cache**: fully compatible (`org.gradle.configuration-cache=true`).
- **Tests & Benchmarks**: run `./gradlew -p tools/kotlin-linter test`.
