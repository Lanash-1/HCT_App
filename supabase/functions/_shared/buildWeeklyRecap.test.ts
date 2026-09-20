import { assertEquals } from "jsr:@std/assert@1";
import { buildWeeklyRecap } from "./buildWeeklyRecap.ts";

const WEEK = ["2026-01-05", "2026-01-06", "2026-01-07", "2026-01-08", "2026-01-09", "2026-01-10", "2026-01-11"];

Deno.test("every habit checked every day is a perfect week", () => {
  const habits = [{ habitId: "h1", name: "Run" }, { habitId: "h2", name: "Read" }];
  const checkIns = habits.flatMap((h) => WEEK.map((date) => ({ habitId: h.habitId, date, done: true })));

  const result = buildWeeklyRecap({ habits, checkIns, weekDates: WEEK });

  assertEquals(result.checkInsTotal, 14);
  assertEquals(result.checkInsPossible, 14);
  assertEquals(result.perfectDays, 7);
  assertEquals(result.perHabitSummary, [
    { habitId: "h1", name: "Run", score: 7, dailyCells: WEEK.map(() => true) },
    { habitId: "h2", name: "Read", score: 7, dailyCells: WEEK.map(() => true) },
  ]);
});

Deno.test("no check-ins at all", () => {
  const habits = [{ habitId: "h1", name: "Run" }];

  const result = buildWeeklyRecap({ habits, checkIns: [], weekDates: WEEK });

  assertEquals(result.checkInsTotal, 0);
  assertEquals(result.checkInsPossible, 7);
  assertEquals(result.perfectDays, 0);
  assertEquals(result.perHabitSummary[0].dailyCells, WEEK.map(() => false));
});

Deno.test("one habit missed on one day breaks that day's perfect-day status only", () => {
  const habits = [{ habitId: "h1", name: "Run" }, { habitId: "h2", name: "Read" }];
  const checkIns = [
    ...WEEK.map((date) => ({ habitId: "h1", date, done: true })),
    ...WEEK.filter((date) => date !== "2026-01-07").map((date) => ({ habitId: "h2", date, done: true })),
  ];

  const result = buildWeeklyRecap({ habits, checkIns, weekDates: WEEK });

  assertEquals(result.checkInsTotal, 13);
  assertEquals(result.perfectDays, 6);
});
