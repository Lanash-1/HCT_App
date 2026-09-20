import { assertEquals } from "jsr:@std/assert@1";
import { shouldAnnounceDayComplete } from "./shouldAnnounceDayComplete.ts";

Deno.test("announces when the final habit of the day gets checked", () => {
  assertEquals(shouldAnnounceDayComplete({ becameDone: true, habitIds: ["h1", "h2"], doneHabitIds: ["h1", "h2"] }), true);
});

Deno.test("stays quiet while habits are still outstanding", () => {
  assertEquals(shouldAnnounceDayComplete({ becameDone: true, habitIds: ["h1", "h2"], doneHabitIds: ["h1"] }), false);
});

Deno.test("does not re-announce a day that was already complete before this write", () => {
  // e.g. a sync-queue replay of an already-synced check-in (PRD §6.6) rewrites an unchanged row.
  assertEquals(shouldAnnounceDayComplete({ becameDone: false, habitIds: ["h1"], doneHabitIds: ["h1"] }), false);
});

Deno.test("does not announce when a habit is unchecked back to incomplete", () => {
  assertEquals(shouldAnnounceDayComplete({ becameDone: false, habitIds: ["h1", "h2"], doneHabitIds: ["h1"] }), false);
});

Deno.test("a challenge with no habits never counts as a complete day", () => {
  assertEquals(shouldAnnounceDayComplete({ becameDone: true, habitIds: [], doneHabitIds: [] }), false);
});

Deno.test("ignores check-ins for habits no longer on the challenge", () => {
  assertEquals(shouldAnnounceDayComplete({ becameDone: true, habitIds: ["h1"], doneHabitIds: ["h1", "deleted-habit"] }), true);
});
