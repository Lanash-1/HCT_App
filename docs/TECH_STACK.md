# Belay — Tech Stack & Architecture

**Status:** Decided (pre-development). Revisit only with explicit reason — see [Open questions](#open-questions).

## 1. Platform

- **Language:** Kotlin
- **UI:** Jetpack Compose, Material 3 (matches the design doc's own label: "Android · Material 3")
- **Min SDK:** 26 (Android 8.0) — covers the large majority of active devices while keeping access to modern notification/scheduling APIs.
- **Target/compile SDK:** latest stable at build time (36 today; Play requires 36 for updates from 30 Aug 2026).
- **Edge-to-edge (mandatory from targetSdk 36):** `MainActivity` calls `enableEdgeToEdge()` and there is no `windowOptOutEdgeToEdgeEnforcement`. Each Navigation 3 entry pads itself with `safeDrawingPadding`; the tabbed shell takes only the top/side insets so `BelayTabBar` can paint its surface under the transparent navigation bar and pad the bottom inset itself. Screens with text input add `imePadding`. Status/navigation-bar icon contrast follows the app's theme choice, not the system's, in `MainActivity`.
- **Predictive back:** `android:enableOnBackInvokedCallback="true"` in the manifest. Android 16 enables it by default for targetSdk 36 and stops delivering `onBackPressed`/`KEYCODE_BACK`, so nothing may override `onBackPressed()` or read back key events. In-app back runs through Navigation 3's `NavDisplay` (`onBack` + `predictivePopTransitionSpec`); a screen that needs to intercept back uses Compose `BackHandler`/`PredictiveBackHandler`, never the Activity.
- **Backup:** `android:allowBackup="false"`. The Catalyst OAuth refresh token (§10) must never leave the device, and Room is only a cache of the server, so there is nothing worth backing up.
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
  └── Remote: a per-domain wrapper interface (see "Provider-agnostic wrappers" below) backed by the Catalyst `api` function
```

- **Dependency injection:** Hilt.
- **Async:** Kotlin Coroutines + Flow throughout; no callbacks/RxJava.
- **Navigation:** Compose Navigation, single-Activity.

### Provider-agnostic wrappers

Every backend touchpoint (auth, data, sync, push, crash reporting) sits behind an interface that ViewModels and UI depend on — never a concrete vendor type. Concretely: `AuthRepository`/`CatalystAuthRepositoryImpl`, `AuthEndpoint`/`OkHttpAuthEndpoint` (the `auth` function), `CatalystSession`/`PortalOAuthSession` (the OAuth session, §10), `CatalystApi`/`OkHttpCatalystApi` (the `api` function), a per-domain `*RemoteDataSource`/`Catalyst*RemoteDataSource` (challenge, habit, check-in, interaction, pairing, user, push-token, recap), `PushNotificationService`/`FirebaseMessagingPushService`, `ErrorReporter`/`SentryErrorReporter`. **No Catalyst or Zoho SDK is used in the app at all** — the backend is plain HTTPS. Nothing outside an `Impl` class, `BelayMessagingService`, or a Hilt `di/*Module.kt` imports `io.sentry.*` or `com.google.firebase.*` directly. This is a deliberate choice, not a speculative one — it has now paid off three times: auth moved off Catalyst mid-build, the whole backend moved from Firebase to Supabase (2026-09-20), and then from Supabase to Catalyst (2026-11-27), each without touching a ViewModel. Every remote call must go through the one shared `OkHttpClient` provided by `di/BackendModule.kt`, because that is where the health interceptor lives (§3a).

## 3. Backend: Zoho Catalyst

**Revised three times during implementation.** v1 originally targeted Zoho Catalyst; its Android auth SDK couldn't drive a custom login form, so the backend moved to Firebase. Firebase then turned out to need the Blaze (pay-as-you-go) plan just to deploy the Cloud Functions the scoring logic lives in, so on 2026-09-20 it moved to Supabase's free tier. On **2026-11-27 the backend moved back to Zoho Catalyst** — this time without the Catalyst Android SDK: the app drives Catalyst's "third-party authentication" over its own HTTP client (§10), which removes the original blocker. The only piece kept from Firebase is still **Cloud Messaging** (§6). The provider-agnostic wrappers (§2) meant the swap was contained to the `Catalyst*`/`OkHttp*` classes, DI modules and the backend folder; `RemoteMirror`, the repositories and every screen are unchanged.

### Environments

**Catalyst project `Belay`, India data centre** (console.catalyst.zoho.in), project time zone Asia/Kolkata. A Catalyst project has a **Development** and a **Production** environment; only Development exists today, Production is created later with the console's "Deploy to Production". The app build (`dev` / `prod` product flavors) points at the matching environment through two gitignored files per flavor:

- `app/src/<flavor>/catalyst.properties` — `CATALYST_FUNCTIONS_URL` (the environment's app domain + `/server`) and `SENTRY_DSN`; checked-in `catalyst.properties.example` template.
- `app/src/<flavor>/assets/app_configuration_<development|production>.properties` — downloaded from the console (Mobile SDK → Add Package); the app reads only the OAuth client details from it.

These become `BuildConfig.CATALYST_FUNCTIONS_URL`, `CATALYST_ENVIRONMENT` and `CATALYST_AUTH_CONFIGURED`. A missing file still builds — the app shows its "backend not configured" state instead of crashing.

- **Development environment:** set up and verified (tables, permissions, auth, functions, job crons). Dev app domain `https://belay-60079565648.development.catalystserverless.in`. Production: not yet created — see [CATALYST_SETUP.md](CATALYST_SETUP.md) for the once-per-environment checklist.
- **Firebase project `belay-883c4`:** kept **only for FCM**. Its `google-services.json` per flavor stays (gitignored, `.example` checked in) and `firebase-messaging` is the only Firebase SDK left in the app. Both flavors share the `applicationId` because this Firebase app is registered under the bare package name.
- **Backend code:** [`catalyst/`](../catalyst) (Catalyst CLI layout) — `functions/<name>/index.js` (wiring only), `shared/*.js` (pure CommonJS logic + sibling `*.test.js`, plus a few untested wiring modules: `store.js`, `fcm.js`, `push.js`, `http.js`), `scripts/sync-shared.sh` (copies `shared/` into each function before deploy, because Catalyst deploys each function directory on its own).

### Services in use

| Service | Role in Belay |
|---|---|
| **Catalyst Authentication** (third-party / custom token) | Sign-in session. Belay owns email + password itself (§10); the `auth` function mints a Catalyst custom token, and every Belay account is also a Catalyst end user. |
| **Catalyst Data Store** | Primary data: users, credentials, push_tokens, challenges, habits, check_ins, pairings, interactions, recaps. See [DATA_MODEL.md](DATA_MODEL.md). The App User role has **no** permission on any table. |
| **`auth` function** (Advanced I/O, Node 20, public) | `POST /signup`, `POST /login` with `{email, password}` → `{jwt_token, client_id, scopes, user_id}`. scrypt password hashing and lockout live here (`shared/credentials.js`). |
| **`api` function** (Advanced I/O, Node 20) | Every client read and write: `POST /` with `{op, args}` → `{data}` or `{error:{code,message}}` with a real HTTP status. Resolves the caller from the Catalyst session, applies `shared/apiRules.js`, then reads/writes the Data Store with admin scope. Sends pushes (and `sync` signals, §4) after writes. |
| **`day_rollover` / `weekly_recap`** (Job functions, Node 20) | Scheduled business logic: streaks, grace, perfect days; weekly recap rows. Keeps scoring off-device and single-sourced. |
| **Job Scheduling** | Pre-defined crons `dayrollover` (`10 0 * * *`) and `weeklyrecap` (`0 0 * * 0`), Asia/Kolkata, job pool `belayjobs`. (Catalyst's older "Cron" function type is deprecated.) |
| **Firebase Cloud Messaging** (kept) | Push delivery only — `shared/fcm.js` calls FCM HTTP v1 with a Firebase service-account JSON. Catalyst's own Push Notifications component is not used. |
| **Sentry** (not Catalyst) | Crash and non-fatal error reporting — §6a. |

### What the `api` function enforces

Catalyst's Data Store has only per-table, per-role permissions — no row-level security, column grants, `CHECK` constraints or partial unique indexes. So the App User role is granted nothing, and `shared/apiRules.js` (pure, tested) is the single place that does what the Postgres schema used to:

- **Derived columns** `challenges.grace_days_used`, `challenges.perfect_days`, `habits.current_streak`, `habits.streak_broken_at` are dropped from every client payload — only `day_rollover` writes them.
- **One nudge per day per challenge**: a second one answers HTTP 409 `NUDGE_LIMIT`, whatever client sent it.
- **140-character, non-blank messages** (mirrors `InteractionRepository.MAX_MESSAGE_LENGTH`).
- **Membership**: habits, check-ins, interactions and recaps are readable only by the challenge's challenger and witness; only the challenger writes the challenge, habits and check-ins; a pairing is completed only from `pending`, only by its `to_user_id` (409 otherwise). `user.get` still lets any signed-in user read any profile ([OPEN_DECISIONS.md §2](OPEN_DECISIONS.md#2-profile-rows-are-readable-by-any-signed-in-user--decided-leave-as-is-for-v1)).
- **Account deletion** is the `account.delete` op, done explicitly because there are no foreign keys: the user's own challenges with their habits/check-ins/interactions/recaps are deleted; challenges they witnessed keep running with `witness_user_id` set to null (PRD §6.7); pairings, interactions they sent, push tokens, profile and credentials are removed; then the Catalyst user is deleted.
- **ZCQL has no bound parameters**, so every value placed in a query goes through `shared/zcql.js`, which *refuses* anything outside a narrow pattern (UUID-ish ids, ISO dates, 4-character codes) rather than escaping it.

## 3a. Free-tier limits & the unavailable state

Catalyst bills by usage once a project's free credits are used up. The app's blocking unavailable screen was built for Supabase, whose over-quota and paused projects answered **HTTP 402** and **HTTP 540**; that classification is unchanged. **What Catalyst returns when a project is over its credits or suspended has not been verified yet** — until it is, the blocking screen may not appear for a Catalyst outage, and the app would show ordinary failures instead ([OPEN_DECISIONS.md §4](OPEN_DECISIONS.md#4-catalyst-backend-setup--dev-done-production-and-a-few-secrets-still-open--blocks-release)).

The user must be told rather than left staring at a spinner, so:

- `core/backend/BackendHealth.kt` holds a `StateFlow<BackendStatus>` (`Available` / `Unavailable(OverQuota | Paused | NotConfigured)`).
- It is fed by an OkHttp interceptor on the one `OkHttpClient` in `di/BackendModule.kt`, so **every** response is seen — the `api` and `auth` functions and the OAuth token exchange/refresh at the Zoho Accounts portal. A 402 or 540 flips the state to unavailable; any other status clears it.
- `MainActivity` observes the state and swaps the entire nav graph for the full-screen, blocking `BackendUnavailableScreen` (`ui/backendunavailable/`), which explains what happened and offers **Retry** (the `api` function's session-less `ping` op; the interceptor's verdict on its response decides whether the app comes back). Nothing else is usable until the backend answers again.
- Underneath, the WorkManager check-in queue (§5) keeps retrying, so a habit ticked just before the outage still lands once the backend is back.

Recovery is on the console side (billing / plan) — see [CATALYST_SETUP.md](CATALYST_SETUP.md).

## 4. Sync model: challenger ⇄ witness live state

**Decision: re-fetch on a signal — an FCM data push, the app coming to the foreground, or a 60-second fallback tick.** Catalyst has no change feed a phone can subscribe to, so this replaced Supabase Realtime on 2026-11-27. FCM still delivers notification-tray alerts when the app isn't open.

Flow for a challenger check-in:
1. Challenger's app writes the check-in to Room first (optimistic UI, §5), then to the `api` function (`checkIn.upsert`) through `CheckInRemoteDataSource`.
2. The `api` function writes the row, sends a data-only FCM push `{type: "sync", challenge_id}` to the *other* member of the challenge, and — on the not-done→done transition that completes the whole day — a `day_complete` push to the witness. Nightly, `day_rollover` recomputes streaks/grace/perfect-days, writes the derived columns and sends `sync` to both members.
3. On the witness's device the push raises `SyncSignal`. `RemoteMirror` (`data/sync/`) is unchanged: each `Catalyst*RemoteDataSource.observe*` is a `CatalystLiveQuery` (`data/remote/`) that fetches on start, on every `SyncSignal`, and on a 60 s fallback tick, then upserts the result into Room. Re-fetches are conflated (a burst of signals is one fetch) and de-duplicated (an unchanged result doesn't rewrite Room); an `IOException` is expected offline and not reported to Sentry. Screens only ever read Room.
4. `SyncSignal` is also raised by any other Belay push and by the app coming to the foreground (`ProcessLifecycleOwner` in `BelayApplication`), so a missed push never leaves the UI stale past the next foreground.
5. Same pattern in reverse for cheer/nudge → the challenger's device gets a `sync` plus a `cheer`/`nudge` tray notification.

Notes:
- Witness latency is therefore push latency when FCM works, and at most ~60 s when it doesn't (including today, until the FCM service account is configured — [OPEN_DECISIONS.md §4](OPEN_DECISIONS.md#4-catalyst-backend-setup--dev-done-production-and-a-few-secrets-still-open--blocks-release)).
- The `sync` push carries only a challenge id; the re-fetch goes through the `api` function's membership checks, so "a miss is visible to exactly one witness" holds on the wire too.
- One FCM channel per event type (day complete, cheer, nudge, recap-ready) so the client can route each to the right in-app surface and a user can mute nudges without muting cheers.

## 5. Offline handling

- Room database mirrors the subset of server data relevant to the signed-in user (their own challenge + the challenges they witness, including their weekly recaps).
- Check-ins write to Room immediately (optimistic UI, matches the design's instant toggle animation), then attempt the remote write with a 3 s timeout; on failure the row is marked `synced=false` and a WorkManager job pushes it when connectivity returns. An OkHttp call throws promptly when offline, so the timeout is a guard against slow networks rather than an indefinite hang. Cheers/nudges and other non-check-in writes are best-effort (Room + one remote attempt, failure reported to Sentry).
- Sync conflicts are unlikely in this data model (each habit's daily check-in is owned by exactly one challenger, each cheer/nudge by exactly one witness) — last-write-wins per field is sufficient; no CRDT/merge logic needed.

## 6. Notifications

- **FCM** (the one Firebase service kept) for user-facing server-sent notifications ("your witness cheered you", "you were nudged", "X finished the day", weekly recap ready) and for the data-only `sync` signals (§4). Sends go out from `catalyst/shared/fcm.js` via FCM HTTP v1, called by the `api` function and the two jobs; device tokens live in the `push_tokens` table (no `api` op ever returns them) and stale tokens are pruned when FCM reports them unregistered. The service account is read from `catalyst/secrets/fcm-service-account.json` (gitignored, copied into each function at deploy) or the `FCM_SERVICE_ACCOUNT_JSON` environment variable. **Not configured yet** — until it is, every push (tray and `sync`) is skipped; writes still succeed.
- Push copy and channels: `catalyst/shared/buildPushMessage.js` ↔ `data/notification/PushChannels.kt`.
- Per-habit reminder times (PRD §6.1) scheduled via `AlarmManager`/`WorkManager` locally, not server-pushed — they're a local scheduling concern, not cross-device sync.
- Runtime notification permission requested contextually (PRD §6.5), not on cold start.

## 6a. Crash & error reporting

**Sentry** (free tier), replacing Firebase Crashlytics along with the rest of the Firebase suite. Wrapped behind `ErrorReporter`/`SentryErrorReporter` (§2): `recordException` for the non-fatal failures the app otherwise swallows (best-effort remote writes), `identify` to tag reports with the signed-in account. Initialised in `BelayApplication` only when `SENTRY_DSN` is set in the flavor's `catalyst.properties` — a fresh checkout without one simply has no crash reporting, rather than a crash on start. Wired in from the first app skeleton alongside CI (§8), not bolted on right before launch.

## 7. Testing — Test-Driven Development

**Decision: TDD for all business logic**, on both client and backend. Red → green → refactor is the default workflow for this project, not an afterthought layered on once features "work." Practically:

- **Write the failing test first** for any unit of logic before writing the implementation — ViewModels, Repositories, streak/grace-day calculation, pairing/role logic, and backend functions.
- **Streak and grace-day math gets the most rigorous TDD treatment.** It's pure logic with unambiguous right/wrong answers (e.g. "day 14, 1 grace day left, habit missed → streak becomes X, grace becomes Y") — write the test table first, then the implementation that satisfies it.
- **Compose UI tests** follow the same discipline for the core interaction loop (check off a habit → ring/streak update, cheer/nudge → toast) and the two most state-dependent screens (Today, Witness detail) — write the test asserting the expected UI state transition, then build the Composable/state to pass it.
- **Backend functions** are unit-tested the same way, independent of the Android client: all business logic is pure CommonJS in `catalyst/shared/*.js`, each with a sibling `*.test.js` run by `node:test` (`cd catalyst && npm test`) — `evaluateDayRollover`, `buildWeeklyRecap`, `buildPushMessage`, `pushRouting`, `shouldAnnounceDayComplete` (ported from the Deno versions), plus `apiRules`, `credentials`, `zcql`, `dates`, `rows` and `syncSignal`. The `functions/*/index.js` entry points and the `store`/`fcm`/`push`/`http` wiring have no tests by design; CI also checks that every function loads with `shared/` copied in.
- The streak/grace rule set exists twice on purpose — `catalyst/shared/evaluateDayRollover.js` (the one that runs) and `app/.../domain/streak/StreakEngine.kt` (the tested Kotlin reference) — and both test tables change together.
- No blanket coverage-percentage target is enforced — TDD's discipline (nothing gets written without a preceding failing test) is the quality gate, not a coverage number after the fact.

## 8. CI/CD

**CI is set up alongside the first app skeleton**, not deferred — this is the natural complement to TDD: a red→green cycle only has teeth if the same checks run automatically on every push.

- GitHub Actions running lint + unit tests on every PR, from the first meaningful commit onward (`android-ci.yml`), and the backend's Node 20 `npm test` plus a load check of every function on any change under `catalyst/` (`backend-ci.yml`).
- Release builds signed and uploaded to Play Console via a manual or scripted step for v1 — full CD to a Play track is a nice-to-have, not a launch blocker. Backend deploys are manual (`cd catalyst && npm run deploy`).

## 9. Naming & identifiers

- **App name:** Belay
- **Package ID:** `com.codigitech.belay` — confirmed. Play Console app entry not yet created; create it under this package ID when ready to publish (package ID is effectively permanent once published, so don't change it casually after that point).

## 9a. App icon

**Text/monogram placeholder for v1 development.** No exported logo assets exist yet — the design bundle is an interactive HTML mockup, not production art. Build a basic Material adaptive icon using a "B" monogram in the brand green (`#1F3D2B`, per the design's palette) so development isn't blocked on branding work. Treat this as swappable: replace with real logo assets whenever they're ready, independent of app development — doesn't require an app code change beyond the icon resource itself.

## 9b. Secrets & environment config

**Local, gitignored config files with a checked-in template**, standard Android approach:
- `app/src/<flavor>/catalyst.properties` (per environment — dev/prod, per §Environments above): `CATALYST_FUNCTIONS_URL`, `SENTRY_DSN` — gitignored, never committed.
- `app/src/<flavor>/assets/app_configuration_<environment>.properties` — downloaded from the Catalyst console; holds the OAuth client id **and secret**, so gitignored. It has no checked-in template because the console generates it.
- `google-services.json` (per environment, FCM only) — gitignored, never committed.
- Server-side secrets never touch the repo: the Firebase service-account JSON lives in `catalyst/secrets/` (gitignored, as are the per-function copies `sync-shared.sh` makes) or a function environment variable.
- `local.properties` for local SDK path config — gitignored (standard Android, not project-specific).
- A checked-in `*.example` / `*.template` version of each hand-written file (with placeholder values) documents the required keys for anyone (including a future you) setting up the project fresh.
- CI (§8) injects real dev-environment secrets via GitHub Actions secrets, not committed files.

## 9c. Git workflow

**Simple feature-branch workflow.** Branch off `development` (or `main`) per feature/fix, merge when ready. No formal PR-review gate required while solo — CI (lint + unit tests, §8) is the actual quality gate on each branch, consistent with the TDD approach: a branch shouldn't merge with red tests.

## 10. Auth

**Email + password, owned by Belay, with a Catalyst session — and no Catalyst Android SDK.** No phone/OTP or social sign-in providers to configure, and no email confirmation (sign-up is sign-in, as on Supabase).

1. The app POSTs `{email, password}` to the `auth` function (`/signup` or `/login`). The function checks/stores an scrypt hash in the `credentials` table (5 wrong passwords → 15-minute lockout), mints Belay's own `user_id` (a UUID) on sign-up, and returns a single-use Catalyst custom token (`userManagement().generateCustomToken`, type `mobile`). Errors: 400 validation codes, 400 `EMAIL_REJECTED` (Zoho refused the address as spam — the token is minted before the credentials row is written, so a refusal leaves nothing behind), 409 `EMAIL_TAKEN`, 401 `INVALID_CREDENTIALS`, 429 `LOCKED`.
2. `PortalOAuthSession` (`data/remote/CatalystSession.kt`) exchanges the token itself over the shared OkHttp client at `{AccountsPortalDomain}/accounts/op/{portalID}/oauth/v2/mobile/remote/auth` (`grant_type=client_mobile_sso`, the console's JWT client id/secret) for a 1-hour access token and a refresh token, stored in private SharedPreferences `belay_oauth`. It refreshes at `…/oauth/v2/token` a minute before expiry and revokes the refresh token on sign-out. The portal reports errors as HTTP 200 `{"error": …}`; `invalid_code`/`invalid_token` mean the session is dead and the user must sign in again.
3. Every `api` call carries `Authorization: Zoho-oauthtoken <access token>`; the function resolves the caller via `getCurrentUser().email_id` → `credentials.user_id`.

`users.user_id` (DATA_MODEL.md) is Belay's UUID, not Catalyst's user id. It is persisted with the email in `SessionStore` (SharedPreferences `belay_session`), and `AuthRepository.currentUserId()`/`observeCurrentUserId()` read it — so everything that must start *because* someone signed in (the mirror, push-token registration) does.

**Why not the SDK** (`com.zoho.catalyst:android-sdk` 3.0.4, tried first on 2026-11-27): `handleCustomLogin` crashed on a device's first login (it reads the portal id from a Zoho Accounts user that doesn't exist yet), and its IAM library's token exchange returned `general_error` while the identical request from curl succeeded. Doing the exchange directly is a few dozen lines, drops the Zoho Accounts library, Jetifier and the `maven.zohodl.com` repository, and puts login traffic behind the BackendHealth interceptor. (The original Catalyst attempt failed for a related reason — the SDK only offered a hosted login page.) Console prerequisites — Public Signup, third-party authentication, the mobile package — are in [CATALYST_SETUP.md](CATALYST_SETUP.md).

## 11. Pairing

**Code + deep link, both in v1.** The 4-character pairing code (e.g. `7K42`) from the design remains the primary UI. Additionally, a shareable deep link (Android App Links) lets a challenger send a direct link that opens Belay straight to the "enter/confirm pairing" state pre-filled with their code — reduces friction versus typing the code manually. Requires:
- An `assetlinks.json` hosted at the package's associated domain (**confirmed: `belay.codigitech.com`**) for App Links verification. Still needs to actually be hosted with the release cert's SHA-256 before submission — see [docs/OPEN_DECISIONS.md](OPEN_DECISIONS.md#1-app-links-domain-for-pairing-invites--blocks-release-for-the-link-path).
- A pairing deep-link route (`https://belay.codigitech.com/pair/{code}`, with a `belay://pair/{code}` custom-scheme fallback) handled by Compose Navigation's deep-link support.

## 12. Cheer / nudge messages

**User-typed, not preset copy.** The design's Warm/Competitive/Dry tone variants are dropped — instead, when a witness cheers or nudges, they type their own short message (with a sensible character limit, e.g. 140 chars). This replaces `challenges.tone` and the tone-keyed copy table referenced in the design's prototype logic. See [DATA_MODEL.md](DATA_MODEL.md) for the resulting `interactions.message` field, which is now witness-authored input rather than server-resolved copy.

A default placeholder/prompt (e.g. "Say something...") is shown in the compose field. **Confirmed: free text only, no quick-pick shortcuts** — keeps the tone-preset system the PRD dropped (§6.10) from coming back in another form.

## Open questions

- **Production environment doesn't exist yet.** "Deploy to Production" in the console, download `app_configuration_production.properties`, create `app/src/prod/catalyst.properties` — step by step in [CATALYST_SETUP.md](CATALYST_SETUP.md). The Development environment is fully set up.
- **FCM service account.** Generate a service-account JSON in the Firebase console (`belay-883c4`, and the prod Firebase app once it exists), save it as `catalyst/secrets/fcm-service-account.json` and redeploy — without it every push, including the `sync` signals, is skipped and witnesses update only on the 60 s tick or a foreground.
- **Catalyst's over-quota/suspension responses** are not verified, so BackendHealth (§3a) may not recognise them.
- **Sentry projects** (dev, prod) and their DSNs in `catalyst.properties`.
- **Catalyst plan** once the free credits run out.
- Confirm final Play Console developer account name once the app entry is created there.
- Real logo/icon assets (§9a) — swap in whenever ready; not a blocker.

Everything else in this doc is settled. Remaining decisions (store listing content, launch date, etc.) are deliberately deferred to when they're actually needed, not resolved speculatively — see [PRD.md](PRD.md) and [ROADMAP.md](ROADMAP.md).
