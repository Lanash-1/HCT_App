# Open decisions — needs your input

Things I hit while implementing the PRD that need a human decision or an
external account/asset I can't create. Each says what I did in the meantime, so
nothing is blocked — but each needs your action before public release.

Status legend: **BLOCKS RELEASE** / **works, needs confirming** / **nice to have**

## 1. App Links domain for pairing invites — **BLOCKS RELEASE (for the link path) — domain confirmed, hosting still open**

`PairingDeepLink.kt` and `AndroidManifest.xml` hardcode `https://belay.codigitech.com/pair/{code}`.
**Decided (2026-09-05): keep this domain.**

**What I did:** built the whole link path against that host, plus a `belay://pair/{code}`
custom-scheme fallback so invites still work on devices where App Links verification hasn't
completed.

**Still needed from you (this is the part I genuinely can't do):**
- Host `.well-known/assetlinks.json` on `belay.codigitech.com` — template and steps in
  [docs/well-known/README.md](well-known/README.md). This needs the **release** signing
  certificate's SHA-256, which only you can generate (it comes from your release keystore).

If the domain ever needs to change, it's a two-line edit (the constant in `PairingDeepLink.kt` and
the `android:host` in the manifest), but any invite link already sent out stops working.

## 2. Profile rows are readable by any signed-in user — **decided: leave as-is for v1**

The RLS policy `users_select` in `supabase/migrations/20260920000000_init.sql` is `using (true)`
for the `authenticated` role — any signed-in user can read any `users` row. That's there so a
witness can resolve a challenger's display name (and vice versa) without a server round-trip.

**What it means in practice:** a signed-in user who already knows another account's Supabase auth
UUID could read that profile's `display_name`, `pair_code` and `last_seen_at`. UIDs aren't discoverable
in the app — you get one by pairing — so the practical exposure is the people you've paired with.
The privacy policy is worded to match this rather than overclaiming.

Habit data, check-ins, misses and cheer/nudge messages are *not* affected: those are already scoped
to challenge membership, and device push tokens live in the owner-only `push_tokens` table.

**Decided (2026-09-05):** leave as-is for v1, revisit before public launch rather than doing it now.
If it's picked back up, the fix is cheap now: RLS policies *can* run queries, so `users_select`
becomes "self, or a user you share a challenge or a paired pairing with" — one `exists (...)`
subquery in the migration, no denormalisation needed.

## 3. Cheer/nudge quick-pick shortcuts, or free text only? — **decided: free text only**

TECH_STACK.md §12 left this open: a witness types their own short message (≤140 chars). The
question was whether to also offer a couple of one-tap defaults ("Nice!", "Don't forget!").

**Decided (2026-09-05): free text only**, as originally implemented. No code change needed —
the tone-preset system the PRD explicitly dropped (§6.10) stays dropped.

## 4. Supabase projects, secrets, and Edge Function deployment — **BLOCKS RELEASE**

None of the backend runs anywhere yet. Everything in `supabase/` (schema + RLS migration, four Edge
Functions) is written and unit-tested, but it has never been deployed, because deploying needs
accounts and secrets only you can create. The full checklist is
[docs/SUPABASE_SETUP.md](SUPABASE_SETUP.md); the short version:

- Create the **dev** and **prod** Supabase projects (free tier allows two) and turn **off** email
  confirmation in each (Auth → Providers → Email).
- Put each project's URL + anon key into `app/src/dev/supabase.properties` and
  `app/src/prod/supabase.properties` (templates checked in as `.example`). Until one exists the app
  still builds, but shows its "backend not configured" screen instead of signing anyone in.
- `supabase link` + `supabase db push` (schema, RLS, triggers, cron jobs) and
  `supabase functions deploy` per project.
- Vault secrets `project_url` and `service_role_key` in each project's SQL editor — the cron jobs
  and push triggers read them; without them `day-rollover`/`weekly-recap` never fire and no push
  is sent (writes still succeed).
- A Firebase **service-account JSON** (the Firebase project `belay-883c4` is kept only for FCM)
  stored as the Edge Function secret `FCM_SERVICE_ACCOUNT_JSON`.
- **Sentry** projects (dev, prod) and their DSNs in the same `supabase.properties` files.

**Worth knowing:** the app depends on the functions being deployed for things a user would notice —
push notifications, the nightly streak/grace rollover, the weekly recap, and account deletion
(PRD §6.3, a Play policy requirement). Deploy before you submit, not after.

**Free-tier reality:** a project that exceeds its quota answers HTTP 402, and one idle for 7 days is
paused and answers HTTP 540. The app detects both and shows a full-screen "Belay is temporarily
unavailable" notice with Retry (TECH_STACK.md §3a); getting it back is a dashboard action
(restore / wait for the monthly reset / upgrade), not an app fix.

## 5. Play Console entry, listing, and legal review — **BLOCKS RELEASE**

Not startable from here:

- Play Console app entry doesn't exist yet (package `com.codigitech.belay` is confirmed).
- [PRIVACY_POLICY.md](PRIVACY_POLICY.md) needs a **legal review** and a public URL before
  submission; the Data Safety form must be answered to match
  [PLAY_DATA_SAFETY.md](PLAY_DATA_SAFETY.md) exactly.
- Confirm the Play Console developer account name.
- Real logo/icon assets — a text-monogram placeholder is in place and is not a blocker, but it is
  what users would see today.

## 6. Room migrations before the first release — **BLOCKS RELEASE**

`DatabaseModule.kt` still uses `fallbackToDestructiveMigration`, which wipes local data on any
schema change. That's correct now (no shipped users) and I kept it while changing the schema this
round — `users.last_seen_at` and a nullable `challenges.witness_user_id` took the database to
version 4.

Once anything is in users' hands, this has to become real `Migration` objects, or an app update
silently deletes people's local check-in queue.

## 7. Things I decided on my own

Flagging these because they're judgment calls, not spec:

- **Witness inactivity threshold: 3 days.** `WITNESS_AWAY_THRESHOLD_DAYS` in
  `domain/challenge/ChallengeEdgeStates.kt`. Long enough not to nag over one quiet evening, short
  enough to matter on a 7-day challenge. One-line change.
- **A challenge that loses its witness adopts the challenger's next paired contact automatically**,
  rather than asking. With one witness per challenge there's nothing to choose between, and the
  alternative was a dead end (see PRD §6.7 work).
- **Check-in sync failures are not sent to Sentry**, unlike other swallowed remote failures —
  they queue in WorkManager and retry, so reporting them would mean a report every time someone
  checks a habit off on the train.
- **Push notification copy** ("Arun finished the day", "Meera cheered you on") is mine —
  `supabase/functions/_shared/buildPushMessage.ts` and `data/notification/PushChannels.kt`. Worth a read
  since it's the app's voice in someone's notification tray.
