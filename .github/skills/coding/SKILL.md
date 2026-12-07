---
name: coding
description: 'Implement Kotlin Android and Jetpack Compose features using MVVM on the developer's feature branch; the developer then asks for the tests in the same session.'
---

# Coding Skill

Use this workflow when implementing a feature or fixing a bug. Once the developer has read the code, they ask for the tests in the same session, with the testing skill. They launch the reviewer separately.

1. Read `AGENTS.md`, inspect the relevant implementation and tests, and identify the smallest owning layer.
2. Work directly in the developer's checkout on the current feature branch. Do not switch branches, commit, or push unless the developer asks.
3. Follow MVVM and Compose conventions. Keep composables focused on rendering, state/events in ViewModels, and external services in repositories/data sources. A ViewModel must never import Firebase.
4. Make the code modular when it helps: split out a function or composable when it can be reused or tested on its own, or when it makes the code easier to read. Don't split for its own sake: one clear, longer function is better than many tiny helpers that are each used once and make the logic hard to follow.
5. Use the helpers that already exist before writing new ones. In the UI layer: the `*Utils.kt` files and the shared button, text and text field helpers. The data layer has some helpers too. Extract a new helper when the same code would otherwise be repeated.
6. Never hardcode user-visible text in Kotlin. Put it in `strings.xml` with its French version in `values-fr/strings.xml`, and have ViewModels expose `@StringRes` or `UiText`, following "Text and translation" in `UI_CONVENTIONS_AGENT.md`.
7. Use camelCase for variables, properties, and parameters. Do not edit generated files or anything under the repository-root `/generated` directory.
8. Keep the change focused and within the sizing guidance in `AGENTS.md`. Include the contributor acknowledgement at the top of each changed source file, in the format given in [`AGENTS.md`](../../../AGENTS.md#crediting); preserve existing attributions and do not invent identities.
9. Make the implementation compile where practical. Do not write tests in this role or invoke another agent.
10. Return the branch name, concise implementation summary, relevant files, compile/check results, known risks, and a suggested prompt for the tests.

Do not claim checks passed unless you ran them and observed success.
