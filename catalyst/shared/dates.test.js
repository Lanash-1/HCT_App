const { test } = require("node:test");
const assert = require("node:assert/strict");
const { dateIn, yesterdayIn, lastSevenDaysEndingIn } = require("./dates.js");

// 2026-11-27T19:00:00Z is 2026-11-28 00:30 in India — the day has already turned there.
const LATE_UTC = new Date("2026-11-27T19:00:00Z");

test("dateIn uses the calendar day of the given zone, not UTC", () => {
  assert.equal(dateIn(LATE_UTC, "UTC"), "2026-11-27");
  assert.equal(dateIn(LATE_UTC, "Asia/Kolkata"), "2026-11-28");
});

test("yesterdayIn is the day before in that zone", () => {
  assert.equal(yesterdayIn(LATE_UTC, "Asia/Kolkata"), "2026-11-27");
  assert.equal(yesterdayIn(new Date("2026-03-01T06:00:00Z"), "Asia/Kolkata"), "2026-02-28");
});

test("lastSevenDaysEndingIn is seven consecutive days, oldest first, ending today", () => {
  assert.deepEqual(lastSevenDaysEndingIn(new Date("2027-01-02T06:00:00Z"), "Asia/Kolkata"), [
    "2026-12-27",
    "2026-12-28",
    "2026-12-29",
    "2026-12-30",
    "2026-12-31",
    "2027-01-01",
    "2027-01-02",
  ]);
});
