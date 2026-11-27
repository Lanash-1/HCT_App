"use strict";
/**
 * Push fan-out wiring (the old `notify` Edge Function + supabase.ts sendPush, minus the database
 * trigger that used to call it — the `api` function now calls these directly after its writes).
 * Best-effort by design: a failed push never fails the write that caused it.
 */
const store = require("./store.js");
const zcql = require("./zcql.js");
const { buildPushMessage } = require("./buildPushMessage.js");
const { resolvePushRecipientId, isPushAllowed, selectSendableTokens } = require("./pushRouting.js");
const { syncRecipients, buildSyncMessage } = require("./syncSignal.js");
const { sendFcm } = require("./fcm.js");

async function tokensFor(app, userId) {
  return selectSendableTokens(await store.select(app, "push_tokens", `user_id = ${zcql.id(userId)}`));
}

async function pruneStale(app, userId, staleTokens) {
  if (staleTokens.length === 0) return;
  const rows = await store.select(app, "push_tokens", `user_id = ${zcql.id(userId)}`);
  for (const row of rows) if (staleTokens.includes(row.token)) await store.remove(app, "push_tokens", row.ROWID);
}

async function displayNameOf(app, userId) {
  if (!userId) return undefined;
  try {
    const row = await store.selectOne(app, "users", `user_id = ${zcql.id(userId)}`);
    return (row && row.display_name) || undefined;
  } catch (error) {
    console.error("Display-name lookup failed", error);
    return undefined;
  }
}

/** A tray notification: day_complete / cheer / nudge / recap_ready. */
async function sendPush(app, { type, challenge, actorName, message }) {
  try {
    const recipientId = resolvePushRecipientId({ type, challenge });
    if (!recipientId) return;
    const profile = await store.selectOne(app, "users", `user_id = ${zcql.id(recipientId)}`);
    const recipientProfile = profile ? { notif_allow_nudge: profile.notif_allow_nudge !== false && profile.notif_allow_nudge !== "false" } : null;
    if (!isPushAllowed({ type, recipientProfile })) return;
    const tokens = await tokensFor(app, recipientId);
    if (tokens.length === 0) return;
    const payload = buildPushMessage({ type, actorName, challengeId: challenge.challenge_id, message });
    const { staleTokens } = await sendFcm(payload, tokens);
    await pruneStale(app, recipientId, staleTokens);
  } catch (error) {
    console.error(`Push (${type}) failed`, error);
  }
}

/** A silent "re-fetch this challenge" signal to the members who didn't make the change. */
async function sendSync(app, challenge, actorId) {
  try {
    for (const userId of syncRecipients(challenge, actorId)) {
      const tokens = await tokensFor(app, userId);
      if (tokens.length === 0) continue;
      const { staleTokens } = await sendFcm(buildSyncMessage(challenge.challenge_id), tokens);
      await pruneStale(app, userId, staleTokens);
    }
  } catch (error) {
    console.error("Sync signal failed", error);
  }
}

module.exports = { sendPush, sendSync, displayNameOf };
