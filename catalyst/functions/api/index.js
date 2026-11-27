"use strict";
/**
 * Every client read and write (docs/TECH_STACK.md §3). Catalyst's Data Store has no row-level
 * security, so the App User role has no table permissions at all and this function is the only
 * way in: it resolves the caller from their Catalyst session, applies shared/apiRules.js, then
 * reads/writes with admin scope.
 *
 *   POST /  { op: "<name>", args: { ... } }  →  { data: ... }  |  { error: { code, message } }
 *
 * Wiring only — the rules are pure and tested in shared/. After a write that the other member of a
 * challenge should see, it sends them a silent sync push (the Realtime replacement) and, where the
 * old `notify` trigger did, a tray notification.
 */
const catalyst = require("zcatalyst-sdk-node");
const { readJson, send, sendError } = require("./shared/http.js");
const rules = require("./shared/apiRules.js");
const { toWire } = require("./shared/rows.js");
const store = require("./shared/store.js");
const zcql = require("./shared/zcql.js");
const push = require("./shared/push.js");
const { shouldAnnounceDayComplete } = require("./shared/shouldAnnounceDayComplete.js");

const { ApiError } = rules;
const unauthenticated = () => new ApiError(401, "UNAUTHENTICATED", "Please sign in again.");

// --- small readers ----------------------------------------------------------------------------------

const getChallenge = (db, challengeId) => store.selectOne(db, "challenges", `challenge_id = ${zcql.id(challengeId)}`);
const wireAll = (table, rows) => rows.map((row) => toWire(table, row));

async function memberChallenge(db, challengeId, callerId) {
  const challenge = await getChallenge(db, challengeId);
  rules.requireMember(challenge, callerId);
  return challenge;
}

// --- ops ----------------------------------------------------------------------------------------------

const ops = {
  ping: async () => ({ ok: true }),

  "user.get": async ({ db }, { user_id }) => {
    // Any signed-in user may read a profile (OPEN_DECISIONS.md §2 — unchanged from the Supabase policy).
    const row = await store.selectOne(db, "users", `user_id = ${zcql.id(user_id)}`);
    return row ? toWire("users", row) : null;
  },

  "user.upsert": async ({ db, callerId }, { user }) => {
    const row = rules.userWrite(user, callerId);
    await store.upsertBy(db, "users", `user_id = ${zcql.id(callerId)}`, row);
    return null;
  },

  "pushToken.add": async ({ db, callerId }, { user_id, token }) => {
    rules.requireSelf(user_id, callerId);
    // `token` is unique: a token that moved to a new account on the same device is re-pointed.
    const existing = await store.selectOne(db, "push_tokens", `token = ${zcql.fcmToken(token)}`);
    if (!existing) await store.insert(db, "push_tokens", { user_id: callerId, token });
    else if (existing.user_id !== callerId) await store.update(db, "push_tokens", existing.ROWID, { user_id: callerId });
    return null;
  },

  "pushToken.remove": async ({ db, callerId }, { user_id, token }) => {
    rules.requireSelf(user_id, callerId);
    for (const row of await store.select(db, "push_tokens", `user_id = ${zcql.id(callerId)}`)) {
      if (row.token === token) await store.remove(db, "push_tokens", row.ROWID);
    }
    return null;
  },

  "challenge.upsert": async ({ db, callerId }, { challenge }) => {
    const existing = challenge && challenge.challenge_id ? await getChallenge(db, challenge.challenge_id) : null;
    const row = rules.challengeWrite(challenge, callerId, existing);
    await store.upsertBy(db, "challenges", `challenge_id = ${zcql.id(row.challenge_id)}`, row);
    await push.sendSync(db, { ...existing, ...row }, callerId);
    if (existing && existing.witness_user_id && existing.witness_user_id !== row.witness_user_id) {
      // The old witness must learn they no longer watch this challenge.
      await push.sendSync(db, { challenge_id: row.challenge_id, challenger_user_id: callerId, witness_user_id: existing.witness_user_id }, callerId);
    }
    return null;
  },

  "challenge.get": async ({ db, callerId }, { challenge_id }) => {
    const challenge = await getChallenge(db, challenge_id);
    if (!challenge) return null;
    rules.requireMember(challenge, callerId);
    return toWire("challenges", challenge);
  },

  "challenges.forChallenger": async ({ db, callerId }, { user_id }) => {
    rules.requireSelf(user_id, callerId);
    return wireAll("challenges", await store.select(db, "challenges", `challenger_user_id = ${zcql.id(callerId)} AND status = 'active'`));
  },

  "challenges.witnessed": async ({ db, callerId }, { user_id }) => {
    rules.requireSelf(user_id, callerId);
    return wireAll("challenges", await store.select(db, "challenges", `witness_user_id = ${zcql.id(callerId)} AND status = 'active'`));
  },

  "habits.upsertAll": async ({ db, callerId }, { habits }) => {
    if (!Array.isArray(habits) || habits.length === 0) return null;
    if (habits.length > 5) throw rules.badRequest("A challenge has at most 5 habits.");
    const challengeIds = new Set(habits.map((habit) => habit && habit.challenge_id));
    if (challengeIds.size !== 1) throw rules.badRequest("All habits must belong to one challenge.");
    const challenge = await getChallenge(db, [...challengeIds][0]);
    for (const habit of habits) {
      const existing = await store.selectOne(db, "habits", `habit_id = ${zcql.id(habit.habit_id)}`);
      const row = rules.habitWrite(habit, challenge, callerId, existing);
      if (existing) await store.update(db, "habits", existing.ROWID, row);
      else await store.insert(db, "habits", { ...row, current_streak: 0 });
    }
    await push.sendSync(db, challenge, callerId);
    return null;
  },

  "habits.forChallenge": async ({ db, callerId }, { challenge_id }) => {
    await memberChallenge(db, challenge_id, callerId);
    return wireAll("habits", await store.select(db, "habits", `challenge_id = ${zcql.id(challenge_id)}`, { orderBy: "sort_order" }));
  },

  "checkIn.upsert": async ({ db, callerId }, { check_in }) => {
    const challenge = await getChallenge(db, check_in && check_in.challenge_id);
    const habit = check_in && check_in.habit_id ? await store.selectOne(db, "habits", `habit_id = ${zcql.id(check_in.habit_id)}`) : null;
    const key = habit && check_in ? `habit_day = '${habit.habit_id}|${zcql.isoDate(check_in.date).slice(1, -1)}'` : null;
    const existing = key ? await store.selectOne(db, "check_ins", key) : null;
    const { row, becameDone } = rules.checkInWrite(check_in, challenge, habit, callerId, existing && { done: existing.done === true || existing.done === "true" });
    if (existing) await store.update(db, "check_ins", existing.ROWID, row);
    else await store.insert(db, "check_ins", row);

    await push.sendSync(db, challenge, callerId);
    if (becameDone) {
      const [habits, dayRows] = await Promise.all([
        store.select(db, "habits", `challenge_id = ${zcql.id(challenge.challenge_id)}`),
        store.select(db, "check_ins", `challenge_id = ${zcql.id(challenge.challenge_id)} AND day = ${zcql.isoDate(row.day)}`),
      ]);
      const complete = shouldAnnounceDayComplete({
        becameDone,
        habitIds: habits.map((h) => h.habit_id),
        doneHabitIds: dayRows.filter((r) => r.done === true || r.done === "true").map((r) => r.habit_id),
      });
      if (complete) await push.sendPush(db, { type: "day_complete", challenge, actorName: await push.displayNameOf(db, challenge.challenger_user_id) });
    }
    return null;
  },

  "checkIns.forChallenge": async ({ db, callerId }, { challenge_id }) => {
    await memberChallenge(db, challenge_id, callerId);
    return wireAll("check_ins", await store.select(db, "check_ins", `challenge_id = ${zcql.id(challenge_id)}`));
  },

  "pairing.upsert": async ({ db, callerId }, { pairing }) => {
    const existing = pairing && pairing.pairing_id ? await store.selectOne(db, "pairings", `pairing_id = ${zcql.id(pairing.pairing_id)}`) : null;
    const row = rules.pairingWrite(pairing, callerId, existing);
    if (existing) await store.update(db, "pairings", existing.ROWID, row);
    else await store.insert(db, "pairings", row);
    return null;
  },

  "pairing.markPaired": async ({ db, callerId }, { pairing_id, to_user_id }) => {
    const pairing = await store.selectOne(db, "pairings", `pairing_id = ${zcql.id(pairing_id)}`);
    const update = rules.markPairedUpdate(pairing, to_user_id, callerId);
    await store.update(db, "pairings", pairing.ROWID, update);
    return null;
  },

  "pairing.findPendingByCode": async ({ db }, { pair_code }) => {
    const row = await store.selectOne(db, "pairings", `pair_code = ${zcql.pairCode(pair_code)} AND status = 'pending'`);
    return row ? toWire("pairings", row) : null;
  },

  "pairing.pairedContacts": async ({ db, callerId }, { user_id }) => {
    rules.requireSelf(user_id, callerId);
    const [sent, received] = await Promise.all([
      store.select(db, "pairings", `from_user_id = ${zcql.id(callerId)} AND status = 'paired'`),
      store.select(db, "pairings", `to_user_id = ${zcql.id(callerId)} AND status = 'paired'`),
    ]);
    return wireAll("pairings", [...sent, ...received]);
  },

  "interaction.upsert": async ({ db, callerId }, { interaction }) => {
    const challenge = await getChallenge(db, interaction && interaction.challenge_id);
    rules.requireMember(challenge, callerId);
    const existing = await store.selectOne(db, "interactions", `interaction_id = ${zcql.id(interaction.interaction_id)}`);
    if (existing) return null; // interactions are immutable; the same id again is the client's own retry
    const nudgesToday =
      interaction.type === "nudge"
        ? await store.select(db, "interactions", `challenge_id = ${zcql.id(challenge.challenge_id)} AND day = ${zcql.isoDate(interaction.date)} AND interaction_type = 'nudge'`)
        : [];
    const row = rules.interactionWrite(interaction, challenge, callerId, { alreadyNudgedToday: nudgesToday.length > 0 });
    await store.insert(db, "interactions", row);

    await push.sendSync(db, challenge, callerId);
    if (row.interaction_type === "cheer" || row.interaction_type === "nudge") {
      await push.sendPush(db, { type: row.interaction_type, challenge, actorName: await push.displayNameOf(db, callerId), message: row.message });
    }
    return null;
  },

  "interactions.forChallenge": async ({ db, callerId }, { challenge_id }) => {
    await memberChallenge(db, challenge_id, callerId);
    return wireAll("interactions", await store.select(db, "interactions", `challenge_id = ${zcql.id(challenge_id)}`));
  },

  "recaps.forChallenge": async ({ db, callerId }, { challenge_id }) => {
    await memberChallenge(db, challenge_id, callerId);
    return wireAll("recaps", await store.select(db, "recaps", `challenge_id = ${zcql.id(challenge_id)}`));
  },

  /**
   * PRD §6.3 (Play policy): deletes the account and everything that belongs to it — the same rules
   * the Postgres foreign keys encoded: the user's own challenges go with all their children; a
   * challenge they merely witnessed keeps running with its witness cleared (PRD §6.7).
   */
  "account.delete": async ({ db, callerId, catalystUserId }) => {
    const id = zcql.id(callerId);
    const own = await store.select(db, "challenges", `challenger_user_id = ${id}`);
    for (const challenge of own) {
      const cid = zcql.id(challenge.challenge_id);
      for (const table of ["check_ins", "interactions", "recaps", "habits"]) {
        for (const row of await store.select(db, table, `challenge_id = ${cid}`)) await store.remove(db, table, row.ROWID);
      }
      await store.remove(db, "challenges", challenge.ROWID);
      await push.sendSync(db, challenge, callerId);
    }
    for (const challenge of await store.select(db, "challenges", `witness_user_id = ${id}`)) {
      await store.update(db, "challenges", challenge.ROWID, { witness_user_id: null });
      await push.sendSync(db, challenge, callerId);
    }
    for (const where of [`from_user_id = ${id}`, `to_user_id = ${id}`]) {
      for (const row of await store.select(db, "pairings", where)) await store.remove(db, "pairings", row.ROWID);
    }
    for (const row of await store.select(db, "interactions", `from_user_id = ${id}`)) await store.remove(db, "interactions", row.ROWID);
    for (const table of ["push_tokens", "users", "credentials"]) {
      for (const row of await store.select(db, table, `user_id = ${id}`)) await store.remove(db, table, row.ROWID);
    }
    await db.userManagement().deleteUser(catalystUserId);
    return null;
  },
};

// --- entry point --------------------------------------------------------------------------------------

async function resolveCaller(req, db) {
  let user;
  try {
    user = await catalyst.initialize(req, { scope: "user", appName: "caller" }).userManagement().getCurrentUser();
  } catch {
    throw unauthenticated();
  }
  if (!user || !user.email_id) throw unauthenticated();
  const credentials = await store.selectOne(db, "credentials", `email = ${zcql.email(String(user.email_id).toLowerCase())}`);
  if (!credentials) throw unauthenticated();
  return { callerId: credentials.user_id, catalystUserId: user.user_id };
}

module.exports = async (req, res) => {
  try {
    if (req.method !== "POST") throw new ApiError(405, "METHOD_NOT_ALLOWED", "POST only.");
    const { op, args } = await readJson(req);
    const handler = Object.prototype.hasOwnProperty.call(ops, op) ? ops[op] : null;
    if (!handler) throw new ApiError(404, "UNKNOWN_OP", `Unknown op: ${String(op).slice(0, 40)}`);
    const db = catalyst.initialize(req, { scope: "admin", appName: "admin" });
    const context = op === "ping" ? { db } : { db, ...(await resolveCaller(req, db)) };
    return send(res, 200, { data: await handler(context, args || {}) });
  } catch (error) {
    return sendError(res, error);
  }
};
