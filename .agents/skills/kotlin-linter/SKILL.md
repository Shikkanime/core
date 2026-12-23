---
name: kotlin-linter
description: Trigger this whenever Kotlin code is modified. Runs ./gradlew lintKotlin (from the tools/linter/kotlin submodule) covering cognitive complexity, line length, file length, unused imports/functions, KDoc, constant/nested-class order, style, and conventions, and iterates until all violations are resolved.
---

# Kotlin Linter workflow

Use this skill whenever any modifications are made to the Kotlin codebase. It replaces Qodana with the
standalone zero-dependency Gradle plugin mounted inside the unified `Shikkanime/linter` Git submodule
at `tools/linter/kotlin`.

## Prerequisites

- JDK + `./gradlew` (no Docker or external runtime required).
- If `tools/linter/kotlin/settings.gradle.kts` is missing on a fresh clone, initialize the submodule:

```bash
git submodule update --init --recursive tools/linter
```

## Run the linter

Run a full single-pass scan across the repository:

```bash
./gradlew lintKotlin
```

Useful flags and scoped checks:

- `./gradlew -q lintKotlin --paths=<path1,path2>` — scan specific modules or files.
- `./gradlew -q lintKotlin --summary --no-fail` — print per-rule violation counts and top affected files.
- `./gradlew -q lintKotlin --rules=<rule1,rule2> --no-fail` — filter output to specific rules (`complexity`, `line-length`, `unused-import`, `unused-function`, `kdoc`, `constant-order`, `nested-class-order`, `style`, `conventions`).
- `./gradlew -q lintKotlin --explain --paths=<file.kt> --no-fail` — print line-by-line cognitive complexity increments.
- `./gradlew -q lintKotlin --format=compact-json --no-fail` (or `--json`) — emit structured JSON for triage.

Individual rule tasks are also available: `checkComplexity`, `checkLineLength`, `checkUnusedImports`,
`checkUnusedFunctions`, `checkKDoc`, `checkConstantOrder`, `checkNestedClassOrder`, `checkStyle`,
and `checkConventions`.

## Fixing findings

1. **Fix the code first** following the project guides in `guidelines/` (`CODE_STYLE.md`,
   `KOTLIN_CONVENTIONS.md`, `TESTING.md`).
2. **Only adjust `kotlinLinter { ... }` exclusions in `build.gradle.kts`** when a finding is a
   genuine structural false positive (for example, classes instantiated reflectively by Koin or Quartz,
   which are already excluded under `unusedFunctions.excludedPaths`). Document why the exclusion is
   needed with a comment.
3. **Iterate until clean**: re-run `./gradlew lintKotlin --paths=<modified-files>` (or full
   `./gradlew lintKotlin`) and `./gradlew test` after fixes until all findings and tests pass.
