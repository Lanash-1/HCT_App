"use strict";
/**
 * Data Store row → the JSON the Android client reads. The wire format is deliberately the same
 * snake_case shape the Supabase rows had (app/.../data/remote/*RemoteDataSource.kt), so the client's
 * row DTOs barely changed. Two Data Store quirks are absorbed here:
 *   * `date` and `type` are reserved column names, so the store has `day` / `interaction_type`.
 *   * ZCQL hands numbers and booleans back as strings.
 */

const SYSTEM_COLUMNS = new Set(["ROWID", "CREATORID", "CREATEDTIME", "MODIFIEDTIME"]);

const SPEC = {
  users: { numbers: ["created_at", "last_seen_at"], booleans: { notif_allow_nudge: true } },
  challenges: {
    numbers: ["duration_days", "grace_days_total", "grace_days_used", "perfect_days", "start_date"],
    zeroDefault: ["grace_days_used", "perfect_days"],
  },
  habits: { numbers: ["sort_order", "current_streak"], zeroDefault: ["sort_order", "current_streak"] },
  check_ins: { numbers: ["checked_at"], booleans: { done: false }, renames: { day: "date" }, hidden: ["habit_day"] },
  pairings: { numbers: ["created_at"] },
  interactions: { numbers: ["created_at"], renames: { day: "date", interaction_type: "type" } },
  recaps: {
    numbers: ["check_ins_total", "check_ins_possible", "perfect_days", "generated_at"],
    json: ["per_habit_summary"],
    hidden: ["challenge_week"],
  },
};

function toNumber(value) {
  if (value === null || value === undefined || value === "") return null;
  const number = Number(value);
  return Number.isFinite(number) ? number : null;
}

function toBoolean(value, fallback) {
  if (value === true || value === "true") return true;
  if (value === false || value === "false") return false;
  return fallback;
}

function toWire(table, row) {
  const spec = SPEC[table];
  if (!spec) throw new Error(`${table} rows are never sent to clients`);
  const out = {};
  for (const [key, value] of Object.entries(row || {})) {
    if (SYSTEM_COLUMNS.has(key) || (spec.hidden || []).includes(key)) continue;
    out[(spec.renames || {})[key] || key] = value;
  }
  for (const key of spec.numbers || []) if (key in out || (spec.zeroDefault || []).includes(key)) out[key] = toNumber(out[key]);
  for (const key of spec.zeroDefault || []) if (out[key] === null) out[key] = 0;
  for (const [key, fallback] of Object.entries(spec.booleans || {})) out[key] = toBoolean(out[key], fallback);
  for (const key of spec.json || []) if (typeof out[key] === "string") out[key] = JSON.parse(out[key]);
  return out;
}

/** ZCQL returns `[{ <table>: { ...columns } }]`. */
function unwrapZcql(result, table) {
  return Array.isArray(result) ? result.map((entry) => entry[table]).filter(Boolean) : [];
}

module.exports = { toWire, unwrapZcql };
