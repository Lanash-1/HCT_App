"use strict";
/**
 * Weekly job (Job Scheduling cron, Sunday 00:00 Asia/Kolkata — docs/CATALYST_SETUP.md): builds the recap for every
 * active challenge over the 7 days ending today (shared/buildWeeklyRecap.js), upserted on
 * challenge+week, then sends the `recap_ready` push the old database trigger used to.
 */
const crypto = require("node:crypto");
const catalyst = require("zcatalyst-sdk-node");
const store = require("./shared/store.js");
const zcql = require("./shared/zcql.js");
const push = require("./shared/push.js");
const { buildWeeklyRecap } = require("./shared/buildWeeklyRecap.js");
const { BELAY_TIME_ZONE, lastSevenDaysEndingIn } = require("./shared/dates.js");

const isTrue = (value) => value === true || value === "true";

module.exports = async (jobRequest, context) => {
  try {
    const db = catalyst.initialize(context);
    const weekDates = lastSevenDaysEndingIn(new Date(), BELAY_TIME_ZONE);
    const weekStart = weekDates[0];
    const weekEnd = weekDates[6];
    const challenges = await store.select(db, "challenges", "status = 'active'");
    let generated = 0;

    for (const challenge of challenges) {
      try {
        const cid = zcql.id(challenge.challenge_id);
        const [habits, checkIns] = await Promise.all([
          store.select(db, "habits", `challenge_id = ${cid}`, { orderBy: "sort_order" }),
          store.select(db, "check_ins", `challenge_id = ${cid} AND day >= ${zcql.isoDate(weekStart)} AND day <= ${zcql.isoDate(weekEnd)}`),
        ]);
        if (habits.length === 0) continue;

        const recap = buildWeeklyRecap({
          habits: habits.map((habit) => ({ habitId: habit.habit_id, name: habit.name })),
          checkIns: checkIns.map((row) => ({ habitId: row.habit_id, date: row.day, done: isTrue(row.done) })),
          weekDates,
        });
        const challengeWeek = `${challenge.challenge_id}|${weekStart}`;
        const row = {
          challenge_id: challenge.challenge_id,
          week_start: weekStart,
          week_end: weekEnd,
          check_ins_total: recap.checkInsTotal,
          check_ins_possible: recap.checkInsPossible,
          perfect_days: recap.perfectDays,
          per_habit_summary: JSON.stringify(recap.perHabitSummary),
          generated_at: Date.now(),
          challenge_week: challengeWeek,
        };
        const before = await store.selectOne(db, "recaps", `challenge_week = '${challengeWeek}'`);
        if (before) await store.update(db, "recaps", before.ROWID, row);
        else await store.insert(db, "recaps", { ...row, recap_id: crypto.randomUUID() });

        await push.sendSync(db, challenge, null);
        if (!before) await push.sendPush(db, { type: "recap_ready", challenge });
        generated += 1;
      } catch (error) {
        console.error(`recap for ${challenge.challenge_id} failed`, error);
      }
    }
    console.log(JSON.stringify({ status: "success", week_start: weekStart, week_end: weekEnd, generated }));
    context.closeWithSuccess();
  } catch (error) {
    console.error(error);
    context.closeWithFailure();
  }
};
