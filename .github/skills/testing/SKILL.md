---
name: testing
description: 'Write and run meaningful unit, Robolectric, Compose UI, and Android instrumentation tests for Kotlin app changes on the developer's feature branch, in the same session as the code.'
---

# Testing Skill

Use this workflow when the developer asks you to test an implementation or add its tests. It runs in the same session as the coding skill, once the developer has read the code. The developer launches and orchestrates the reviewer separately.

1. Read `AGENTS.md`, inspect the implementation and current tests, and identify concrete behavior that must be verified.
2. Work directly in the developer's checkout on their current feature branch, alongside the implementation. Do not modify production code, switch branches, commit, or push unless the developer asks.
3. Add focused tests using the existing Compose testing, and instrumentation setup. Use mocks or MockWebServer for HTTP behavior so tests are deterministic and never depend on a live network. Assert parsed fields and observable behavior, not merely call counts or non-empty results. Find UI text by `testTag` or `context.getString(R.string.key)`, never by hardcoded English, and have ViewModel tests compare resource IDs or `UiText` values (see "Text and translation" in `UI_CONVENTIONS_AGENT.md`).
4. Create test helpers when several tests need the same setup, fixtures or fakes. Reuse the helpers and fakes that already exist when they fit, instead of writing new ones.
5. Aim for at least 95% coverage of the new code, which the SonarCloud quality gate checks. Prioritize meaningful behavior and risk.
6. Include the contributor acknowledgement at the top of each changed test file, in the format given in [`AGENTS.md`](../../../AGENTS.md#crediting); preserve existing attributions.
7. Run focused tests, `./gradlew check`, and relevant connected tests when instrumentation changed and a device/emulator is available. Report exact commands and results, including unavailable or failing checks.
8. Return the branch name, tests added, exact results, and any gaps to the developer. The developer reviews the tests with the implementation before launching the fresh reviewer session; the final feature PR contains code and tests together.

Do not invoke another agent or report a test as passing unless it was actually run and passed.
