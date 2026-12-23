# Project instructions

<!-- android-architecture:start -->
## Android architecture

This project follows the **android-architecture** skill. Before any Android change — new feature or screen, ViewModel, UI state, repository, data source, use case, Gradle or Koin module, navigation, theme or design-system component, or a naming decision — load the `android-architecture` skill and follow it. Match existing code when it differs, and say so.

- Root package: `com.rix.mugenx.app` · convention plugin prefix: `com`
- Stack: Kotlin, Jetpack Compose, Material 3 Expressive, Koin, Navigation 3, multi-module Gradle with `build-logic` convention plugins and a version catalog.
- Modules: `:app`, `:feature:<name>:api` (NavKey only) + `:feature:<name>:impl`, `:core:*`. An `impl` depends only on other features' `api`; `core` never depends on `feature` or `app`.
- Layers: UI → (optional domain) → data. Repositories are the only entry point to data. A ViewModel exposes one `StateFlow` `uiState`, no `Context`, no event channels.
- Screens: `XRoute` (koinViewModel + collectAsStateWithLifecycle) + stateless `XScreen` with previews.
- UI: only `AppTheme` and `App*` components from `:core:designsystem`; no Material 2, no hard-coded colors, text styles or animation specs.
- Naming: `XViewModel`, `XUiState`, `XNavKey`, `XRepository` / `OfflineFirstXRepository`, `XRemoteDataSource`, `VerbNounUseCase`; no `Impl`/`Manager`/`Helper`/`Util`.
- New feature: run the skill's `scripts/new-feature.sh <name> com.rix.mugenx.app com`.
- Before finishing: build and test the touched modules (`./gradlew :<module>:assembleDebug :<module>:testDebugUnitTest`).
<!-- android-architecture:end -->

## This repository

Where it differs from the skill, this wins:

- Kotlin Multiplatform (Android + `jvm("desktop")`): `:app` is the shared UI, `:androidApp` and `:desktopApp` are the entry points, features are single `:feature:<name>` modules.
- There is no `testDebugUnitTest` in the shared modules. Tests: `./gradlew :<module>:desktopTest`, `:desktopApp:test`; Android build: `:androidApp:assembleDebug`.
- User-visible text comes from `core/resources`, in all five languages (en, it, de, es, fr).
- One documentation block per file, no other comments. No keys, personal data or names of other apps and sources in tracked files.
- User guides are in `docs/`: update them with the feature.
- Every release updates `CHANGELOG.md`: a `## <versionName>` section at the top, in English, plain text and `- ` lists only (the app shows it as it is), with every change users can notice since the last release. Commit it before starting the build: the release reads it from the commit it was started on.
