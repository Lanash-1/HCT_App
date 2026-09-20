-- Belay schema (docs/DATA_MODEL.md). One migration for v1: the app is unpublished, so there is
-- no data to carry forward from the Firestore era — this file *is* the data model.
--
-- Conventions the Android client relies on (see app/.../data/remote/Supabase*RemoteDataSource.kt):
--   * snake_case column names == the JSON keys the client serialises.
--   * `*_at` millisecond epochs and `start_date`/`last_seen_at` epoch *days* are plain bigints,
--     exactly as the Room entities hold them. Calendar dates the backend has to query
--     (check_ins.date, interactions.date, recaps.week_*) are real `date` columns; the client
--     sends/receives them as ISO "yyyy-MM-dd".
--   * Ids are UUIDs minted on the device (core/IdGenerator.kt) — never generated here, so an
--     offline write and its later retry are the same row.

create extension if not exists pg_net with schema extensions;
create extension if not exists pg_cron;

-- ---------------------------------------------------------------------------------------------
-- Tables
-- ---------------------------------------------------------------------------------------------

create table public.users (
  user_id uuid primary key references auth.users (id) on delete cascade,
  display_name text not null,
  pair_code text not null,
  default_mode text not null check (default_mode in ('challenger', 'witness')),
  theme_pref text not null check (theme_pref in ('light', 'dark', 'system')),
  notif_daily_reminder_time text,
  notif_allow_nudge boolean not null default true,
  created_at bigint not null,
  last_seen_at bigint
);

-- FCM device tokens. A separate table rather than a column on users: the profile row is readable
-- by every signed-in user (a witness resolves a challenger's display name from it) and RLS can't
-- hide one column, so tokens live where only their owner (and the service role) can read them.
create table public.push_tokens (
  user_id uuid not null references auth.users (id) on delete cascade,
  token text not null,
  created_at timestamptz not null default now(),
  primary key (user_id, token)
);

create table public.challenges (
  challenge_id uuid primary key,
  challenger_user_id uuid not null references auth.users (id) on delete cascade,
  -- Null before anyone accepts, and set back to null if the witness deletes their account
  -- (PRD §6.7). `on delete set null` is what used to be classifyChallengeForDeletion's
  -- 'clear_witness' branch; the cascade above is its 'cascade_delete' branch.
  witness_user_id uuid references auth.users (id) on delete set null,
  title text not null,
  duration_days integer not null check (duration_days in (7, 21, 30, 66)),
  grace_days_total integer not null check (grace_days_total between 0 and 3),
  grace_days_used integer not null default 0,
  perfect_days integer not null default 0,
  start_date bigint not null,
  status text not null check (status in ('active', 'completed', 'abandoned'))
);
create index challenges_challenger_idx on public.challenges (challenger_user_id, status);
create index challenges_witness_idx on public.challenges (witness_user_id, status);

create table public.habits (
  habit_id uuid primary key,
  challenge_id uuid not null references public.challenges (challenge_id) on delete cascade,
  name text not null,
  detail text,
  icon text,
  reminder_time text,
  sort_order integer not null default 0,
  current_streak integer not null default 0,
  streak_broken_at date
);
create index habits_challenge_idx on public.habits (challenge_id);

create table public.check_ins (
  check_in_id uuid primary key,
  habit_id uuid not null references public.habits (habit_id) on delete cascade,
  challenge_id uuid not null references public.challenges (challenge_id) on delete cascade,
  date date not null,
  done boolean not null default false,
  checked_at bigint,
  client_idempotency_key text not null,
  unique (habit_id, date)
);
create index check_ins_challenge_date_idx on public.check_ins (challenge_id, date);

create table public.pairings (
  pairing_id uuid primary key,
  pair_code text not null,
  from_user_id uuid not null references auth.users (id) on delete cascade,
  to_user_id uuid references auth.users (id) on delete cascade,
  status text not null check (status in ('pending', 'paired', 'expired')),
  created_at bigint not null
);
create index pairings_code_idx on public.pairings (pair_code, status);
create index pairings_from_idx on public.pairings (from_user_id, status);
create index pairings_to_idx on public.pairings (to_user_id, status);

create table public.interactions (
  interaction_id uuid primary key,
  challenge_id uuid not null references public.challenges (challenge_id) on delete cascade,
  from_user_id uuid not null references auth.users (id) on delete cascade,
  type text not null check (type in ('cheer', 'nudge', 'checkin_summary')),
  date date not null,
  -- The server-authoritative copy of InteractionRepository.MAX_MESSAGE_LENGTH (140).
  message text not null check (length(btrim(message)) > 0 and length(message) <= 140),
  created_at bigint not null
);
create index interactions_challenge_idx on public.interactions (challenge_id, date);
-- The 1-nudge-per-day rule (PRD §6.10), enforced by the database rather than a function: a
-- second nudge on the same day is a unique violation, whatever client sent it.
create unique index interactions_one_nudge_per_day on public.interactions (challenge_id, date) where type = 'nudge';

-- Written only by the weekly-recap Edge Function (service role).
create table public.recaps (
  recap_id uuid primary key default gen_random_uuid(),
  challenge_id uuid not null references public.challenges (challenge_id) on delete cascade,
  week_start date not null,
  week_end date not null,
  check_ins_total integer not null,
  check_ins_possible integer not null,
  perfect_days integer not null,
  per_habit_summary jsonb not null,
  generated_at bigint not null,
  unique (challenge_id, week_start)
);

-- ---------------------------------------------------------------------------------------------
-- Row-level security (the former backend/firestore.rules)
-- ---------------------------------------------------------------------------------------------

alter table public.users enable row level security;
alter table public.push_tokens enable row level security;
alter table public.challenges enable row level security;
alter table public.habits enable row level security;
alter table public.check_ins enable row level security;
alter table public.pairings enable row level security;
alter table public.interactions enable row level security;
alter table public.recaps enable row level security;

-- security definer so a policy on habits/check_ins can consult challenges without recursing
-- into the challenges policy.
create or replace function public.is_challenge_member(cid uuid) returns boolean
language sql stable security definer set search_path = public as $$
  select exists (
    select 1 from public.challenges c
    where c.challenge_id = cid and (c.challenger_user_id = auth.uid() or c.witness_user_id = auth.uid())
  );
$$;

create or replace function public.is_challenger(cid uuid) returns boolean
language sql stable security definer set search_path = public as $$
  select exists (select 1 from public.challenges c where c.challenge_id = cid and c.challenger_user_id = auth.uid());
$$;

-- Profiles: readable by anyone signed in (display names), writable only by their owner.
create policy users_select on public.users for select to authenticated using (true);
create policy users_insert on public.users for insert to authenticated with check (user_id = auth.uid());
create policy users_update on public.users for update to authenticated using (user_id = auth.uid()) with check (user_id = auth.uid());

create policy push_tokens_all on public.push_tokens for all to authenticated
  using (user_id = auth.uid()) with check (user_id = auth.uid());

create policy challenges_select on public.challenges for select to authenticated
  using (challenger_user_id = auth.uid() or witness_user_id = auth.uid());
create policy challenges_insert on public.challenges for insert to authenticated
  with check (challenger_user_id = auth.uid());
create policy challenges_update on public.challenges for update to authenticated
  using (challenger_user_id = auth.uid()) with check (challenger_user_id = auth.uid());

-- A miss/incomplete day is only ever visible to the challenger and their one witness
-- (CLAUDE.md) — habits/check-ins are scoped to challenge membership, not just "signed in".
create policy habits_select on public.habits for select to authenticated using (public.is_challenge_member(challenge_id));
create policy habits_insert on public.habits for insert to authenticated with check (public.is_challenger(challenge_id));
create policy habits_update on public.habits for update to authenticated
  using (public.is_challenger(challenge_id)) with check (public.is_challenger(challenge_id));

create policy check_ins_select on public.check_ins for select to authenticated using (public.is_challenge_member(challenge_id));
create policy check_ins_insert on public.check_ins for insert to authenticated with check (public.is_challenger(challenge_id));
create policy check_ins_update on public.check_ins for update to authenticated
  using (public.is_challenger(challenge_id)) with check (public.is_challenger(challenge_id));

-- A pairing is created on one device and completed on another, so the acceptor must be able to
-- find a pending row by code and set themselves as to_user_id.
create policy pairings_select on public.pairings for select to authenticated using (true);
create policy pairings_insert on public.pairings for insert to authenticated with check (from_user_id = auth.uid());
create policy pairings_update on public.pairings for update to authenticated using (true) with check (true);

create policy interactions_select on public.interactions for select to authenticated using (public.is_challenge_member(challenge_id));
create policy interactions_insert on public.interactions for insert to authenticated
  with check (public.is_challenge_member(challenge_id) and from_user_id = auth.uid());

create policy recaps_select on public.recaps for select to authenticated using (public.is_challenge_member(challenge_id));

-- ---------------------------------------------------------------------------------------------
-- Table/column privileges — "scoring lives on the server"
-- ---------------------------------------------------------------------------------------------
-- Supabase grants `anon`/`authenticated` everything on public by default. Nothing here is for
-- anonymous callers, clients never delete (accounts go through delete-account), and the derived
-- columns (grace_days_used, perfect_days, current_streak, streak_broken_at) are written only by
-- the day-rollover Edge Function with the service role. A column-level REVOKE does nothing while a
-- table-level GRANT stands, hence revoke-everything-then-grant-columns.

revoke all on all tables in schema public from anon;
revoke all on all tables in schema public from authenticated;
alter default privileges in schema public revoke all on tables from anon;

grant select, insert, update on public.users to authenticated;
grant select, insert, update, delete on public.push_tokens to authenticated;
grant select, insert, update on public.pairings to authenticated;
grant select, insert on public.interactions to authenticated;
grant select on public.recaps to authenticated;
grant select, insert, update on public.check_ins to authenticated;

grant select on public.challenges to authenticated;
grant insert (challenge_id, challenger_user_id, witness_user_id, title, duration_days, grace_days_total, start_date, status)
  on public.challenges to authenticated;
-- The same column list for update as for insert: the client writes with an upsert (INSERT … ON
-- CONFLICT DO UPDATE SET <every payload column>), which needs UPDATE on each payload column even
-- when the value is unchanged. RLS still pins challenger_user_id to auth.uid().
grant update (challenge_id, challenger_user_id, witness_user_id, title, duration_days, grace_days_total, start_date, status)
  on public.challenges to authenticated;

grant select on public.habits to authenticated;
grant insert (habit_id, challenge_id, name, detail, icon, reminder_time, sort_order) on public.habits to authenticated;
grant update (habit_id, challenge_id, name, detail, icon, reminder_time, sort_order) on public.habits to authenticated;

-- ---------------------------------------------------------------------------------------------
-- Realtime — what the app's RemoteMirror listens to while it is open (TECH_STACK.md §4)
-- ---------------------------------------------------------------------------------------------
alter publication supabase_realtime add table public.challenges, public.habits, public.check_ins, public.interactions, public.recaps;

-- ---------------------------------------------------------------------------------------------
-- Push fan-out — database → `notify` Edge Function (replaces the Firestore onDocumentWritten
-- trigger and the cheerNudge callable's push step). Best-effort: if the Vault secrets the
-- webhook needs aren't set yet, the write still succeeds and nothing is sent.
-- Secrets (see docs/SUPABASE_SETUP.md): vault 'project_url', vault 'service_role_key'.
-- ---------------------------------------------------------------------------------------------
create or replace function public.notify_edge_function() returns trigger
language plpgsql security definer set search_path = public as $$
declare
  project_url text;
  service_key text;
begin
  select decrypted_secret into project_url from vault.decrypted_secrets where name = 'project_url';
  select decrypted_secret into service_key from vault.decrypted_secrets where name = 'service_role_key';
  if project_url is null or service_key is null then
    return coalesce(new, old);
  end if;
  perform net.http_post(
    url := project_url || '/functions/v1/notify',
    headers := jsonb_build_object('Content-Type', 'application/json', 'Authorization', 'Bearer ' || service_key),
    body := jsonb_build_object('type', tg_op, 'table', tg_table_name, 'record', to_jsonb(new), 'old_record', to_jsonb(old))
  );
  return coalesce(new, old);
exception when others then
  -- A push must never fail the write that caused it (TECH_STACK.md §4).
  return coalesce(new, old);
end;
$$;

create trigger check_ins_notify after insert or update on public.check_ins
  for each row execute function public.notify_edge_function();
create trigger interactions_notify after insert on public.interactions
  for each row execute function public.notify_edge_function();
create trigger recaps_notify after insert on public.recaps
  for each row execute function public.notify_edge_function();

-- ---------------------------------------------------------------------------------------------
-- Schedules — the former Cloud Scheduler entries. Both call an Edge Function with the service
-- role so it can write the derived columns. Times are UTC.
-- ---------------------------------------------------------------------------------------------
create or replace function public.invoke_edge_function(function_name text) returns void
language plpgsql security definer set search_path = public as $$
declare
  project_url text;
  service_key text;
begin
  select decrypted_secret into project_url from vault.decrypted_secrets where name = 'project_url';
  select decrypted_secret into service_key from vault.decrypted_secrets where name = 'service_role_key';
  if project_url is null or service_key is null then
    raise notice 'invoke_edge_function(%): vault secrets project_url/service_role_key not set', function_name;
    return;
  end if;
  perform net.http_post(
    url := project_url || '/functions/v1/' || function_name,
    headers := jsonb_build_object('Content-Type', 'application/json', 'Authorization', 'Bearer ' || service_key),
    body := jsonb_build_object('scheduled_at', now())
  );
end;
$$;

select cron.schedule('belay-day-rollover', '10 0 * * *', $$select public.invoke_edge_function('day-rollover')$$);
select cron.schedule('belay-weekly-recap', '0 0 * * 0', $$select public.invoke_edge_function('weekly-recap')$$);
