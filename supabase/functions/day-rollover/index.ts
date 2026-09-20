/**
 * Daily (pg_cron, 00:10 UTC — see supabase/migrations): evaluates the day that just elapsed for
 * every active challenge and writes the resulting streaks/grace/perfect-day counts
 * (docs/DATA_MODEL.md — derived columns are written only here, with the service role; the
 * `authenticated` role has no grant on them).
 */
import { evaluateDayRollover } from "../_shared/evaluateDayRollover.ts";
import { json, requireServiceRole, serviceClient, yesterdayDateString } from "../_shared/supabase.ts";

Deno.serve(async (req) => {
  const refused = requireServiceRole(req);
  if (refused) return refused;

  const db = serviceClient();
  const date = yesterdayDateString();

  const { data: challenges, error } = await db
    .from("challenges")
    .select("challenge_id, grace_days_total, grace_days_used, perfect_days")
    .eq("status", "active");
  if (error) return json({ error: error.message }, 500);

  let evaluated = 0;
  for (const challenge of challenges ?? []) {
    const [{ data: habits }, { data: checkIns }] = await Promise.all([
      db.from("habits").select("habit_id, current_streak").eq("challenge_id", challenge.challenge_id),
      db.from("check_ins").select("habit_id, done").eq("challenge_id", challenge.challenge_id).eq("date", date),
    ]);
    if (!habits || habits.length === 0) continue;

    const doneHabitIds = new Set((checkIns ?? []).filter((row) => row.done === true).map((row) => row.habit_id as string));

    const result = evaluateDayRollover({
      habits: habits.map((habit) => ({
        habitId: habit.habit_id as string,
        checked: doneHabitIds.has(habit.habit_id as string),
        currentStreak: Number(habit.current_streak) || 0,
      })),
      grace: {
        graceDaysTotal: Number(challenge.grace_days_total) || 0,
        graceDaysUsed: Number(challenge.grace_days_used) || 0,
      },
    });

    for (const update of result.habitUpdates) {
      const { error: habitError } = await db
        .from("habits")
        .update({
          current_streak: update.newStreak,
          // Set only on the day a streak actually breaks; cleared otherwise so a stale flag from an
          // earlier day never lingers (PRD §6.2 — the client shows a recovery moment for this).
          streak_broken_at: update.streakBroken ? date : null,
        })
        .eq("habit_id", update.habitId);
      if (habitError) console.error(`habit ${update.habitId} update failed`, habitError);
    }

    const perfectDays = Number(challenge.perfect_days) || 0;
    const { error: challengeError } = await db
      .from("challenges")
      .update({
        grace_days_used: result.newGraceDaysUsed,
        perfect_days: result.isPerfectDay ? perfectDays + 1 : perfectDays,
      })
      .eq("challenge_id", challenge.challenge_id);
    if (challengeError) console.error(`challenge ${challenge.challenge_id} update failed`, challengeError);
    evaluated += 1;
  }

  return json({ status: "success", date, evaluated });
});
