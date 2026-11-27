const { test } = require("node:test");
const assert = require("node:assert/strict");
const { toWire, unwrapZcql } = require("./rows.js");

const META = { ROWID: "52818000000150001", CREATORID: "1", CREATEDTIME: "2026-11-27 19:00:00:000", MODIFIEDTIME: "2026-11-27 19:00:00:000" };

test("strips Catalyst's system columns", () => {
  const wire = toWire("pairings", { ...META, pairing_id: "p1", pair_code: "7K42", from_user_id: "u1", to_user_id: null, status: "pending", created_at: "9" });
  assert.deepEqual(wire, { pairing_id: "p1", pair_code: "7K42", from_user_id: "u1", to_user_id: null, status: "pending", created_at: 9 });
});

test("numbers come back as numbers even when the store returns strings", () => {
  const wire = toWire("challenges", {
    ...META,
    challenge_id: "c1",
    challenger_user_id: "u1",
    witness_user_id: null,
    title: "T",
    duration_days: "21",
    grace_days_total: "2",
    grace_days_used: "1",
    perfect_days: null,
    start_date: "20400",
    status: "active",
  });
  assert.equal(wire.duration_days, 21);
  assert.equal(wire.start_date, 20400);
  assert.equal(wire.perfect_days, 0, "derived counters default to 0, as the Postgres column default did");
});

test("booleans come back as booleans", () => {
  const wire = toWire("check_ins", { ...META, check_in_id: "k", habit_id: "h", challenge_id: "c", day: "2026-11-27", done: "true", checked_at: null, client_idempotency_key: "x", habit_day: "h|2026-11-27" });
  assert.equal(wire.done, true);
  assert.equal(toWire("users", { notif_allow_nudge: false }).notif_allow_nudge, false);
  assert.equal(toWire("users", { notif_allow_nudge: null }).notif_allow_nudge, true, "absent means allowed, the old column default");
});

test("check-ins and interactions are renamed back to the client's field names", () => {
  const checkIn = toWire("check_ins", { ...META, check_in_id: "k", habit_id: "h", challenge_id: "c", day: "2026-11-27", done: false, checked_at: "5", client_idempotency_key: "x", habit_day: "h|2026-11-27" });
  assert.equal(checkIn.date, "2026-11-27");
  assert.equal("day" in checkIn, false);
  assert.equal("habit_day" in checkIn, false, "the synthetic unique key never leaves the server");

  const interaction = toWire("interactions", { ...META, interaction_id: "i", challenge_id: "c", from_user_id: "u", interaction_type: "nudge", day: "2026-11-27", message: "go", created_at: "1" });
  assert.equal(interaction.type, "nudge");
  assert.equal(interaction.date, "2026-11-27");
  assert.equal("interaction_type" in interaction, false);
});

test("a recap's per-habit summary is parsed back into JSON", () => {
  const recap = toWire("recaps", {
    ...META,
    recap_id: "r",
    challenge_id: "c",
    week_start: "2026-11-21",
    week_end: "2026-11-27",
    check_ins_total: "3",
    check_ins_possible: "14",
    perfect_days: "1",
    per_habit_summary: '[{"habitId":"h","name":"Run","score":3,"dailyCells":[true]}]',
    generated_at: "7",
    challenge_week: "c|2026-11-21",
  });
  assert.deepEqual(recap.per_habit_summary, [{ habitId: "h", name: "Run", score: 3, dailyCells: [true] }]);
  assert.equal("challenge_week" in recap, false);
});

test("credentials and push tokens are never mapped for the wire", () => {
  assert.throws(() => toWire("credentials", {}));
  assert.throws(() => toWire("push_tokens", {}));
});

test("unwrapZcql flattens ZCQL's { table: row } envelope", () => {
  assert.deepEqual(unwrapZcql([{ habits: { habit_id: "h1" } }, { habits: { habit_id: "h2" } }], "habits"), [{ habit_id: "h1" }, { habit_id: "h2" }]);
  assert.deepEqual(unwrapZcql(null, "habits"), []);
});
