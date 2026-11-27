"use strict";
/**
 * Who may read and write what — the Catalyst replacement for the Postgres row-level-security
 * policies, column grants, CHECK constraints and partial unique index that used to live in
 * supabase/migrations.
 *
 * Catalyst's Data Store only has per-table, per-role permissions, so the App User role is granted
 * nothing on any table (docs/CATALYST_SETUP.md) and every client read/write goes through the `api`
 * function, which calls these pure checks before touching the store with admin scope. That makes
 * this file the single place the privacy principle is enforced: a miss is visible only to the
 * challenger and their one witness (CLAUDE.md).
 *
 * Each `*Write` returns exactly the columns a client may set — derived/scored columns are dropped
 * here, never accepted (scoring lives on the server).
 */

class ApiError extends Error {
  constructor(status, code, message) {
    super(message || code);
    this.name = "ApiError";
    this.status = status;
    this.code = code;
  }
}

const badRequest = (message) => new ApiError(400, "BAD_REQUEST", message);
const forbidden = (message = "Not allowed.") => new ApiError(403, "FORBIDDEN", message);
const notFound = (message = "Not found.") => new ApiError(404, "NOT_FOUND", message);
const conflict = (code, message) => new ApiError(409, code, message);

const MAX_MESSAGE_LENGTH = 140; // InteractionRepository.MAX_MESSAGE_LENGTH on the client
const DURATIONS = new Set([7, 21, 30, 66]);
const CHALLENGE_STATUSES = new Set(["active", "completed", "abandoned"]);
const PAIRING_STATUSES = new Set(["pending", "paired", "expired"]);
const INTERACTION_TYPES = new Set(["cheer", "nudge", "checkin_summary"]);
const MODES = new Set(["challenger", "witness"]);
const THEMES = new Set(["light", "dark", "system"]);
const ID = /^[A-Za-z0-9-]{1,64}$/;
const ISO_DATE = /^\d{4}-\d{2}-\d{2}$/;
const TIME = /^\d{2}:\d{2}$/;
const PAIR_CODE = /^[A-Z0-9]{1,8}$/;

// --- field validators -----------------------------------------------------------------------------

function idField(value, name, { nullable = false } = {}) {
  if (nullable && (value === null || value === undefined)) return null;
  if (typeof value !== "string" || !ID.test(value)) throw badRequest(`${name} is invalid`);
  return value;
}

function textField(value, name, max, { nullable = false } = {}) {
  if (nullable && (value === null || value === undefined || value === "")) return null;
  if (typeof value !== "string" || value.trim().length === 0 || value.length > max) throw badRequest(`${name} is invalid`);
  return value;
}

function intField(value, name, { nullable = false, min = Number.MIN_SAFE_INTEGER } = {}) {
  if (nullable && (value === null || value === undefined)) return null;
  const number = Number(value);
  if (!Number.isSafeInteger(number) || number < min) throw badRequest(`${name} is invalid`);
  return number;
}

function oneOf(value, set, name) {
  if (!set.has(value)) throw badRequest(`${name} is invalid`);
  return value;
}

function patternField(value, pattern, name, { nullable = false } = {}) {
  if (nullable && (value === null || value === undefined || value === "")) return null;
  if (typeof value !== "string" || !pattern.test(value)) throw badRequest(`${name} is invalid`);
  return value;
}

function boolField(value, name) {
  if (typeof value !== "boolean") throw badRequest(`${name} is invalid`);
  return value;
}

// --- membership -------------------------------------------------------------------------------------

function isChallenger(challenge, userId) {
  return Boolean(challenge && userId && challenge.challenger_user_id === userId);
}

function isMember(challenge, userId) {
  return Boolean(challenge && userId && (challenge.challenger_user_id === userId || challenge.witness_user_id === userId));
}

function requireMember(challenge, userId) {
  if (!challenge) throw notFound("No such challenge.");
  if (!isMember(challenge, userId)) throw forbidden();
}

function requireChallenger(challenge, userId) {
  if (!challenge) throw notFound("No such challenge.");
  if (!isChallenger(challenge, userId)) throw forbidden();
}

function requireSelf(userId, callerId) {
  if (!userId || userId !== callerId) throw forbidden();
}

// --- writes -----------------------------------------------------------------------------------------

function userWrite(payload, callerId) {
  requireSelf(payload && payload.user_id, callerId);
  return {
    user_id: payload.user_id,
    display_name: textField(payload.display_name, "display_name", 100),
    pair_code: patternField(String(payload.pair_code || "").toUpperCase(), PAIR_CODE, "pair_code"),
    default_mode: oneOf(payload.default_mode, MODES, "default_mode"),
    theme_pref: oneOf(payload.theme_pref, THEMES, "theme_pref"),
    notif_daily_reminder_time: patternField(payload.notif_daily_reminder_time, TIME, "notif_daily_reminder_time", { nullable: true }),
    notif_allow_nudge: payload.notif_allow_nudge !== false,
    created_at: intField(payload.created_at, "created_at", { min: 0 }),
    last_seen_at: intField(payload.last_seen_at, "last_seen_at", { nullable: true, min: 0 }),
  };
}

function challengeWrite(payload, callerId, existing) {
  if (!payload || payload.challenger_user_id !== callerId) throw forbidden();
  if (existing && existing.challenger_user_id !== callerId) throw forbidden();
  return {
    challenge_id: idField(payload.challenge_id, "challenge_id"),
    challenger_user_id: callerId,
    witness_user_id: idField(payload.witness_user_id, "witness_user_id", { nullable: true }),
    title: textField(payload.title, "title", 200),
    duration_days: (() => {
      const days = intField(payload.duration_days, "duration_days");
      if (!DURATIONS.has(days)) throw badRequest("duration_days is invalid");
      return days;
    })(),
    grace_days_total: (() => {
      const grace = intField(payload.grace_days_total, "grace_days_total");
      if (grace < 0 || grace > 3) throw badRequest("grace_days_total is invalid");
      return grace;
    })(),
    start_date: intField(payload.start_date, "start_date", { min: 0 }),
    status: oneOf(payload.status, CHALLENGE_STATUSES, "status"),
  };
}

function habitWrite(payload, challenge, callerId, existing) {
  requireChallenger(challenge, callerId);
  if (!payload || payload.challenge_id !== challenge.challenge_id) throw badRequest("challenge_id does not match");
  if (existing && existing.challenge_id !== challenge.challenge_id) throw forbidden();
  return {
    habit_id: idField(payload.habit_id, "habit_id"),
    challenge_id: challenge.challenge_id,
    name: textField(payload.name, "name", 200),
    detail: textField(payload.detail, "detail", 255, { nullable: true }),
    icon: textField(payload.icon, "icon", 64, { nullable: true }),
    reminder_time: patternField(payload.reminder_time, TIME, "reminder_time", { nullable: true }),
    sort_order: intField(payload.sort_order ?? 0, "sort_order", { min: 0 }),
  };
}

/** `existing` is the stored row for the same habit and day, if any. */
function checkInWrite(payload, challenge, habit, callerId, existing) {
  requireChallenger(challenge, callerId);
  if (!habit) throw notFound("No such habit.");
  if (!payload || habit.challenge_id !== challenge.challenge_id || payload.challenge_id !== challenge.challenge_id) {
    throw badRequest("habit does not belong to this challenge");
  }
  const day = patternField(payload.date, ISO_DATE, "date");
  const done = boolField(payload.done, "done");
  return {
    row: {
      check_in_id: idField(payload.check_in_id, "check_in_id"),
      habit_id: habit.habit_id,
      challenge_id: challenge.challenge_id,
      day,
      done,
      checked_at: intField(payload.checked_at, "checked_at", { nullable: true, min: 0 }),
      client_idempotency_key: textField(payload.client_idempotency_key, "client_idempotency_key", 128),
      habit_day: `${habit.habit_id}|${day}`,
    },
    becameDone: done && !(existing && existing.done === true),
  };
}

function interactionWrite(payload, challenge, callerId, { alreadyNudgedToday }) {
  requireMember(challenge, callerId);
  if (!payload || payload.from_user_id !== callerId) throw forbidden();
  const type = oneOf(payload.type, INTERACTION_TYPES, "type");
  const message = typeof payload.message === "string" ? payload.message : "";
  if (message.trim().length === 0 || message.length > MAX_MESSAGE_LENGTH) throw badRequest("message must be 1–140 characters");
  if (type === "nudge" && alreadyNudgedToday) throw conflict("NUDGE_LIMIT", "Only one nudge per day.");
  return {
    interaction_id: idField(payload.interaction_id, "interaction_id"),
    challenge_id: challenge.challenge_id,
    from_user_id: callerId,
    interaction_type: type,
    day: patternField(payload.date, ISO_DATE, "date"),
    message,
    created_at: intField(payload.created_at, "created_at", { min: 0 }),
  };
}

function pairingWrite(payload, callerId, existing) {
  if (!payload || payload.from_user_id !== callerId) throw forbidden();
  if (existing && existing.from_user_id !== callerId) throw forbidden();
  return {
    pairing_id: idField(payload.pairing_id, "pairing_id"),
    pair_code: patternField(String(payload.pair_code || "").toUpperCase(), PAIR_CODE, "pair_code"),
    from_user_id: callerId,
    to_user_id: idField(payload.to_user_id, "to_user_id", { nullable: true }),
    status: oneOf(payload.status, PAIRING_STATUSES, "status"),
    created_at: intField(payload.created_at, "created_at", { min: 0 }),
  };
}

/** The one write made by someone other than the row's creator: the acceptor completing it. */
function markPairedUpdate(pairing, toUserId, callerId) {
  if (!pairing) throw notFound("No such pairing.");
  if (toUserId !== callerId) throw forbidden();
  if (pairing.status !== "pending") throw conflict("NOT_PENDING", "This invite has already been used.");
  return { to_user_id: callerId, status: "paired" };
}

module.exports = {
  ApiError,
  badRequest,
  forbidden,
  notFound,
  conflict,
  isMember,
  isChallenger,
  requireMember,
  requireChallenger,
  requireSelf,
  userWrite,
  challengeWrite,
  habitWrite,
  checkInWrite,
  interactionWrite,
  pairingWrite,
  markPairedUpdate,
  MAX_MESSAGE_LENGTH,
};
