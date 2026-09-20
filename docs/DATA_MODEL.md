# Belay — Data Model (Postgres on Supabase)

**Status:** Implemented — the source of truth is [`supabase/migrations/20260920000000_init.sql`](../supabase/migrations/20260920000000_init.sql); this document explains it. If the two disagree, the migration wins and this file needs fixing.

This is a plain relational schema in the `public` schema of a Supabase Postgres database: eight tables, real foreign keys, and **row-level security (RLS)** policies doing what `firestore.rules` used to do. Because the app was still unpublished when the backend moved from Firestore (2026-09-20), there was nothing to migrate — one migration file *is* the data model.

(Originally written against Zoho Catalyst Data Store, then re-labelled for Firestore, hence the always-relational shape — which is now simply what it is. See [TECH_STACK.md §3](TECH_STACK.md#3-backend-supabase) for the history.)

## Conventions the client depends on

- **Column names are snake_case** and are exactly the JSON keys the Android client serialises (`app/.../data/remote/Supabase*RemoteDataSource.kt`).
- **Ids are UUIDs minted on the device** (`core/IdGenerator.kt`), never generated server-side — so an offline write and its later retry are the same row. The only exception is `recaps.recap_id`, which the server generates because only the server writes recaps. User ids are the Supabase Auth UUIDs.
- **Timestamps and epoch days are `bigint`**, held exactly as the Room entities hold them: `*_at` columns are millisecond epochs, `challenges.start_date` and `users.last_seen_at` are epoch *days*. Calendar dates the backend has to query by (`check_ins.date`, `interactions.date`, `habits.streak_broken_at`, `recaps.week_start`/`week_end`) are real `date` columns; the client sends and receives them as ISO `yyyy-MM-dd`.
- **Anonymous callers have no access at all** — every grant is to the `authenticated` role; the service role (used only by Edge Functions) bypasses RLS.
- **Clients never delete rows** (no `DELETE` grant, except on their own `push_tokens`). Account deletion is the `delete-account` Edge Function calling `auth.admin.deleteUser`, and the foreign keys' `on delete` behaviour does the rest.

## Tables

### `users`
The signed-in user's profile. One row per auth user; `user_id` is the Supabase Auth UUID.

| Column | Type | Notes |
|---|---|---|
| `user_id` | `uuid` PK, FK → `auth.users(id)` **on delete cascade** | see [TECH_STACK.md §10](TECH_STACK.md#10-auth) |
| `display_name` | `text` not null | |
| `pair_code` | `text` not null | a stable personal code generated at profile creation (shown on Profile); not the code actually exchanged for a specific pairing — see `pairings.pair_code` |
| `default_mode` | `text` not null, check in (`challenger`,`witness`) | last-used mode, restored on app open |
| `theme_pref` | `text` not null, check in (`light`,`dark`,`system`) | |
| `notif_daily_reminder_time` | `text` (HH:mm), nullable | |
| `notif_allow_nudge` | `boolean` not null default true | "let X nudge me" toggle — enforced server-side in the `notify` Edge Function |
| `created_at` | `bigint` (epoch ms) not null | |
| `last_seen_at` | `bigint` (epoch day), nullable | last app open — what a challenger's "your witness hasn't looked in for N days" state is measured from (PRD §6.7); null until their first open |

### `push_tokens`
FCM device registration tokens. A separate table rather than a column on `users` because the profile row is readable by every signed-in user (a witness resolves a challenger's display name from it) and RLS cannot hide a single column — so tokens live where only their owner (and the service role) can read them. Written by the client on sign-in, pruned by the `notify` Edge Function when FCM reports a token as unregistered.

| Column | Type | Notes |
|---|---|---|
| `user_id` | `uuid` not null, FK → `auth.users(id)` **on delete cascade** | |
| `token` | `text` not null | |
| `created_at` | `timestamptz` not null default now() | |
| | PK (`user_id`, `token`) | one row per signed-in device |

### `challenges`
| Column | Type | Notes |
|---|---|---|
| `challenge_id` | `uuid` PK | |
| `challenger_user_id` | `uuid` not null, FK → `auth.users(id)` **on delete cascade** | deleting the challenger deletes the challenge and everything under it |
| `witness_user_id` | `uuid` nullable, FK → `auth.users(id)` **on delete set null** | null before anyone accepts, and set back to null if the witness deletes their account (PRD §6.7) — the challenge keeps running |
| `title` | `text` not null | e.g. "Morning reset" |
| `duration_days` | `integer` not null, check in (7, 21, 30, 66) | |
| `grace_days_total` | `integer` not null, check 0–3 | set at creation |
| `grace_days_used` | `integer` not null default 0 | **service-role-only** — written by `day-rollover` |
| `perfect_days` | `integer` not null default 0 | **service-role-only** — running total for the whole challenge (PRD §4.3 "perfect days belong to the challenge"), incremented by `day-rollover` |
| `start_date` | `bigint` (epoch day) not null | |
| `status` | `text` not null, check in (`active`,`completed`,`abandoned`) | |

Indexes: `(challenger_user_id, status)`, `(witness_user_id, status)` — the two queries `RemoteMirror` runs on sign-in.

### `habits`
| Column | Type | Notes |
|---|---|---|
| `habit_id` | `uuid` PK | |
| `challenge_id` | `uuid` not null, FK → `challenges` **on delete cascade** | |
| `name` | `text` not null | e.g. "Run 3 km" |
| `detail` | `text`, nullable | e.g. "before 8 am" |
| `icon` | `text`, nullable | short glyph/initial per design |
| `reminder_time` | `text` (HH:mm), nullable | per-habit reminder — PRD §6.1; scheduled locally, never server-pushed |
| `sort_order` | `integer` not null default 0 | max 5 habits per challenge, enforced by `ChallengeRepository` at write time |
| `current_streak` | `integer` not null default 0 | **service-role-only** — recalculated nightly by `day-rollover` |
| `streak_broken_at` | `date`, nullable | **service-role-only** — set by `day-rollover` only on the day this habit's streak was reset by grace exhaustion (PRD §6.2); cleared on every later rollover that doesn't re-break it |

Index: `(challenge_id)`.

### `check_ins`
One row per habit per day.

| Column | Type | Notes |
|---|---|---|
| `check_in_id` | `uuid` PK | |
| `habit_id` | `uuid` not null, FK → `habits` **on delete cascade** | |
| `challenge_id` | `uuid` not null, FK → `challenges` **on delete cascade** | denormalized for query-by-day |
| `date` | `date` not null | |
| `done` | `boolean` not null default false | |
| `checked_at` | `bigint` (epoch ms), nullable | timestamp of the toggle-to-done event |
| `client_idempotency_key` | `text` not null | dedupes retried offline-queue writes (see [TECH_STACK.md §5](TECH_STACK.md#5-offline-handling)) |
| | unique (`habit_id`, `date`) | matches Room's unique index; an offline retry upserts onto the same row |

Index: `(challenge_id, date)` — the `day-rollover`/`weekly-recap` query. An `after insert or update` trigger POSTs each write to the `notify` Edge Function, which decides whether it completed the day (→ push to the witness).

### `pairings`
| Column | Type | Notes |
|---|---|---|
| `pairing_id` | `uuid` PK | |
| `pair_code` | `text` not null | a fresh one-time invite code generated by `PairingRepository.createPendingPairing` for this specific pairing attempt — distinct from the initiator's permanent `users.pair_code`, which is informational (Profile display) only |
| `from_user_id` | `uuid` not null, FK → `auth.users(id)` **on delete cascade** | who initiated |
| `to_user_id` | `uuid` nullable, FK → `auth.users(id)` **on delete cascade** | filled once paired; either side deleting their account removes the pairing |
| `status` | `text` not null, check in (`pending`,`paired`,`expired`) | |
| `created_at` | `bigint` (epoch ms) not null | |

Indexes: `(pair_code, status)`, `(from_user_id, status)`, `(to_user_id, status)`.

### `interactions`
Cheer/nudge events.

| Column | Type | Notes |
|---|---|---|
| `interaction_id` | `uuid` PK | |
| `challenge_id` | `uuid` not null, FK → `challenges` **on delete cascade** | |
| `from_user_id` | `uuid` not null, FK → `auth.users(id)` **on delete cascade** | witness (cheer/nudge) or challenger (implicit, via check-in) |
| `type` | `text` not null, check in (`cheer`,`nudge`,`checkin_summary`) | `checkin_summary` is reserved but unused — nothing writes it yet (see note below) |
| `date` | `date` not null | |
| `message` | `text` not null, check non-blank and `length ≤ 140` | witness-typed free text, not preset/tone-resolved copy — see [TECH_STACK.md §12](TECH_STACK.md#12-cheer--nudge-messages). The `CHECK` is the server-authoritative copy of `InteractionRepository.MAX_MESSAGE_LENGTH` |
| `created_at` | `bigint` (epoch ms) not null | |

Index: `(challenge_id, date)`. **Nudge is rate-limited to 1/day per challenge by a partial unique index** `(challenge_id, date) where type = 'nudge'` — a second nudge that day is a unique-constraint violation whatever client sent it; the app's own pre-check in `InteractionRepository` is only for immediate UX feedback. There is no longer a `cheerNudge` function: the witness's device inserts the row directly under RLS, and an `after insert` trigger hands it to the `notify` Edge Function for the push.

The witness-detail "Log" (PRD §5.7) turned out **not** to need this table: it's built client-side by grouping the challenge's raw `check_ins` by date (a per-day done/total tally + a "perfect/partial/nothing" label), which isn't a scored/derived field in the sense §Notes-for-implementation means — no streak, grace, or perfect-day math, just a group-by over already-synced rows. `checkin_summary` was speculative scope from the original draft; leave it reserved rather than building anything for it unless a real need shows up.

### `recaps`
Generated weekly by the `weekly-recap` Edge Function (pg_cron, Sunday 00:00 UTC), matching the shareable recap screen. Read-only for clients; mirrored into Room by `RemoteMirror` like everything else.

| Column | Type | Notes |
|---|---|---|
| `recap_id` | `uuid` PK default `gen_random_uuid()` | the one server-generated id |
| `challenge_id` | `uuid` not null, FK → `challenges` **on delete cascade** | |
| `week_start` | `date` not null | |
| `week_end` | `date` not null | |
| `check_ins_total` | `integer` not null | |
| `check_ins_possible` | `integer` not null | `habits.count * 7` |
| `perfect_days` | `integer` not null | |
| `per_habit_summary` | `jsonb` not null | `[{habit_id, name, score, daily_cells}]` — mirrors the design's 7-cell grid; the client stores it as a raw JSON string |
| `generated_at` | `bigint` (epoch ms) not null | |
| | unique (`challenge_id`, `week_start`) | a re-run of the job for the same week replaces rather than duplicates |

An `after insert` trigger POSTs each new recap to `notify` (→ "Your weekly recap is ready").

## Relationships at a glance

```
auth.users 1──1 users (profile)               on delete cascade
auth.users 1──* push_tokens                    on delete cascade
auth.users 1──* challenges (as challenger)     on delete cascade
auth.users 1──* challenges (as witness)        on delete set null
challenges 1──* habits (max 5)                 on delete cascade
habits     1──* check_ins (1 per day)          on delete cascade
challenges 1──* interactions (cheer/nudge log) on delete cascade
challenges 1──* recaps (weekly)                on delete cascade
auth.users 1──* pairings (either side)         on delete cascade
```

## Row-level security

All eight tables have RLS enabled. `is_challenge_member(challenge_id)` and `is_challenger(challenge_id)` are `security definer` helpers so the habit/check-in/interaction policies can consult `challenges` without recursing into its own policy. `auth.uid()` is the caller.

| Table | select | insert | update | delete |
|---|---|---|---|---|
| `users` | any signed-in user (display names) | own row | own row | — |
| `push_tokens` | own rows | own rows | own rows | own rows |
| `challenges` | challenger or witness | as challenger | challenger only; derived columns not grantable | — |
| `habits` | challenge member | challenger of the challenge | challenger; derived columns not grantable | — |
| `check_ins` | challenge member | challenger of the challenge | challenger of the challenge | — |
| `pairings` | any signed-in user (needed to resolve a code) | as `from_user_id` | a `pending` row only, and only into `paired` with `to_user_id = auth.uid()` (`to_user_id`, `status` are the only updatable columns) — the client does this with a plain UPDATE, never an upsert, because an upsert is still checked against the insert policy | — |
| `interactions` | challenge member | challenge member, as themselves | — | — |
| `recaps` | challenge member | — (service role) | — | — |

"Challenge member" scoping on habits/check-ins/interactions/recaps is what enforces the product rule that **a miss or incomplete day is only ever visible to the challenger and their one witness** (CLAUDE.md, PRD §4) — and because Supabase Realtime applies the same policies, it holds on the live change stream too. The `users` read-by-anyone policy is a known, accepted v1 trade-off: [OPEN_DECISIONS.md §2](OPEN_DECISIONS.md#2-profile-rows-are-readable-by-any-signed-in-user--decided-leave-as-is-for-v1).

## Notes for implementation

- `habits.current_streak`, `habits.streak_broken_at`, `challenges.grace_days_used` and `challenges.perfect_days` are **written only by the `day-rollover` Edge Function** (service role), never computed client-side and pushed up — this keeps the scoring logic single-sourced, per [TECH_STACK.md §3](TECH_STACK.md#3-backend-supabase). This is enforced by the database, not convention: the `authenticated` role's `INSERT`/`UPDATE` grants on `challenges` and `habits` are column lists that leave those four columns out, so a client payload that includes them is rejected outright. (A column-level `REVOKE` does nothing while a table-level `GRANT` stands, which is why the migration revokes everything and then grants column lists.)
- Because the client writes with an upsert (`INSERT … ON CONFLICT DO UPDATE SET <every payload column>`), the update grant on those two tables lists the same non-derived columns as the insert grant, and the client's write DTOs simply omit the derived columns. RLS still pins `challenger_user_id` to `auth.uid()`.
- The rule set behind `day-rollover` exists twice on purpose — `supabase/functions/_shared/evaluateDayRollover.ts` (runs) and `app/.../domain/streak/StreakEngine.kt` (tested Kotlin reference) — and both test tables change together.
- Local Room schema mirrors this shape for the subset relevant to the signed-in user (their own challenge's habits/check-ins/interactions/recaps, plus each witnessed challenge's read-only view). Room is a cache — Postgres is the source of truth — so it uses destructive migration.
- Realtime is enabled (publication `supabase_realtime`) on `challenges`, `habits`, `check_ins`, `interactions` and `recaps`; `users`, `push_tokens` and `pairings` are fetched on demand, not streamed.
