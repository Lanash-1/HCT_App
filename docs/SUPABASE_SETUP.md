# Belay — Supabase setup checklist

Everything the backend needs that a repo can't create for you. Run through it **once per
environment** — dev first, prod before the first release build. Each step says how to check it
worked. Terminology: `<flavor>` is `dev` or `prod`; `<ref>` is the project ref Supabase shows in the
project URL (`https://<ref>.supabase.co`).

Why two projects: the free tier allows two active projects, and the `dev`/`prod` product flavors
map one-to-one onto them so development never touches production data ([TECH_STACK.md §3](TECH_STACK.md#3-backend-supabase)).

## 1. Create the project

1. [supabase.com/dashboard](https://supabase.com/dashboard) → **New project**. Name it `belay-dev`
   or `belay-prod`, pick a region close to your users, choose a strong database password (you
   rarely need it again — the CLI and the app use keys, not the DB password).
2. **Auth → Providers → Email:** leave *Enable email provider* on, turn **Confirm email OFF**.
   Belay signs users in immediately after sign-up ([TECH_STACK.md §10](TECH_STACK.md#10-auth));
   the free tier's built-in mailer is limited to roughly 4 emails/hour, so a confirmation step
   would throttle sign-ups. Leave the other providers off.
3. **Project Settings → API:** copy the **Project URL** and the **anon / publishable** key.

## 2. Point the app at it

Create `app/src/<flavor>/supabase.properties` from the checked-in
`app/src/<flavor>/supabase.properties.example`:

```properties
SUPABASE_URL=https://<ref>.supabase.co
SUPABASE_ANON_KEY=<anon key>
SENTRY_DSN=            # filled in at step 8; may stay empty
```

Both files are gitignored. The build reads them into `BuildConfig`; a missing file still builds,
but the app shows its "backend not configured" screen instead of a login form.

**Check:** `./gradlew :app:assembleDevDebug`, run the app, and the Auth screen appears (not the
"not configured" notice).

## 3. Install and link the CLI

```sh
brew install supabase/tap/supabase      # or: npx supabase --version
supabase login                           # opens a browser once
cd <repo root>
supabase link --project-ref <ref>        # asks for the DB password from step 1
```

`supabase/config.toml` is checked in; linking only records which remote project this checkout
talks to (in `supabase/.temp/`, gitignored).

## 4. Push the schema

```sh
supabase db push
```

This applies `supabase/migrations/*.sql`: tables, RLS policies, column grants, the push triggers
and the two pg_cron schedules ([DATA_MODEL.md](DATA_MODEL.md)).

**Check:** Dashboard → Table Editor shows `users`, `push_tokens`, `challenges`, `habits`,
`check_ins`, `pairings`, `interactions`, `recaps`, each with the RLS shield on. SQL editor:
`select jobname, schedule from cron.job;` lists `belay-day-rollover` (`10 0 * * *`) and
`belay-weekly-recap` (`0 0 * * 0`).

## 5. Vault secrets (cron jobs and push triggers need these)

The scheduled jobs and the `after insert/update` triggers call the Edge Functions over HTTP. They
read the project URL and the **service-role** key from Vault — never hardcode either in a
migration. In the SQL editor (Project Settings → API for the service-role key):

```sql
select vault.create_secret('https://<ref>.supabase.co', 'project_url');
select vault.create_secret('<service role key>', 'service_role_key');
```

Until these exist, writes still succeed but no push is sent and the nightly rollover never runs.

**Check:** `select name from vault.decrypted_secrets;` returns both names.

## 6. FCM service account (push delivery)

Belay keeps its Firebase project **only** for Cloud Messaging ([TECH_STACK.md §6](TECH_STACK.md#6-notifications)).

1. Firebase console → project `belay-883c4` (dev; create/use the prod Firebase app for prod) →
   **Project settings → Service accounts → Generate new private key**. Download the JSON.
2. Store it as an Edge Function secret:
   ```sh
   supabase secrets set FCM_SERVICE_ACCOUNT_JSON="$(cat ~/Downloads/belay-xxxx-firebase-adminsdk.json)"
   ```
3. Delete the downloaded file afterwards; it is a server credential.
4. The app still needs `app/src/<flavor>/google-services.json` (from the same Firebase project's
   *Your apps* page) so the device can obtain an FCM token — see its `.example`.

Without the secret, `notify` logs and skips every push; nothing else breaks.

## 7. Deploy the Edge Functions

```sh
supabase functions deploy
```

Deploys `day-rollover`, `weekly-recap`, `notify` and `delete-account` from `supabase/functions/`.

**Check:** Dashboard → Edge Functions lists all four. Trigger a rollover by hand from the SQL
editor with `select public.invoke_edge_function('day-rollover');` and watch its logs. Delete a
test account from the app's Profile screen and confirm the row disappears from
Authentication → Users and from `users`.

## 8. Sentry (crash reporting)

1. [sentry.io](https://sentry.io) → create a project of type **Android** per environment
   (`belay-dev`, `belay-prod`).
2. Copy its DSN into `SENTRY_DSN=` in the matching `supabase.properties`.

Sentry is only initialised when the DSN is non-empty ([TECH_STACK.md §6a](TECH_STACK.md#6a-crash--error-reporting)).

**Check:** run the app, sign in, and the Sentry project shows a session.

## 9. Local development (optional)

`supabase start` (needs Docker) brings up Postgres, Auth, Realtime and Edge Functions locally with
the migration applied; `supabase functions serve` runs the functions with hot reload. Point a
`supabase.properties` at the printed local URL/anon key to run the app against it. Realtime and
RLS behave as in the cloud; pg_cron/pg_net/Vault-driven calls do not fire locally — invoke
`day-rollover` by hand via `curl` against `http://127.0.0.1:54321/functions/v1/day-rollover`
with the local service-role key as bearer.

Unit tests never need any of this: `cd supabase/functions && deno test`.

## What the free tier does at its limits — and how the app behaves

Quotas (per project, per month, from [supabase.com/pricing](https://supabase.com/pricing)):
500 MB database, 5 GB egress, 50,000 monthly active users, 500,000 Edge Function invocations,
2 million Realtime messages and 200 concurrent Realtime connections. Projects with **no API
activity for 7 days are paused**.

| Situation | What Supabase does | What Belay shows | How you recover |
|---|---|---|---|
| Quota exceeded (egress, DB size, invocations…) | Every request answers **HTTP 402** with the exceeded quota named in the body | Full-screen "Belay is temporarily unavailable" notice with **Retry** ([TECH_STACK.md §3a](TECH_STACK.md#3a-free-tier-limits--the-unavailable-state)) | Wait for the monthly reset, reduce usage, or upgrade the org in the dashboard. Retry in the app once the dashboard shows the restriction lifted. |
| Project paused (7 idle days) | Every request answers **HTTP 540** | The same notice, worded for a paused project | Dashboard → project → **Restore project** (a minute or two). Retry in the app. |
| `supabase.properties` missing / placeholder | (no request is made) | "Backend not configured" notice | Do step 2. |

Local data is unaffected in every case: check-ins made just before an outage sit in the WorkManager
queue and sync once the project answers again ([TECH_STACK.md §5](TECH_STACK.md#5-offline-handling)).
Status codes reference: [Supabase troubleshooting — HTTP status codes](https://supabase.com/docs/guides/troubleshooting/http-status-codes).

## Repeat for prod

Steps 1–8 again with the `prod` flavor, a `belay-prod` Supabase project, the prod Firebase app's
service account and `google-services.json`, and a `belay-prod` Sentry project. Keep the two
`supabase.properties` files distinct — the point of two projects is that a dev build can never
write production rows.
