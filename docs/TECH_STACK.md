# Belay — Tech Stack & Architecture

**Status:** Decided (pre-development). Revisit only with explicit reason — see [Open questions](#open-questions).

## 1. Platform

- **Language:** Kotlin
- **UI:** Jetpack Compose, Material 3 (matches the design doc's own label: "Android · Material 3")
- **Min SDK:** 26 (Android 8.0) — covers the large majority of active devices while keeping access to modern notification/scheduling APIs.
- **Target/compile SDK:** latest stable at build time (36 today; Play requires 36 for updates from 30 Aug 2026).
- **Edge-to-edge (mandatory from targetSdk 36):** `MainActivity` calls `enableEdgeToEdge()` and there is no `windowOptOutEdgeToEdgeEnforcement`. Each Navigation 3 entry pads itself with `safeDrawingPadding`; the tabbed shell takes only the top/side insets so `BelayTabBar` can paint its surface under the transparent navigation bar and pad the bottom inset itself. Screens with text input add `imePadding`. Status/navigation-bar icon contrast follows the app's theme choice, not the system's, in `MainActivity`.
- **Predictive back:** `android:enableOnBackInvokedCallback="true"` in the manifest. Android 16 enables it by default for targetSdk 36 and stops delivering `onBackPressed`/`KEYCODE_BACK`, so nothing may override `onBackPressed()` or read back key events. In-app back runs through Navigation 3's `NavDisplay` (`onBack` + `predictivePopTransitionSpec`); a screen that needs to intercept back uses Compose `BackHandler`/`PredictiveBackHandler`, never the Activity.
- **Distribution:** Google Play Store, public listing.

## 2. App architecture

**Single module (`:app`) for v1.** No multi-module split at the start — a 7-screen v1 doesn't justify the ceremony. Split into feature/core modules later only when build times or contributor count actually make it worth doing; don't pre-modularize speculatively.

**MVVM + Repository**, standard modern Android shape:

```
UI (Compose screens)
  ↓ observes
ViewModel (per screen/feature, StateFlow-based UI state)
  ↓ calls
Repository (one per domain: Challenges, Habits, People/Pairing, Recap, Notifications)
  ↓ reads/writes
  ├── Local: Room (offline cache + queue)
  └── Remote: a per-domain wrapper interface (see "Provider-agnostic wrappers" below) backed by Supabase
```

- **Dependency injection:** Hilt.
- **Async:** Kotlin Coroutines + Flow throughout; no callbacks/RxJava.
- **Navigation:** Compose Navigation, single-Activity.

### Provider-agnostic wrappers

Every backend touchpoint (auth, database, realtime, push, Edge Function calls, crash reporting) sits behind an interface that ViewModels and UI depend on — never a concrete vendor type. Concretely: `AuthRepository`/`SupabaseAuthRepositoryImpl`, a per-domain `*RemoteDataSource`/`Supabase*RemoteDataSource` (challenge, habit, check-in, interaction, pairing, user, push-token, recap), `PushNotificationService`/`FirebaseMessagingPushService`, `ErrorReporter`/`SentryErrorReporter`. Nothing outside an `Impl`/`Supabase*` class, `BelayMessagingService`, or a Hilt `di/*Module.kt` imports `io.github.jan.supabase.*`, `io.sentry.*` or `com.google.firebase.*` directly. This is a deliberate choice, not a speculative one — it has now paid off twice: auth moved off Catalyst mid-build, and then the whole backend moved from Firebase to Supabase (2026-09-20), both without touching a ViewModel. Every remote call must go through the one shared `SupabaseClient` provided by `di/BackendModule.kt`, because that is where the free-tier health interceptor lives (§3a).

## 3. Backend: Supabase

**Revised twice during implementation.** v1 originally targeted Zoho Catalyst; its Android auth SDK couldn't drive a custom login form, so the backend moved to Firebase. Firebase then turned out to need the Blaze (pay-as-you-go) plan just to deploy the Cloud Functions the scoring logic lives in. On 2026-09-20 the backend moved to **Supabase's free tier**, which covers auth, a Postgres database with row-level security, realtime change streams, scheduled jobs (pg_cron) and server-side functions (Edge Functions) without a paid plan. The only piece kept from Firebase is **Cloud Messaging**, because Supabase has no push service (§6). The provider-agnostic wrappers (§2) meant the swap was contained to the `Impl` classes, DI modules and the backend folder.

### Environments

**Separate dev and production Supabase projects from the start** (the free tier allows two active projects). The app build (`dev` / `prod` product flavors) points at the matching project through a gitignored `app/src/<flavor>/supabase.properties` (`SUPABASE_URL`, `SUPABASE_ANON_KEY`, `SENTRY_DSN`), read into `BuildConfig` at build time; checked-in `.example` templates document the keys. A missing file still builds — placeholders go in and the app shows its "backend not configured" state instead of crashing.

- **Dev / prod Supabase projects:** not yet created — see [SUPABASE_SETUP.md](SUPABASE_SETUP.md) for the once-per-environment checklist.
- **Firebase project `belay-883c4`:** kept **only for FCM**. Its `google-services.json` per flavor stays (gitignored, `.example` checked in) and `firebase-messaging` is the only Firebase SDK left in the app. Both flavors share the `applicationId` because this Firebase app is registered under the bare package name.
- **Backend code:** [`supabase/`](../supabase) — `migrations/*.sql` (schema, RLS, grants, triggers, cron), `functions/<name>/index.ts` (Edge Functions), `functions/_shared/*.ts` (pure logic + tests).

### Services in use

| Supabase service | Role in Belay |
|---|---|
| **Auth** | Email + password sign-up/sign-in, **email confirmation disabled** (§10). `users.user_id` is the Supabase auth UUID. |
| **Postgres + RLS** | Primary data: users, push_tokens, challenges, habits, check_ins, pairings, interactions, recaps. See [DATA_MODEL.md](DATA_MODEL.md). Row-level security policies replace the old `firestore.rules`; column-level grants keep the derived/scored columns service-role-only. |
| **Realtime** (Postgres Changes) | Live challenger ⇄ witness state while the app is open — see §4. |
| **Edge Functions** (Deno/TypeScript) | Server-side business logic: `day-rollover` (streaks, grace, perfect days), `weekly-recap`, `notify` (push fan-out), `delete-account`. Keeps scoring off-device and single-sourced. |
| **pg_cron + pg_net** | Replace Cloud Scheduler and Firestore triggers: cron entries and `after insert/update` triggers `POST` to the Edge Functions, reading the project URL and service-role key from **Vault** secrets `project_url` / `service_role_key`. |
| **Firebase Cloud Messaging** (kept) | Push delivery only. The `notify` Edge Function calls FCM HTTP v1 with a Firebase service-account JSON stored as the Edge Function secret `FCM_SERVICE_ACCOUNT_JSON`. |
| **Sentry** (not Supabase) | Crash and non-fatal error reporting — §6a. |

### What moved into the database itself

Rules that used to be re-checked in Cloud Functions are now enforced by Postgres, so no client (or bug) can bypass them:

- **Derived columns** `challenges.grace_days_used`, `challenges.perfect_days`, `habits.current_streak`, `habits.streak_broken_at` are excluded from the `authenticated` role's column-level `INSERT`/`UPDATE` grants — only the service role (used by `day-rollover`) can write them.
- **One nudge per day per challenge** is a partial unique index on `interactions (challenge_id, date) where type = 'nudge'`.
- **140-character, non-blank messages** are a `CHECK` constraint on `interactions.message` (mirrors `InteractionRepository.MAX_MESSAGE_LENGTH`).
- **Account deletion** is `auth.admin.deleteUser` in the `delete-account` Edge Function; the foreign keys do the rest — `on delete cascade` from `auth.users` removes the profile, push tokens, the user's own challenges (and their habits/check-ins/interactions/recaps) and pairings, while `challenges.witness_user_id … on delete set null` leaves a witnessed challenge running with its witness cleared (PRD §6.7).
- Clients no longer delete rows at all (no `DELETE` grant except on their own `push_tokens`), and the old `cheerNudge` callable is gone — a witness inserts an interaction directly under RLS.

## 3a. Free-tier limits & the unavailable state

The free tier has hard quotas ([supabase.com/pricing](https://supabase.com/pricing)): 500 MB database, 5 GB egress, 50,000 monthly active users, 500,000 Edge Function invocations, 2 million Realtime messages and 200 concurrent Realtime connections per month, and a project **pauses after 7 days without activity**. When a project exceeds its quota Supabase restricts it and every request answers **HTTP 402** (with a body naming the exceeded quota); a paused project answers **HTTP 540** on everything — see [Supabase's HTTP status codes](https://supabase.com/docs/guides/troubleshooting/http-status-codes).

The user must be told rather than left staring at a spinner, so:

- `core/backend/BackendHealth.kt` holds a `StateFlow<BackendStatus>` (`Available` / `Unavailable(OverQuota | Paused | NotConfigured)`).
- It is fed by an OkHttp interceptor installed on the Supabase client's Ktor engine in `di/BackendModule.kt`, so **every** PostgREST, Auth, Functions and Realtime-handshake response is seen. A 402 or 540 flips the state to unavailable; any other status clears it.
- `MainActivity` observes the state and swaps the entire nav graph for the full-screen, blocking `BackendUnavailableScreen` (`ui/backendunavailable/`), which explains what happened and offers **Retry** (a lightweight probe request; the interceptor's verdict on its response decides whether the app comes back). Nothing else is usable until the backend answers again.
- Underneath, the WorkManager check-in queue (§5) keeps retrying, so a habit ticked just before the outage still lands once the project is back.

Recovery is manual and on the dashboard side (restore a paused project, wait for the monthly quota reset, or upgrade) — see [SUPABASE_SETUP.md](SUPABASE_SETUP.md).

## 4. Sync model: challenger ⇄ witness live state

**Decision: Supabase Realtime (Postgres Changes) while the app is open, FCM for notification-tray alerts when it isn't.**

Flow for a challenger check-in:
1. Challenger's app writes the check-in to Room first (optimistic UI, §5), then to Postgres through `CheckInRemoteDataSource`.
2. An `after insert or update` trigger on `check_ins` POSTs the row to the `notify` Edge Function (via pg_net); nightly, `day-rollover` (pg_cron → Edge Function, service role) recomputes streaks/grace/perfect-days and writes the derived columns.
3. The witness's app has a Realtime channel open on the challenge it's watching. `RemoteMirror` (`data/sync/`) subscribes one channel per table per challenge, filtered on one column (e.g. `challenge_id`), and on **every change event and every (re)subscribe** it re-fetches the rows through PostgREST and upserts them into Room — so the UI updates live, and a reconnect after being offline catches up without replaying events. Screens only ever read Room.
4. If the witness's app isn't running, `notify` sends an FCM push ("Arun finished the day") — the mirror picks up the real state once the app opens.
5. Same pattern in reverse for cheer/nudge → the challenger sees it live via the `interactions` channel, or via FCM if the app isn't open.

Notes:
- Realtime respects RLS: a device only ever receives changes for rows its policies let it read, so "a miss is visible to exactly one witness" holds on the wire too.
- Every screen also does a plain refetch on resume (`onStart`) as a safety net, so even a dropped channel/missed push never leaves the UI stale for more than one foreground.
- One FCM channel per event type (day complete, cheer, nudge, recap-ready) so the client can route each to the right in-app surface and a user can mute nudges without muting cheers.

## 5. Offline handling

- Room database mirrors the subset of Postgres data relevant to the signed-in user (their own challenge + the challenges they witness, including their weekly recaps).
- Check-ins write to Room immediately (optimistic UI, matches the design's instant toggle animation), then attempt the remote write with a 3 s timeout; on failure the row is marked `synced=false` and a WorkManager job pushes it when connectivity returns. Unlike Firestore's SDK, a Supabase HTTP write throws promptly when offline, so the timeout is a guard against slow networks rather than an indefinite hang. Cheers/nudges and other non-check-in writes are best-effort (Room + one remote attempt, failure reported to Sentry).
- Sync conflicts are unlikely in this data model (each habit's daily check-in is owned by exactly one challenger, each cheer/nudge by exactly one witness) — last-write-wins per field is sufficient; no CRDT/merge logic needed.

## 6. Notifications

- **FCM** (the one Firebase service kept) for user-facing server-sent notifications ("your witness cheered you", "you were nudged", "X finished the day", weekly recap ready) as the fallback for sync events when the app isn't open (§4). Sends go out from the `notify` Edge Function via FCM HTTP v1; device tokens live in the owner-only `push_tokens` table and stale tokens are pruned when FCM reports them unregistered.
- Per-habit reminder times (PRD §6.1) scheduled via `AlarmManager`/`WorkManager` locally, not server-pushed — they're a local scheduling concern, not cross-device sync.
- Runtime notification permission requested contextually (PRD §6.5), not on cold start.

## 6a. Crash & error reporting

**Sentry** (free tier), replacing Firebase Crashlytics along with the rest of the Firebase suite. Wrapped behind `ErrorReporter`/`SentryErrorReporter` (§2): `recordException` for the non-fatal failures the app otherwise swallows (best-effort remote writes), `identify` to tag reports with the signed-in account. Initialised in `BelayApplication` only when `SENTRY_DSN` is set in the flavor's `supabase.properties` — a fresh checkout without one simply has no crash reporting, rather than a crash on start. Wired in from the first app skeleton alongside CI (§8), not bolted on right before launch.

## 7. Testing — Test-Driven Development

**Decision: TDD for all business logic**, on both client and backend. Red → green → refactor is the default workflow for this project, not an afterthought layered on once features "work." Practically:

- **Write the failing test first** for any unit of logic before writing the implementation — ViewModels, Repositories, streak/grace-day calculation, pairing/role logic, and Edge Functions.
- **Streak and grace-day math gets the most rigorous TDD treatment.** It's pure logic with unambiguous right/wrong answers (e.g. "day 14, 1 grace day left, habit missed → streak becomes X, grace becomes Y") — write the test table first, then the implementation that satisfies it.
- **Compose UI tests** follow the same discipline for the core interaction loop (check off a habit → ring/streak update, cheer/nudge → toast) and the two most state-dependent screens (Today, Witness detail) — write the test asserting the expected UI state transition, then build the Composable/state to pass it.
- **Edge Functions** are unit-tested the same way, independent of the Android client: all business logic is pure TypeScript in `supabase/functions/_shared/*.ts`, each with a sibling `*.test.ts` run by `deno test` (from `supabase/functions`); the `index.ts` entry points are wiring only and have no tests by design. Verified against the local Supabase stack (`supabase start`, needs Docker, then `supabase functions serve`) before real deployment.
- The streak/grace rule set exists twice on purpose — `supabase/functions/_shared/evaluateDayRollover.ts` (the one that runs) and `app/.../domain/streak/StreakEngine.kt` (the tested Kotlin reference) — and both test tables change together.
- No blanket coverage-percentage target is enforced — TDD's discipline (nothing gets written without a preceding failing test) is the quality gate, not a coverage number after the fact.

## 8. CI/CD

**CI is set up alongside the first app skeleton**, not deferred — this is the natural complement to TDD: a red→green cycle only has teeth if the same checks run automatically on every push.

- GitHub Actions (or equivalent) running lint + unit tests on every PR, from the first meaningful commit onward.
- Release builds signed and uploaded to Play Console via a manual or scripted step for v1 — full CD to a Play track is a nice-to-have, not a launch blocker.

## 9. Naming & identifiers

- **App name:** Belay
- **Package ID:** `com.codigitech.belay` — confirmed. Play Console app entry not yet created; create it under this package ID when ready to publish (package ID is effectively permanent once published, so don't change it casually after that point).

## 9a. App icon

**Text/monogram placeholder for v1 development.** No exported logo assets exist yet — the design bundle is an interactive HTML mockup, not production art. Build a basic Material adaptive icon using a "B" monogram in the brand green (`#1F3D2B`, per the design's palette) so development isn't blocked on branding work. Treat this as swappable: replace with real logo assets whenever they're ready, independent of app development — doesn't require an app code change beyond the icon resource itself.

## 9b. Secrets & environment config

**Local, gitignored config files with a checked-in template**, standard Android approach:
- `app/src/<flavor>/supabase.properties` (per environment — dev/prod, per §Environments above): `SUPABASE_URL`, `SUPABASE_ANON_KEY`, `SENTRY_DSN` — gitignored, never committed. The anon key is a publishable key gated by RLS, but the Sentry DSN and the two Supabase projects' identities still don't belong in history.
- `google-services.json` (per environment, FCM only) — gitignored, never committed.
- Server-side secrets never touch the repo at all: the Firebase service-account JSON is an Edge Function secret (`supabase secrets set FCM_SERVICE_ACCOUNT_JSON`), and the project URL / service-role key the triggers and cron jobs need are Vault secrets set from the SQL editor.
- `local.properties` for local SDK path config — gitignored (standard Android, not project-specific).
- A checked-in `*.example` / `*.template` version of each (with placeholder values) documents the required keys for anyone (including a future you) setting up the project fresh.
- CI (§8) injects real dev-environment secrets via GitHub Actions secrets, not committed files.

## 9c. Git workflow

**Simple feature-branch workflow.** Branch off `development` (or `main`) per feature/fix, merge when ready. No formal PR-review gate required while solo — CI (lint + unit tests, §8) is the actual quality gate on each branch, consistent with the TDD approach: a branch shouldn't merge with red tests.

## 10. Auth

**Email + password via Supabase Auth, with email confirmation disabled.** No phone/OTP or social sign-in providers to configure. `signUpWith(Email)`/`signInWith(Email)` are direct, immediate calls that support a fully custom-styled in-app form (unlike the originally-considered Zoho Catalyst, whose SDK only offered a hosted login page — see §3). Confirmation is off because the free tier's built-in mailer is capped at roughly 4 emails per hour, which would throttle sign-ups; the address is therefore only a login identifier for now (password reset by email stays possible later, with custom SMTP). This is a dashboard setting (Auth → Providers → Email → "Confirm email" off), recorded in [SUPABASE_SETUP.md](SUPABASE_SETUP.md). The `users` table's `user_id` (DATA_MODEL.md) is the Supabase auth UUID. Wrapped behind `AuthRepository` per the provider-agnostic-wrapper principle in §2; `observeCurrentUserId()` is driven by the SDK's `sessionStatus` flow so everything that must start *because* someone signed in (the mirror, push-token registration) does.

## 11. Pairing

**Code + deep link, both in v1.** The 4-character pairing code (e.g. `7K42`) from the design remains the primary UI. Additionally, a shareable deep link (Android App Links) lets a challenger send a direct link that opens Belay straight to the "enter/confirm pairing" state pre-filled with their code — reduces friction versus typing the code manually. Requires:
- An `assetlinks.json` hosted at the package's associated domain (**confirmed: `belay.codigitech.com`**) for App Links verification. Still needs to actually be hosted with the release cert's SHA-256 before submission — see [docs/OPEN_DECISIONS.md](OPEN_DECISIONS.md#1-app-links-domain-for-pairing-invites--blocks-release-for-the-link-path).
- A pairing deep-link route (`https://belay.codigitech.com/pair/{code}`, with a `belay://pair/{code}` custom-scheme fallback) handled by Compose Navigation's deep-link support.

## 12. Cheer / nudge messages

**User-typed, not preset copy.** The design's Warm/Competitive/Dry tone variants are dropped — instead, when a witness cheers or nudges, they type their own short message (with a sensible character limit, e.g. 140 chars). This replaces `challenges.tone` and the tone-keyed copy table referenced in the design's prototype logic. See [DATA_MODEL.md](DATA_MODEL.md) for the resulting `interactions.message` field, which is now witness-authored input rather than server-resolved copy.

A default placeholder/prompt (e.g. "Say something...") is shown in the compose field. **Confirmed: free text only, no quick-pick shortcuts** — keeps the tone-preset system the PRD dropped (§6.10) from coming back in another form.

## Open questions

- **Neither Supabase project exists yet.** Create the dev and prod projects, disable email confirmation, fill in each flavor's `supabase.properties`, `supabase db push` the migration, set the Vault secrets (`project_url`, `service_role_key`) and deploy the Edge Functions — step by step in [SUPABASE_SETUP.md](SUPABASE_SETUP.md). Until then Auth, data, realtime and push are all inert and the app shows its "backend not configured" state.
- **FCM service account.** Generate a service-account JSON in the Firebase console (`belay-883c4`, and the prod Firebase app once it exists) and store it as the Edge Function secret `FCM_SERVICE_ACCOUNT_JSON` per Supabase project — without it `notify` logs and skips every push.
- **Sentry projects** (dev, prod) and their DSNs in `supabase.properties`.
- Confirm final Play Console developer account name once the app entry is created there.
- Real logo/icon assets (§9a) — swap in whenever ready; not a blocker.

Everything else in this doc is settled. Remaining decisions (store listing content, launch date, etc.) are deliberately deferred to when they're actually needed, not resolved speculatively — see [PRD.md](PRD.md) and [ROADMAP.md](ROADMAP.md).
