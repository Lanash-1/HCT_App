/**
 * Push fan-out. Called by the `notify_edge_function()` trigger in supabase/migrations with
 * `{ type: TG_OP, table, record, old_record }` after a write to check_ins, interactions or recaps —
 * the replacement for the Firestore `onDocumentWritten` trigger and the push step of the old
 * cheerNudge callable. Realtime already covers a recipient whose app is open; this is the tray
 * notification for when it isn't (docs/TECH_STACK.md §4).
 */
import { shouldAnnounceDayComplete } from "../_shared/shouldAnnounceDayComplete.ts";
import { displayNameOf, json, requireServiceRole, sendPush, serviceClient } from "../_shared/supabase.ts";

interface WebhookPayload {
  type: "INSERT" | "UPDATE" | "DELETE";
  table: string;
  record: Record<string, unknown> | null;
  old_record: Record<string, unknown> | null;
}

Deno.serve(async (req) => {
  const refused = requireServiceRole(req);
  if (refused) return refused;

  let payload: WebhookPayload;
  try {
    payload = (await req.json()) as WebhookPayload;
  } catch {
    return json({ error: "invalid JSON" }, 400);
  }
  const { table, record, old_record: before } = payload;
  if (!record) return new Response(null, { status: 204 });

  const db = serviceClient();

  if (table === "check_ins" && (payload.type === "INSERT" || payload.type === "UPDATE")) {
    const becameDone = record.done === true && before?.done !== true;
    if (!becameDone) return new Response(null, { status: 204 });

    const challengeId = record.challenge_id as string;
    const [{ data: habits }, { data: checkIns }, { data: challenge }] = await Promise.all([
      db.from("habits").select("habit_id").eq("challenge_id", challengeId),
      db.from("check_ins").select("habit_id, done").eq("challenge_id", challengeId).eq("date", record.date as string),
      db.from("challenges").select("challenge_id, challenger_user_id, witness_user_id").eq("challenge_id", challengeId).maybeSingle(),
    ]);
    if (!challenge) return new Response(null, { status: 204 });

    const complete = shouldAnnounceDayComplete({
      becameDone,
      habitIds: (habits ?? []).map((habit) => habit.habit_id as string),
      doneHabitIds: (checkIns ?? []).filter((row) => row.done === true).map((row) => row.habit_id as string),
    });
    if (!complete) return new Response(null, { status: 204 });

    await sendPush(db, { type: "day_complete", challenge, actorName: await displayNameOf(db, challenge.challenger_user_id) });
    return json({ status: "sent", type: "day_complete" });
  }

  if (table === "interactions" && payload.type === "INSERT") {
    const type = record.type as string;
    if (type !== "cheer" && type !== "nudge") return new Response(null, { status: 204 });

    const { data: challenge } = await db
      .from("challenges")
      .select("challenge_id, challenger_user_id, witness_user_id")
      .eq("challenge_id", record.challenge_id as string)
      .maybeSingle();
    if (!challenge) return new Response(null, { status: 204 });

    await sendPush(db, {
      type,
      challenge,
      actorName: await displayNameOf(db, record.from_user_id as string),
      message: record.message as string,
    });
    return json({ status: "sent", type });
  }

  if (table === "recaps" && payload.type === "INSERT") {
    const { data: challenge } = await db
      .from("challenges")
      .select("challenge_id, challenger_user_id, witness_user_id")
      .eq("challenge_id", record.challenge_id as string)
      .maybeSingle();
    if (!challenge) return new Response(null, { status: 204 });

    await sendPush(db, { type: "recap_ready", challenge });
    return json({ status: "sent", type: "recap_ready" });
  }

  return new Response(null, { status: 204 });
});
