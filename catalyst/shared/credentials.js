"use strict";
/**
 * Belay's own email + password credentials (docs/TECH_STACK.md §10). Catalyst's Android SDK has no
 * native email/password sign-in, so the `auth` function checks these and then mints a Catalyst
 * custom token ("third-party authentication").
 *
 * Passwords are hashed with scrypt from Node's standard library — no dependency, memory-hard, and
 * the stored string names its parameters so they can be raised later without a migration.
 */
const crypto = require("node:crypto");

const MIN_PASSWORD_LENGTH = 6; // matches the client's domain/auth/validateSignup
const MAX_PASSWORD_LENGTH = 128;
const MAX_EMAIL_LENGTH = 254;
const MAX_FAILED_ATTEMPTS = 5;
const LOCKOUT_MILLIS = 15 * 60 * 1000;

const SCRYPT = { N: 16384, r: 8, p: 1, keyLength: 64 };
// Deliberately narrow: no quotes, spaces or other characters that could ever reach a ZCQL literal.
const EMAIL_PATTERN = /^[A-Za-z0-9._%+-]+@[A-Za-z0-9-]+(\.[A-Za-z0-9-]+)+$/;

function normalizeEmail(email) {
  return typeof email === "string" ? email.trim().toLowerCase() : "";
}

/** null when acceptable, otherwise an error code the client maps to copy. */
function validateCredentials(email, password) {
  const normalized = normalizeEmail(email);
  if (normalized.length === 0) return "BLANK_EMAIL";
  if (normalized.length > MAX_EMAIL_LENGTH || !EMAIL_PATTERN.test(normalized)) return "INVALID_EMAIL";
  if (typeof password !== "string" || password.length < MIN_PASSWORD_LENGTH) return "PASSWORD_TOO_SHORT";
  if (password.length > MAX_PASSWORD_LENGTH) return "PASSWORD_TOO_LONG";
  return null;
}

function scrypt(password, salt, { N, r, p, keyLength }) {
  return new Promise((resolve, reject) => {
    crypto.scrypt(password, salt, keyLength, { N, r, p }, (error, key) => (error ? reject(error) : resolve(key)));
  });
}

async function hashPassword(password) {
  const salt = crypto.randomBytes(16).toString("hex");
  const key = await scrypt(password, salt, SCRYPT);
  return { salt, passwordHash: `scrypt$${SCRYPT.N}$${SCRYPT.r}$${SCRYPT.p}$${key.toString("hex")}` };
}

async function verifyPassword(password, stored) {
  try {
    if (!stored || typeof stored.passwordHash !== "string" || typeof stored.salt !== "string") return false;
    const [algorithm, N, r, p, hex] = stored.passwordHash.split("$");
    if (algorithm !== "scrypt" || !hex) return false;
    const expected = Buffer.from(hex, "hex");
    const actual = await scrypt(String(password), stored.salt, { N: Number(N), r: Number(r), p: Number(p), keyLength: expected.length });
    return expected.length > 0 && crypto.timingSafeEqual(expected, actual);
  } catch {
    return false;
  }
}

function isLockedOut(row, now) {
  const until = Number(row && row.locked_until);
  return Number.isFinite(until) && until > now;
}

/** The credential row's new counters after one wrong password. */
function afterFailedLogin(row, now) {
  const attempts = (Number(row && row.failed_attempts) || 0) + 1;
  if (attempts >= MAX_FAILED_ATTEMPTS) return { failed_attempts: 0, locked_until: now + LOCKOUT_MILLIS };
  return { failed_attempts: attempts, locked_until: null };
}

module.exports = {
  normalizeEmail,
  validateCredentials,
  hashPassword,
  verifyPassword,
  isLockedOut,
  afterFailedLogin,
  MAX_FAILED_ATTEMPTS,
  LOCKOUT_MILLIS,
};
