---
name: cognitive-complexity
description: Check Kotlin cognitive complexity (Sonar S3776 rules, threshold 15) with tools/check_complexity.py and refactor overly complex functions before running Qodana. Trigger before qodana-local whenever Kotlin code is modified.
---

# Kotlin Cognitive Complexity workflow

Use this skill to measure and reduce the Sonar Cognitive Complexity (`kotlin:S3776`) of Kotlin
functions **before** running `qodana-local`, so high-complexity methods are caught and simplified
locally in milliseconds instead of waiting for a full Qodana scan.

## Prerequisites

- `uv` on `PATH` (installed at `~/.local/bin/uv`).
- `tools/check_complexity.py` (uses `tree-sitter-kotlin` via `uv`).

## Run the check

Run the checker on the modified Kotlin files or modules:

```bash
uv run tools/check_complexity.py <paths>
```

Useful flags:

- `uv run tools/check_complexity.py --explain <file.kt>` — prints each line's complexity
  increment (`+base + nesting`), pinpointing what drives the score up.
- `uv run tools/check_complexity.py --all --no-fail <file.kt>` — lists every function in the file,
  even those within the limit.
- `uv run tools/check_complexity.py --max-complexity 15 <paths>` — overrides the default threshold
  (`15`).
- `uv run tools/check_complexity.py --json <paths>` — emits structured JSON for automated triage.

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
   - Keep every code line at or under 110 characters (`tools/check_line_length.py`).
   - Keep return types explicit and omit `{}` on single-statement `if` / `else` branches
     (`guidelines/KOTLIN_CONVENTIONS.md`).
4. **Verify before handing off to Qodana**:
   - Re-run `uv run tools/check_complexity.py <modified-files>` until all modified/new functions
     score `<= 15`.
   - Run `tools/check_line_length.py <modified-files>`.
   - Run the relevant Gradle tests (`./gradlew test` or module test task).
   - Proceed to `qodana-local`.
