"use strict";
/**
 * Public endpoint (no Catalyst session yet): email + password sign-up and log-in, answered with a
 * Catalyst custom token, which the app exchanges at the project's Zoho Accounts portal for an
 * OAuth session (app/.../data/remote/CatalystSession.kt; "third-party authentication",
 * docs/CATALYST_SETUP.md). Belay owns the passwords — scrypt-hashed
 * in the `credentials` table, which no app user can read (table permissions grant App User nothing).
 *
 *   POST /signup  { email, password }  → { jwt_token, client_id, scopes, user_id }
 *   POST /login   { email, password }  → { jwt_token, client_id, scopes, user_id }
 *
 * `user_id` is Belay's own id for the account (a UUID minted here), not Catalyst's — it is what
 * every other table keys on, and what the client stores as the signed-in user.
 */
const crypto = require("node:crypto");
const catalyst = require("zcatalyst-sdk-node");
const { readJson, send, sendError } = require("./shared/http.js");
const { ApiError } = require("./shared/apiRules.js");
const store = require("./shared/store.js");
const zcql = require("./shared/zcql.js");
const creds = require("./shared/credentials.js");

const invalidCredentials = () => new ApiError(401, "INVALID_CREDENTIALS", "Email or password is incorrect.");

async function customToken(app, email) {
  const local = email.split("@")[0].slice(0, 50) || "Belay";
  try {
    const token = await app.userManagement().generateCustomToken({
      type: "mobile",
      user_details: { email_id: email, first_name: local, last_name: "Belay" },
    });
    return token;
  } catch (error) {
    // Zoho's account service refuses some addresses (disposable/flagged domains) outright.
    if (/spam/i.test(String(error && error.message))) {
      throw new ApiError(400, "EMAIL_REJECTED", "This email address can't be used. Try another one.");
    }
    throw error;
  }
}

async function signUp(app, body) {
  const problem = creds.validateCredentials(body.email, body.password);
  if (problem) throw new ApiError(400, problem, problem);
  const email = creds.normalizeEmail(body.email);
  if (await store.selectOne(app, "credentials", `email = ${zcql.email(email)}`)) {
    throw new ApiError(409, "EMAIL_TAKEN", "An account with this email already exists.");
  }
  // Token first: if Catalyst refuses the address, no credentials row is left behind.
  const token = await customToken(app, email);
  const { salt, passwordHash } = await creds.hashPassword(body.password);
  const userId = crypto.randomUUID();
  await store.insert(app, "credentials", { email, user_id: userId, password_hash: passwordHash, salt, failed_attempts: 0, locked_until: null });
  return { jwt_token: token.jwt_token, client_id: token.client_id, scopes: token.scopes, user_id: userId };
}

async function logIn(app, body) {
  if (creds.validateCredentials(body.email, body.password)) throw invalidCredentials();
  const email = creds.normalizeEmail(body.email);
  const row = await store.selectOne(app, "credentials", `email = ${zcql.email(email)}`);
  if (!row) {
    // Burn comparable time so response timing doesn't reveal which emails have accounts.
    await creds.hashPassword(body.password);
    throw invalidCredentials();
  }
  const now = Date.now();
  if (creds.isLockedOut(row, now)) throw new ApiError(429, "LOCKED", "Too many attempts. Try again in a few minutes.");
  const ok = await creds.verifyPassword(body.password, { salt: row.salt, passwordHash: row.password_hash });
  if (!ok) {
    await store.update(app, "credentials", row.ROWID, creds.afterFailedLogin(row, now));
    throw invalidCredentials();
  }
  if (Number(row.failed_attempts) > 0 || row.locked_until) {
    await store.update(app, "credentials", row.ROWID, { failed_attempts: 0, locked_until: null });
  }
  const token = await customToken(app, email);
  return { jwt_token: token.jwt_token, client_id: token.client_id, scopes: token.scopes, user_id: row.user_id };
}

module.exports = async (req, res) => {
  try {
    if (req.method !== "POST") throw new ApiError(405, "METHOD_NOT_ALLOWED", "POST only.");
    const app = catalyst.initialize(req, { scope: "admin" });
    const body = await readJson(req);
    const route = (req.url || "").split("?")[0].replace(/\/+$/, "");
    if (route.endsWith("/signup")) return send(res, 200, await signUp(app, body));
    if (route.endsWith("/login")) return send(res, 200, await logIn(app, body));
    throw new ApiError(404, "NOT_FOUND", "Unknown route.");
  } catch (error) {
    return sendError(res, error);
  }
};
