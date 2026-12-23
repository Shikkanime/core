---
name: cognitive-complexity
description: Check Kotlin cognitive complexity (Sonar S3776 rules, threshold 15) with ./gradlew checkComplexity and refactor overly complex functions before running the full kotlin-linter suite. Trigger alongside kotlin-linter whenever Kotlin code is modified.
---

# Kotlin Cognitive Complexity workflow

Use this skill to measure and reduce the Sonar Cognitive Complexity (`kotlin:S3776`) of Kotlin
functions so high-complexity methods are caught and simplified locally in ~1 second.

## Prerequisites

- JDK + `./gradlew` (no Python or external runtime required).
- Standalone zero-dependency Gradle plugin in `tools/kotlin-linter` (streaming Kotlin lexer/parser).

## Run the check

Run the checker on the modified Kotlin files or modules:

```bash
./gradlew checkComplexity --paths=<path1,path2>
```

Useful flags:

- `./gradlew -q checkComplexity --explain --paths=<file.kt>` — prints each line's complexity
  increment (`+base + nesting`), pinpointing what drives the score up.
- `./gradlew -q checkComplexity --all --no-fail --paths=<file.kt>` — lists every function in the
  file, even those within the limit.
- `./gradlew checkComplexity --max-complexity=15 --paths=<paths>` — overrides the default
  threshold (`15`).
- `./gradlew -q checkComplexity --json --paths=<paths>` — emits structured JSON for automated
  triage.
- `./gradlew lintKotlin --paths=<paths>` — runs both cognitive complexity and line-length checks
  in a single pass.
- `./gradlew checkComplexity` — scans the whole repository.

## Scoring rules (`kotlin:S3776`)

| Construct | Increment | Nesting change |
|---|---|---|
| `if`, `when`, `for`, `while`, `do-while`, `catch` | `+1 + nesting` | `nesting + 1` inside body |
| `else if`, `else` | `+1` | `nesting + 1` inside `else` body |
| Sequences of `&&` / `||` (per operator change) | `+1` | none |
| `break@label`, `continue@label` | `+1` | none |
| Direct recursion | `+1` | none |
| Lambdas, anonymous functions, local functions, `object` literals | `+0` | `nesting + 1` inside body |
| `try`, `finally`, `?.`, `?:`, `return` / `return@label`, `when` `else ->` | `+0` | none |

## Refactoring workflow

Only refactor functions flagged above the threshold (do not rewrite unrelated functions):

1. **Inspect increments** with `--explain` to identify the biggest contributors (usually `if` or
   `catch` blocks nested inside lambdas like `mapNotNull`/`forEach`/`run`, or mutable state flags
   gating post-checks).
2. **Flatten nesting**:
   - Extract focused private helpers named after what each step does (`guidelines/CODE_STYLE.md`),
     with complete KDoc (`@param`, `@return`, `@see`).
   - Replace `if (...) return@mapNotNull null` inside lambdas with `.filter { ... }` or a
     dedicated helper function.
   - Remove mutable control flags (e.g. `var conversionFailed = false`) by moving the post-check
     into the `try` block or a helper's return path.
   - Place guard clauses at the start of the function (`guidelines/CODE_STYLE.md`).
3. **Respect project style**:
   - Keep every code line at or under 110 characters (`./gradlew checkLineLength`).
   - Keep return types explicit and omit `{}` on single-statement `if` / `else` branches
     (`guidelines/KOTLIN_CONVENTIONS.md`).
4. **Verify with the full linter suite**:
   - Re-run `./gradlew lintKotlin --paths=<modified-files>` until all modified/new functions
     score `<= 15` and every code line is `<= 110` characters.
   - Run the relevant Gradle tests (`./gradlew test` or module test task).
   - Proceed to `kotlin-linter` for the full repository check (`./gradlew lintKotlin`).
