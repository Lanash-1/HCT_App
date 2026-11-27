"use strict";
/**
 * The stand-in for Supabase Realtime (docs/TECH_STACK.md §4). Catalyst has no change feed a mobile
 * client can subscribe to, so after a write the `api` function sends the *other* member of the
 * challenge a data-only FCM message; the app's CatalystLiveQuery re-fetches when it arrives (and on
 * foreground, and on a slow fallback tick).
 *
 * Recipients are only ever the challenge's two members — the same privacy boundary as everything
 * else (CLAUDE.md: a miss is visible to the challenger and their one witness only).
 */

function syncRecipients(challenge, actorId) {
  if (!challenge) return [];
  const members = [...new Set([challenge.challenger_user_id, challenge.witness_user_id].filter(Boolean))];
  return members.filter((userId) => userId !== actorId);
}

function buildSyncMessage(challengeId) {
  // HIGH so a dozing device still wakes to refresh; data-only so nothing appears in the tray.
  return { data: { type: "sync", challenge_id: String(challengeId) }, android: { priority: "HIGH" } };
}

module.exports = { syncRecipients, buildSyncMessage };
