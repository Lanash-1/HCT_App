const { test } = require("node:test");
const assert = require("node:assert/strict");
const rules = require("./apiRules.js");
const { ApiError } = rules;

const CHALLENGER = "u-challenger";
const WITNESS = "u-witness";
const STRANGER = "u-stranger";
const challenge = { challenge_id: "c1", challenger_user_id: CHALLENGER, witness_user_id: WITNESS };

function rejects(fn, status, code) {
  assert.throws(fn, (error) => {
    assert.ok(error instanceof ApiError, `expected ApiError, got ${error}`);
    assert.equal(error.status, status);
    if (code) assert.equal(error.code, code);
    return true;
  });
}

// --- membership (the former is_challenge_member / is_challenger SQL functions) -------------------

test("challenger and witness are members; anyone else is not", () => {
  assert.equal(rules.isMember(challenge, CHALLENGER), true);
  assert.equal(rules.isMember(challenge, WITNESS), true);
  assert.equal(rules.isMember(challenge, STRANGER), false);
  assert.equal(rules.isMember(null, CHALLENGER), false);
});

test("a challenge with no witness yet has only its challenger as member", () => {
  assert.equal(rules.isMember({ ...challenge, witness_user_id: null }, null), false);
});

test("requireMember refuses a stranger with 403 and a missing challenge with 404", () => {
  rejects(() => rules.requireMember(challenge, STRANGER), 403);
  rejects(() => rules.requireMember(null, CHALLENGER), 404);
  assert.doesNotThrow(() => rules.requireMember(challenge, WITNESS));
});

test("requireSelf only lets a caller act as themselves", () => {
  assert.doesNotThrow(() => rules.requireSelf(CHALLENGER, CHALLENGER));
  rejects(() => rules.requireSelf(WITNESS, CHALLENGER), 403);
});

// --- users ---------------------------------------------------------------------------------------

const user = {
  user_id: CHALLENGER,
  display_name: "Arun",
  pair_code: "7k42",
  default_mode: "challenger",
  theme_pref: "system",
  notif_daily_reminder_time: "07:30",
  notif_allow_nudge: true,
  created_at: 1,
  last_seen_at: 20000,
};

test("a user may write only their own profile, normalised", () => {
  assert.deepEqual(rules.userWrite(user, CHALLENGER), { ...user, pair_code: "7K42" });
  rejects(() => rules.userWrite(user, WITNESS), 403);
});

test("profile enums and lengths are validated server-side", () => {
  rejects(() => rules.userWrite({ ...user, default_mode: "boss" }, CHALLENGER), 400);
  rejects(() => rules.userWrite({ ...user, theme_pref: "neon" }, CHALLENGER), 400);
  rejects(() => rules.userWrite({ ...user, display_name: "  " }, CHALLENGER), 400);
  rejects(() => rules.userWrite({ ...user, display_name: "x".repeat(101) }, CHALLENGER), 400);
});

test("optional profile fields may be null", () => {
  const row = rules.userWrite({ ...user, notif_daily_reminder_time: null, last_seen_at: null }, CHALLENGER);
  assert.equal(row.notif_daily_reminder_time, null);
  assert.equal(row.last_seen_at, null);
});

// --- challenges (scoring lives on the server) ----------------------------------------------------

const challengePayload = {
  challenge_id: "c1",
  challenger_user_id: CHALLENGER,
  witness_user_id: WITNESS,
  title: "Mornings",
  duration_days: 21,
  grace_days_total: 2,
  start_date: 20400,
  status: "active",
  // A client must never be able to set these — the day-rollover job owns them.
  grace_days_used: 0,
  perfect_days: 99,
};

test("challenge writes drop the derived columns", () => {
  const row = rules.challengeWrite(challengePayload, CHALLENGER, null);
  assert.equal("perfect_days" in row, false);
  assert.equal("grace_days_used" in row, false);
  assert.equal(row.title, "Mornings");
});

test("only the challenger can create or update a challenge", () => {
  rejects(() => rules.challengeWrite(challengePayload, WITNESS, null), 403);
  rejects(() => rules.challengeWrite({ ...challengePayload, challenger_user_id: STRANGER }, STRANGER, challenge), 403);
});

test("challenge fields are range-checked like the old CHECK constraints", () => {
  rejects(() => rules.challengeWrite({ ...challengePayload, duration_days: 10 }, CHALLENGER, null), 400);
  rejects(() => rules.challengeWrite({ ...challengePayload, grace_days_total: 4 }, CHALLENGER, null), 400);
  rejects(() => rules.challengeWrite({ ...challengePayload, status: "paused" }, CHALLENGER, null), 400);
  rejects(() => rules.challengeWrite({ ...challengePayload, title: "" }, CHALLENGER, null), 400);
});

test("a challenge may have no witness yet", () => {
  assert.equal(rules.challengeWrite({ ...challengePayload, witness_user_id: null }, CHALLENGER, null).witness_user_id, null);
});

// --- habits --------------------------------------------------------------------------------------

const habitPayload = {
  habit_id: "h1",
  challenge_id: "c1",
  name: "Run",
  detail: "5k",
  icon: null,
  reminder_time: "06:30",
  sort_order: 0,
  current_streak: 50,
  streak_broken_at: "2026-01-01",
};

test("habit writes drop the derived columns and require the challenger", () => {
  const row = rules.habitWrite(habitPayload, challenge, CHALLENGER, null);
  assert.equal("current_streak" in row, false);
  assert.equal("streak_broken_at" in row, false);
  rejects(() => rules.habitWrite(habitPayload, challenge, WITNESS, null), 403);
});

test("a habit can't be written into a different challenge than the one checked", () => {
  rejects(() => rules.habitWrite({ ...habitPayload, challenge_id: "c2" }, challenge, CHALLENGER, null), 400);
});

test("an existing habit can't be moved to another challenge", () => {
  rejects(() => rules.habitWrite(habitPayload, challenge, CHALLENGER, { habit_id: "h1", challenge_id: "c-other" }), 403);
});

// --- check-ins -----------------------------------------------------------------------------------

const habit = { habit_id: "h1", challenge_id: "c1" };
const checkInPayload = {
  check_in_id: "k1",
  habit_id: "h1",
  challenge_id: "c1",
  date: "2026-11-27",
  done: true,
  checked_at: 123,
  client_idempotency_key: "h1-2026-11-27",
};

test("a check-in write is keyed on habit and day, and reports the not-done → done transition", () => {
  const { row, becameDone } = rules.checkInWrite(checkInPayload, challenge, habit, CHALLENGER, null);
  assert.equal(row.day, "2026-11-27");
  assert.equal(row.habit_day, "h1|2026-11-27");
  assert.equal(becameDone, true);
});

test("re-sending an already-done check-in is not a new completion (sync replay)", () => {
  const { becameDone } = rules.checkInWrite(checkInPayload, challenge, habit, CHALLENGER, { done: true });
  assert.equal(becameDone, false);
});

test("unchecking is never a completion", () => {
  const { becameDone } = rules.checkInWrite({ ...checkInPayload, done: false }, challenge, habit, CHALLENGER, { done: true });
  assert.equal(becameDone, false);
});

test("only the challenger checks in, only for a habit of that challenge, only on a real date", () => {
  rejects(() => rules.checkInWrite(checkInPayload, challenge, habit, WITNESS, null), 403);
  rejects(() => rules.checkInWrite(checkInPayload, challenge, { habit_id: "h1", challenge_id: "c9" }, CHALLENGER, null), 400);
  rejects(() => rules.checkInWrite(checkInPayload, challenge, null, CHALLENGER, null), 404);
  rejects(() => rules.checkInWrite({ ...checkInPayload, date: "yesterday" }, challenge, habit, CHALLENGER, null), 400);
});

// --- interactions (cheer / nudge) ----------------------------------------------------------------

const cheer = {
  interaction_id: "i1",
  challenge_id: "c1",
  from_user_id: WITNESS,
  type: "cheer",
  date: "2026-11-27",
  message: "Nice one!",
  created_at: 5,
};

test("a member can send an interaction as themselves", () => {
  const row = rules.interactionWrite(cheer, challenge, WITNESS, { alreadyNudgedToday: false });
  assert.equal(row.interaction_type, "cheer");
  assert.equal(row.day, "2026-11-27");
});

test("nobody can send an interaction as someone else, and strangers can't send at all", () => {
  rejects(() => rules.interactionWrite(cheer, challenge, CHALLENGER, { alreadyNudgedToday: false }), 403);
  rejects(() => rules.interactionWrite({ ...cheer, from_user_id: STRANGER }, challenge, STRANGER, { alreadyNudgedToday: false }), 403);
});

test("the message is 1–140 characters after trimming (the old CHECK constraint)", () => {
  rejects(() => rules.interactionWrite({ ...cheer, message: "   " }, challenge, WITNESS, { alreadyNudgedToday: false }), 400);
  rejects(() => rules.interactionWrite({ ...cheer, message: "x".repeat(141) }, challenge, WITNESS, { alreadyNudgedToday: false }), 400);
  assert.doesNotThrow(() => rules.interactionWrite({ ...cheer, message: "x".repeat(140) }, challenge, WITNESS, { alreadyNudgedToday: false }));
});

test("unknown interaction types are refused", () => {
  rejects(() => rules.interactionWrite({ ...cheer, type: "roast" }, challenge, WITNESS, { alreadyNudgedToday: false }), 400);
});

test("a second nudge on the same day is a conflict (the old partial unique index)", () => {
  const nudge = { ...cheer, type: "nudge" };
  assert.doesNotThrow(() => rules.interactionWrite(nudge, challenge, WITNESS, { alreadyNudgedToday: false }));
  rejects(() => rules.interactionWrite(nudge, challenge, WITNESS, { alreadyNudgedToday: true }), 409, "NUDGE_LIMIT");
});

test("the nudge limit doesn't apply to cheers", () => {
  assert.doesNotThrow(() => rules.interactionWrite(cheer, challenge, WITNESS, { alreadyNudgedToday: true }));
});

// --- pairings ------------------------------------------------------------------------------------

const pairing = { pairing_id: "p1", pair_code: "7k42", from_user_id: CHALLENGER, to_user_id: null, status: "pending", created_at: 9 };

test("a pairing is created by its sender only", () => {
  assert.equal(rules.pairingWrite(pairing, CHALLENGER, null).pair_code, "7K42");
  rejects(() => rules.pairingWrite(pairing, WITNESS, null), 403);
  rejects(() => rules.pairingWrite(pairing, CHALLENGER, { ...pairing, from_user_id: STRANGER }), 403);
});

test("completing a pairing: pending only, and only as yourself", () => {
  assert.deepEqual(rules.markPairedUpdate(pairing, WITNESS, WITNESS), { to_user_id: WITNESS, status: "paired" });
  rejects(() => rules.markPairedUpdate(pairing, WITNESS, STRANGER), 403);
  rejects(() => rules.markPairedUpdate({ ...pairing, status: "paired" }, WITNESS, WITNESS), 409);
  rejects(() => rules.markPairedUpdate(null, WITNESS, WITNESS), 404);
});

test("pairing statuses are validated", () => {
  rejects(() => rules.pairingWrite({ ...pairing, status: "maybe" }, CHALLENGER, null), 400);
});
