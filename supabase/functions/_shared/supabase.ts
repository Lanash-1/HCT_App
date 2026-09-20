/**
 * The Supabase-side wiring shared by every Edge Function: clients, caller checks, the UTC date
 * helpers the schedules run on, and the push fan-out. Business logic stays in the pure siblings
 * (evaluateDayRollover, buildWeeklyRecap, …) — this file is glue, like the old index.js was.
 */
import { createClient, type SupabaseClient } from "jsr:@supabase/supabase-js@2";
import { buildPushMessage } from "./buildPushMessage.ts";
import { isPushAllowed, resolvePushRecipientId, selectSendableTokens, type ChallengeParties } from "./pushRouting.ts";
import { sendFcm } from "./fcm.ts";

function env(name: string): string {
  const value = Deno.env.get(name);
  if (!value) throw new Error(`${name} is not set`);
  return value;
}

/** Admin client — bypasses RLS and the column grants, so it may write the derived columns. */
export function serviceClient(): SupabaseClient {
  return createClient(env("SUPABASE_URL"), env("SUPABASE_SERVICE_ROLE_KEY"), {
    auth: { persistSession: false, autoRefreshToken: false },
  });
}

function bearerOf(req: Request): string | null {
  const header = req.headers.get("Authorization") ?? "";
  return header.startsWith("Bearer ") ? header.slice("Bearer ".length) : null;
}

/**
 * Scheduled (pg_cron) and trigger (pg_net) calls authenticate with the service-role key stored in
 * Vault. Anything else — including a real user's JWT — is refused.
 */
export function requireServiceRole(req: Request): Response | null {
  if (bearerOf(req) === env("SUPABASE_SERVICE_ROLE_KEY")) return null;
  return json({ error: "service role required" }, 401);
}

/** Resolves the signed-in user from the request's JWT, the way `request.auth` did in Cloud Functions. */
export async function requireUser(req: Request): Promise<{ id: string } | Response> {
  const token = bearerOf(req);
  if (!token) return json({ error: "Must be signed in." }, 401);
  const client = createClient(env("SUPABASE_URL"), env("SUPABASE_ANON_KEY"), {
    global: { headers: { Authorization: `Bearer ${token}` } },
    auth: { persistSession: false, autoRefreshToken: false },
  });
  const { data, error } = await client.auth.getUser(token);
  if (error || !data.user) return json({ error: "Must be signed in." }, 401);
  return { id: data.user.id };
}

export function json(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), { status, headers: { "Content-Type": "application/json" } });
}

// UTC, matching what the schedules in the migration run on.
export function todayDateString(): string {
  return new Date().toISOString().slice(0, 10);
}

export function yesterdayDateString(): string {
  const date = new Date();
  date.setUTCDate(date.getUTCDate() - 1);
  return date.toISOString().slice(0, 10);
}

export function lastSevenDaysEndingToday(): string[] {
  const dates: string[] = [];
  for (let i = 6; i >= 0; i--) {
    const date = new Date();
    date.setUTCDate(date.getUTCDate() - i);
    dates.push(date.toISOString().slice(0, 10));
  }
  return dates;
}

/** The display name to put in a push, without failing the send if the profile read does. */
export async function displayNameOf(db: SupabaseClient, userId: string | null | undefined): Promise<string | undefined> {
  if (!userId) return undefined;
  const { data, error } = await db.from("users").select("display_name").eq("user_id", userId).maybeSingle();
  if (error) {
    console.error("Display-name lookup failed", error);
    return undefined;
  }
  return data?.display_name ?? undefined;
}

export interface PushEvent {
  type: string;
  challenge: ChallengeParties & { challenge_id: string };
  actorName?: string;
  message?: string;
}

/**
 * Sends one event as an FCM push (docs/TECH_STACK.md §4, §6): the tray fallback for when the
 * recipient's app isn't open to receive it over a Realtime subscription.
 *
 * Best-effort by design — a failed push must never fail the write that triggered it, since the
 * recipient's subscription will show the real state as soon as they open the app anyway.
 *
 * Tokens FCM rejects as unregistered are pruned from `push_tokens`: a stale token from a
 * reinstalled or wiped device would otherwise be retried on every event forever.
 */
export async function sendPush(db: SupabaseClient, { type, challenge, actorName, message }: PushEvent): Promise<void> {
  try {
    const recipientId = resolvePushRecipientId({ type, challenge });
    if (!recipientId) return;

    const [{ data: profile }, { data: tokenRows }] = await Promise.all([
      db.from("users").select("notif_allow_nudge").eq("user_id", recipientId).maybeSingle(),
      db.from("push_tokens").select("token").eq("user_id", recipientId),
    ]);
    if (!isPushAllowed({ type, recipientProfile: profile })) return;

    const tokens = selectSendableTokens(tokenRows);
    if (tokens.length === 0) return;

    const payload = buildPushMessage({ type, actorName, challengeId: challenge.challenge_id, message });
    const { staleTokens } = await sendFcm(payload, tokens);

    if (staleTokens.length > 0) {
      await db.from("push_tokens").delete().eq("user_id", recipientId).in("token", staleTokens);
    }
  } catch (error) {
    console.error(`Push (${type}) failed`, error);
  }
}
