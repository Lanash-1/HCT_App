# Belay — Data Model (Catalyst Data Store)

**Status:** Implemented. The tables themselves live in the Catalyst console (Data Store has no migration files); the code that defines what a client may write and what it reads back is [`catalyst/shared/apiRules.js`](../catalyst/shared/apiRules.js) (validation and access rules) and [`catalyst/shared/rows.js`](../catalyst/shared/rows.js) (row → wire JSON). This document explains both. If the console, the code and this file disagree, the code wins and the other two need fixing.

Nine tables in the Development environment of the Catalyst project `Belay` (India data centre). The Data Store is relational but deliberately thin: **single-column unique constraints only, no foreign keys or cascades, no row-level security, no `CHECK` constraints**. Every rule the Postgres schema used to enforce is now enforced by the `api` function ([TECH_STACK.md §3](TECH_STACK.md#what-the-api-function-enforces)). Because the app was still unpublished when the backend moved from Supabase (2026-11-27), there was nothing to migrate.

(Originally written against Zoho Catalyst Data Store, then re-labelled for Firestore, then Postgres on Supabase, and now Catalyst again — hence the always-relational shape. See [TECH_STACK.md §3](TECH_STACK.md#3-backend-zoho-catalyst) for the history.)

## Conventions the client depends on

- **Column names are snake_case** and are exactly the JSON keys the Android client serialises (`app/.../data/remote/*RemoteDataSource.kt`). Two exceptions inside the store: `date` and `type` are **reserved column names** in Catalyst, so the columns are `check_ins.day`, `interactions.day` and `interactions.interaction_type` — `rows.js` renames them back, so the **wire format still says `date` and `type`**, unchanged from Supabase.
- **Ids are UUIDs minted on the device** (`core/IdGenerator.kt`), never generated server-side — so an offline write and its later retry are the same row. Exceptions: `recaps.recap_id` (minted by `weekly_recap`, the only writer) and `users.user_id`/`credentials.user_id` (minted by the `auth` function at sign-up). User ids are **Belay's own UUIDs**, not Catalyst user ids.
- **Timestamps and epoch days are numbers**, held exactly as the Room entities hold them: `*_at` columns are millisecond epochs, `challenges.start_date` and `users.last_seen_at` are epoch *days*. **Calendar dates are varchar `yyyy-MM-dd`** (`check_ins.day`, `interactions.day`, `habits.streak_broken_at`, `recaps.week_start`/`week_end`); ISO strings sort and compare correctly, which is all ZCQL needs.
- **ZCQL returns numbers and booleans as strings**; `rows.js` converts them back (and applies `0` defaults for counters) before anything reaches the client.
- **Composite uniqueness uses a synthetic unique column**, because the Data Store only has single-column unique: `check_ins.habit_day` (`"<habit_id>|<day>"`) and `recaps.challenge_week` (`"<challenge_id>|<week_start>"`). Both are set server-side and hidden from the wire.
- **Every row also has Catalyst's system columns** `ROWID`, `CREATORID`, `CREATEDTIME`, `MODIFIEDTIME`. The backend uses `ROWID` to update/delete; `rows.js` strips all four from responses.
- **The App User role has no permission on any table** — no select, insert, update or delete. Clients never touch the Data Store; every read and write is an `api` op run with admin scope after `apiRules.js` has checked it.
- **Clients never delete rows directly.** The only client-triggered deletes are `pushToken.remove` (own tokens) and `account.delete` (§[Account deletion](#account-deletion)).

## Tables

### `users`
The signed-in user's profile. One row per account; `user_id` is Belay's UUID.

| Column | Type | Notes |
|---|---|---|
| `user_id` | varchar, unique | Belay's UUID, minted by `auth` — see [TECH_STACK.md §10](TECH_STACK.md#10-auth) |
| `display_name` | varchar, required | |
| `pair_code` | varchar, required | a stable personal code generated at profile creation (shown on Profile); not the code actually exchanged for a specific pairing — see `pairings.pair_code` |
| `default_mode` | varchar, one of `challenger`,`witness` | last-used mode, restored on app open |
| `theme_pref` | varchar, one of `light`,`dark`,`system` | |
| `notif_daily_reminder_time` | varchar (HH:mm), nullable | |
| `notif_allow_nudge` | boolean, default true | "let X nudge me" toggle — enforced server-side when a nudge push is routed (`shared/pushRouting.js`) |
| `created_at` | number (epoch ms) | |
| `last_seen_at` | number (epoch day), nullable | last app open — what a challenger's "your witness hasn't looked in for N days" state is measured from (PRD §6.7); null until their first open |

### `credentials`
Belay's own password store — new with Catalyst, because Belay (not the platform) owns email + password. **Never returned by any op**, and like every table, unreadable by the App User role.

| Column | Type | Notes |
|---|---|---|
| `email` | varchar, unique | lower-cased login identifier |
| `user_id` | varchar, unique | Belay's UUID; the `api` function maps the session's `email_id` to this |
| `password_hash` | varchar | `scrypt$N$r$p$<hex>` (Node `crypto.scrypt`, N = 16384) |
| `salt` | varchar | per-account random salt |
| `failed_attempts` | number | consecutive wrong passwords |
| `locked_until` | number (epoch ms), nullable | set after **5** wrong passwords, for **15 minutes**; login answers 429 `LOCKED` until then |

### `push_tokens`
FCM device registration tokens. A separate table rather than a column on `users` because the profile is readable by every signed-in user (a witness resolves a challenger's display name from it), so tokens live where no op ever returns them. Written by the client on sign-in (`pushToken.add`), pruned by `shared/push.js` when FCM reports a token as unregistered.

| Column | Type | Notes |
|---|---|---|
| `user_id` | varchar | owner |
| `token` | varchar, unique | a token that moves to a new account on the same device is re-pointed rather than duplicated — one row per device |

### `challenges`
| Column | Type | Notes |
|---|---|---|
| `challenge_id` | varchar, unique | |
| `challenger_user_id` | varchar | deleting the challenger's account deletes the challenge and everything under it |
| `witness_user_id` | varchar, nullable | null before anyone accepts, and set back to null if the witness deletes their account (PRD §6.7) — the challenge keeps running |
| `title` | varchar | e.g. "Morning reset" |
| `duration_days` | number, one of 7, 21, 30, 66 | |
| `grace_days_total` | number, 0–3 | set at creation |
| `grace_days_used` | number, default 0 | **server-only** — written by `day_rollover` |
| `perfect_days` | number, default 0 | **server-only** — running total for the whole challenge (PRD §4.3 "perfect days belong to the challenge"), incremented by `day_rollover` |
| `start_date` | number (epoch day) | |
| `status` | varchar, one of `active`,`completed`,`abandoned` | |

Queried by `challenger_user_id` and by `witness_user_id` (with `status = 'active'`) — the two queries `RemoteMirror` runs on sign-in.

### `habits`
| Column | Type | Notes |
|---|---|---|
| `habit_id` | varchar, unique | |
| `challenge_id` | varchar | |
| `name` | varchar | e.g. "Run 3 km" |
| `detail` | varchar, nullable | e.g. "before 8 am" |
| `icon` | varchar, nullable | short glyph/initial per design |
| `reminder_time` | varchar (HH:mm), nullable | per-habit reminder — PRD §6.1; scheduled locally, never server-pushed |
| `sort_order` | number, default 0 | max 5 habits per challenge, enforced by `ChallengeRepository` and again by `habits.upsertAll` |
| `current_streak` | number, default 0 | **server-only** — recalculated nightly by `day_rollover` |
| `streak_broken_at` | varchar `yyyy-MM-dd`, nullable | **server-only** — set by `day_rollover` only on the day this habit's streak was reset by grace exhaustion (PRD §6.2); cleared on every later rollover that doesn't re-break it |

### `check_ins`
One row per habit per day.

| Column | Type | Notes |
|---|---|---|
| `check_in_id` | varchar, unique | |
| `habit_id` | varchar | |
| `challenge_id` | varchar | denormalized for query-by-day |
| `day` | varchar `yyyy-MM-dd` | `date` on the wire |
| `done` | boolean, default false | |
| `checked_at` | number (epoch ms), nullable | timestamp of the toggle-to-done event |
| `client_idempotency_key` | varchar | dedupes retried offline-queue writes (see [TECH_STACK.md §5](TECH_STACK.md#5-offline-handling)) |
| `habit_day` | varchar, unique | `"<habit_id>|<day>"` — the stand-in for unique (`habit_id`, `date`); matches Room's unique index, so an offline retry upserts onto the same row. Hidden from the wire |

`checkIn.upsert` is keyed on habit + day. On the not-done → done transition that completes the whole day it sends the `day_complete` push to the witness (`shared/shouldAnnounceDayComplete.js`), and it always sends a `sync` signal to the other member.

### `pairings`
| Column | Type | Notes |
|---|---|---|
| `pairing_id` | varchar, unique | |
| `pair_code` | varchar | a fresh one-time invite code generated by `PairingRepository.createPendingPairing` for this specific pairing attempt — distinct from the initiator's permanent `users.pair_code`, which is informational (Profile display) only |
| `from_user_id` | varchar | who initiated |
| `to_user_id` | varchar, nullable | filled once paired; either side deleting their account removes the pairing |
| `status` | varchar, one of `pending`,`paired`,`expired` | |
| `created_at` | number (epoch ms) | |

Any signed-in user can look up a *pending* pairing by code (`pairing.findPendingByCode`) — that's how a code is resolved. Only `pairing.markPaired` completes one: the row must be `pending` (409 otherwise) and the caller must be the `to_user_id` being set.

### `interactions`
Cheer/nudge events.

| Column | Type | Notes |
|---|---|---|
| `interaction_id` | varchar, unique | |
| `challenge_id` | varchar | |
| `from_user_id` | varchar | witness (cheer/nudge) or challenger (implicit, via check-in); always the caller |
| `interaction_type` | varchar, one of `cheer`,`nudge`,`checkin_summary` | `type` on the wire. `checkin_summary` is reserved but unused — nothing writes it yet (see note below) |
| `day` | varchar `yyyy-MM-dd` | `date` on the wire |
| `message` | text, non-blank, ≤ 140 characters | witness-typed free text, not preset/tone-resolved copy — see [TECH_STACK.md §12](TECH_STACK.md#12-cheer--nudge-messages). `apiRules.js` holds the server-authoritative copy of `InteractionRepository.MAX_MESSAGE_LENGTH` |
| `created_at` | number (epoch ms) | |

**Nudge is rate-limited to 1/day per challenge by the `api` function**: `interaction.upsert` counts that challenge's nudges for the day and answers HTTP 409 `NUDGE_LIMIT` for a second one, whatever client sent it; the app's own pre-check in `InteractionRepository` is only for immediate UX feedback. Interactions are immutable — the same `interaction_id` again is treated as the client's own retry and ignored. A new cheer/nudge triggers the matching push to the challenger.

The witness-detail "Log" (PRD §5.7) turned out **not** to need this table: it's built client-side by grouping the challenge's raw `check_ins` by date (a per-day done/total tally + a "perfect/partial/nothing" label), which isn't a scored/derived field in the sense §Notes-for-implementation means — no streak, grace, or perfect-day math, just a group-by over already-synced rows. `checkin_summary` was speculative scope from the original draft; leave it reserved rather than building anything for it unless a real need shows up.

### `recaps`
Generated weekly by the `weekly_recap` job (Job Scheduling cron `weeklyrecap`, Sunday 00:00 Asia/Kolkata), matching the shareable recap screen. Read-only for clients; mirrored into Room by `RemoteMirror` like everything else.

| Column | Type | Notes |
|---|---|---|
| `recap_id` | varchar, unique | minted by `weekly_recap` |
| `challenge_id` | varchar | |
| `week_start` | varchar `yyyy-MM-dd` | |
| `week_end` | varchar `yyyy-MM-dd` | |
| `check_ins_total` | number | |
| `check_ins_possible` | number | `habits.count * 7` |
| `perfect_days` | number | |
| `per_habit_summary` | text (JSON) | `[{habit_id, name, score, daily_cells}]` — mirrors the design's 7-cell grid; the client stores it as a raw JSON string |
| `generated_at` | number (epoch ms) | |
| `challenge_week` | varchar, unique | `"<challenge_id>|<week_start>"` — the stand-in for unique (`challenge_id`, `week_start`): a re-run of the job for the same week replaces rather than duplicates. Hidden from the wire |

The "Your weekly recap is ready" push goes out only when the job creates a *new* recap, not when a re-run replaces one.

## Relationships at a glance

There are no foreign keys; these are the relationships the `api` function maintains, and what `account.delete` does to each.

```
users      1──1 credentials                    deleted with the account
users      1──* push_tokens                    deleted with the account
users      1──* challenges (as challenger)     deleted with the account (and their children)
users      1──* challenges (as witness)        witness_user_id set to null
challenges 1──* habits (max 5)                 deleted with the challenge
habits     1──* check_ins (1 per day)          deleted with the challenge
challenges 1──* interactions (cheer/nudge log) deleted with the challenge; ones the user sent elsewhere also deleted
challenges 1──* recaps (weekly)                deleted with the challenge
users      1──* pairings (either side)         deleted with the account
```

## Access rules

No table is readable or writable by the App User role. The `api` function resolves the caller from the Catalyst session (`getCurrentUser().email_id` → `credentials.user_id`) and applies `shared/apiRules.js`:

| Table | read | write |
|---|---|---|
| `users` | any signed-in user (`user.get` — display names) | own row (`user.upsert`) |
| `credentials` | never | only the `auth` function |
| `push_tokens` | never | own tokens (`pushToken.add` / `pushToken.remove`) |
| `challenges` | challenger or witness | challenger only; derived columns dropped from the payload |
| `habits` | challenge member | challenger of the challenge (≤ 5 per call); derived columns dropped |
| `check_ins` | challenge member | challenger of the challenge |
| `pairings` | a pending pairing by code (any signed-in user); own paired contacts | create as `from_user_id`; complete a `pending` one as its `to_user_id` |
| `interactions` | challenge member | challenge member, as themselves; 1 nudge/day; ≤ 140 chars |
| `recaps` | challenge member | — (`weekly_recap` only) |

"Challenge member" scoping on habits/check-ins/interactions/recaps is what enforces the product rule that **a miss or incomplete day is only ever visible to the challenger and their one witness** (CLAUDE.md, PRD §4) — and because the `sync` push carries only a challenge id and every re-fetch goes through the same ops, it holds on the wire too. The `users` read-by-anyone rule is a known, accepted v1 trade-off carried over from Supabase: [OPEN_DECISIONS.md §2](OPEN_DECISIONS.md#2-profile-rows-are-readable-by-any-signed-in-user--decided-leave-as-is-for-v1).

ZCQL has no bound parameters, so every value interpolated into a query goes through `shared/zcql.js`, which refuses (never escapes) anything outside a narrow pattern.

### Account deletion

`account.delete` (PRD §6.3, a Play policy requirement) does explicitly what the Postgres foreign keys used to: deletes the user's own challenges with their habits, check-ins, interactions and recaps; sets `witness_user_id` to null on challenges they witnessed (which keep running); deletes their pairings (either side), the interactions they sent, their push tokens, profile and credentials; and finally deletes the Catalyst end user. Affected challenge members get a `sync` signal.

## Notes for implementation

- `habits.current_streak`, `habits.streak_broken_at`, `challenges.grace_days_used` and `challenges.perfect_days` are **written only by the `day_rollover` job**, never computed client-side and pushed up — this keeps the scoring logic single-sourced, per [TECH_STACK.md §3](TECH_STACK.md#3-backend-zoho-catalyst). This is enforced by the `api` function, not convention: `apiRules.js`'s `challengeWrite`/`habitWrite` return only the client-settable columns, so derived values in a payload are dropped. The client's write DTOs omit them anyway.
- `day_rollover` evaluates **yesterday in Asia/Kolkata** (the project's time zone, `shared/dates.js`) — it used to be UTC on Supabase.
- The rule set behind `day_rollover` exists twice on purpose — `catalyst/shared/evaluateDayRollover.js` (runs) and `app/.../domain/streak/StreakEngine.kt` (tested Kotlin reference) — and both test tables change together.
- Local Room schema mirrors this shape for the subset relevant to the signed-in user (their own challenge's habits/check-ins/interactions/recaps, plus each witnessed challenge's read-only view). Room is a cache — the Data Store is the source of truth — so it uses destructive migration.
- Nothing is streamed: every table is fetched by an `api` op, re-fetched on a `sync` push, an app foreground or a 60 s tick ([TECH_STACK.md §4](TECH_STACK.md#4-sync-model-challenger--witness-live-state)).
- Adding a column means: add it in the console (both environments), in `apiRules.js` if clients may write it, in `rows.js` if it needs type conversion, and in the client's row DTO.
