const { test } = require("node:test");
const assert = require("node:assert/strict");
const { shouldAnnounceDayComplete } = require("./shouldAnnounceDayComplete.js");

test("announces when the final habit of the day gets checked", () => {
  assert.deepStrictEqual(shouldAnnounceDayComplete({ becameDone: true, habitIds: ["h1", "h2"], doneHabitIds: ["h1", "h2"] }), true);
});

test("stays quiet while habits are still outstanding", () => {
  assert.deepStrictEqual(shouldAnnounceDayComplete({ becameDone: true, habitIds: ["h1", "h2"], doneHabitIds: ["h1"] }), false);
});

test("does not re-announce a day that was already complete before this write", () => {
  // e.g. a sync-queue replay of an already-synced check-in (PRD §6.6) rewrites an unchanged row.
  assert.deepStrictEqual(shouldAnnounceDayComplete({ becameDone: false, habitIds: ["h1"], doneHabitIds: ["h1"] }), false);
});

test("does not announce when a habit is unchecked back to incomplete", () => {
  assert.deepStrictEqual(shouldAnnounceDayComplete({ becameDone: false, habitIds: ["h1", "h2"], doneHabitIds: ["h1"] }), false);
});

test("a challenge with no habits never counts as a complete day", () => {
  assert.deepStrictEqual(shouldAnnounceDayComplete({ becameDone: true, habitIds: [], doneHabitIds: [] }), false);
});

test("ignores check-ins for habits no longer on the challenge", () => {
  assert.deepStrictEqual(shouldAnnounceDayComplete({ becameDone: true, habitIds: ["h1"], doneHabitIds: ["h1", "deleted-habit"] }), true);
});
