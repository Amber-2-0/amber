# Agent Instructions

## Architecture
- Use MVVM: composables render UI, ViewModels own UI state/events, and repositories or data sources handle external access.
- ViewModels must never import Firebase; access Firebase only through the data layer.
- Prefer testable, state-hoisted composables and lifecycle-aware state collection.

## Changes
- Do not edit generated files or anything under the repository-root `/generated`; update their sources instead.
- Use camelCase for variables, properties, and parameters; use PascalCase for Kotlin types.
- User-visible text goes in `strings.xml` with a French version in `values-fr`, never hardcoded in Kotlin; follow "Text and translation" in `UI_CONVENTIONS_AGENT.md`.
- Preserve existing attribution and add the required contributor acknowledgment to changed source files, using the format in "Crediting" below.
- Before writing a helper or a constant in the data layer, check whether a shared one already does it, and use it. Most are in `data/helpers`: `resultOf`/`mapFailure` and `FirebaseFailure` (Firebase errors, Storage included), `FirestorePaths` and `newId()` (Firestore), `LocalFiles` (file writes and deletes, `TEMPORARY_SUFFIX`), `OfflineWrites` and `WriteFailure` (writes that don't wait for the server). Elsewhere: `AuthRepository.currentUser` (the signed-in user), `read(connectivityMonitor)` (offline reads) and `causedByConnection()` in `data/connectivity`, `findActiveCircleId`, `mediaResultOf`, `mediaStoragePath`, `PICTURE_EXTENSION`/`AUDIO_EXTENSION` and `bucketUrl`. Each error type goes in the same file as the repository interface that returns it.
- Keep PRs focused. A PR should not go beyond 500-600 lines of production code; tests and docs are not counted. Use these numbers as targets, not quotas.

## Tests
- Aim for at least 95% coverage of the new code, which the SonarCloud quality gate checks. For substantial features, aim for around 10 unit tests and 2-3 or more integration/UI tests, scaled to risk and behavior. Use these numbers as targets, not quotas.
- Assert meaningful behavior; mock network calls or use local fixtures, never live services.
- Keep feature code and tests together in the final PR. Run `./gradlew check`; run relevant connected tests when instrumentation changes and a device is available.

## Workflow
- The developer creates a feature branch from `main` and works on it directly in their own checkout. Agents edit that branch in place; do not create separate `agent/` branches or worktrees unless the developer asks for them.
- Do not switch branches, commit, or push unless the developer asks. The developer inspects and integrates each result.
- The code and its tests are written in the same session: first with `.github/skills/coding/SKILL.md`, then with `.github/skills/testing/SKILL.md`.
- Run review in a fresh session using `.github/skills/review-checklist/SKILL.md`. The reviewer may open the code-and-tests PR when authorized, but never approves or merges; the developer owns the final decision.
- If GitHub access is unavailable, report that instead of claiming a PR was opened.

## PRs
- Every PR follows the PR template in `.github/PULL_REQUEST_TEMPLATE.md`.
- Include a brief feature/fix summary and relevant check results in each PR description.

## Crediting
- Credit file authors using the following format: "// Written by [author], with assistance from [AI agent, if any]"
- Credit developers who modified files, using the following format: "// Modified by [author], with assistance from [AI agent, if any]"
- For several-line crediting, use // for each line

