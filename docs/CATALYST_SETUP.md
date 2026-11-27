# Belay — Catalyst setup checklist

Everything the backend needs that a repo can't create for you. Run through it **once per
environment** — Development is done (2026-11-27, steps 1–7 verified live); Production still has to
be created before the first release build. Each step says how to check it worked. Terminology:
`<flavor>` is `dev` or `prod`; `<environment>` is `development` or `production`.

Why two environments: a Catalyst project has a **Development** and a **Production** environment,
each with its own Data Store, functions, users and app domain. The `dev`/`prod` product flavors map
one-to-one onto them so development never touches production data ([TECH_STACK.md §3](TECH_STACK.md#3-backend-zoho-catalyst)).

**The project today:** Catalyst project **Belay**, India data centre
([console.catalyst.zoho.in](https://console.catalyst.zoho.in)), org `60079565648`, project id
`52818000000146001`, project time zone **Asia/Kolkata**. Development app domain:
`https://belay-60079565648.development.catalystserverless.in`; functions are served at
`<domain>/server/<function>/`.

## 1. Create the project

1. Catalyst console (India DC) → **Create project** → `Belay`.
2. **Settings → General → Project Time zone:** `Asia/Kolkata`. The scheduled jobs fire in this
   zone and `catalyst/shared/dates.js` computes "yesterday" in the same zone — change one, change
   both.

New projects start with only the Development environment. Production is created from it in step 9.

## 2. Authentication (must come before the mobile config in step 4)

**Cloud Scale → Authentication:**

1. Enable **Public Signup**.
2. Enable **Third-party authentication** (custom token). This is what lets the `auth` function mint
   a JWT the app exchanges for a session ([TECH_STACK.md §10](TECH_STACK.md#10-auth)). Without it,
   the downloaded `app_configuration_*.properties` has no `JWTClientID`, and the app treats the
   backend as not configured.

There is no email confirmation: Belay owns the passwords (the `credentials` table) and sign-up is
sign-in, as before. Each Belay account is also a Catalyst end user (needed for the session); Zoho
may refuse some addresses as spam (seen for a `.test` domain), which the app shows as
`EMAIL_REJECTED`.

## 3. Data Store tables and permissions

**Cloud Scale → Data Store:** create the nine tables in [DATA_MODEL.md](DATA_MODEL.md) — `users`,
`credentials`, `push_tokens`, `challenges`, `habits`, `check_ins`, `pairings`, `interactions`,
`recaps` — with the columns listed there. Watch for:

- `date` and `type` are reserved column names: use `day` (`check_ins`, `interactions`) and
  `interaction_type` (`interactions`).
- Mark these columns **unique**: `credentials.email`, `credentials.user_id`, `push_tokens.token`,
  `check_ins.habit_day`, `recaps.challenge_week`, plus each table's id column.

**Permissions:** for every table, the **App User** role gets **no** select/insert/update/delete.
All client access goes through the `api` function, which uses admin scope after applying
`catalyst/shared/apiRules.js`. A table left readable by App User would bypass every rule Belay
enforces, including the privacy rule that a miss is visible only to the challenger and their witness.

**Check:** Data Store lists all nine tables; each table's Permissions tab shows App User with
nothing ticked.

## 4. Mobile app config (OAuth client)

**Settings → Developer Tools → Mobile SDK → Add Package:** platform Android, package name
`com.codigitech.belay`, redirect URL scheme `belayauth`. Download the generated
`app_configuration_<environment>.properties` into
`app/src/<flavor>/assets/` (gitignored — it holds a client secret). The app reads
`AccountsPortalDomain`, `portalID`, `JWTClientID`, `JWTClientSecret` and `oauthScopes` from it; it
does **not** use the Catalyst Android SDK ([TECH_STACK.md §10](TECH_STACK.md#10-auth)).

A newly registered mobile client can take a few minutes to start working — token exchanges answer
`invalid_client` until then. Wait before debugging.

## 5. Point the app at it

Create `app/src/<flavor>/catalyst.properties` from the checked-in
`app/src/<flavor>/catalyst.properties.example`:

```properties
CATALYST_FUNCTIONS_URL=https://belay-60079565648.development.catalystserverless.in/server
SENTRY_DSN=            # filled in at step 8; may stay empty
```

Both files (this and the step 4 config) are gitignored. The build reads them into `BuildConfig`
(`CATALYST_FUNCTIONS_URL`, `CATALYST_ENVIRONMENT`, `CATALYST_AUTH_CONFIGURED`, `SENTRY_DSN`); a
missing file still builds, but the app shows its "backend not configured" screen instead of a
login form.

**Check:** `./gradlew :app:assembleDevDebug`, run the app, and the Auth screen appears (not the
"not configured" notice). Signing up lands on the next screen.

## 6. Install the CLI and deploy the functions

```sh
npm install -g zcatalyst-cli
catalyst login                    # choose the IN data centre
cd <repo root>/catalyst
npm test                          # 98 node:test tests over shared/
npm run deploy                    # = scripts/sync-shared.sh && catalyst deploy --only functions
```

`catalyst/.catalystrc` (project + environment binding) and `catalyst.json` (function targets) are
meant to be committed; they hold ids, not secrets.
Catalyst deploys each function directory on its own, so `scripts/sync-shared.sh` first copies
`shared/*.js` (not the tests) — and `secrets/fcm-service-account.json`, if present — into every
`functions/<fn>/`. The copies are gitignored; never edit them.

This deploys four functions (all Node 20):

| Function | Type | Role |
|---|---|---|
| `auth` | Advanced I/O, public | `POST /signup`, `POST /login` → custom token + Belay user id |
| `api` | Advanced I/O | every client read/write, as `POST /` with `{op, args}` |
| `day_rollover` | Job | nightly streak/grace/perfect-day scoring |
| `weekly_recap` | Job | weekly recap rows + `recap_ready` push |

A function's type can't be changed by redeploying. Catalyst's old **Cron** function type is
deprecated; if a function was ever created as Cron, delete it in the console and redeploy it as Job.

**Check:** Serverless → Functions lists all four. `curl -X POST <domain>/server/api/ -d '{"op":"ping"}'`
answers `{"data":{"ok":true}}`.

## 7. Job Scheduling (the nightly and weekly jobs)

**Cloud Scale → Job Scheduling:**

1. **Job pool:** `belayjobs`, type Function, 256 MB.
2. **Pre-defined cron** `dayrollover` → function `day_rollover`, expression `10 0 * * *`, time zone
   Asia/Kolkata, pool `belayjobs`. Evaluates *yesterday in Asia/Kolkata*.
3. **Pre-defined cron** `weeklyrecap` → function `weekly_recap`, expression `0 0 * * 0`,
   Asia/Kolkata, pool `belayjobs`.

**Check:** run each once with **Submit Job** and read its logs (Serverless → Functions → the
function → Logs). A rollover on a project with an active challenge updates that challenge's
`grace_days_used`/`perfect_days` or the habits' `current_streak`.

## 8. FCM service account (push delivery) — not done yet

Belay keeps its Firebase project **only** for Cloud Messaging ([TECH_STACK.md §6](TECH_STACK.md#6-notifications));
Catalyst's own Push Notifications component is not used.

1. Firebase console → project `belay-883c4` (dev; create/use the prod Firebase app for prod) →
   **Project settings → Service accounts → Generate new private key**. Download the JSON.
2. Save it as `catalyst/secrets/fcm-service-account.json` (gitignored) and redeploy with
   `npm run deploy` — the sync script copies it into each function. (`catalyst/shared/fcm.js` also
   accepts the JSON in an `FCM_SERVICE_ACCOUNT_JSON` environment variable instead.)
3. The app still needs `app/src/<flavor>/google-services.json` (from the same Firebase project's
   *Your apps* page) so the device can obtain an FCM token — see its `.example`.

Without the service account, every push is skipped — both tray notifications and the data-only
`sync` pushes that make a witness's screen update promptly ([TECH_STACK.md §4](TECH_STACK.md#4-sync-model-challenger--witness-live-state)).
Writes still succeed, and the app's 60-second fallback refresh still syncs.

**Check:** with two devices paired, a check-in on the challenger's shows up on the witness's within
seconds rather than up to a minute, and completing the day puts a notification in the witness's tray.

## 9. Sentry (crash reporting) — not done yet

1. [sentry.io](https://sentry.io) → create a project of type **Android** per environment
   (`belay-dev`, `belay-prod`).
2. Copy its DSN into `SENTRY_DSN=` in the matching `catalyst.properties`.

Sentry is only initialised when the DSN is non-empty ([TECH_STACK.md §6a](TECH_STACK.md#6a-crash--error-reporting)).

**Check:** run the app, sign in, and the Sentry project shows a session.

## 10. Production environment — not done yet

1. Console → **Deploy to Production**. This creates the Production environment from Development's
   tables, functions and settings; re-check step 3's permissions and step 7's crons there.
2. Repeat step 4 for Production and save `app_configuration_production.properties` into
   `app/src/prod/assets/`.
3. Create `app/src/prod/catalyst.properties` with the **production** app domain + `/server` and
   the prod Sentry DSN.
4. The prod Firebase app's service account and `google-services.json` (step 8).

Keep the two environments' config distinct — the point of two is that a dev build can never write
production rows.

## Free credits, limits — and how the app behaves

Catalyst bills by usage after its free credits; check the console's billing page for what the
project has left and choose a plan before they run out.

| Situation | What the backend does | What Belay shows | How you recover |
|---|---|---|---|
| Over quota / suspended | **Not verified yet.** BackendHealth still classifies HTTP **402** and **540** (the codes Supabase used); what Catalyst actually returns is an open item ([OPEN_DECISIONS.md §4](OPEN_DECISIONS.md#4-catalyst-backend-setup--dev-done-production-and-a-few-secrets-still-open--blocks-release)) | Full-screen "Belay is temporarily unavailable" notice with **Retry**, *if* the status matches ([TECH_STACK.md §3a](TECH_STACK.md#3a-free-tier-limits--the-unavailable-state)) | Console → billing. Retry in the app. |
| `catalyst.properties` or `app_configuration_*.properties` missing | (no request is made) | "Backend not configured" notice | Do steps 4–5. |
| Session dead (`invalid_code` / `invalid_token` from the portal) | — | Signed out; log in again | Nothing to do server-side. |

Local data is unaffected in every case: check-ins made just before an outage sit in the WorkManager
queue and sync once the backend answers again ([TECH_STACK.md §5](TECH_STACK.md#5-offline-handling)).
