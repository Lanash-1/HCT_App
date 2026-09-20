/**
 * Sunday (pg_cron, 00:00 UTC): generates the weekly recap (docs/DATA_MODEL.md `recaps`) for every
 * active challenge, covering the 7 days ending on the day this runs. The `recap_ready` push is
 * not sent from here — the `recaps` insert trigger routes the new row to the `notify` function.
 */
import { buildWeeklyRecap } from "../_shared/buildWeeklyRecap.ts";
import { json, lastSevenDaysEndingToday, requireServiceRole, serviceClient } from "../_shared/supabase.ts";

Deno.serve(async (req) => {
  const refused = requireServiceRole(req);
  if (refused) return refused;

  const db = serviceClient();
  const weekDates = lastSevenDaysEndingToday();
  const weekStart = weekDates[0];
  const weekEnd = weekDates[weekDates.length - 1];

  const { data: challenges, error } = await db.from("challenges").select("challenge_id").eq("status", "active");
  if (error) return json({ error: error.message }, 500);

  let generated = 0;
  for (const challenge of challenges ?? []) {
    const [{ data: habits }, { data: checkIns }] = await Promise.all([
      db.from("habits").select("habit_id, name").eq("challenge_id", challenge.challenge_id).order("sort_order"),
      db
        .from("check_ins")
        .select("habit_id, date, done")
        .eq("challenge_id", challenge.challenge_id)
        .gte("date", weekStart)
        .lte("date", weekEnd),
    ]);
    if (!habits || habits.length === 0) continue;

    const recap = buildWeeklyRecap({
      habits: habits.map((habit) => ({ habitId: habit.habit_id as string, name: habit.name as string })),
      checkIns: (checkIns ?? []).map((row) => ({ habitId: row.habit_id as string, date: row.date as string, done: row.done === true })),
      weekDates,
    });

    const { error: insertError } = await db.from("recaps").upsert(
      {
        challenge_id: challenge.challenge_id,
        week_start: weekStart,
        week_end: weekEnd,
        check_ins_total: recap.checkInsTotal,
        check_ins_possible: recap.checkInsPossible,
        perfect_days: recap.perfectDays,
        per_habit_summary: recap.perHabitSummary,
        generated_at: Date.now(),
      },
      { onConflict: "challenge_id,week_start" },
    );
    if (insertError) {
      console.error(`recap for ${challenge.challenge_id} failed`, insertError);
      continue;
    }
    generated += 1;
  }

  return json({ status: "success", week_start: weekStart, week_end: weekEnd, generated });
});
