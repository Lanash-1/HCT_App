# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

# Belay — Project Guide

Android habit-accountability app. Challenger commits to daily habits; a single witness sees every check-in/miss and can cheer or nudge (1/day). See [docs/PRD.md](docs/PRD.md) for full product spec.

## Docs to read before touching code

- [docs/PRD.md](docs/PRD.md) — product requirements, screens, v1 scope
- [docs/TECH_STACK.md](docs/TECH_STACK.md) — architecture, backend, sync model, testing approach
- [docs/DATA_MODEL.md](docs/DATA_MODEL.md) — Postgres schema, RLS policies, what the DB enforces
- [docs/SUPABASE_SETUP.md](docs/SUPABASE_SETUP.md) — once-per-environment checklist (projects, secrets, deploy) and what the free-tier limits do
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
- Backend: **Supabase free tier** (Auth, Postgres + RLS, Realtime, Edge Functions, pg_cron), **separate dev and prod Supabase projects**. **FCM is kept only for push delivery** — the Firebase project and `google-services.json` exist for that alone. Crash reporting is **Sentry**. Every touchpoint sits behind a swappable wrapper interface (`AuthRepository`, per-domain `*RemoteDataSource`, `PushNotificationService`, `ErrorReporter`) — no `io.github.jan.supabase.*`, `io.sentry.*` or `com.google.firebase.*` import outside an `Impl`/`Supabase*` class, `BelayMessagingService`, or `di/*Module.kt`. All remote calls go through the one `SupabaseClient` from `di/BackendModule.kt`
- Auth: email + password via Supabase Auth, email confirmation **disabled** (free-tier mailer is ~4/hour); `user_id` is the Supabase auth UUID
- Sync: Supabase Realtime (Postgres Changes) while the app is open, FCM for notification-tray alerts when it isn't
- Offline: Room mirrors relevant Postgres data; check-ins queue via WorkManager
- Crash reporting: Sentry (`SentryErrorReporter`), initialised only when `SENTRY_DSN` is set
- Free-tier limits: Supabase answers **HTTP 402** when a project is over quota and **HTTP 540** when it is paused. `core/backend/BackendHealth` (fed by an OkHttp interceptor on the Supabase client) flips to `Unavailable` and `MainActivity` replaces the whole nav graph with the blocking `ui/backendunavailable/BackendUnavailableScreen` (Retry probes the backend). Never call Supabase through a second HTTP client — the interceptor wouldn't see it
- Pairing: 4-character code + shareable deep link (Android App Links)
- Cheer/nudge: witness-typed free-text messages, not preset tone copy
- Secrets: local gitignored config per environment — `app/src/<flavor>/supabase.properties` (`SUPABASE_URL`, `SUPABASE_ANON_KEY`, `SENTRY_DSN`, read into `BuildConfig`) and `google-services.json` (FCM only) — each with a checked-in `.example` template; never commit real credentials. Server-side secrets live in Supabase (Vault: `project_url`, `service_role_key`; Edge Function secret: `FCM_SERVICE_ACCOUNT_JSON`)
- Git: simple feature branches off `development`, CI (lint + tests) is the merge gate, no formal review required while solo

Full detail and rationale in [docs/TECH_STACK.md](docs/TECH_STACK.md) — don't relitigate these decisions without a concrete reason; if one comes up, update the doc, don't just diverge in code.

## How data moves (read this before touching `data/`)

Screens only ever read **Room** (via a `*Repository` → `*Dao` `Flow`). Supabase is never read directly by a ViewModel.

- **Pull half — `data/sync/RemoteMirror`.** Started once per signed-in user from `AppSessionViewModel` (driven by `AuthRepository.observeCurrentUserId()`, not a one-shot read). It observes the user's own challenges plus the challenges they witness and writes the results (challenges, habits, check-ins, interactions, **recaps**) into Room. Each `Supabase*RemoteDataSource.observe*` fetches via PostgREST, subscribes a Realtime channel filtered on one column, and re-fetches on every change event *and* on every (re)subscribe — so a reconnect after offline catches up without replaying events. If a witness sees "Not watching anyone yet" or a reinstalled challenger loses their challenge, this is the first place to look.
- **Push half — repositories.** Writes go to Room *and* the matching `*RemoteDataSource`. Two patterns exist and the distinction is deliberate:
  - Best-effort-and-forget (`ErrorReporter.bestEffort { }`) for writes with no retry path (challenge/pairing/user/interaction). A failure is recorded to Sentry, never surfaced to the user.
  - Queued retry for **check-ins only**: `CheckInRepositoryImpl.setCheckIn` tries the remote write with a 3s timeout (a Supabase HTTP write throws promptly when offline, so the timeout guards against slow networks rather than a hang), marks the row `synced=false` on failure and schedules `CheckInSyncWorker` via `CheckInSyncScheduler`. Don't copy the timeout/queue pattern to other writes without a reason.
- **Entity ↔ row mapping** is `@Serializable` row DTOs (snake_case `@SerialName`s matching the Postgres columns) with `toEntity()` / `toRow()` inside each `*RemoteDataSource.kt`. Write DTOs for `challenges`/`habits` **omit the derived columns** — the DB's column grants reject a client payload that includes them. Room entities (`data/local/entity/Entities.kt`) are the single in-app model; there is no separate domain model layer. Room schema JSON is exported to `app/schemas/`; the DB uses `fallbackToDestructiveMigration` (Room is a cache, Postgres is the source of truth), so an entity change just needs a `version` bump in `BelayDatabase` — no hand-written migration.
- **Testability seams in `core/`**: `BelayClock` (never call `System.currentTimeMillis()` in repositories/ViewModels), `IdGenerator`, `ErrorReporter`, `LocalDataReset` (wipes Room on sign-out/account deletion). Inject these; tests swap in fakes.

## Scoring lives on the server

Derived/scored fields (streaks, perfect-day counts, grace remaining) are computed server-side by the `day-rollover` Edge Function, never computed client-side and pushed up — keeps scoring single-sourced across devices. The database enforces it: `grace_days_used`, `perfect_days`, `current_streak`, `streak_broken_at` are outside the `authenticated` role's column grants, so only the service role can write them. Likewise the 1-nudge/day rule is a partial unique index and the 140-char message rule is a `CHECK` constraint. See [docs/DATA_MODEL.md](docs/DATA_MODEL.md#notes-for-implementation).

The rule set exists in two places that must stay in lockstep: `supabase/functions/_shared/evaluateDayRollover.ts` (the one that actually runs, on pg_cron) and `app/.../domain/streak/StreakEngine.kt` (the tested Kotlin reference, not wired into any write path). If you change a grace/streak rule, change both and both test tables.

Backend layout: `supabase/migrations/*.sql` is the schema, RLS policies, grants, push triggers and cron schedules. `supabase/functions/<name>/index.ts` (`day-rollover`, `weekly-recap`, `notify`, `delete-account`) is *only* Supabase wiring; all business logic is pure functions in `supabase/functions/_shared/*.ts`, each with a sibling `*.test.ts`. Keep it that way — new logic goes in `_shared/` with a test, `index.ts` just calls it. Schema changes are a new timestamped migration file, never an edit to a pushed one.

## Workflow: TDD is mandatory, not optional

This project follows test-driven development for all business logic — client-side (ViewModels, Repositories, streak/grace-day math, pairing/role logic) and backend (Edge Functions).

1. Write a failing test first, for the specific behavior you're about to build.
2. Write the minimum code to make it pass.
3. Refactor with the test green.
4. Only then move to the next behavior.

Don't write implementation code speculatively "ahead of" a test. Streak and grace-day calculation especially should be driven by a test table of concrete scenarios (day N, grace remaining, miss/check-in → expected new state) written before the implementation.

### Where each kind of test lives

- **JVM unit tests** (`app/src/test`): ViewModels, repositories, domain logic, `core/backend/*` (402/540 classification and the health state machine), `theme/BelayContrastTest` (WCAG palette assertions), `theme/BelayMotionTest`, `ui/a11y/AccessibilityCopyTest`. ViewModel tests use `testutil/MainDispatcherRule` (unconfined Main) and hand-written `Fake*` repositories declared in the test file — no mocking library. `testutil/RecordingErrorReporter` captures what would have gone to Sentry.
- **Instrumented tests** (`app/src/androidTest`, needs an emulator): `data/local/*DaoTest` run against real in-memory SQLite via `InMemoryBelayDatabaseRule` (SQL correctness, unique indexes, cascades — things repository fakes can't cover); `ui/a11y/*` Compose tests assert semantics and 48dp touch targets on the shared components and the Today screen.
- **Backend** (`supabase/functions/_shared/*.test.ts`): `deno test` over the pure functions only; each function's `index.ts` has no tests by design.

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

Per-environment config is gitignored: `app/src/dev/supabase.properties` and `app/src/prod/supabase.properties` (`SUPABASE_URL`, `SUPABASE_ANON_KEY`, `SENTRY_DSN` — see the `.example` templates and [docs/SUPABASE_SETUP.md](docs/SUPABASE_SETUP.md)). Without one the app still builds and runs, but shows its "backend not configured" screen. `google-services.json` per flavor is still needed, for FCM only; without it the Google Services Gradle plugin is skipped and push is inert.

Backend lives in [`supabase/`](supabase) (Supabase CLI layout, Edge Functions on Deno — see [docs/TECH_STACK.md §3](docs/TECH_STACK.md#3-backend-supabase)):

- Unit tests: `cd supabase/functions && deno test` (or `deno test _shared/evaluateDayRollover.test.ts` for one file)
- Local stack (Postgres + Auth + Realtime + Functions, needs Docker): `supabase start`, then `supabase functions serve`
- Deploy to a linked project: `supabase db push` (migrations) and `supabase functions deploy` (functions); secrets via `supabase secrets set FCM_SERVICE_ACCOUNT_JSON="$(cat sa.json)"`, Vault secrets via the SQL editor — full checklist in [docs/SUPABASE_SETUP.md](docs/SUPABASE_SETUP.md)
- CI (`.github/workflows/backend-ci.yml`) runs the Deno test suite on any push/PR touching `supabase/`.
