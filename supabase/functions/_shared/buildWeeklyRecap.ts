/**
 * Builds one week's recap for a challenge (docs/DATA_MODEL.md `recaps`, matching the
 * shareable recap screen's 7-cell-per-habit grid).
 *
 * weekDates is the 7 ISO date strings (YYYY-MM-DD) covered by the recap, in order.
 */
export interface RecapHabit {
  habitId: string;
  name: string;
}

export interface RecapCheckIn {
  habitId: string;
  date: string;
  done: boolean;
}

export interface HabitSummary {
  habitId: string;
  name: string;
  score: number;
  dailyCells: boolean[];
}

export interface WeeklyRecap {
  checkInsTotal: number;
  checkInsPossible: number;
  perfectDays: number;
  perHabitSummary: HabitSummary[];
}

export function buildWeeklyRecap(
  { habits, checkIns, weekDates }: { habits: RecapHabit[]; checkIns: RecapCheckIn[]; weekDates: string[] },
): WeeklyRecap {
  const checkInsPossible = habits.length * weekDates.length;
  const doneKeys = new Set(checkIns.filter((c) => c.done).map((c) => `${c.habitId}|${c.date}`));

  let checkInsTotal = 0;
  const perHabitSummary = habits.map((habit) => {
    const dailyCells = weekDates.map((date) => doneKeys.has(`${habit.habitId}|${date}`));
    const score = dailyCells.filter(Boolean).length;
    checkInsTotal += score;
    return { habitId: habit.habitId, name: habit.name, score, dailyCells };
  });

  let perfectDays = 0;
  for (const date of weekDates) {
    const allChecked = habits.every((habit) => doneKeys.has(`${habit.habitId}|${date}`));
    if (allChecked) perfectDays += 1;
  }

  return { checkInsTotal, checkInsPossible, perfectDays, perHabitSummary };
}
