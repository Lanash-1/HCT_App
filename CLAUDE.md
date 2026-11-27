# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

# Belay — Project Guide

Android habit-accountability app. Challenger commits to daily habits; a single witness sees every check-in/miss and can cheer or nudge (1/day). See [docs/PRD.md](docs/PRD.md) for full product spec.

## Docs to read before touching code

- [docs/PRD.md](docs/PRD.md) — product requirements, screens, v1 scope
- [docs/TECH_STACK.md](docs/TECH_STACK.md) — architecture, backend, sync model, testing approach
- [docs/DATA_MODEL.md](docs/DATA_MODEL.md) — Catalyst Data Store tables, the access rules the `api` function enforces
- [docs/CATALYST_SETUP.md](docs/CATALYST_SETUP.md) — once-per-environment checklist (tables, permissions, auth, functions, crons, secrets) and what the app does when the backend is unavailable
- [docs/ROADMAP.md](docs/ROADMAP.md) — explicitly out-of-scope-for-v1 items; don't build these unless asked
- [docs/PRIVACY_POLICY.md](docs/PRIVACY_POLICY.md) — draft policy; keep in sync with DATA_MODEL.md if the data model changes
- [docs/PLAY_DATA_SAFETY.md](docs/PLAY_DATA_SAFETY.md) — maps the privacy policy onto Play Console's Data Safety questionnaire; keep both in sync
- [docs/DESIGN_SYSTEM.md](docs/DESIGN_SYSTEM.md) — the colour/type/shape/motion tokens, which of the prototype's values had to change to pass WCAG, and where each accessibility commitment is enforced
- Design source of truth: [`app-logo-and-names/project/Habit Challenge.dc.html`](app-logo-and-names/project/Habit%20Challenge.dc.html) — pixel/interaction spec. Recreate the visual output in Compose; don't copy the prototype's HTML/JS structure.

## Stack summary

- Kotlin + Jetpack Compose, Material 3, minSdk 26, compileSdk/targetSdk 36, JDK 17
- MVVM + Repository, Hilt DI (KSP, not kapt), Coroutines/Flow
- Navigation: **Navigation 3** (`androidx.navigation3`), not the classic Compose Navigation. Routes are `@Serializable` `NavKey` objects in `NavigationKeys.kt`; the back stack and transitions live in `Navigation.kt`; the four tabs (Today/Habits/Recap/Profile for challengers, Watching/Profile for witnesses) are a `MainTabsScreen` inside the single `MainTabs` entry, not separate back-stack entries. `NavDisplay` must keep both `entryDecorators` (saveable state holder **and** `rememberViewModelStoreNavEntryDecorator`) — without the second, every `hiltViewModel()` is Activity-scoped and a screen's ViewModel outlives it (seen live: a stale `AuthViewModel` auto-advanced past the login screen after account deletion). Sign-out navigation is driven from `AppSessionUiState.isSignedIn` in `Navigation.kt`, not from the screen that triggered it
- Single module (`:app`) — don't split into multi-module speculatively
- Backend: **Zoho Catalyst** (moved from Supabase on 2026-11-27) — project `Belay`, India data centre, time zone Asia/Kolkata; Data Store, Advanced I/O functions `auth` + `api`, Job functions `day_rollover` + `weekly_recap` on Job Scheduling crons. **Development and Production environments** map onto the `dev`/`prod` flavors; only Development exists so far. The App User role has **no** Data Store permissions: every client read/write is one `POST` to the `api` function (`{op, args}`), which enforces access in `catalyst/shared/apiRules.js`. **No Catalyst/Zoho SDK is used in the app** — it's plain HTTPS over OkHttp. **FCM is kept only for push delivery** — the Firebase project and `google-services.json` exist for that alone. Crash reporting is **Sentry**. Every touchpoint sits behind a swappable wrapper interface (`CatalystApi`, `AuthEndpoint`, `CatalystSession`, `AuthRepository`, per-domain `*RemoteDataSource`, `PushNotificationService`, `ErrorReporter`) — no `io.sentry.*` or `com.google.firebase.*` import outside an `Impl` class, `BelayMessagingService`, or `di/*Module.kt`. All remote calls (including the OAuth token exchange) go through the one `OkHttpClient` from `di/BackendModule.kt`
- Auth: email + password owned by Belay — the `auth` function checks an scrypt hash in the `credentials` table (5 wrong → 15-min lockout) and returns a Catalyst custom JWT, which `PortalOAuthSession` (`data/remote/CatalystSession.kt`) exchanges itself at the project's Zoho Accounts portal for an access + refresh token (the Catalyst Android SDK was tried and dropped — see [docs/TECH_STACK.md §10](docs/TECH_STACK.md#10-auth)). No email confirmation (sign-up is sign-in). `user_id` is **Belay's own UUID** minted by `auth`, held in `SessionStore`, not Catalyst's user id
- Sync: no change feed — `CatalystLiveQuery` re-fetches on every `SyncSignal` (a data-only FCM `sync` push the `api` function sends to the other challenge member after a write, any other Belay push, or the app coming to the foreground) plus a 60 s fallback tick. FCM also carries the notification-tray alerts
- Offline: Room mirrors relevant server data; check-ins queue via WorkManager
- Crash reporting: Sentry (`SentryErrorReporter`), initialised only when `SENTRY_DSN` is set
- Backend unavailable: `core/backend/BackendHealth` (fed by an OkHttp interceptor on the one client) flips to `Unavailable` on **HTTP 402**/**540** — still Supabase's over-quota/paused codes; what Catalyst returns when over its credits or suspended is **not verified yet** (open item in [docs/OPEN_DECISIONS.md §4](docs/OPEN_DECISIONS.md)) — and `MainActivity` replaces the whole nav graph with the blocking `ui/backendunavailable/BackendUnavailableScreen` (Retry probes the `api` function's `ping`). Never call the backend through a second HTTP client — the interceptor wouldn't see it
- Pairing: 4-character code + shareable deep link (Android App Links)
- Cheer/nudge: witness-typed free-text messages, not preset tone copy
- Secrets: local gitignored config per environment — `app/src/<flavor>/catalyst.properties` (`CATALYST_FUNCTIONS_URL`, `SENTRY_DSN`; `.example` template checked in), `app/src/<flavor>/assets/app_configuration_<development|production>.properties` (downloaded from the Catalyst console; OAuth client id + secret) and `google-services.json` (FCM only, `.example` checked in) — read into `BuildConfig` (`CATALYST_FUNCTIONS_URL`, `CATALYST_ENVIRONMENT`, `CATALYST_AUTH_CONFIGURED`, `SENTRY_DSN`); never commit real credentials. The FCM service-account JSON lives in `catalyst/secrets/fcm-service-account.json` (gitignored) or the `FCM_SERVICE_ACCOUNT_JSON` env var. `android:allowBackup` is false so the refresh token never leaves the device
- Git: simple feature branches off `development`, CI (lint + tests) is the merge gate, no formal review required while solo

Full detail and rationale in [docs/TECH_STACK.md](docs/TECH_STACK.md) — don't relitigate these decisions without a concrete reason; if one comes up, update the doc, don't just diverge in code.

## How data moves (read this before touching `data/`)

Screens only ever read **Room** (via a `*Repository` → `*Dao` `Flow`). The backend is never read directly by a ViewModel.

- **Pull half — `data/sync/RemoteMirror`.** Started once per signed-in user from `AppSessionViewModel` (driven by `AuthRepository.observeCurrentUserId()`, not a one-shot read). It observes the user's own challenges plus the challenges they witness and writes the results (challenges, habits, check-ins, interactions, **recaps**) into Room. Each `Catalyst*RemoteDataSource.observe*` is a `CatalystLiveQuery` over one `api` op: it fetches on start, on every `SyncSignal` and on a 60 s tick, conflated and `distinctUntilChanged`, with `IOException` treated as expected-offline (not reported) — so coming back online catches up on the next signal without replaying anything. If a witness sees "Not watching anyone yet" or a reinstalled challenger loses their challenge, this is the first place to look.
- **Push half — repositories.** Writes go to Room *and* the matching `*RemoteDataSource`. Two patterns exist and the distinction is deliberate:
  - Best-effort-and-forget (`ErrorReporter.bestEffort { }`) for writes with no retry path (challenge/pairing/user/interaction). A failure is recorded to Sentry, never surfaced to the user.
  - Queued retry for **check-ins only**: `CheckInRepositoryImpl.setCheckIn` tries the remote write with a 3s timeout (an OkHttp call throws promptly when offline, so the timeout guards against slow networks rather than a hang), marks the row `synced=false` on failure and schedules `CheckInSyncWorker` via `CheckInSyncScheduler`. Don't copy the timeout/queue pattern to other writes without a reason.
- **Entity ↔ row mapping** is `@Serializable` row DTOs (snake_case `@SerialName`s matching the `api` function's wire JSON — the Data Store's own `day`/`interaction_type` columns are renamed back to `date`/`type` by `catalyst/shared/rows.js`) with `toEntity()` / `toRow()` inside each `*RemoteDataSource.kt`. Write DTOs for `challenges`/`habits` **omit the derived columns** — `apiRules.js` drops them from any client payload anyway. Room entities (`data/local/entity/Entities.kt`) are the single in-app model; there is no separate domain model layer. Room schema JSON is exported to `app/schemas/`; the DB uses `fallbackToDestructiveMigration` (Room is a cache, the Data Store is the source of truth), so an entity change just needs a `version` bump in `BelayDatabase` — no hand-written migration.
- **Testability seams in `core/`**: `BelayClock` (never call `System.currentTimeMillis()` in repositories/ViewModels), `IdGenerator`, `ErrorReporter`, `LocalDataReset` (wipes Room on sign-out/account deletion). Inject these; tests swap in fakes.

## Scoring lives on the server

Derived/scored fields (streaks, perfect-day counts, grace remaining) are computed server-side by the `day_rollover` job (nightly, evaluating *yesterday in Asia/Kolkata*), never computed client-side and pushed up — keeps scoring single-sourced across devices. The `api` function enforces it: `catalyst/shared/apiRules.js` drops `grace_days_used`, `perfect_days`, `current_streak`, `streak_broken_at` from every client payload, so only `day_rollover` writes them. Likewise the 1-nudge/day rule (HTTP 409 `NUDGE_LIMIT`), the 140-char message rule and challenge-membership checks live there — the Data Store has no RLS, constraints or foreign keys, so `apiRules.js` is the one place they exist. See [docs/DATA_MODEL.md](docs/DATA_MODEL.md#notes-for-implementation).

The rule set exists in two places that must stay in lockstep: `catalyst/shared/evaluateDayRollover.js` (the one that actually runs, in the `day_rollover` job) and `app/.../domain/streak/StreakEngine.kt` (the tested Kotlin reference, not wired into any write path). If you change a grace/streak rule, change both and both test tables.

Backend layout: `catalyst/` (Catalyst CLI layout). `functions/<name>/index.js` (`auth`, `api` — Advanced I/O; `day_rollover`, `weekly_recap` — Job; all Node 20) is *only* wiring; all business logic is pure CommonJS in `catalyst/shared/*.js`, each with a sibling `*.test.js` (`node:test`). `store.js`, `fcm.js`, `push.js`, `http.js` are the untested wiring modules. Keep it that way — new logic goes in `shared/` with a test, `index.js` just calls it. Catalyst deploys each function directory on its own, so `scripts/sync-shared.sh` copies `shared/*.js` into every `functions/<fn>/shared/` (gitignored) before deploy — never edit those copies. Tables live in the console, not in files: a schema change means updating the console (both environments), `apiRules.js`/`rows.js` and [docs/DATA_MODEL.md](docs/DATA_MODEL.md). ZCQL has no bound parameters — every value in a query goes through `shared/zcql.js`, which refuses rather than escapes anything outside a narrow pattern.

## Workflow: TDD is mandatory, not optional

This project follows test-driven development for all business logic — client-side (ViewModels, Repositories, streak/grace-day math, pairing/role logic) and backend (Catalyst functions' `shared/` logic).

1. Write a failing test first, for the specific behavior you're about to build.
2. Write the minimum code to make it pass.
3. Refactor with the test green.
4. Only then move to the next behavior.

Don't write implementation code speculatively "ahead of" a test. Streak and grace-day calculation especially should be driven by a test table of concrete scenarios (day N, grace remaining, miss/check-in → expected new state) written before the implementation.

### Where each kind of test lives

- **JVM unit tests** (`app/src/test`): ViewModels, repositories, domain logic, `core/backend/*` (402/540 classification and the health state machine), `theme/BelayContrastTest` (WCAG palette assertions), `theme/BelayMotionTest`, `ui/a11y/AccessibilityCopyTest`. ViewModel tests use `testutil/MainDispatcherRule` (unconfined Main) and hand-written `Fake*` repositories declared in the test file — no mocking library. `testutil/RecordingErrorReporter` captures what would have gone to Sentry.
- **Instrumented tests** (`app/src/androidTest`, needs an emulator): `data/local/*DaoTest` run against real in-memory SQLite via `InMemoryBelayDatabaseRule` (SQL correctness, unique indexes, cascades — things repository fakes can't cover); `ui/a11y/*` Compose tests assert semantics and 48dp touch targets on the shared components and the Today screen.
- **Backend** (`catalyst/shared/*.test.js`): `node:test` over the pure functions only; each function's `index.js` and the wiring modules have no tests by design.

## Conventions

- No speculative abstraction — build what the current screen/feature needs, not a generalized system for hypothetical future ones (matches the "single module for v1" call — same underlying reasoning).
- Each screen is a package under `ui/<screen>/` with exactly three files: `<Screen>Screen.kt` (a `<Screen>Route` composable that takes the Hilt ViewModel plus a stateless `<Screen>Screen`), `<Screen>ViewModel.kt` (exposes one `StateFlow<…UiState>`), and `<Screen>Copy.kt`.
- Centralize user-facing copy in the screen's `*Copy` object rather than inlining strings in Composables — v1 is English-only, but this keeps later localization tractable (see [docs/PRD.md §7](docs/PRD.md#7-non-functional-requirements)). This includes copy only a screen reader hears: content descriptions and state descriptions live in the same `*Copy` objects as the visible strings. Notification copy is `data/notification/ReminderNotificationCopy.kt`.
- Screens compose from `ui/components/` (`Belay*` prefixed) and never reach for a raw colour, radius or animation duration — if the one you need doesn't exist, add a token in `theme/`, don't inline a value. Every animation must collapse to an instant swap when the user has animations off (see `ui/components/Transitions.kt` and `theme/Motion.kt`). See [docs/DESIGN_SYSTEM.md](docs/DESIGN_SYSTEM.md).
- Accessibility is a build gate, not a pass at the end: palette contrast is asserted in `BelayContrastTest`, semantics and target sizes in the instrumented `ui/a11y` suite. A new colour or control is expected to arrive with its assertion.
- Both product flavors share the `applicationId` on purpose (the FCM-only Firebase app is registered under the bare package name, and Google Services matches `applicationId` exactly) — don't add an `applicationIdSuffix`.
- A miss/incomplete day is only ever shown to the challenger and their one witness. Never write code that aggregates or surfaces this more broadly (no feeds, no cross-witness visibility) — this is a stated product/privacy principle, not just a UI choice.

## Commands

Two product flavors (`dev`/`prod`, see [docs/TECH_STACK.md §Environments](docs/TECH_STACK.md#environments)) × two build types (`debug`/`release`). Use the `dev` flavor for local work.

- Build: `./gradlew :app:assembleDevDebug`
- Unit tests: `./gradlew testDevDebugUnitTest`
- Single unit test class: `./gradlew testDevDebugUnitTest --tests "com.codigitech.belay.domain.streak.StreakEngineTest"` (append `.methodName` for one test)
- Lint: `./gradlew lintDevDebug`
- Instrumented tests (needs a connected device/emulator): `./gradlew connectedDevDebugAndroidTest`
- Single instrumented class: `./gradlew connectedDevDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.codigitech.belay.data.local.HabitDaoTest`
- CI (`.github/workflows/android-ci.yml`) runs `lintDevDebug` + `testDevDebugUnitTest` on every push/PR to `main`/`development`. Instrumented tests are not in CI; run them locally before merging DAO or component changes.

Per-environment config is gitignored: `app/src/<flavor>/catalyst.properties` (`CATALYST_FUNCTIONS_URL`, `SENTRY_DSN` — see the `.example` templates) and `app/src/<flavor>/assets/app_configuration_<development|production>.properties` (from the Catalyst console — see [docs/CATALYST_SETUP.md](docs/CATALYST_SETUP.md)). Without both the app still builds and runs, but shows its "backend not configured" screen. Only the dev pair exists today. `google-services.json` per flavor is still needed, for FCM only; without it the Google Services Gradle plugin is skipped and push is inert.

Backend lives in [`catalyst/`](catalyst) (Catalyst CLI layout, Node 20 functions — see [docs/TECH_STACK.md §3](docs/TECH_STACK.md#3-backend-zoho-catalyst)):

- Unit tests: `cd catalyst && npm test` (or `node --test shared/evaluateDayRollover.test.js` for one file)
- Deploy: `catalyst login` once (India DC), then `cd catalyst && npm run deploy` (= `scripts/sync-shared.sh` + `catalyst deploy --only functions`). Tables, permissions, auth settings and the Job Scheduling crons are console-only — full checklist in [docs/CATALYST_SETUP.md](docs/CATALYST_SETUP.md). There is no local backend stack.
- Push is inert until a Firebase service-account JSON is saved as `catalyst/secrets/fcm-service-account.json` and redeployed (writes still succeed; sync falls back to foreground + 60 s tick).
- CI (`.github/workflows/backend-ci.yml`) runs Node 20 `npm test` and loads every function with `shared/` synced in, on any push/PR touching `catalyst/`.
