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

The `api` function's `user.get` op lets any signed-in user read any `users` row
(`catalyst/functions/api/index.js`; on Supabase this was the RLS policy `users_select`,
`using (true)` — the behaviour was carried over unchanged on 2026-11-27). That's there so a
witness can resolve a challenger's display name (and vice versa) without extra plumbing.

**What it means in practice:** a signed-in user who already knows another account's Belay user
UUID could read that profile's `display_name`, `pair_code` and `last_seen_at`. UIDs aren't discoverable
in the app — you get one by pairing — so the practical exposure is the people you've paired with.
The privacy policy is worded to match this rather than overclaiming.

Habit data, check-ins, misses and cheer/nudge messages are *not* affected: those are already scoped
to challenge membership, and device push tokens live in the owner-only `push_tokens` table.

**Decided (2026-09-05):** leave as-is for v1, revisit before public launch rather than doing it now.
If it's picked back up, the fix is cheap: `user.get` becomes "self, or a user you share a
challenge or a paired pairing with" — two lookups and a check in `shared/apiRules.js` (with a
test), no denormalisation needed.

## 3. Cheer/nudge quick-pick shortcuts, or free text only? — **decided: free text only**

TECH_STACK.md §12 left this open: a witness types their own short message (≤140 chars). The
question was whether to also offer a couple of one-tap defaults ("Nice!", "Don't forget!").

**Decided (2026-09-05): free text only**, as originally implemented. No code change needed —
the tone-preset system the PRD explicitly dropped (§6.10) stays dropped.

## 4. Catalyst backend setup — **dev done; Production and a few secrets still open — BLOCKS RELEASE**

**Moved from Supabase to Zoho Catalyst on 2026-11-27**; the `supabase/` folder (migrations, Edge
Functions, Deno tests) is gone. The full checklist is [docs/CATALYST_SETUP.md](CATALYST_SETUP.md).

**Done (Development environment, verified live 2026-11-27):** Catalyst project `Belay` in the
India data centre, time zone Asia/Kolkata — the nine Data Store tables, App User permissions
removed on every table, Public Signup + third-party authentication, the Android mobile package,
the four functions (`auth`, `api`, `day_rollover`, `weekly_recap`) deployed, and the two Job
Scheduling crons (`dayrollover`, `weeklyrecap`) set up and run once each with "Submit Job".
`app/src/dev/catalyst.properties` and the dev `app_configuration_development.properties` exist,
so a dev build signs in against it.

**Still needed from you:**
- A Firebase **service-account JSON** (the Firebase project `belay-883c4` is kept only for FCM)
  saved as `catalyst/secrets/fcm-service-account.json`, then `cd catalyst && npm run deploy`.
  Until then **every push is skipped** — tray notifications *and* the data-only `sync` pushes that
  make a witness's screen update promptly. Writes still succeed, and the app's 60-second fallback
  refresh still syncs, so it works, just slower.
- **Sentry** projects (dev, prod) and their DSNs in `app/src/<flavor>/catalyst.properties`.
- The **Production environment**: console → "Deploy to Production", then add the mobile package
  there, download `app_configuration_production.properties` into `app/src/prod/assets/`, and
  create `app/src/prod/catalyst.properties` with the production app domain.
- **Verify Catalyst's quota/suspension behaviour.** The blocking "Belay is temporarily
  unavailable" screen (TECH_STACK.md §3a) still recognises Supabase's HTTP 402/540. What Catalyst
  answers when free credits run out or a project is suspended hasn't been observed; once it has,
  `core/backend/` needs to classify it (with a test).
- **Choose a Catalyst plan** if the free credits run out.

**Worth knowing:** the app depends on the functions for everything a user would notice — sign-in,
all data, the nightly streak/grace rollover, the weekly recap, and account deletion (PRD §6.3, a
Play policy requirement). Production must be deployed before you submit, not after.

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
  `catalyst/shared/buildPushMessage.js` and `data/notification/PushChannels.kt`. Worth a read
  since it's the app's voice in someone's notification tray.

Judgement calls from the Catalyst migration (2026-11-27):

- **Own OAuth exchange instead of the Catalyst Android SDK.** The SDK (3.0.4) crashed on a
  device's first custom login and its token exchange failed where the same request from curl
  worked, so `data/remote/CatalystSession.kt` does the JWT → access/refresh token exchange, refresh
  and revoke itself (TECH_STACK.md §10). Fewer dependencies, and login traffic goes through the
  BackendHealth interceptor.
- **Sync = FCM data push + app foreground + a 60-second tick**, replacing Supabase Realtime
  (Catalyst has nothing a phone can subscribe to). The `api` function pushes a `sync` signal to
  the other member of a challenge after each write. 60 s is the worst case when push is down; a
  shorter tick costs function invocations on every open device.
- **The rollover day is computed in Asia/Kolkata**, the project's time zone, where the crons fire
  (it was UTC on Supabase). A user far from India still has their "day" end at Indian midnight —
  same class of limitation as before, just a different zone.
- **Login lockout: 5 wrong passwords → 15 minutes** (`shared/credentials.js`). Belay now owns
  password checking, so it has to own brute-force protection too.
- **`android:allowBackup="false"`** — the refresh token must not leave the device in a backup,
  and Room is only a cache.
- **Belay owns the `credentials` table** (scrypt hashes) rather than Catalyst holding passwords;
  that's what keeps the custom email + password form. Each account is still registered as a
  Catalyst end user, because the session needs one.
