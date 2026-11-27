"use strict";
/**
 * Calendar-day helpers for the scheduled jobs. The Catalyst project runs in Asia/Kolkata (Settings →
 * General → Project Time zone), and its cron schedules fire in that zone, so "yesterday" has to be
 * computed there too — a UTC calendar would evaluate the wrong day for 5½ hours after midnight.
 */

const BELAY_TIME_ZONE = "Asia/Kolkata";

function dateIn(instant, timeZone) {
  // en-CA formats as yyyy-MM-dd.
  return new Intl.DateTimeFormat("en-CA", { timeZone, year: "numeric", month: "2-digit", day: "2-digit" }).format(instant);
}

function shiftDays(isoDay, days) {
  const date = new Date(`${isoDay}T00:00:00Z`);
  date.setUTCDate(date.getUTCDate() + days);
  return date.toISOString().slice(0, 10);
}

function yesterdayIn(instant, timeZone) {
  return shiftDays(dateIn(instant, timeZone), -1);
}

function lastSevenDaysEndingIn(instant, timeZone) {
  const today = dateIn(instant, timeZone);
  return [6, 5, 4, 3, 2, 1, 0].map((back) => shiftDays(today, -back));
}

module.exports = { BELAY_TIME_ZONE, dateIn, yesterdayIn, lastSevenDaysEndingIn };
