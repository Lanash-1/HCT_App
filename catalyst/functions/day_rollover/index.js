"use strict";
/**
 * Daily job (Job Scheduling cron, 00:10 Asia/Kolkata — docs/CATALYST_SETUP.md): evaluates the day that just elapsed for
 * every active challenge and writes the derived streak/grace/perfect-day columns. Only this job
 * writes them — the `api` function drops them from every client payload (scoring lives on the
 * server). The rule itself is shared/evaluateDayRollover.js, kept in lockstep with StreakEngine.kt.
 */
const catalyst = require("zcatalyst-sdk-node");
const store = require("./shared/store.js");
const zcql = require("./shared/zcql.js");
const push = require("./shared/push.js");
const { evaluateDayRollover } = require("./shared/evaluateDayRollover.js");
const { BELAY_TIME_ZONE, yesterdayIn } = require("./shared/dates.js");

const isTrue = (value) => value === true || value === "true";

module.exports = async (jobRequest, context) => {
  try {
    const db = catalyst.initialize(context);
    const date = yesterdayIn(new Date(), BELAY_TIME_ZONE);
    const challenges = await store.select(db, "challenges", "status = 'active'");
    let evaluated = 0;

    for (const challenge of challenges) {
      try {
        const cid = zcql.id(challenge.challenge_id);
        const [habits, checkIns] = await Promise.all([
          store.select(db, "habits", `challenge_id = ${cid}`),
          store.select(db, "check_ins", `challenge_id = ${cid} AND day = ${zcql.isoDate(date)}`),
        ]);
        if (habits.length === 0) continue;
        const done = new Set(checkIns.filter((row) => isTrue(row.done)).map((row) => row.habit_id));

        const result = evaluateDayRollover({
          habits: habits.map((habit) => ({ habitId: habit.habit_id, checked: done.has(habit.habit_id), currentStreak: Number(habit.current_streak) || 0 })),
          grace: { graceDaysTotal: Number(challenge.grace_days_total) || 0, graceDaysUsed: Number(challenge.grace_days_used) || 0 },
        });

        for (const update of result.habitUpdates) {
          const habit = habits.find((h) => h.habit_id === update.habitId);
          // streak_broken_at is set only on the day a streak breaks and cleared otherwise (PRD §6.2).
          await store.update(db, "habits", habit.ROWID, { current_streak: update.newStreak, streak_broken_at: update.streakBroken ? date : null });
        }
        const perfectDays = Number(challenge.perfect_days) || 0;
        await store.update(db, "challenges", challenge.ROWID, {
          grace_days_used: result.newGraceDaysUsed,
          perfect_days: result.isPerfectDay ? perfectDays + 1 : perfectDays,
        });
        await push.sendSync(db, challenge, null);
        evaluated += 1;
      } catch (error) {
        console.error(`rollover for ${challenge.challenge_id} failed`, error);
      }
    }
    console.log(JSON.stringify({ status: "success", date, evaluated }));
    context.closeWithSuccess();
  } catch (error) {
    console.error(error);
    context.closeWithFailure();
  }
};
