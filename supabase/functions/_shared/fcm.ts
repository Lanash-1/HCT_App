/**
 * Firebase Cloud Messaging over the HTTP v1 API, from Deno — the one piece of Firebase Belay still
 * uses (docs/TECH_STACK.md §6): Supabase has no push service, so the tray notification for a
 * recipient whose app isn't open still goes through FCM.
 *
 * Auth is a service-account JSON in the Edge Function secret `FCM_SERVICE_ACCOUNT_JSON`
 * (Firebase console → Project settings → Service accounts → Generate new private key). We mint a
 * short-lived OAuth2 access token ourselves (RS256 JWT signed with WebCrypto, exchanged at
 * Google's token endpoint) rather than pulling in the Admin SDK, which doesn't run on Deno.
 */
import type { PushMessage } from "./buildPushMessage.ts";

interface ServiceAccount {
  project_id: string;
  client_email: string;
  private_key: string;
  token_uri?: string;
}

export interface FcmSendResult {
  /** Tokens FCM said are dead (UNREGISTERED / INVALID_ARGUMENT) — the caller should delete them. */
  staleTokens: string[];
  sent: number;
}

const FCM_SCOPE = "https://www.googleapis.com/auth/firebase.messaging";
const TOKEN_URI = "https://oauth2.googleapis.com/token";
// Error codes that mean "this token will never work again", so retrying it forever is pointless.
const STALE_ERROR_CODES = new Set(["UNREGISTERED", "INVALID_ARGUMENT"]);

let cachedToken: { value: string; expiresAt: number } | null = null;
let warnedMissingConfig = false;

function loadServiceAccount(): ServiceAccount | null {
  const raw = Deno.env.get("FCM_SERVICE_ACCOUNT_JSON");
  if (!raw) {
    if (!warnedMissingConfig) {
      console.warn("FCM_SERVICE_ACCOUNT_JSON is not set — push notifications are disabled");
      warnedMissingConfig = true;
    }
    return null;
  }
  return JSON.parse(raw) as ServiceAccount;
}

function base64Url(input: Uint8Array | string): string {
  const bytes = typeof input === "string" ? new TextEncoder().encode(input) : input;
  let binary = "";
  for (const byte of bytes) binary += String.fromCharCode(byte);
  return btoa(binary).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

function pemToPkcs8(pem: string): Uint8Array<ArrayBuffer> {
  const body = pem.replace(/-----BEGIN PRIVATE KEY-----/, "").replace(/-----END PRIVATE KEY-----/, "").replace(/\s+/g, "");
  const binary = atob(body);
  const bytes = new Uint8Array(new ArrayBuffer(binary.length));
  for (let i = 0; i < binary.length; i++) bytes[i] = binary.charCodeAt(i);
  return bytes;
}

async function signJwt(account: ServiceAccount, nowSeconds: number): Promise<string> {
  const header = base64Url(JSON.stringify({ alg: "RS256", typ: "JWT" }));
  const claims = base64Url(
    JSON.stringify({
      iss: account.client_email,
      scope: FCM_SCOPE,
      aud: account.token_uri ?? TOKEN_URI,
      iat: nowSeconds,
      exp: nowSeconds + 3600,
    }),
  );
  const unsigned = `${header}.${claims}`;
  const key = await crypto.subtle.importKey(
    "pkcs8",
    pemToPkcs8(account.private_key),
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["sign"],
  );
  const signature = await crypto.subtle.sign("RSASSA-PKCS1-v1_5", key, new TextEncoder().encode(unsigned));
  return `${unsigned}.${base64Url(new Uint8Array(signature))}`;
}

async function accessToken(account: ServiceAccount): Promise<string> {
  const now = Math.floor(Date.now() / 1000);
  // Refresh a minute early so a token never expires between the check and the send.
  if (cachedToken && cachedToken.expiresAt - 60 > now) return cachedToken.value;

  const assertion = await signJwt(account, now);
  const response = await fetch(account.token_uri ?? TOKEN_URI, {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({ grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer", assertion }),
  });
  if (!response.ok) throw new Error(`FCM OAuth token exchange failed: ${response.status} ${await response.text()}`);
  const json = (await response.json()) as { access_token: string; expires_in: number };
  cachedToken = { value: json.access_token, expiresAt: now + json.expires_in };
  return cachedToken.value;
}

/** Reads FCM's v1 error envelope for the FcmError errorCode, falling back to the HTTP status. */
function isStaleTokenError(status: number, body: string): boolean {
  try {
    const parsed = JSON.parse(body) as { error?: { details?: Array<{ errorCode?: string }>; status?: string } };
    const codes = (parsed.error?.details ?? []).map((detail) => detail.errorCode).filter(Boolean) as string[];
    if (codes.some((code) => STALE_ERROR_CODES.has(code))) return true;
    if (parsed.error?.status && STALE_ERROR_CODES.has(parsed.error.status)) return true;
  } catch {
    // Not JSON — fall through to the status-code heuristic.
  }
  return status === 404 || status === 400;
}

/**
 * Sends [message] to each device token, one request per token (v1 has no multicast endpoint).
 * Individual failures are logged, never thrown — a push must not fail the write that caused it.
 */
export async function sendFcm(message: PushMessage, tokens: string[]): Promise<FcmSendResult> {
  const account = loadServiceAccount();
  if (!account || tokens.length === 0) return { staleTokens: [], sent: 0 };

  const bearer = await accessToken(account);
  const endpoint = `https://fcm.googleapis.com/v1/projects/${account.project_id}/messages:send`;
  const staleTokens: string[] = [];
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
        if (isStaleTokenError(response.status, body)) {
          staleTokens.push(token);
        } else {
          console.error(`FCM send failed (${response.status})`, body);
        }
      } catch (error) {
        console.error("FCM send threw", error);
      }
    }),
  );

  return { staleTokens, sent };
}
