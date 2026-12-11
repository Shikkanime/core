---
name: qodana-review
description: Trigger this if any modifications are made to the codebase.
---

# Qodana-review

When any modifications are made to the codebase:

1. **Before Qodana**, trigger the skill `cognitive-complexity` on the modified Kotlin files and
   refactor any function exceeding the threshold (`15`) until the complexity check passes.
2. Trigger the skill `qodana-local` to collect Qodana findings and fix them.

Count each scan with Qodana as one round. A new scan after fixes starts a new round.

Make the changes to the codebase to fix the findings and re-run `cognitive-complexity` (when
Kotlin code changed) followed by a new `qodana-local` scan. Continue this process until all
findings are resolved.