---
name: review-checklist
description: How to review a feature pull request in SwEnt
---

# Review Checklist

Review against `AGENTS.md` and these points. For each point, report `OK` or `ISSUE` with concise evidence:

- The tests pass, and they assert behavior rather than relying on counts, empty checks, or vacuous assertions.
- The diff is bounded and reviewable; a small feature does not touch unrelated files.
- Error handling and relevant edge cases are covered.
- The code follows MVVM and does not modify generated files.
- No user-visible text is hardcoded in Kotlin: it uses `strings.xml` plus `values-fr`, and no `UiText.Dynamic` holds app text (see "Text and translation" in `UI_CONVENTIONS_AGENT.md`). Lint catches a key missing from `values-fr`, but not text hardcoded in Compose, so check the diff.
- Contributors are acknowledged at the top of each changed source file, following the attribution format in [`AGENTS.md`](../../../AGENTS.md#crediting).
- The PR description follows the PR template in `.github/PULL_REQUEST_TEMPLATE.md`.

Refuse to approve anything you cannot review. List missing evidence and unresolved questions as `ISSUE`; do not infer that a check passed from the author's claim alone.
