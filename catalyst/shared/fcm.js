"use strict";
/**
 * Firebase Cloud Messaging over the HTTP v1 API from Node — the one piece of Firebase Belay still
 * uses (docs/TECH_STACK.md §6). A straight port of the Deno sender it replaces: mint a short-lived
 * OAuth2 token from a service-account JSON (RS256 JWT, exchanged at Google's token endpoint) and
 * send one request per device token.
 *
 * The service account is read from `fcm-service-account.json` next to the function (copied in,
 * gitignored, by scripts/sync-shared.sh) or the FCM_SERVICE_ACCOUNT_JSON environment variable.
 * Without either, push is inert and every write still succeeds.
 */
const crypto = require("node:crypto");
const fs = require("node:fs");
const path = require("node:path");

const FCM_SCOPE = "https://www.googleapis.com/auth/firebase.messaging";
const TOKEN_URI = "https://oauth2.googleapis.com/token";
const STALE_ERROR_CODES = new Set(["UNREGISTERED", "INVALID_ARGUMENT"]);

let cachedToken = null;
let warnedMissingConfig = false;

function loadServiceAccount() {
  try {
    if (process.env.FCM_SERVICE_ACCOUNT_JSON) return JSON.parse(process.env.FCM_SERVICE_ACCOUNT_JSON);
    const file = path.join(__dirname, "..", "fcm-service-account.json");
    if (fs.existsSync(file)) return JSON.parse(fs.readFileSync(file, "utf8"));
  } catch (error) {
    console.error("FCM service account is unreadable", error);
    return null;
  }
  if (!warnedMissingConfig) {
    console.warn("No FCM service account configured — push notifications are disabled");
    warnedMissingConfig = true;
  }
  return null;
}

const base64Url = (input) => Buffer.from(input).toString("base64url");

function signJwt(account, nowSeconds) {
  const header = base64Url(JSON.stringify({ alg: "RS256", typ: "JWT" }));
  const claims = base64Url(
    JSON.stringify({ iss: account.client_email, scope: FCM_SCOPE, aud: account.token_uri || TOKEN_URI, iat: nowSeconds, exp: nowSeconds + 3600 }),
  );
  const unsigned = `${header}.${claims}`;
  const signature = crypto.sign("RSA-SHA256", Buffer.from(unsigned), account.private_key);
  return `${unsigned}.${base64Url(signature)}`;
}

async function accessToken(account) {
  const now = Math.floor(Date.now() / 1000);
  if (cachedToken && cachedToken.expiresAt - 60 > now) return cachedToken.value;
  const response = await fetch(account.token_uri || TOKEN_URI, {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({ grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer", assertion: signJwt(account, now) }),
  });
  if (!response.ok) throw new Error(`FCM OAuth token exchange failed: ${response.status} ${await response.text()}`);
  const json = await response.json();
  cachedToken = { value: json.access_token, expiresAt: now + json.expires_in };
  return cachedToken.value;
}

function isStaleTokenError(status, body) {
  try {
    const parsed = JSON.parse(body);
    const codes = ((parsed.error && parsed.error.details) || []).map((detail) => detail.errorCode).filter(Boolean);
    if (codes.some((code) => STALE_ERROR_CODES.has(code))) return true;
    if (parsed.error && STALE_ERROR_CODES.has(parsed.error.status)) return true;
  } catch {
    // Not JSON — fall through to the status-code heuristic.
  }
  return status === 404 || status === 400;
}

/** Sends `message` (an FCM v1 message minus `token`) to each token. Never throws. */
async function sendFcm(message, tokens) {
  const account = loadServiceAccount();
  if (!account || tokens.length === 0) return { staleTokens: [], sent: 0 };
  const bearer = await accessToken(account);
  const endpoint = `https://fcm.googleapis.com/v1/projects/${account.project_id}/messages:send`;
  const staleTokens = [];
  let sent = 0;
  await Promise.all(
    tokens.map(async (token) => {
      try {
        const response = await fetch(endpoint, {
          method: "POST",
          headers: { Authorization: `Bearer ${bearer}`, "Content-Type": "application/json" },
          body: JSON.stringify({ message: { ...message, token } }),
        });
        if (response.ok) {
          sent += 1;
          return;
        }
        const body = await response.text();
        if (isStaleTokenError(response.status, body)) staleTokens.push(token);
        else console.error(`FCM send failed (${response.status})`, body);
      } catch (error) {
        console.error("FCM send threw", error);
      }
    }),
  );
  return { staleTokens, sent };
}

module.exports = { sendFcm };
