/**
 * Evaluates one elapsed challenge day. Mirrors the Kotlin reference implementation in
 * app/src/main/java/com/codigitech/belay/domain/streak/StreakEngine.kt — keep both in sync;
 * this is the server-authoritative version (docs/DATA_MODEL.md: derived fields are written
 * only by the day-rollover Edge Function, never computed client-side and pushed up).
 *
 * A day is perfect only if every habit was checked. A miss consumes at most one grace day for
 * the whole day (never per habit). While grace remains, missed habits are frozen (streak
 * unchanged); once grace is exhausted, missed habits reset to 0.
 */
export interface RolloverHabit {
  habitId: string;
  checked: boolean;
  currentStreak: number;
}

export interface RolloverInput {
  habits: RolloverHabit[];
  grace: { graceDaysTotal: number; graceDaysUsed: number };
}

export interface HabitUpdate {
  habitId: string;
  newStreak: number;
  streakBroken: boolean;
}

export interface RolloverResult {
  habitUpdates: HabitUpdate[];
  newGraceDaysUsed: number;
  isPerfectDay: boolean;
}

export function evaluateDayRollover(input: RolloverInput): RolloverResult {
  const { habits, grace } = input;
  const isPerfectDay = habits.every((habit) => habit.checked);

  if (isPerfectDay) {
    return {
      habitUpdates: habits.map((habit) => ({ habitId: habit.habitId, newStreak: habit.currentStreak + 1, streakBroken: false })),
      newGraceDaysUsed: grace.graceDaysUsed,
      isPerfectDay: true,
    };
  }

  const graceAvailable = grace.graceDaysUsed < grace.graceDaysTotal;
  const newGraceDaysUsed = graceAvailable ? grace.graceDaysUsed + 1 : grace.graceDaysUsed;

  const habitUpdates = habits.map((habit) => {
    let newStreak: number;
    if (habit.checked) {
      newStreak = habit.currentStreak + 1;
    } else if (graceAvailable) {
      newStreak = habit.currentStreak;
    } else {
      newStreak = 0;
    }
    const streakBroken = !habit.checked && !graceAvailable && habit.currentStreak > 0;
    return { habitId: habit.habitId, newStreak, streakBroken };
  });

  return { habitUpdates, newGraceDaysUsed, isPerfectDay: false };
}
